package com.example.itismobmco;

import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads confirmed ("Yes") paddlers from Firebase RSVPs + Users, runs the automated
 * boat-balancing algorithm, previews metrics, and saves drafts or publishes lineups.
 */
public class GenerateLineupActivity extends PrototypeActivity {

    private TextView tvPracticeContextTitle, tvPracticeContextSub;
    private TextView tvCountYes, tvCountMaybe, tvCountNo;
    private Chip chipRosterReady;
    private MaterialButton btnGenerateLineup, btnProceedToEdit, btnPublishGeneratedLineup;
    private MaterialCardView cardGeneratedResult;
    private Chip chipGeneratedStatus;
    private TextView tvLeftWeightPreview, tvRightWeightPreview, tvWeightDeltaPreview;
    private TextView tvFrontWeightPreview, tvBackWeightPreview, tvTrimDeltaPreview;
    private TextView tvStrokersSummary, tvEngineSummary, tvRocketsSummary;

    private String practiceId;
    private String userRole;
    private DatabaseReference rootRef;

    private final Map<String, User> usersById = new HashMap<>();
    private final List<SeatPaddler> confirmedPaddlers = new ArrayList<>();
    private final List<SeatPaddler> maybePaddlers = new ArrayList<>();
    private final List<SeatPaddler> allRegisteredPaddlers = new ArrayList<>();
    private SeatPaddler defaultSteerer;
    private Lineup currentLineup;

    @Override
    protected int getLayoutResource() {
        return R.layout.activity_generate_lineup;
    }

    @Override
    protected void onScreenReady() {
        practiceId = getIntent().getStringExtra("PRACTICE_ID");
        userRole = getIntent().getStringExtra("USER_ROLE");
        rootRef = FirebaseDatabase.getInstance().getReference();

        initViews();
        cardGeneratedResult.setVisibility(View.GONE);
        setupListeners();

        if (practiceId != null && !practiceId.isEmpty()) {
            loadAllData();
        } else {
            loadFirstPracticeFallback();
        }
    }

    private void initViews() {
        tvPracticeContextTitle = findViewById(R.id.tvPracticeContextTitle);
        tvPracticeContextSub = findViewById(R.id.tvPracticeContextSub);

        tvCountYes = findViewById(R.id.tvCountYes);
        tvCountMaybe = findViewById(R.id.tvCountMaybe);
        tvCountNo = findViewById(R.id.tvCountNo);
        chipRosterReady = findViewById(R.id.chipRosterReady);

        btnGenerateLineup = findViewById(R.id.btnGenerateLineup);
        btnProceedToEdit = findViewById(R.id.btnProceedToEdit);
        btnPublishGeneratedLineup = findViewById(R.id.btnPublishGeneratedLineup);

        cardGeneratedResult = findViewById(R.id.cardGeneratedResult);
        chipGeneratedStatus = findViewById(R.id.chipGeneratedStatus);
        tvLeftWeightPreview = findViewById(R.id.tvLeftWeightPreview);
        tvRightWeightPreview = findViewById(R.id.tvRightWeightPreview);
        tvWeightDeltaPreview = findViewById(R.id.tvWeightDeltaPreview);
        tvFrontWeightPreview = findViewById(R.id.tvFrontWeightPreview);
        tvBackWeightPreview = findViewById(R.id.tvBackWeightPreview);
        tvTrimDeltaPreview = findViewById(R.id.tvTrimDeltaPreview);

        tvStrokersSummary = findViewById(R.id.tvStrokersSummary);
        tvEngineSummary = findViewById(R.id.tvEngineSummary);
        tvRocketsSummary = findViewById(R.id.tvRocketsSummary);
    }

    private void setupListeners() {
        btnGenerateLineup.setOnClickListener(v -> handleGenerateClick());

        btnProceedToEdit.setOnClickListener(v -> {
            if (currentLineup == null) {
                Toast.makeText(this, "Generate a lineup first before editing.", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(GenerateLineupActivity.this, EditLineupActivity.class);
            intent.putExtra("PRACTICE_ID", practiceId);
            if (userRole != null) {
                intent.putExtra("USER_ROLE", userRole);
            }
            startActivity(intent);
        });

        btnPublishGeneratedLineup.setOnClickListener(v -> handlePublishClick());
    }

    private void loadFirstPracticeFallback() {
        rootRef.child("practices").limitToFirst(1).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                for (DataSnapshot child : snapshot.getChildren()) {
                    practiceId = child.getKey();
                    break;
                }
                if (practiceId != null && !practiceId.isEmpty()) {
                    loadAllData();
                } else {
                    tvPracticeContextTitle.setText("No Practice Found");
                    tvPracticeContextSub.setText("Create a practice first before generating a lineup.");
                    btnGenerateLineup.setEnabled(false);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(GenerateLineupActivity.this,
                        "Database error: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void loadAllData() {
        loadPracticeHeader();
        loadUsersThenRsvps();
        loadExistingLineup();
    }

    private void loadPracticeHeader() {
        rootRef.child("practices").child(practiceId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Practice practice = snapshot.getValue(Practice.class);
                if (practice != null) {
                    tvPracticeContextTitle.setText(nonEmpty(practice.getTitle()));
                    tvPracticeContextSub.setText(nonEmpty(practice.getDate()) + " • "
                            + nonEmpty(practice.getTime()) + " • " + nonEmpty(practice.getVenue()));
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }

    private void loadUsersThenRsvps() {
        rootRef.child("users").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                usersById.clear();
                allRegisteredPaddlers.clear();
                defaultSteerer = null;

                FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
                String currentUid = currentUser != null ? currentUser.getUid() : "";

                for (DataSnapshot child : snapshot.getChildren()) {
                    User user = child.getValue(User.class);
                    if (user == null) {
                        continue;
                    }
                    if (user.getUid() == null || user.getUid().isEmpty()) {
                        user.setUid(child.getKey());
                    }
                    usersById.put(user.getUid(), user);

                    if ("coach".equalsIgnoreCase(user.getRole())) {
                        if (defaultSteerer == null || user.getUid().equals(currentUid)) {
                            defaultSteerer = new SeatPaddler(
                                    user.getUid(),
                                    user.getFullName() != null ? user.getFullName() : "Coach",
                                    user.getWeight() != null && user.getWeight() > 0 ? user.getWeight() : 75.0,
                                    "either",
                                    "advanced"
                            );
                        }
                    } else {
                        SeatPaddler paddler = SeatPaddler.fromUser(user);
                        if (paddler != null) {
                            allRegisteredPaddlers.add(paddler);
                        }
                    }
                }

                loadRsvps();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(GenerateLineupActivity.this,
                        "Failed to load crew profiles: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void loadRsvps() {
        rootRef.child("rsvps").child(practiceId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                confirmedPaddlers.clear();
                maybePaddlers.clear();

                int yesCount = 0;
                int maybeCount = 0;
                int noCount = 0;

                for (DataSnapshot child : snapshot.getChildren()) {
                    String uid = child.getKey();
                    String status = extractRsvpStatus(child);
                    if (uid == null || status == null) {
                        continue;
                    }

                    User user = usersById.get(uid);
                    if ("yes".equalsIgnoreCase(status)) {
                        yesCount++;
                        if (user != null) {
                            if ("coach".equalsIgnoreCase(user.getRole())) {
                                defaultSteerer = SeatPaddler.fromUser(user);
                            } else {
                                confirmedPaddlers.add(SeatPaddler.fromUser(user));
                            }
                        }
                    } else if ("maybe".equalsIgnoreCase(status)) {
                        maybeCount++;
                        if (user != null && !"coach".equalsIgnoreCase(user.getRole())) {
                            maybePaddlers.add(SeatPaddler.fromUser(user));
                        }
                    } else if ("no".equalsIgnoreCase(status)) {
                        noCount++;
                    }
                }

                tvCountYes.setText(String.valueOf(yesCount));
                tvCountMaybe.setText(String.valueOf(maybeCount));
                tvCountNo.setText(String.valueOf(noCount));

                if (confirmedPaddlers.size() >= 20) {
                    chipRosterReady.setText("✓ Full 20-Paddler Crew Available");
                } else if (!confirmedPaddlers.isEmpty()) {
                    chipRosterReady.setText("✓ " + confirmedPaddlers.size() + " Confirmed Paddler(s) Ready");
                } else {
                    chipRosterReady.setText("No Confirmed 'Yes' Paddlers Yet");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(GenerateLineupActivity.this,
                        "Failed to load RSVPs: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void loadExistingLineup() {
        rootRef.child("lineups").child(practiceId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Lineup existing = snapshot.getValue(Lineup.class);
                if (existing != null && existing.countSeatedPaddlers() > 0) {
                    currentLineup = existing;
                    currentLineup.computeMetrics();
                    displayGeneratedMetrics(currentLineup);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }

    private void handleGenerateClick() {
        if (practiceId == null || practiceId.isEmpty()) {
            Toast.makeText(this, "No practice selected.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!confirmedPaddlers.isEmpty()) {
            generateAndSaveDraft(confirmedPaddlers, maybePaddlers);
            return;
        }

        if (!allRegisteredPaddlers.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("No 'Yes' RSVPs Yet")
                    .setMessage("No paddlers have RSVP'd 'Yes' for this practice yet. Generate a lineup using the "
                            + allRegisteredPaddlers.size() + " registered paddler(s) on the team?")
                    .setPositiveButton("Generate", (dialog, which) ->
                            generateAndSaveDraft(allRegisteredPaddlers, new ArrayList<>()))
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            Toast.makeText(this, "No paddlers found in RSVPs or registered users.", Toast.LENGTH_LONG).show();
        }
    }

    private void generateAndSaveDraft(List<SeatPaddler> pool, List<SeatPaddler> reserves) {
        Lineup generated = LineupGenerator.generate(practiceId, pool, reserves, null, defaultSteerer);
        generated.setPublished(false);

        btnGenerateLineup.setEnabled(false);
        btnGenerateLineup.setText("Generating...");

        rootRef.child("lineups").child(practiceId).setValue(generated)
                .addOnCompleteListener(this, task -> {
                    btnGenerateLineup.setEnabled(true);
                    btnGenerateLineup.setText("⚡ Generate Balanced Lineup");

                    if (task.isSuccessful()) {
                        currentLineup = generated;
                        displayGeneratedMetrics(generated);
                        Toast.makeText(GenerateLineupActivity.this,
                                "Balanced lineup generated and saved!", Toast.LENGTH_SHORT).show();
                    } else {
                        String err = task.getException() != null && task.getException().getMessage() != null
                                ? task.getException().getMessage()
                                : "Failed to save generated lineup.";
                        Toast.makeText(GenerateLineupActivity.this, "Database Error: " + err, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void handlePublishClick() {
        if (currentLineup == null) {
            Toast.makeText(this, "Generate a lineup first before publishing.", Toast.LENGTH_SHORT).show();
            return;
        }

        currentLineup.computeMetrics();
        currentLineup.setPublished(true);
        currentLineup.setUpdatedAt(System.currentTimeMillis());

        btnPublishGeneratedLineup.setEnabled(false);
        btnPublishGeneratedLineup.setText("Publishing...");

        rootRef.child("lineups").child(practiceId).setValue(currentLineup)
                .addOnCompleteListener(this, task -> {
                    btnPublishGeneratedLineup.setEnabled(true);
                    btnPublishGeneratedLineup.setText("Save & Publish Lineup");

                    if (task.isSuccessful()) {
                        Toast.makeText(GenerateLineupActivity.this,
                                "Lineup published to team!", Toast.LENGTH_SHORT).show();
                        Intent intent = new Intent(GenerateLineupActivity.this, ViewLineupActivity.class);
                        intent.putExtra("PRACTICE_ID", practiceId);
                        if (userRole != null) {
                            intent.putExtra("USER_ROLE", userRole);
                        }
                        startActivity(intent);
                        finish();
                    } else {
                        String err = task.getException() != null && task.getException().getMessage() != null
                                ? task.getException().getMessage()
                                : "Failed to publish lineup.";
                        Toast.makeText(GenerateLineupActivity.this, "Database Error: " + err, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void displayGeneratedMetrics(Lineup lineup) {
        cardGeneratedResult.setVisibility(View.VISIBLE);

        double left = lineup.getLeftWeight();
        double right = lineup.getRightWeight();
        double totalLateral = left + right;
        double leftPct = totalLateral > 0 ? (left * 100.0 / totalLateral) : 50.0;
        double rightPct = totalLateral > 0 ? (right * 100.0 / totalLateral) : 50.0;
        double lateralDiff = Math.abs(left - right);

        double front = lineup.getFrontWeight();
        double back = lineup.getBackWeight();
        double trimDiff = Math.abs(front - back);

        tvLeftWeightPreview.setText(String.format(Locale.US, "Left: %.1f kg (%.1f%%)", left, leftPct));
        tvRightWeightPreview.setText(String.format(Locale.US, "Right: %.1f kg (%.1f%%)", right, rightPct));
        tvWeightDeltaPreview.setText(String.format(Locale.US,
                "Weight Difference: %.1f kg • %s", lateralDiff, describeBalance(lateralDiff)));

        tvFrontWeightPreview.setText(String.format(Locale.US, "Front (Rows 1-5): %.1f kg", front));
        tvBackWeightPreview.setText(String.format(Locale.US, "Back (Rows 6-10): %.1f kg", back));
        tvTrimDeltaPreview.setText(String.format(Locale.US,
                "Trim Difference: %.1f kg • %s", trimDiff, describeBalance(trimDiff)));

        if (lateralDiff <= 10.0 && trimDiff <= 15.0) {
            chipGeneratedStatus.setText("Optimal Balance ✓");
        } else if (lateralDiff <= 25.0 && trimDiff <= 30.0) {
            chipGeneratedStatus.setText("Good Balance");
        } else {
            chipGeneratedStatus.setText("Review Balance");
        }

        int strokers = countRowsOccupied(lineup, 1, 2);
        int engine = countRowsOccupied(lineup, 3, 8);
        int rockets = countRowsOccupied(lineup, 9, 10);

        tvStrokersSummary.setText("• Strokers (Rows 1-2): " + strokers + " paddler(s) (Tempo & Rhythm)");
        tvEngineSummary.setText("• Engine Room (Rows 3-8): " + engine + " paddler(s) (Maximum Power)");
        tvRocketsSummary.setText("• Rockets / Stern (Rows 9-10): " + rockets + " paddler(s) (Wash Acceleration)");
    }

    private int countRowsOccupied(Lineup lineup, int startRow, int endRow) {
        int count = 0;
        for (int row = startRow; row <= endRow; row++) {
            if (lineup.getSeats().get(row + "L") != null) {
                count++;
            }
            if (lineup.getSeats().get(row + "R") != null) {
                count++;
            }
        }
        return count;
    }

    private static String describeBalance(double diffKg) {
        if (diffKg <= 5.0) {
            return "Excellent balance";
        } else if (diffKg <= 15.0) {
            return "Well balanced";
        } else {
            return "Consider fine-tuning";
        }
    }

    private static String extractRsvpStatus(DataSnapshot userSnap) {
        Object val = userSnap.getValue();
        if (val instanceof String) {
            return ((String) val).trim();
        }
        String status = userSnap.child("status").getValue(String.class);
        if (status != null) {
            return status.trim();
        }
        String response = userSnap.child("response").getValue(String.class);
        return response != null ? response.trim() : null;
    }

    private static String nonEmpty(String s) {
        return (s != null && !s.trim().isEmpty()) ? s.trim() : "-";
    }
}

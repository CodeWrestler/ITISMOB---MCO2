package com.example.itismobmco;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.Intent;
import android.view.DragEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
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
 * Allows the coach to drag-and-drop (or tap-to-swap) paddlers across seats 1L-10R and reserves,
 * shows a live balance meter updating instantly on every swap, and saves & publishes to Firebase.
 */
public class EditLineupActivity extends PrototypeActivity {

    private static final String RESERVE_PREFIX = "RESERVE:";

    private Chip chipLiveBalanceStatus;
    private TextView tvLiveLeftWeight, tvLiveWeightDiff, tvLiveRightWeight;
    private TextView tvLiveFrontWeight, tvLiveTrimDiff, tvLiveBackWeight;
    private ScrollView scrollEditLineup;
    private LinearLayout llEditRowsContainer;
    private TextView tvDrummerName, tvDrummerDetails;
    private TextView tvSteererName, tvSteererDetails;
    private TextView tvNoReserves;
    private LinearLayout llReservesContainer;
    private MaterialButton btnAutoRebalance, btnSaveAndPublishLineup;

    private String practiceId;
    private String userRole;
    private DatabaseReference rootRef;
    private Lineup currentLineup;
    private String selectedTapKey = null;

    @Override
    protected int getLayoutResource() {
        return R.layout.activity_edit_lineup;
    }

    @Override
    protected void onScreenReady() {
        practiceId = getIntent().getStringExtra("PRACTICE_ID");
        userRole = getIntent().getStringExtra("USER_ROLE");
        rootRef = FirebaseDatabase.getInstance().getReference();

        initViews();
        setupBottomButtons();

        if (practiceId != null && !practiceId.isEmpty()) {
            loadLineupFromDatabase();
        } else {
            loadFirstPracticeFallback();
        }
    }

    private void initViews() {
        chipLiveBalanceStatus = findViewById(R.id.chipLiveBalanceStatus);
        tvLiveLeftWeight = findViewById(R.id.tvLiveLeftWeight);
        tvLiveWeightDiff = findViewById(R.id.tvLiveWeightDiff);
        tvLiveRightWeight = findViewById(R.id.tvLiveRightWeight);
        tvLiveFrontWeight = findViewById(R.id.tvLiveFrontWeight);
        tvLiveTrimDiff = findViewById(R.id.tvLiveTrimDiff);
        tvLiveBackWeight = findViewById(R.id.tvLiveBackWeight);

        scrollEditLineup = findViewById(R.id.scrollEditLineup);
        llEditRowsContainer = findViewById(R.id.llEditRowsContainer);
        tvDrummerName = findViewById(R.id.tvDrummerName);
        tvDrummerDetails = findViewById(R.id.tvDrummerDetails);
        tvSteererName = findViewById(R.id.tvSteererName);
        tvSteererDetails = findViewById(R.id.tvSteererDetails);
        tvNoReserves = findViewById(R.id.tvNoReserves);
        llReservesContainer = findViewById(R.id.llReservesContainer);

        btnAutoRebalance = findViewById(R.id.btnAutoRebalance);
        btnSaveAndPublishLineup = findViewById(R.id.btnSaveAndPublishLineup);
    }

    private void setupBottomButtons() {
        btnAutoRebalance.setOnClickListener(v -> {
            if (currentLineup == null) {
                Toast.makeText(this, "No lineup loaded yet.", Toast.LENGTH_SHORT).show();
                return;
            }
            selectedTapKey = null;
            LineupGenerator.rebalance(currentLineup);
            renderAll();
            Toast.makeText(this, "Lineup re-balanced!", Toast.LENGTH_SHORT).show();
        });

        btnSaveAndPublishLineup.setOnClickListener(v -> saveAndPublishLineup());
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
                    loadLineupFromDatabase();
                } else {
                    currentLineup = new Lineup("");
                    renderAll();
                    Toast.makeText(EditLineupActivity.this,
                            "No practices found. Create a practice first.", Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(EditLineupActivity.this,
                        "Database error: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void loadLineupFromDatabase() {
        rootRef.child("lineups").child(practiceId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Lineup loaded = snapshot.getValue(Lineup.class);
                if (loaded != null) {
                    currentLineup = loaded;
                    if (currentLineup.getPracticeId() == null) {
                        currentLineup.setPracticeId(practiceId);
                    }
                    currentLineup.computeMetrics();
                    renderAll();
                } else {
                    // No lineup saved yet; initialize from confirmed RSVPs if available
                    initializeLineupFromRsvps();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(EditLineupActivity.this,
                        "Failed to load lineup: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void initializeLineupFromRsvps() {
        rootRef.child("users").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot usersSnap) {
                Map<String, User> users = new HashMap<>();
                for (DataSnapshot child : usersSnap.getChildren()) {
                    User u = child.getValue(User.class);
                    if (u != null) {
                        if (u.getUid() == null || u.getUid().isEmpty()) {
                            u.setUid(child.getKey());
                        }
                        users.put(u.getUid(), u);
                    }
                }

                rootRef.child("rsvps").child(practiceId).addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot rsvpsSnap) {
                        List<SeatPaddler> confirmed = new ArrayList<>();
                        List<SeatPaddler> reserves = new ArrayList<>();
                        SeatPaddler steerer = null;

                        for (DataSnapshot child : rsvpsSnap.getChildren()) {
                            String uid = child.getKey();
                            String status = extractRsvpStatus(child);
                            User u = uid != null ? users.get(uid) : null;
                            if (u == null || status == null) {
                                continue;
                            }
                            if ("yes".equalsIgnoreCase(status)) {
                                if ("coach".equalsIgnoreCase(u.getRole())) {
                                    steerer = SeatPaddler.fromUser(u);
                                } else {
                                    confirmed.add(SeatPaddler.fromUser(u));
                                }
                            } else if ("maybe".equalsIgnoreCase(status) && !"coach".equalsIgnoreCase(u.getRole())) {
                                reserves.add(SeatPaddler.fromUser(u));
                            }
                        }

                        currentLineup = LineupGenerator.generate(practiceId, confirmed, reserves, null, steerer);
                        renderAll();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        currentLineup = new Lineup(practiceId);
                        renderAll();
                    }
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                currentLineup = new Lineup(practiceId);
                renderAll();
            }
        });
    }

    private void renderAll() {
        if (currentLineup == null) {
            return;
        }
        currentLineup.computeMetrics();
        renderBalanceMeter();
        renderOfficers();
        renderSeatRows();
        renderReserves();
    }

    private void renderBalanceMeter() {
        double left = currentLineup.getLeftWeight();
        double right = currentLineup.getRightWeight();
        double lateralDiff = Math.abs(left - right);

        double front = currentLineup.getFrontWeight();
        double back = currentLineup.getBackWeight();
        double trimDiff = Math.abs(front - back);

        tvLiveLeftWeight.setText(String.format(Locale.US, "Left: %.1f kg", left));
        tvLiveRightWeight.setText(String.format(Locale.US, "Right: %.1f kg", right));
        tvLiveWeightDiff.setText(String.format(Locale.US, "Diff: %.1f kg", lateralDiff));

        tvLiveFrontWeight.setText(String.format(Locale.US, "Bow (Front): %.1f kg", front));
        tvLiveBackWeight.setText(String.format(Locale.US, "Stern (Back): %.1f kg", back));
        tvLiveTrimDiff.setText(String.format(Locale.US, "Trim Diff: %.1f kg", trimDiff));

        if (lateralDiff <= 10.0 && trimDiff <= 15.0) {
            chipLiveBalanceStatus.setText("Optimal Trim ✓");
        } else if (lateralDiff <= 25.0 && trimDiff <= 30.0) {
            chipLiveBalanceStatus.setText("Good Balance");
        } else {
            chipLiveBalanceStatus.setText("Needs Rebalance");
        }
    }

    private void renderOfficers() {
        SeatPaddler drummer = currentLineup.getDrummer();
        if (drummer != null) {
            tvDrummerName.setText(drummer.getFullName());
            tvDrummerDetails.setText(String.format(Locale.US, "%.0f kg • Drummer / Cadence", drummer.getWeight()));
        } else {
            tvDrummerName.setText("Unassigned");
            tvDrummerDetails.setText("Drummer / Cadence");
        }

        SeatPaddler steerer = currentLineup.getSteerer();
        if (steerer != null) {
            tvSteererName.setText(steerer.getFullName());
            tvSteererDetails.setText(String.format(Locale.US, "%.0f kg • Steerer / Helm", steerer.getWeight()));
        } else {
            tvSteererName.setText("Coach / Steerer");
            tvSteererDetails.setText("Steerer / Helm");
        }
    }

    private void renderSeatRows() {
        llEditRowsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int row = 1; row <= 10; row++) {
            View rowView = inflater.inflate(R.layout.item_edit_seat_row, llEditRowsContainer, false);
            TextView tvRowNum = rowView.findViewById(R.id.tvEditRowNumber);
            tvRowNum.setText(String.valueOf(row));

            String leftKey = row + "L";
            MaterialCardView cardLeft = rowView.findViewById(R.id.cardSeatLeft);
            TextView badgeLeft = rowView.findViewById(R.id.tvSeatBadgeLeft);
            TextView nameLeft = rowView.findViewById(R.id.tvSeatNameLeft);
            TextView detailsLeft = rowView.findViewById(R.id.tvSeatDetailsLeft);
            TextView handleLeft = rowView.findViewById(R.id.tvDragHandleLeft);
            bindSeatCard(cardLeft, badgeLeft, nameLeft, detailsLeft, handleLeft, leftKey, row, "left");

            String rightKey = row + "R";
            MaterialCardView cardRight = rowView.findViewById(R.id.cardSeatRight);
            TextView badgeRight = rowView.findViewById(R.id.tvSeatBadgeRight);
            TextView nameRight = rowView.findViewById(R.id.tvSeatNameRight);
            TextView detailsRight = rowView.findViewById(R.id.tvSeatDetailsRight);
            TextView handleRight = rowView.findViewById(R.id.tvDragHandleRight);
            bindSeatCard(cardRight, badgeRight, nameRight, detailsRight, handleRight, rightKey, row, "right");

            llEditRowsContainer.addView(rowView);
        }
    }

    private void bindSeatCard(MaterialCardView card, TextView badge, TextView tvName,
                              TextView tvDetails, TextView tvHandle,
                              String seatKey, int row, String seatSide) {
        badge.setText(seatKey);
        SeatPaddler paddler = currentLineup.getSeats().get(seatKey);

        if (paddler != null) {
            tvName.setText(paddler.getFullName());
            tvName.setTextColor(ContextCompat.getColor(this, R.color.black));
            String pref = capitalize(paddler.getPreferredSide());
            String roleLabel = Lineup.rowSectionLabel(row);
            String mismatchWarn = (!"either".equalsIgnoreCase(paddler.getPreferredSide())
                    && !seatSide.equalsIgnoreCase(paddler.getPreferredSide())) ? " ⚠" : "";
            tvDetails.setText(String.format(Locale.US, "%.0f kg • %s • %s%s",
                    paddler.getWeight(), pref, roleLabel, mismatchWarn));
            tvHandle.setVisibility(View.VISIBLE);
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.white));
        } else {
            tvName.setText("Empty Seat");
            tvName.setTextColor(ContextCompat.getColor(this, R.color.green_primary));
            tvDetails.setText("Drop paddler • " + Lineup.rowSectionLabel(row));
            tvHandle.setVisibility(View.INVISIBLE);
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.green_background));
        }

        updateSelectionStroke(card, seatKey);
        attachDragAndTapHandlers(card, seatKey, paddler != null);
    }

    private void renderReserves() {
        llReservesContainer.removeAllViews();
        Map<String, SeatPaddler> reserves = currentLineup.getReserves();

        if (reserves.isEmpty()) {
            tvNoReserves.setVisibility(View.VISIBLE);
            return;
        }

        tvNoReserves.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (Map.Entry<String, SeatPaddler> entry : reserves.entrySet()) {
            String rKey = entry.getKey();
            SeatPaddler paddler = entry.getValue();
            if (paddler == null) {
                continue;
            }

            View itemView = inflater.inflate(R.layout.item_reserve_paddler, llReservesContainer, false);
            MaterialCardView card = itemView.findViewById(R.id.cardReservePaddler);
            TextView tvName = itemView.findViewById(R.id.tvReserveName);
            TextView tvDetails = itemView.findViewById(R.id.tvReserveDetails);

            tvName.setText(paddler.getFullName());
            tvDetails.setText(String.format(Locale.US, "%.0f kg • %s • %s",
                    paddler.getWeight(),
                    capitalize(paddler.getPreferredSide()),
                    capitalize(paddler.getExperienceLevel())));

            String fullKey = RESERVE_PREFIX + rKey;
            updateSelectionStroke(card, fullKey);
            attachDragAndTapHandlers(card, fullKey, true);

            llReservesContainer.addView(itemView);
        }
    }

    private void updateSelectionStroke(MaterialCardView card, String key) {
        if (key.equals(selectedTapKey)) {
            card.setStrokeColor(ContextCompat.getColor(this, R.color.green_primary));
            card.setStrokeWidth(dpToPx(2));
        } else {
            card.setStrokeWidth(0);
        }
    }

    private void attachDragAndTapHandlers(MaterialCardView card, String targetKey, boolean hasPaddler) {
        if (hasPaddler) {
            card.setOnLongClickListener(v -> {
                selectedTapKey = null;
                ClipData data = ClipData.newPlainText("lineup_swap", targetKey);
                View.DragShadowBuilder shadow = new View.DragShadowBuilder(v);
                v.startDragAndDrop(data, shadow, targetKey, 0);
                return true;
            });
        } else {
            card.setOnLongClickListener(null);
        }

        card.setOnClickListener(v -> {
            if (selectedTapKey == null) {
                if (!hasPaddler) {
                    Toast.makeText(this, "Tap or drag a paddler to move into this seat.", Toast.LENGTH_SHORT).show();
                    return;
                }
                selectedTapKey = targetKey;
                renderAll();
            } else if (selectedTapKey.equals(targetKey)) {
                selectedTapKey = null;
                renderAll();
            } else {
                String source = selectedTapKey;
                selectedTapKey = null;
                swapPositions(source, targetKey);
            }
        });

        card.setOnDragListener((v, event) -> {
            switch (event.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED:
                    return event.getClipDescription() != null
                            && event.getClipDescription().hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN);

                case DragEvent.ACTION_DRAG_ENTERED:
                    card.setStrokeColor(ContextCompat.getColor(this, R.color.green_primary));
                    card.setStrokeWidth(dpToPx(2));
                    return true;

                case DragEvent.ACTION_DRAG_LOCATION:
                    autoScrollIfNearEdge(v, event.getY());
                    return true;

                case DragEvent.ACTION_DRAG_EXITED:
                case DragEvent.ACTION_DRAG_ENDED:
                    updateSelectionStroke(card, targetKey);
                    return true;

                case DragEvent.ACTION_DROP:
                    card.setStrokeWidth(0);
                    if (event.getClipData() != null && event.getClipData().getItemCount() > 0) {
                        CharSequence text = event.getClipData().getItemAt(0).getText();
                        if (text != null) {
                            String sourceKey = text.toString();
                            if (!sourceKey.equals(targetKey)) {
                                swapPositions(sourceKey, targetKey);
                            }
                        }
                    }
                    return true;

                default:
                    return false;
            }
        });
    }

    private void autoScrollIfNearEdge(View targetView, float localY) {
        if (scrollEditLineup == null) {
            return;
        }
        int[] targetLoc = new int[2];
        int[] scrollLoc = new int[2];
        targetView.getLocationOnScreen(targetLoc);
        scrollEditLineup.getLocationOnScreen(scrollLoc);

        float yInScroll = (targetLoc[1] - scrollLoc[1]) + localY;
        int threshold = dpToPx(64);
        int scrollStep = dpToPx(14);

        if (yInScroll < threshold) {
            scrollEditLineup.smoothScrollBy(0, -scrollStep);
        } else if (yInScroll > scrollEditLineup.getHeight() - threshold) {
            scrollEditLineup.smoothScrollBy(0, scrollStep);
        }
    }

    /**
     * Swaps two positions in currentLineup (seat <-> seat, seat <-> reserve, or reserve <-> reserve)
     * and immediately refreshes the seats, reserves, and live balance meter.
     */
    private void swapPositions(String keyA, String keyB) {
        SeatPaddler paddlerA = getPaddlerAt(keyA);
        SeatPaddler paddlerB = getPaddlerAt(keyB);

        if (paddlerA == null && paddlerB == null) {
            return;
        }

        setPaddlerAt(keyA, paddlerB);
        setPaddlerAt(keyB, paddlerA);

        currentLineup.computeMetrics();
        currentLineup.setUpdatedAt(System.currentTimeMillis());
        renderAll();
    }

    private SeatPaddler getPaddlerAt(String key) {
        if (key.startsWith(RESERVE_PREFIX)) {
            return currentLineup.getReserves().get(key.substring(RESERVE_PREFIX.length()));
        }
        return currentLineup.getSeats().get(key);
    }

    private void setPaddlerAt(String key, SeatPaddler paddler) {
        if (key.startsWith(RESERVE_PREFIX)) {
            String rKey = key.substring(RESERVE_PREFIX.length());
            if (paddler == null) {
                currentLineup.getReserves().remove(rKey);
            } else {
                currentLineup.getReserves().put(rKey, paddler);
            }
        } else {
            if (paddler == null) {
                currentLineup.getSeats().remove(key);
            } else {
                currentLineup.getSeats().put(key, paddler);
            }
        }
    }

    private void saveAndPublishLineup() {
        if (currentLineup == null || practiceId == null || practiceId.isEmpty()) {
            Toast.makeText(this, "No practice lineup to publish.", Toast.LENGTH_SHORT).show();
            return;
        }

        currentLineup.setPracticeId(practiceId);
        currentLineup.computeMetrics();
        currentLineup.setPublished(true);
        currentLineup.setUpdatedAt(System.currentTimeMillis());

        btnSaveAndPublishLineup.setEnabled(false);
        btnSaveAndPublishLineup.setText("Publishing...");

        rootRef.child("lineups").child(practiceId).setValue(currentLineup)
                .addOnCompleteListener(this, task -> {
                    btnSaveAndPublishLineup.setEnabled(true);
                    btnSaveAndPublishLineup.setText("Save & Publish");

                    if (task.isSuccessful()) {
                        Toast.makeText(EditLineupActivity.this,
                                "Lineup saved and published!", Toast.LENGTH_SHORT).show();
                        Intent intent = new Intent(EditLineupActivity.this, ViewLineupActivity.class);
                        intent.putExtra("PRACTICE_ID", practiceId);
                        if (userRole != null) {
                            intent.putExtra("USER_ROLE", userRole);
                        }
                        startActivity(intent);
                        finish();
                    } else {
                        String err = task.getException() != null && task.getException().getMessage() != null
                                ? task.getException().getMessage()
                                : "Failed to save lineup.";
                        Toast.makeText(EditLineupActivity.this, "Database Error: " + err, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private static String capitalize(String s) {
        if (s == null || s.trim().isEmpty()) {
            return "Either";
        }
        String lower = s.trim().toLowerCase(Locale.US);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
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
}

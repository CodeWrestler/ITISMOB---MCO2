package com.example.itismobmco;

import android.content.Intent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

/**
 * Displays details for a selected practice and forwards PRACTICE_ID to Lineup, RSVP, and Plan screens.
 */
public class PracticeDetailsActivity extends PrototypeActivity {

    private Chip chipEventType;
    private TextView tvPracticeTitle, tvPracticeDate, tvPracticeTime, tvPracticeVenue, tvRsvpDeadline;
    private TextView tvLineupStatus, tvYourSeat;

    private String practiceId;
    private String userRole;
    private String currentUid = "";

    private DatabaseReference practiceRef;
    private DatabaseReference lineupRef;
    private ValueEventListener practiceListener;
    private ValueEventListener lineupListener;

    @Override
    protected int getLayoutResource() {
        return R.layout.activity_practice_details;
    }

    @Override
    protected void onScreenReady() {
        practiceId = getIntent().getStringExtra("PRACTICE_ID");
        userRole = getIntent().getStringExtra("USER_ROLE");

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            currentUid = user.getUid();
        }

        initViews();
        setupNavigation();

        if (practiceId != null && !practiceId.isEmpty()) {
            loadPracticeAndLineup(practiceId);
        } else {
            loadFirstPracticeFallback();
        }
    }

    private void initViews() {
        chipEventType = findViewById(R.id.chipEventType);
        tvPracticeTitle = findViewById(R.id.tvPracticeTitle);
        tvPracticeDate = findViewById(R.id.tvPracticeDate);
        tvPracticeTime = findViewById(R.id.tvPracticeTime);
        tvPracticeVenue = findViewById(R.id.tvPracticeVenue);
        tvRsvpDeadline = findViewById(R.id.tvRsvpDeadline);
        tvLineupStatus = findViewById(R.id.tvLineupStatus);
        tvYourSeat = findViewById(R.id.tvYourSeat);
    }

    private void setupNavigation() {
        View btnViewLineup = findViewById(R.id.btnViewLineup);
        btnViewLineup.setOnClickListener(v -> launchWithContext(ViewLineupActivity.class));

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        Map<Integer, Class<? extends AppCompatActivity>> destinations = new HashMap<>();

        int rsvpId = View.generateViewId();
        destinations.put(rsvpId, RsvpActivity.class);
        toolbar.getMenu().add(Menu.NONE, rsvpId, Menu.NONE, "RSVP")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);

        int planId = View.generateViewId();
        destinations.put(planId, AttachTrainingPlanActivity.class);
        toolbar.getMenu().add(Menu.NONE, planId, Menu.NONE, "Training plan")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);

        int genId = View.generateViewId();
        destinations.put(genId, GenerateLineupActivity.class);
        toolbar.getMenu().add(Menu.NONE, genId, Menu.NONE, "Generate lineup")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);

        int attId = View.generateViewId();
        destinations.put(attId, AttendanceRecordActivity.class);
        toolbar.getMenu().add(Menu.NONE, attId, Menu.NONE, "Attendance")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);

        toolbar.setOnMenuItemClickListener(item -> {
            Class<? extends AppCompatActivity> dest = destinations.get(item.getItemId());
            if (dest == null) {
                return false;
            }
            launchWithContext(dest);
            return true;
        });
    }

    private void launchWithContext(Class<? extends AppCompatActivity> destination) {
        Intent intent = new Intent(this, destination);
        if (practiceId != null) {
            intent.putExtra("PRACTICE_ID", practiceId);
        }
        if (userRole != null) {
            intent.putExtra("USER_ROLE", userRole);
        }
        startActivity(intent);
    }

    private void loadFirstPracticeFallback() {
        FirebaseDatabase.getInstance().getReference("practices").limitToFirst(1)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        for (DataSnapshot child : snapshot.getChildren()) {
                            practiceId = child.getKey();
                            if (practiceId != null) {
                                loadPracticeAndLineup(practiceId);
                            }
                            break;
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                    }
                });
    }

    private void loadPracticeAndLineup(String id) {
        FirebaseDatabase db = FirebaseDatabase.getInstance();
        practiceRef = db.getReference("practices").child(id);
        lineupRef = db.getReference("lineups").child(id);

        practiceListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Practice practice = snapshot.getValue(Practice.class);
                if (practice != null) {
                    chipEventType.setText("race".equalsIgnoreCase(practice.getEventType()) ? "Race" : "Practice");
                    tvPracticeTitle.setText(nonEmpty(practice.getTitle()));
                    tvPracticeDate.setText(nonEmpty(practice.getDate()));
                    tvPracticeTime.setText(nonEmpty(practice.getTime()));
                    tvPracticeVenue.setText(nonEmpty(practice.getVenue()));
                    tvRsvpDeadline.setText(nonEmpty(practice.getRsvpDeadline()));
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };

        lineupListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Lineup lineup = snapshot.getValue(Lineup.class);
                if (lineup == null) {
                    tvLineupStatus.setText("Lineup not generated yet");
                    tvYourSeat.setText("Your seat: Pending");
                    return;
                }

                if (lineup.isPublished()) {
                    tvLineupStatus.setText("Lineup published ✓");
                } else {
                    tvLineupStatus.setText("Draft lineup (not yet published)");
                }

                if (!lineup.isPublished() && "paddler".equalsIgnoreCase(userRole)) {
                    tvYourSeat.setText("Your seat: Awaiting publication");
                    return;
                }

                String seatKey = lineup.findSeatKeyForUser(currentUid);
                if (seatKey == null) {
                    if ("coach".equalsIgnoreCase(userRole)) {
                        tvYourSeat.setText("Coach View • " + lineup.countSeatedPaddlers() + " paddlers seated");
                    } else {
                        tvYourSeat.setText("Your seat: Not assigned");
                    }
                } else if ("DRUMMER".equals(seatKey)) {
                    tvYourSeat.setText("Your seat: Drummer (Bow)");
                } else if ("STEERER".equals(seatKey)) {
                    tvYourSeat.setText("Your seat: Steerer (Stern)");
                } else {
                    String side = seatKey.endsWith("L") ? "Left" : "Right";
                    String row = seatKey.substring(0, seatKey.length() - 1);
                    tvYourSeat.setText("Your seat: Row " + row + ", " + side);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };

        practiceRef.addValueEventListener(practiceListener);
        lineupRef.addValueEventListener(lineupListener);
    }

    private static String nonEmpty(String s) {
        return (s != null && !s.trim().isEmpty()) ? s.trim() : "-";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (practiceRef != null && practiceListener != null) {
            practiceRef.removeEventListener(practiceListener);
        }
        if (lineupRef != null && lineupListener != null) {
            lineupRef.removeEventListener(lineupListener);
        }
    }
}

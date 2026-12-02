package com.example.itismobmco;

import android.content.Intent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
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

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Displays the published boat lineup from Firebase Realtime Database,
 * highlighting the logged-in paddler's assigned seat and showing all 10 rows and balance metrics.
 */
public class ViewLineupActivity extends PrototypeActivity {

    private TextView tvViewLineupPracticeTitle, tvViewLineupPracticeDate;
    private Chip chipLineupPublished;
    private TextView tvYourSeatBadge, tvYourSeatHighlight, tvYourSeatRole, tvYourRowPartner, tvYourSeatTip;
    private TextView tvBoatLineupCountSub;
    private MaterialCardView cardUnpublishedNotice;
    private TextView tvUnpublishedNotice;
    private LinearLayout llViewRowsContainer;
    private TextView tvViewDrummer, tvViewSteerer;
    private TextView tvViewLeftWeight, tvViewRightWeight, tvViewLateralBalance, tvViewTotalMass;
    private MaterialButton btnCheckInPrompt;

    private String practiceId;
    private String userRole;
    private String currentUid = "";

    private DatabaseReference rootRef;
    private DatabaseReference lineupRef;
    private ValueEventListener lineupListener;
    private Lineup latestLineup;

    @Override
    protected int getLayoutResource() {
        return R.layout.activity_view_lineup;
    }

    @Override
    protected void onScreenReady() {
        practiceId = getIntent().getStringExtra("PRACTICE_ID");
        userRole = getIntent().getStringExtra("USER_ROLE");
        rootRef = FirebaseDatabase.getInstance().getReference();

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            currentUid = user.getUid();
        }

        initViews();
        setupToolbarAndActions();
        fetchUserRoleIfNeeded();

        if (practiceId != null && !practiceId.isEmpty()) {
            loadPracticeAndLineup();
        } else {
            loadFirstPracticeFallback();
        }
    }

    private void initViews() {
        tvViewLineupPracticeTitle = findViewById(R.id.tvViewLineupPracticeTitle);
        tvViewLineupPracticeDate = findViewById(R.id.tvViewLineupPracticeDate);
        chipLineupPublished = findViewById(R.id.chipLineupPublished);

        tvYourSeatBadge = findViewById(R.id.tvYourSeatBadge);
        tvYourSeatHighlight = findViewById(R.id.tvYourSeatHighlight);
        tvYourSeatRole = findViewById(R.id.tvYourSeatRole);
        tvYourRowPartner = findViewById(R.id.tvYourRowPartner);
        tvYourSeatTip = findViewById(R.id.tvYourSeatTip);

        tvBoatLineupCountSub = findViewById(R.id.tvBoatLineupCountSub);
        cardUnpublishedNotice = findViewById(R.id.cardUnpublishedNotice);
        tvUnpublishedNotice = findViewById(R.id.tvUnpublishedNotice);
        llViewRowsContainer = findViewById(R.id.llViewRowsContainer);

        tvViewDrummer = findViewById(R.id.tvViewDrummer);
        tvViewSteerer = findViewById(R.id.tvViewSteerer);

        tvViewLeftWeight = findViewById(R.id.tvViewLeftWeight);
        tvViewRightWeight = findViewById(R.id.tvViewRightWeight);
        tvViewLateralBalance = findViewById(R.id.tvViewLateralBalance);
        tvViewTotalMass = findViewById(R.id.tvViewTotalMass);

        btnCheckInPrompt = findViewById(R.id.btnCheckInPrompt);
    }

    private void setupToolbarAndActions() {
        btnCheckInPrompt.setOnClickListener(v -> launchWithContext(CheckInActivity.class));

        MaterialToolbar toolbar = findViewById(R.id.toolbarViewLineup);
        Map<Integer, Class<? extends AppCompatActivity>> destinations = new HashMap<>();

        int detailsId = View.generateViewId();
        destinations.put(detailsId, PracticeDetailsActivity.class);
        toolbar.getMenu().add(Menu.NONE, detailsId, Menu.NONE, "Practice details")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);

        int editId = View.generateViewId();
        destinations.put(editId, EditLineupActivity.class);
        toolbar.getMenu().add(Menu.NONE, editId, Menu.NONE, "Edit lineup")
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
            if (dest == EditLineupActivity.class && "paddler".equalsIgnoreCase(userRole)) {
                Toast.makeText(this, "Only coaches can edit the lineup.", Toast.LENGTH_SHORT).show();
                return true;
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

    private void fetchUserRoleIfNeeded() {
        if (currentUid.isEmpty() || userRole != null) {
            return;
        }
        rootRef.child("users").child(currentUid).child("role")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String role = snapshot.getValue(String.class);
                        if (role != null) {
                            userRole = role;
                            if (latestLineup != null) {
                                renderLineup(latestLineup);
                            }
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                    }
                });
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
                    loadPracticeAndLineup();
                } else {
                    renderEmptyLineup("No practices scheduled yet.");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(ViewLineupActivity.this,
                        "Database error: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void loadPracticeAndLineup() {
        rootRef.child("practices").child(practiceId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Practice practice = snapshot.getValue(Practice.class);
                if (practice != null) {
                    tvViewLineupPracticeTitle.setText(nonEmpty(practice.getTitle()));
                    tvViewLineupPracticeDate.setText(nonEmpty(practice.getDate())
                            + " • " + nonEmpty(practice.getTime())
                            + " • " + nonEmpty(practice.getVenue()));
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });

        lineupRef = rootRef.child("lineups").child(practiceId);
        lineupListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Lineup lineup = snapshot.getValue(Lineup.class);
                latestLineup = lineup;
                if (lineup == null) {
                    renderEmptyLineup("No lineup has been created for this practice yet.");
                } else {
                    lineup.computeMetrics();
                    renderLineup(lineup);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(ViewLineupActivity.this,
                        "Failed to load lineup: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        };
        lineupRef.addValueEventListener(lineupListener);
    }

    private void renderEmptyLineup(String message) {
        chipLineupPublished.setText("Not Published");
        tvYourSeatBadge.setText("PENDING");
        tvYourSeatHighlight.setText("No Lineup Yet");
        tvYourSeatRole.setText(message);
        tvYourRowPartner.setText("-");
        tvYourSeatTip.setText("Check back once the coach generates and publishes the lineup.");

        tvBoatLineupCountSub.setText("0 Paddlers Seated");
        cardUnpublishedNotice.setVisibility(View.VISIBLE);
        tvUnpublishedNotice.setText(message);
        llViewRowsContainer.removeAllViews();

        tvViewDrummer.setText("Unassigned");
        tvViewSteerer.setText("Unassigned");
        tvViewLeftWeight.setText("Left Side Weight: 0.0 kg");
        tvViewRightWeight.setText("Right Side Weight: 0.0 kg");
        tvViewLateralBalance.setText("⚖️ Lateral Balance: 0.0 kg difference");
        tvViewTotalMass.setText("Total Crew Mass: 0.0 kg (0 paddlers)");
    }

    private void renderLineup(Lineup lineup) {
        boolean isPaddler = "paddler".equalsIgnoreCase(userRole);
        if (!lineup.isPublished() && isPaddler) {
            chipLineupPublished.setText("Pending Publish");
            tvYourSeatBadge.setText("PENDING");
            tvYourSeatHighlight.setText("Lineup Not Published Yet");
            tvYourSeatRole.setText("Your coach is finalizing the boat seating.");
            tvYourRowPartner.setText("-");
            tvYourSeatTip.setText("You will see your assigned seat here once the lineup is published.");

            tvBoatLineupCountSub.setText("Awaiting coach publication");
            cardUnpublishedNotice.setVisibility(View.VISIBLE);
            tvUnpublishedNotice.setText("The boat lineup will appear here once published by your coach.");
            llViewRowsContainer.removeAllViews();

            tvViewDrummer.setText("Pending");
            tvViewSteerer.setText("Pending");
            tvViewLeftWeight.setText("Left Side Weight: -");
            tvViewRightWeight.setText("Right Side Weight: -");
            tvViewLateralBalance.setText("⚖️ Lateral Balance: Pending publication");
            tvViewTotalMass.setText("Total Crew Mass: -");
            return;
        }

        cardUnpublishedNotice.setVisibility(View.GONE);
        chipLineupPublished.setText(lineup.isPublished() ? "Published ✓" : "Draft Preview");

        renderHeroSeatCard(lineup);
        renderOfficers(lineup);
        renderBoatRows(lineup);
        renderStats(lineup);
    }

    private void renderHeroSeatCard(Lineup lineup) {
        String seatKey = lineup.findSeatKeyForUser(currentUid);

        if (seatKey != null) {
            if ("DRUMMER".equals(seatKey)) {
                tvYourSeatBadge.setText("DRUMMER");
                tvYourSeatHighlight.setText("Drummer (Bow)");
                tvYourSeatRole.setText("Section: Bow / Cadence Keeper");
                tvYourRowPartner.setText("All 10 Rows follow your beat");
                tvYourSeatTip.setText("Set a clear, steady stroke rhythm from the bow.");
                return;
            }
            if ("STEERER".equals(seatKey)) {
                tvYourSeatBadge.setText("STEERER");
                tvYourSeatHighlight.setText("Steerer / Helm (Stern)");
                tvYourSeatRole.setText("Section: Stern / Navigation");
                tvYourRowPartner.setText("Full boat steering control");
                tvYourSeatTip.setText("Keep the boat tracking straight and call commands clearly.");
                return;
            }

            int row = Integer.parseInt(seatKey.substring(0, seatKey.length() - 1));
            boolean isLeft = seatKey.endsWith("L");
            String sideName = isLeft ? "Left" : "Right";
            String partnerKey = row + (isLeft ? "R" : "L");
            SeatPaddler partner = lineup.getSeats().get(partnerKey);

            tvYourSeatBadge.setText("SEAT " + seatKey);
            tvYourSeatHighlight.setText("Row " + row + " — " + sideName + " Side");
            tvYourSeatRole.setText("Section: " + sectionDescription(row));
            if (partner != null) {
                tvYourRowPartner.setText(String.format(Locale.US, "%s (%.0f kg • %s)",
                        partner.getFullName(), partner.getWeight(), capitalize(partner.getPreferredSide())));
            } else {
                tvYourRowPartner.setText("No partner assigned (" + partnerKey + " open)");
            }
            tvYourSeatTip.setText(sectionTip(row));
            return;
        }

        // Not seated in boat: check reserves or coach role
        boolean inReserves = false;
        if (!currentUid.isEmpty()) {
            for (SeatPaddler r : lineup.getReserves().values()) {
                if (r != null && currentUid.equals(r.getUid())) {
                    inReserves = true;
                    break;
                }
            }
        }

        if (inReserves) {
            tvYourSeatBadge.setText("RESERVE");
            tvYourSeatHighlight.setText("Bench / Reserve");
            tvYourSeatRole.setText("Section: Standby Crew");
            tvYourRowPartner.setText("Ready to sub into any seat");
            tvYourSeatTip.setText("Stay warmed up and ready in case a seat opens up.");
        } else if ("coach".equalsIgnoreCase(userRole)) {
            tvYourSeatBadge.setText("COACH");
            tvYourSeatHighlight.setText("Coach Overview");
            tvYourSeatRole.setText(lineup.countSeatedPaddlers() + " paddler(s) seated across 10 rows");
            tvYourRowPartner.setText(lineup.getReserves().size() + " reserve(s) on bench");
            tvYourSeatTip.setText("Use the top-right menu to edit or rebalance seats anytime.");
        } else {
            tvYourSeatBadge.setText("UNASSIGNED");
            tvYourSeatHighlight.setText("Not Assigned to a Seat");
            tvYourSeatRole.setText("Confirm RSVP 'Yes' or contact your coach.");
            tvYourRowPartner.setText("-");
            tvYourSeatTip.setText("Ask your coach if you should be added to the boat or reserves.");
        }
    }

    private void renderOfficers(Lineup lineup) {
        SeatPaddler drummer = lineup.getDrummer();
        if (drummer != null) {
            tvViewDrummer.setText(String.format(Locale.US, "%s (%.0f kg)",
                    drummer.getFullName(), drummer.getWeight()));
        } else {
            tvViewDrummer.setText("Unassigned");
        }

        SeatPaddler steerer = lineup.getSteerer();
        if (steerer != null) {
            tvViewSteerer.setText(String.format(Locale.US, "%s (%.0f kg)",
                    steerer.getFullName(), steerer.getWeight()));
        } else {
            tvViewSteerer.setText("Coach / Steerer");
        }
    }

    private void renderBoatRows(Lineup lineup) {
        llViewRowsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        int seatedCount = lineup.countSeatedPaddlers();
        tvBoatLineupCountSub.setText(seatedCount + " Paddler(s) Seated • 10-Row Standard Boat");

        for (int row = 1; row <= 10; row++) {
            View rowView = inflater.inflate(R.layout.item_view_seat_row, llViewRowsContainer, false);
            TextView tvRowNum = rowView.findViewById(R.id.tvViewRowNumber);
            tvRowNum.setText(String.valueOf(row));

            MaterialCardView cardLeft = rowView.findViewById(R.id.cardViewSeatLeft);
            TextView nameLeft = rowView.findViewById(R.id.tvViewSeatNameLeft);
            TextView detailsLeft = rowView.findViewById(R.id.tvViewSeatDetailsLeft);
            bindViewSeatCard(cardLeft, nameLeft, detailsLeft, lineup.getSeats().get(row + "L"), row, "Left");

            MaterialCardView cardRight = rowView.findViewById(R.id.cardViewSeatRight);
            TextView nameRight = rowView.findViewById(R.id.tvViewSeatNameRight);
            TextView detailsRight = rowView.findViewById(R.id.tvViewSeatDetailsRight);
            bindViewSeatCard(cardRight, nameRight, detailsRight, lineup.getSeats().get(row + "R"), row, "Right");

            llViewRowsContainer.addView(rowView);
        }
    }

    private void bindViewSeatCard(MaterialCardView card, TextView tvName, TextView tvDetails,
                                  SeatPaddler paddler, int row, String sideLabel) {
        if (paddler == null) {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.green_background));
            card.setStrokeWidth(0);
            tvName.setText("Open Seat");
            tvName.setTextColor(ContextCompat.getColor(this, R.color.green_primary));
            tvDetails.setText(row + sideLabel.substring(0, 1) + " • " + Lineup.rowSectionLabel(row));
            tvDetails.setTextColor(ContextCompat.getColor(this, R.color.green_primary));
            return;
        }

        boolean isCurrentUser = !currentUid.isEmpty() && currentUid.equals(paddler.getUid());
        if (isCurrentUser) {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.green_light));
            card.setStrokeColor(ContextCompat.getColor(this, R.color.green_primary));
            card.setStrokeWidth(dpToPx(2));
            tvName.setText("★ YOU (" + paddler.getFullName() + ")");
            tvName.setTextColor(ContextCompat.getColor(this, R.color.green_dark));
            tvDetails.setText(String.format(Locale.US, "%.0f kg • %s • %s",
                    paddler.getWeight(), sideLabel, Lineup.rowSectionLabel(row)));
            tvDetails.setTextColor(ContextCompat.getColor(this, R.color.black));
        } else {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.white));
            card.setStrokeWidth(0);
            tvName.setText(paddler.getFullName());
            tvName.setTextColor(ContextCompat.getColor(this, R.color.black));
            tvDetails.setText(String.format(Locale.US, "%.0f kg • %s",
                    paddler.getWeight(), Lineup.rowSectionLabel(row)));
            tvDetails.setTextColor(ContextCompat.getColor(this, R.color.green_primary));
        }
    }

    private void renderStats(Lineup lineup) {
        double left = lineup.getLeftWeight();
        double right = lineup.getRightWeight();
        double lateralDiff = Math.abs(left - right);

        double officersWeight = 0;
        int officersCount = 0;
        if (lineup.getDrummer() != null) {
            officersWeight += lineup.getDrummer().getWeight();
            officersCount++;
        }
        if (lineup.getSteerer() != null) {
            officersWeight += lineup.getSteerer().getWeight();
            officersCount++;
        }

        double totalMass = left + right + officersWeight;
        int seated = lineup.countSeatedPaddlers();

        tvViewLeftWeight.setText(String.format(Locale.US, "Left Side Weight: %.1f kg", left));
        tvViewRightWeight.setText(String.format(Locale.US, "Right Side Weight: %.1f kg", right));
        String statusWord = lateralDiff <= 10.0 ? "Balanced" : (lateralDiff <= 25.0 ? "Moderate" : "Uneven");
        tvViewLateralBalance.setText(String.format(Locale.US,
                "⚖️ Lateral Balance: %.1f kg difference (%s)", lateralDiff, statusWord));
        tvViewTotalMass.setText(String.format(Locale.US,
                "Total Crew Mass: %.1f kg (%d paddler(s) + %d officer(s))",
                totalMass, seated, officersCount));
    }

    private static String sectionDescription(int row) {
        if (row <= 2) {
            return "Strokers (Tempo & Rhythm)";
        } else if (row <= 8) {
            return "Engine Room (Power House)";
        } else {
            return "Rockets / Stern (Acceleration)";
        }
    }

    private static String sectionTip(int row) {
        if (row <= 2) {
            return "Set a clean, consistent stroke rate for the entire boat to follow.";
        } else if (row <= 8) {
            return "Sync your stroke rhythm with Rows 1 & 2 and deliver continuous power through the drive.";
        } else {
            return "Maintain clean exits and drive through the wash to keep stern speed high.";
        }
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

    private static String nonEmpty(String s) {
        return (s != null && !s.trim().isEmpty()) ? s.trim() : "-";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (lineupRef != null && lineupListener != null) {
            lineupRef.removeEventListener(lineupListener);
        }
    }
}

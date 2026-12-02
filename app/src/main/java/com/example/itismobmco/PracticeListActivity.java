package com.example.itismobmco;

import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Displays the real-time list of practices and races from Firebase Realtime Database,
 * with filter chips, RSVP summaries, and coach creation entry point.
 */
public class PracticeListActivity extends PrototypeActivity {

    private ChipGroup chipGroupFilter;
    private Chip chipFilterAll;
    private ProgressBar progressBarPractices;
    private TextView tvEmptyPractices;
    private LinearLayout llPracticeListContainer;
    private ExtendedFloatingActionButton fabCreatePractice;

    private FirebaseAuth mAuth;
    private DatabaseReference practicesRef;
    private DatabaseReference rsvpsRef;
    private ValueEventListener practicesListener;
    private ValueEventListener rsvpsListener;

    private final List<Practice> allPractices = new ArrayList<>();
    // Maps practiceId -> (uid -> rsvpStatus)
    private final Map<String, Map<String, String>> rsvpsByPractice = new HashMap<>();

    private String currentUid = "";
    private String currentUserRole = null;

    @Override
    protected int getLayoutResource() {
        return R.layout.activity_practice_list;
    }

    @Override
    protected void onScreenReady() {
        mAuth = FirebaseAuth.getInstance();
        FirebaseDatabase db = FirebaseDatabase.getInstance();
        practicesRef = db.getReference("practices");
        rsvpsRef = db.getReference("rsvps");

        FirebaseUser user = mAuth.getCurrentUser();
        if (user != null) {
            currentUid = user.getUid();
        }
        currentUserRole = getIntent().getStringExtra("USER_ROLE");

        initViews();
        configureMenuNavigation(R.id.toolbarPracticeList,
                new MenuDestination("Reminders", PracticeNotificationActivity.class),
                new MenuDestination("Attendance", AttendanceRecordActivity.class));

        applyRoleVisibility();
        fetchUserRoleIfNeeded();
        setupFilters();
        setupFab();
        attachDatabaseListeners();
    }

    private void initViews() {
        chipGroupFilter = findViewById(R.id.chipGroupFilter);
        chipFilterAll = findViewById(R.id.chipFilterAll);
        progressBarPractices = findViewById(R.id.progressBarPractices);
        tvEmptyPractices = findViewById(R.id.tvEmptyPractices);
        llPracticeListContainer = findViewById(R.id.llPracticeListContainer);
        fabCreatePractice = findViewById(R.id.fabCreatePractice);
    }

    private void applyRoleVisibility() {
        if ("paddler".equalsIgnoreCase(currentUserRole)) {
            fabCreatePractice.setVisibility(View.GONE);
        } else {
            fabCreatePractice.setVisibility(View.VISIBLE);
        }
    }

    private void fetchUserRoleIfNeeded() {
        if (currentUid.isEmpty() || currentUserRole != null) {
            return;
        }
        FirebaseDatabase.getInstance().getReference("users").child(currentUid).child("role")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String role = snapshot.getValue(String.class);
                        if (role != null) {
                            currentUserRole = role;
                            applyRoleVisibility();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                    }
                });
    }

    private void setupFilters() {
        chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> renderPracticeList());
    }

    private void setupFab() {
        fabCreatePractice.setOnClickListener(v -> {
            Intent intent = new Intent(PracticeListActivity.this, CreatePracticeActivity.class);
            if (currentUserRole != null) {
                intent.putExtra("USER_ROLE", currentUserRole);
            }
            startActivity(intent);
        });
    }

    private void attachDatabaseListeners() {
        practicesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                allPractices.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Practice practice = child.getValue(Practice.class);
                    if (practice != null) {
                        if (practice.getPracticeId() == null || practice.getPracticeId().isEmpty()) {
                            practice.setPracticeId(child.getKey());
                        }
                        allPractices.add(practice);
                    }
                }

                // Sort by parsed date ascending; unparseable dates follow ordered by createdAt descending
                Collections.sort(allPractices, (a, b) -> {
                    Date da = parsePracticeDate(a.getDate());
                    Date db = parsePracticeDate(b.getDate());
                    if (da != null && db != null) {
                        int cmp = da.compareTo(db);
                        if (cmp != 0) {
                            return cmp;
                        }
                    } else if (da != null) {
                        return -1;
                    } else if (db != null) {
                        return 1;
                    }
                    return Long.compare(b.getCreatedAt(), a.getCreatedAt());
                });

                progressBarPractices.setVisibility(View.GONE);
                chipFilterAll.setText("All Sessions (" + allPractices.size() + ")");
                renderPracticeList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                progressBarPractices.setVisibility(View.GONE);
                Toast.makeText(PracticeListActivity.this,
                        "Failed to load practices: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        };

        rsvpsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                rsvpsByPractice.clear();
                for (DataSnapshot practiceSnap : snapshot.getChildren()) {
                    String practiceId = practiceSnap.getKey();
                    if (practiceId == null) {
                        continue;
                    }
                    Map<String, String> userMap = new HashMap<>();
                    for (DataSnapshot userSnap : practiceSnap.getChildren()) {
                        String uid = userSnap.getKey();
                        String status = extractRsvpStatus(userSnap);
                        if (uid != null && status != null) {
                            userMap.put(uid, status);
                        }
                    }
                    rsvpsByPractice.put(practiceId, userMap);
                }
                renderPracticeList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };

        practicesRef.addValueEventListener(practicesListener);
        rsvpsRef.addValueEventListener(rsvpsListener);
    }

    private void renderPracticeList() {
        llPracticeListContainer.removeAllViews();

        int selectedFilterId = chipGroupFilter.getCheckedChipId();
        List<Practice> filtered = new ArrayList<>();

        Calendar todayCal = Calendar.getInstance();
        todayCal.set(Calendar.HOUR_OF_DAY, 0);
        todayCal.set(Calendar.MINUTE, 0);
        todayCal.set(Calendar.SECOND, 0);
        todayCal.set(Calendar.MILLISECOND, 0);
        Date todayStart = todayCal.getTime();

        for (Practice practice : allPractices) {
            if (selectedFilterId == R.id.chipFilterRaces) {
                if (!"race".equalsIgnoreCase(practice.getEventType())) {
                    continue;
                }
            } else if (selectedFilterId == R.id.chipFilterJoined) {
                String myRsvp = getUserRsvpForPractice(practice.getPracticeId());
                if (!"yes".equalsIgnoreCase(myRsvp)) {
                    continue;
                }
            } else if (selectedFilterId == R.id.chipFilterUpcoming) {
                Date parsed = parsePracticeDate(practice.getDate());
                if (parsed != null && parsed.before(todayStart)) {
                    continue;
                }
            }
            filtered.add(practice);
        }

        if (filtered.isEmpty()) {
            tvEmptyPractices.setVisibility(View.VISIBLE);
            if (allPractices.isEmpty()) {
                tvEmptyPractices.setText("No practices or races scheduled yet.");
            } else {
                tvEmptyPractices.setText("No sessions match the selected filter.");
            }
            return;
        }

        tvEmptyPractices.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (Practice practice : filtered) {
            View cardView = inflater.inflate(R.layout.item_practice_card, llPracticeListContainer, false);
            bindPracticeCard(cardView, practice);
            llPracticeListContainer.addView(cardView);
        }
    }

    private void bindPracticeCard(View cardView, Practice practice) {
        MaterialCardView card = cardView.findViewById(R.id.cardPracticeItem);
        Chip chipType = cardView.findViewById(R.id.chipPracticeType);
        TextView tvRsvpStatus = cardView.findViewById(R.id.tvPracticeRsvpStatus);
        TextView tvTitle = cardView.findViewById(R.id.tvItemPracticeTitle);
        TextView tvDate = cardView.findViewById(R.id.tvItemPracticeDate);
        TextView tvTime = cardView.findViewById(R.id.tvItemPracticeTime);
        TextView tvVenue = cardView.findViewById(R.id.tvItemPracticeVenue);
        TextView tvDeadline = cardView.findViewById(R.id.tvItemRsvpDeadline);
        TextView tvAttendeesCount = cardView.findViewById(R.id.tvItemAttendeesCount);
        MaterialButton btnViewDetails = cardView.findViewById(R.id.btnItemViewDetails);

        boolean isRace = "race".equalsIgnoreCase(practice.getEventType());
        chipType.setText(isRace ? "Race 🏆" : "Practice 🛶");

        tvTitle.setText(nonEmptyOrDash(practice.getTitle()));
        tvDate.setText(nonEmptyOrDash(practice.getDate()));
        tvTime.setText(nonEmptyOrDash(practice.getTime()));
        tvVenue.setText(nonEmptyOrDash(practice.getVenue()));
        tvDeadline.setText(nonEmptyOrDash(practice.getRsvpDeadline()));

        // Compute RSVP counts and current user's RSVP status
        Map<String, String> practiceRsvps = rsvpsByPractice.get(practice.getPracticeId());
        int yesCount = 0;
        String myStatus = null;
        if (practiceRsvps != null) {
            for (Map.Entry<String, String> entry : practiceRsvps.entrySet()) {
                if ("yes".equalsIgnoreCase(entry.getValue())) {
                    yesCount++;
                }
                if (!currentUid.isEmpty() && currentUid.equals(entry.getKey())) {
                    myStatus = entry.getValue();
                }
            }
        }

        tvAttendeesCount.setText("👥 " + yesCount + " Confirmed");

        if ("yes".equalsIgnoreCase(myStatus)) {
            tvRsvpStatus.setText("RSVP: YES ✓");
            tvRsvpStatus.setTextColor(ContextCompat.getColor(this, R.color.green_primary));
        } else if ("maybe".equalsIgnoreCase(myStatus)) {
            tvRsvpStatus.setText("RSVP: MAYBE ❓");
            tvRsvpStatus.setTextColor(ContextCompat.getColor(this, R.color.black));
        } else if ("no".equalsIgnoreCase(myStatus)) {
            tvRsvpStatus.setText("RSVP: NO ✗");
            tvRsvpStatus.setTextColor(ContextCompat.getColor(this, R.color.black));
        } else {
            tvRsvpStatus.setText("RSVP: PENDING ⏳");
            tvRsvpStatus.setTextColor(ContextCompat.getColor(this, R.color.black));
        }

        View.OnClickListener openDetailsListener = v -> openPracticeDetails(practice.getPracticeId());
        btnViewDetails.setOnClickListener(openDetailsListener);
        card.setOnClickListener(openDetailsListener);
    }

    private void openPracticeDetails(String practiceId) {
        Intent intent = new Intent(PracticeListActivity.this, PracticeDetailsActivity.class);
        intent.putExtra("PRACTICE_ID", practiceId);
        if (currentUserRole != null) {
            intent.putExtra("USER_ROLE", currentUserRole);
        }
        startActivity(intent);
    }

    private String getUserRsvpForPractice(String practiceId) {
        if (practiceId == null || currentUid.isEmpty()) {
            return null;
        }
        Map<String, String> map = rsvpsByPractice.get(practiceId);
        return map != null ? map.get(currentUid) : null;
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

    private static Date parsePracticeDate(String dateStr) {
        if (dateStr == null || dateStr.trim().isEmpty()) {
            return null;
        }
        String clean = dateStr.trim();
        String[] formats = {
                "MMMM d, yyyy",
                "EEEE, MMMM d, yyyy",
                "MMM d, yyyy",
                "yyyy-MM-dd",
                "MM/dd/yyyy"
        };
        for (String fmt : formats) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(fmt, Locale.US);
                sdf.setLenient(false);
                return sdf.parse(clean);
            } catch (ParseException ignored) {
            }
        }
        return null;
    }

    private static String nonEmptyOrDash(String s) {
        return (s != null && !s.trim().isEmpty()) ? s.trim() : "-";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (practicesRef != null && practicesListener != null) {
            practicesRef.removeEventListener(practicesListener);
        }
        if (rsvpsRef != null && rsvpsListener != null) {
            rsvpsRef.removeEventListener(rsvpsListener);
        }
    }
}

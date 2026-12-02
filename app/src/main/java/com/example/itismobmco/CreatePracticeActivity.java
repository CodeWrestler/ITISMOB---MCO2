package com.example.itismobmco;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Allows a coach to create a new practice or race session and save it to Firebase Realtime Database.
 */
public class CreatePracticeActivity extends PrototypeActivity {

    private MaterialButtonToggleGroup toggleEventType;
    private TextInputLayout tilPracticeTitle, tilPracticeDate, tilPracticeTime, tilPracticeVenue, tilRsvpDeadline;
    private TextInputEditText etPracticeTitle, etPracticeDate, etPracticeTime, etPracticeVenue,
            etRsvpDeadline, etBoatCapacity, etPracticeNotes;
    private MaterialButton btnCreatePractice;

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    @Override
    protected int getLayoutResource() {
        return R.layout.activity_create_practice;
    }

    @Override
    protected void onScreenReady() {
        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        initViews();
        setupDatePicker();
        setupTextWatcherClearingErrors();

        btnCreatePractice.setOnClickListener(v -> handleCreatePractice());
    }

    private void initViews() {
        toggleEventType = findViewById(R.id.toggleEventType);

        tilPracticeTitle = findViewById(R.id.tilPracticeTitle);
        tilPracticeDate = findViewById(R.id.tilPracticeDate);
        tilPracticeTime = findViewById(R.id.tilPracticeTime);
        tilPracticeVenue = findViewById(R.id.tilPracticeVenue);
        tilRsvpDeadline = findViewById(R.id.tilRsvpDeadline);

        etPracticeTitle = findViewById(R.id.etPracticeTitle);
        etPracticeDate = findViewById(R.id.etPracticeDate);
        etPracticeTime = findViewById(R.id.etPracticeTime);
        etPracticeVenue = findViewById(R.id.etPracticeVenue);
        etRsvpDeadline = findViewById(R.id.etRsvpDeadline);
        etBoatCapacity = findViewById(R.id.etBoatCapacity);
        etPracticeNotes = findViewById(R.id.etPracticeNotes);

        btnCreatePractice = findViewById(R.id.btnCreatePractice);
    }

    private void setupDatePicker() {
        etPracticeDate.setOnClickListener(v -> {
            Calendar calendar = Calendar.getInstance();
            DatePickerDialog dialog = new DatePickerDialog(
                    CreatePracticeActivity.this,
                    (view, year, month, dayOfMonth) -> {
                        Calendar selected = Calendar.getInstance();
                        selected.set(year, month, dayOfMonth);
                        SimpleDateFormat sdf = new SimpleDateFormat("MMMM d, yyyy", Locale.US);
                        etPracticeDate.setText(sdf.format(selected.getTime()));
                        tilPracticeDate.setError(null);
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH)
            );
            dialog.show();
        });
    }

    private void setupTextWatcherClearingErrors() {
        TextWatcher clearErrorWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tilPracticeTitle.setError(null);
                tilPracticeDate.setError(null);
                tilPracticeTime.setError(null);
                tilPracticeVenue.setError(null);
                tilRsvpDeadline.setError(null);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };

        etPracticeTitle.addTextChangedListener(clearErrorWatcher);
        etPracticeDate.addTextChangedListener(clearErrorWatcher);
        etPracticeTime.addTextChangedListener(clearErrorWatcher);
        etPracticeVenue.addTextChangedListener(clearErrorWatcher);
        etRsvpDeadline.addTextChangedListener(clearErrorWatcher);
    }

    private void handleCreatePractice() {
        String eventType = toggleEventType.getCheckedButtonId() == R.id.btnTypeRace ? "race" : "practice";
        String title = getTextValue(etPracticeTitle);
        String date = getTextValue(etPracticeDate);
        String time = getTextValue(etPracticeTime);
        String venue = getTextValue(etPracticeVenue);
        String rsvpDeadline = getTextValue(etRsvpDeadline);
        String boatCapacity = getTextValue(etBoatCapacity);
        String notes = getTextValue(etPracticeNotes);

        boolean isValid = true;

        if (TextUtils.isEmpty(title)) {
            tilPracticeTitle.setError("Title is required");
            isValid = false;
        }
        if (TextUtils.isEmpty(date)) {
            tilPracticeDate.setError("Date is required");
            isValid = false;
        }
        if (TextUtils.isEmpty(time)) {
            tilPracticeTime.setError("Time is required");
            isValid = false;
        }
        if (TextUtils.isEmpty(venue)) {
            tilPracticeVenue.setError("Venue is required");
            isValid = false;
        }
        if (TextUtils.isEmpty(rsvpDeadline)) {
            tilRsvpDeadline.setError("RSVP deadline is required");
            isValid = false;
        }

        if (!isValid) {
            return;
        }

        if (TextUtils.isEmpty(boatCapacity)) {
            boatCapacity = "Standard Boat (20 Paddlers + Drummer + Steer)";
        }

        String practiceId = mDatabase.child("practices").push().getKey();
        if (practiceId == null) {
            Toast.makeText(this, "Failed to generate practice ID.", Toast.LENGTH_SHORT).show();
            return;
        }

        String createdBy = mAuth.getCurrentUser() != null ? mAuth.getCurrentUser().getUid() : "";
        Practice practice = new Practice(
                practiceId,
                eventType,
                title,
                date,
                time,
                venue,
                rsvpDeadline,
                boatCapacity,
                notes,
                createdBy,
                System.currentTimeMillis()
        );

        btnCreatePractice.setEnabled(false);
        btnCreatePractice.setText("Creating...");

        mDatabase.child("practices").child(practiceId).setValue(practice)
                .addOnCompleteListener(this, task -> {
                    btnCreatePractice.setEnabled(true);
                    btnCreatePractice.setText("Create Practice");

                    if (task.isSuccessful()) {
                        Toast.makeText(CreatePracticeActivity.this, "Practice created!", Toast.LENGTH_SHORT).show();
                        Intent intent = new Intent(CreatePracticeActivity.this, AttachTrainingPlanActivity.class);
                        intent.putExtra("PRACTICE_ID", practiceId);
                        String userRole = getIntent().getStringExtra("USER_ROLE");
                        if (userRole != null) {
                            intent.putExtra("USER_ROLE", userRole);
                        }
                        startActivity(intent);
                        finish();
                    } else {
                        String err = task.getException() != null && task.getException().getMessage() != null
                                ? task.getException().getMessage()
                                : "Failed to save practice.";
                        Toast.makeText(CreatePracticeActivity.this, "Database Error: " + err, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private String getTextValue(TextInputEditText editText) {
        return editText.getText() != null ? editText.getText().toString().trim() : "";
    }
}

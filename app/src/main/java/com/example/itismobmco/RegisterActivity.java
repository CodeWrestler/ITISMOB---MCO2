package com.example.itismobmco;

import android.content.Intent;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

public class RegisterActivity extends PrototypeActivity {

    private TextInputLayout tilFullName, tilEmail, tilPassword, tilWeight;
    private TextInputEditText etFullName, etEmail, etPassword, etWeight;
    private MaterialButtonToggleGroup toggleRole;
    private LinearLayout layoutPaddlerInfo;
    private ChipGroup chipGroupSide, chipGroupExperience;
    private MaterialButton btnRegister;

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    @Override
    protected int getLayoutResource() {
        return R.layout.activity_register;
    }

    @Override
    protected void onScreenReady() {
        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        initViews();
        setupRoleToggleListener();
        setupTextWatcherClearingErrors();
        bindNavigation(R.id.tvGoToLogin, MainActivity.class);

        btnRegister.setOnClickListener(v -> handleRegistration());
    }

    private void initViews() {
        tilFullName = findViewById(R.id.tilFullName);
        tilEmail = findViewById(R.id.tilEmail);
        tilPassword = findViewById(R.id.tilPassword);
        tilWeight = findViewById(R.id.tilWeight);

        etFullName = findViewById(R.id.etFullName);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        etWeight = findViewById(R.id.etWeight);

        toggleRole = findViewById(R.id.toggleRole);
        layoutPaddlerInfo = findViewById(R.id.layoutPaddlerInfo);
        chipGroupSide = findViewById(R.id.chipGroupSide);
        chipGroupExperience = findViewById(R.id.chipGroupExperience);

        btnRegister = findViewById(R.id.btnRegister);
    }

    private void setupRoleToggleListener() {
        toggleRole.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                if (checkedId == R.id.btnRoleCoach) {
                    layoutPaddlerInfo.setVisibility(View.GONE);
                } else if (checkedId == R.id.btnRolePaddler) {
                    layoutPaddlerInfo.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    private void setupTextWatcherClearingErrors() {
        TextWatcher clearErrorWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tilFullName.setError(null);
                tilEmail.setError(null);
                tilPassword.setError(null);
                tilWeight.setError(null);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        };

        etFullName.addTextChangedListener(clearErrorWatcher);
        etEmail.addTextChangedListener(clearErrorWatcher);
        etPassword.addTextChangedListener(clearErrorWatcher);
        etWeight.addTextChangedListener(clearErrorWatcher);
    }

    private void handleRegistration() {
        String fullName = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString().trim() : "";

        boolean isPaddler = toggleRole.getCheckedButtonId() == R.id.btnRolePaddler;
        String role = isPaddler ? "paddler" : "coach";

        // Validation
        boolean isValid = true;

        if (TextUtils.isEmpty(fullName)) {
            tilFullName.setError("Full name is required");
            isValid = false;
        }

        if (TextUtils.isEmpty(email)) {
            tilEmail.setError("Email is required");
            isValid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            tilEmail.setError("Enter a valid email address");
            isValid = false;
        }

        if (TextUtils.isEmpty(password)) {
            tilPassword.setError("Password is required");
            isValid = false;
        } else if (password.length() < 6) {
            tilPassword.setError("Password must be at least 6 characters");
            isValid = false;
        }

        Double weight = null;
        String preferredSide = null;
        String experienceLevel = null;

        if (isPaddler) {
            String weightStr = etWeight.getText() != null ? etWeight.getText().toString().trim() : "";
            if (TextUtils.isEmpty(weightStr)) {
                tilWeight.setError("Weight is required for paddlers");
                isValid = false;
            } else {
                try {
                    weight = Double.parseDouble(weightStr);
                    if (weight <= 0) {
                        tilWeight.setError("Weight must be greater than 0");
                        isValid = false;
                    }
                } catch (NumberFormatException e) {
                    tilWeight.setError("Enter a valid weight");
                    isValid = false;
                }
            }

            int sideChipId = chipGroupSide.getCheckedChipId();
            if (sideChipId == R.id.chipLeft) {
                preferredSide = "left";
            } else if (sideChipId == R.id.chipRight) {
                preferredSide = "right";
            } else {
                preferredSide = "either";
            }

            int expChipId = chipGroupExperience.getCheckedChipId();
            if (expChipId == R.id.chipIntermediate) {
                experienceLevel = "intermediate";
            } else if (expChipId == R.id.chipAdvanced) {
                experienceLevel = "advanced";
            } else {
                experienceLevel = "beginner";
            }
        }

        if (!isValid) {
            return;
        }

        final Double finalWeight = weight;
        final String finalPreferredSide = preferredSide;
        final String finalExperienceLevel = experienceLevel;

        // Show loading state
        btnRegister.setEnabled(false);
        btnRegister.setText("Registering...");

        // Create Firebase Authentication Account
        mAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful() && mAuth.getCurrentUser() != null) {
                        FirebaseUser firebaseUser = mAuth.getCurrentUser();
                        String uid = firebaseUser.getUid();

                        // Save User Profile in Firebase Realtime Database
                        User newUser = new User(uid, fullName, email, role, finalWeight, finalPreferredSide, finalExperienceLevel, System.currentTimeMillis());

                        mDatabase.child("users").child(uid).setValue(newUser)
                                .addOnCompleteListener(dbTask -> {
                                    btnRegister.setEnabled(true);
                                    btnRegister.setText("Register");

                                    if (dbTask.isSuccessful()) {
                                        Toast.makeText(RegisterActivity.this, "Registration successful!", Toast.LENGTH_SHORT).show();
                                        // Navigate to PracticeListActivity
                                        startActivity(new Intent(RegisterActivity.this, PracticeListActivity.class));
                                        finish();
                                    } else {
                                        String dbError = dbTask.getException() != null ? dbTask.getException().getMessage() : "Failed to save user profile";
                                        Toast.makeText(RegisterActivity.this, "Database Error: " + dbError, Toast.LENGTH_LONG).show();
                                    }
                                });
                    } else {
                        btnRegister.setEnabled(true);
                        btnRegister.setText("Register");

                        String authError = "Registration failed";
                        if (task.getException() instanceof FirebaseAuthUserCollisionException) {
                            authError = "This email is already registered";
                            tilEmail.setError(authError);
                        } else if (task.getException() != null) {
                            authError = task.getException().getMessage();
                        }
                        Toast.makeText(RegisterActivity.this, authError, Toast.LENGTH_LONG).show();
                    }
                });
    }
}

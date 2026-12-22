package com.example.internshipms;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.auth.GoogleAuthHelper;
import com.example.internshipms.databinding.ActivityRegisterBinding;
import com.example.internshipms.model.ApiResponse;
import com.example.internshipms.model.GoogleLoginRequest;
import com.example.internshipms.model.GoogleProfile;
import com.example.internshipms.model.LoginResponseData;
import com.example.internshipms.model.RegisterRequest;
import com.example.internshipms.model.User;
import com.example.internshipms.network.ApiError;
import com.example.internshipms.repository.AuthRepository;
import com.example.internshipms.view.ButtonLoader;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;

import retrofit2.Call;

public class RegisterActivity extends AppCompatActivity {

    private ActivityRegisterBinding binding;
    private AuthRepository repository;
    private Call<ApiResponse<LoginResponseData>> currentCall;
    private boolean selectedStudent = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.main, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        repository = new AuthRepository(this);

        binding.btnStudent.setOnClickListener(v -> selectRole(true));
        binding.btnCompany.setOnClickListener(v -> selectRole(false));
        selectRole(true);

        TextWatcher passwordWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String pass = binding.etPassword.getText() == null ? "" : binding.etPassword.getText().toString();
                String confirm = binding.etConfirm.getText() == null ? "" : binding.etConfirm.getText().toString();
                if (pass.length() >= 8) binding.tilPassword.setError(null);
                updatePasswordStrength(pass);
                updateConfirmMatch(pass, confirm);
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        binding.etPassword.addTextChangedListener(passwordWatcher);
        binding.etConfirm.addTextChangedListener(passwordWatcher);
        binding.etConfirm.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                attemptRegister();
                return true;
            }
            return false;
        });

        binding.btnRegister.setOnClickListener(v -> attemptRegister());
        binding.btnGoogleRegister.setOnClickListener(v -> attemptGoogleRegister());
        binding.btnGoLogin.setOnClickListener(v -> finish());
    }

    private void selectRole(boolean student) {
        selectedStudent = student;
        binding.btnStudent.setChecked(student);
        binding.btnCompany.setChecked(!student);

        binding.tvNameLabel.setText(student ? "FULL NAME" : "COMPANY NAME");
        binding.etName.setHint(student ? getString(R.string.full_name) : "Enter company name");
        binding.tilName.setStartIconDrawable(student ? R.drawable.ic_person : R.drawable.ic_work);

        binding.tvEmailLabel.setText(student ? "EMAIL ADDRESS" : "WORK EMAIL ADDRESS");
        binding.etEmail.setHint(student ? "Enter your email address" : "Enter work email address");

        binding.boxContactPerson.setVisibility(student ? View.GONE : View.VISIBLE);
        binding.cardCompanyNotice.setVisibility(student ? View.GONE : View.VISIBLE);
        binding.tilContactPerson.setError(null);

        binding.ivLogoBadge.setImageResource(student ? R.drawable.ic_logo_cap : R.drawable.ic_work);
        binding.btnRegister.setText(student ? "Create Student Account" : "Create Company Account");
    }

    private void updatePasswordStrength(String pass) {
        if (pass.isEmpty()) {
            binding.boxPasswordStrength.setVisibility(View.GONE);
            return;
        }
        binding.boxPasswordStrength.setVisibility(View.VISIBLE);

        int score = 0;
        if (pass.length() >= 8) score++;
        if (pass.matches(".*[A-Z].*") && pass.matches(".*[a-z].*")) score++;
        if (pass.matches(".*\\d.*")) score++;
        if (pass.matches(".*[^a-zA-Z0-9].*") || pass.length() >= 12) score++;

        String label;
        int progress;
        int color;
        if (pass.length() < 8 || score <= 1) {
            label = "Weak";
            progress = 25;
            color = ContextCompat.getColor(this, R.color.tint_red);
        } else if (score == 2) {
            label = "Fair";
            progress = 50;
            color = ContextCompat.getColor(this, R.color.tint_amber);
        } else if (score == 3) {
            label = "Good";
            progress = 75;
            color = ContextCompat.getColor(this, R.color.tint_indigo);
        } else {
            label = "Strong";
            progress = 100;
            color = ContextCompat.getColor(this, R.color.tint_green);
        }

        binding.progressPasswordStrength.setProgress(progress, true);
        binding.progressPasswordStrength.setIndicatorColor(color);
        binding.tvPasswordStrength.setText(label);
        binding.tvPasswordStrength.setTextColor(color);
    }

    private void updateConfirmMatch(String pass, String confirm) {
        if (confirm.isEmpty()) {
            binding.tilConfirm.setError(null);
            binding.tvConfirmMatch.setVisibility(View.GONE);
            return;
        }
        if (pass.equals(confirm)) {
            binding.tilConfirm.setError(null);
            binding.tvConfirmMatch.setVisibility(View.VISIBLE);
        } else {
            binding.tvConfirmMatch.setVisibility(View.GONE);
            binding.tilConfirm.setError(getString(R.string.error_password_match));
        }
    }

    private boolean isStudent() {
        return selectedStudent;
    }

    private void attemptRegister() {
        clearErrors();

        String name = text(binding.etName.getText());
        String contactPerson = text(binding.etContactPerson.getText());
        String email = text(binding.etEmail.getText());
        String pass = binding.etPassword.getText() == null ? "" : binding.etPassword.getText().toString();
        String confirm = binding.etConfirm.getText() == null ? "" : binding.etConfirm.getText().toString();
        boolean student = isStudent();

        boolean ok = true;
        if (name.isEmpty()) {
            binding.tilName.setError(getString(R.string.error_required));
            ok = false;
        }
        if (!student && contactPerson.isEmpty()) {
            binding.tilContactPerson.setError(getString(R.string.error_required));
            ok = false;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError(getString(R.string.error_email));
            ok = false;
        }
        if (pass.length() < 8) {
            binding.tilPassword.setError(getString(R.string.error_password_short));
            ok = false;
        }
        if (!pass.equals(confirm)) {
            binding.tilConfirm.setError(getString(R.string.error_password_match));
            ok = false;
        }
        if (!ok) {
            shakeIfError(binding.tilName);
            if (!student) shakeIfError(binding.tilContactPerson);
            shakeIfError(binding.tilEmail);
            shakeIfError(binding.tilPassword);
            shakeIfError(binding.tilConfirm);
            return;
        }

        RegisterRequest req = new RegisterRequest();
        req.name = name;
        req.contactPerson = student ? null : contactPerson;
        req.email = email;
        req.password = pass;
        req.passwordConfirmation = confirm;
        req.role = student ? "student" : "company";

        setLoading(true);
        currentCall = repository.register(req, new AuthRepository.Result() {
            @Override
            public void onSuccess(User user) {
                setLoading(false);
                Navigator.openDashboard(RegisterActivity.this, user.role);
            }

            @Override
            public void onError(ApiError error) {
                setLoading(false);
                boolean shown = false;
                shown |= show(binding.tilName, error, "name");
                shown |= show(binding.tilContactPerson, error, "contact_person");
                shown |= show(binding.tilEmail, error, "email");
                shown |= show(binding.tilPassword, error, "password");
                if (!shown || error.code != 422) {
                    Snackbar.make(binding.getRoot(), error.message, Snackbar.LENGTH_LONG).show();
                }
            }
        });
    }

    private static boolean show(TextInputLayout layout, ApiError error, String field) {
        String msg = error.fieldErrors.get(field);
        if (msg != null) {
            layout.setError(msg);
            ButtonLoader.shake(layout);
        }
        return msg != null;
    }

    private static void shakeIfError(TextInputLayout layout) {
        if (layout.getError() != null) ButtonLoader.shake(layout);
    }

    private void clearErrors() {
        binding.tilName.setError(null);
        binding.tilContactPerson.setError(null);
        binding.tilEmail.setError(null);
        binding.tilPassword.setError(null);
        binding.tilConfirm.setError(null);
    }

    private void setLoading(boolean loading) {
        if (loading) {
            ButtonLoader.start(binding.btnRegister, "Creating account...");
        } else {
            ButtonLoader.stop(binding.btnRegister);
            binding.btnRegister.setText(selectedStudent
                    ? "Create Student Account" : "Create Company Account");
        }
        setInputsEnabled(!loading);
    }

    private void setGoogleLoading(boolean loading) {
        binding.btnRegister.setEnabled(!loading);
        binding.btnGoogleRegister.setText(loading ? "Connecting to Google..." : getString(R.string.continue_with_google));
        setInputsEnabled(!loading);
    }

    private void setInputsEnabled(boolean enabled) {
        binding.tilName.setEnabled(enabled);
        binding.tilContactPerson.setEnabled(enabled);
        binding.tilEmail.setEnabled(enabled);
        binding.tilPassword.setEnabled(enabled);
        binding.tilConfirm.setEnabled(enabled);
        binding.toggleRole.setEnabled(enabled);
        for (int i = 0; i < binding.toggleRole.getChildCount(); i++) {
            binding.toggleRole.getChildAt(i).setEnabled(enabled);
        }
        binding.btnGoogleRegister.setEnabled(enabled);
        binding.btnGoLogin.setEnabled(enabled);
    }

    private void attemptGoogleRegister() {
        clearErrors();
        setGoogleLoading(true);

        boolean student = selectedStudent;
        String typedName = text(binding.etName.getText());
        String typedContact = text(binding.etContactPerson.getText());

        GoogleAuthHelper.launchSignIn(this, new GoogleAuthHelper.TokenCallback() {
            @Override
            public void onToken(String idToken) {
                GoogleLoginRequest req = new GoogleLoginRequest(
                        idToken,
                        student ? "student" : null,
                        student && !typedName.isEmpty() ? typedName : null,
                        null,
                        null,
                        AuthRepository.DEVICE_NAME
                );

                currentCall = repository.googleLogin(req, new AuthRepository.GoogleResult() {
                    @Override
                    public void onAuthenticated(User user) {
                        setGoogleLoading(false);
                        Navigator.openDashboard(RegisterActivity.this, user.role);
                    }

                    @Override
                    public void onNeedsRegistration(GoogleProfile profile) {
                        setGoogleLoading(false);
                        GoogleCompleteBottomSheet.show(
                                getSupportFragmentManager(),
                                idToken,
                                profile.email != null ? profile.email : "",
                                profile.name,
                                student ? "student" : "company",
                                student ? null : typedName,
                                student ? null : typedContact
                        );
                    }

                    @Override
                    public void onError(ApiError error) {
                        setGoogleLoading(false);
                        Snackbar.make(binding.getRoot(), error.message, Snackbar.LENGTH_LONG).show();
                    }
                });
            }

            @Override
            public void onCancelled() {
                setGoogleLoading(false);
            }

            @Override
            public void onError(String message) {
                setGoogleLoading(false);
                Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private static String text(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    @Override
    protected void onDestroy() {
        if (currentCall != null) currentCall.cancel();
        super.onDestroy();
    }
}

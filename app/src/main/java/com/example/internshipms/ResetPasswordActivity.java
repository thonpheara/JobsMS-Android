package com.example.internshipms;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.databinding.ActivityResetPasswordBinding;
import com.example.internshipms.network.ApiError;
import com.example.internshipms.repository.AuthRepository;
import com.example.internshipms.session.SessionManager;
import com.example.internshipms.view.ButtonLoader;
import com.google.gson.JsonObject;

import java.util.List;

import retrofit2.Call;

public class ResetPasswordActivity extends AppCompatActivity {

    public static final String EXTRA_EMAIL = "extra_email";
    public static final String EXTRA_TOKEN = "extra_token";

    private ActivityResetPasswordBinding binding;
    private AuthRepository repository;
    private Call<JsonObject> currentCall;
    private boolean resetCompleted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityResetPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.main, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        repository = new AuthRepository(this);
        applyIntentData(getIntent());

        // If user pastes a full reset URL into the token box, auto-extract token & email
        binding.etToken.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (s == null) return;
                String raw = s.toString().trim();
                if (raw.startsWith("http://") || raw.startsWith("https://")) {
                    parseUriIntoFields(Uri.parse(raw), false);
                }
            }
        });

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
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptReset();
                return true;
            }
            return false;
        });

        binding.btnResetPassword.setOnClickListener(v -> {
            if (resetCompleted) {
                goToSignIn();
            } else {
                attemptReset();
            }
        });
        binding.btnBackToSignIn.setOnClickListener(v -> goToSignIn());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyIntentData(intent);
    }

    private void applyIntentData(Intent intent) {
        if (intent == null) return;
        Uri data = intent.getData();
        if (data != null) {
            parseUriIntoFields(data, true);
            return;
        }
        String extraToken = intent.getStringExtra(EXTRA_TOKEN);
        String extraEmail = intent.getStringExtra(EXTRA_EMAIL);
        if (extraToken != null && !extraToken.trim().isEmpty()) {
            binding.etToken.setText(extraToken.trim());
            binding.boxResetToken.setVisibility(View.GONE);
        } else {
            binding.boxResetToken.setVisibility(View.VISIBLE);
        }
        if (extraEmail != null && !extraEmail.trim().isEmpty()) {
            binding.etEmail.setText(extraEmail.trim());
        }
    }

    private void parseUriIntoFields(Uri uri, boolean hideTokenBoxWhenFound) {
        if (uri == null) return;
        String token = null;
        List<String> segments = uri.getPathSegments();
        if (segments != null && !segments.isEmpty()) {
            for (int i = 0; i < segments.size(); i++) {
                if ("reset-password".equalsIgnoreCase(segments.get(i)) && i + 1 < segments.size()) {
                    token = segments.get(i + 1);
                    break;
                }
            }
            if (token == null && segments.size() >= 1) {
                String last = segments.get(segments.size() - 1);
                if (!"reset-password".equalsIgnoreCase(last)) {
                    token = last;
                }
            }
        }
        if (token == null || token.isEmpty()) {
            token = uri.getQueryParameter("token");
        }
        String email = uri.getQueryParameter("email");

        if (token != null && !token.trim().isEmpty()) {
            String cleanToken = token.trim();
            String current = binding.etToken.getText() == null ? "" : binding.etToken.getText().toString();
            if (!cleanToken.equals(current)) {
                binding.etToken.setText(cleanToken);
            }
            if (hideTokenBoxWhenFound) {
                binding.boxResetToken.setVisibility(View.GONE);
            }
        }
        if (email != null && !email.trim().isEmpty()) {
            binding.etEmail.setText(email.trim());
        }
    }

    private void attemptReset() {
        binding.tilToken.setError(null);
        binding.tilEmail.setError(null);
        binding.tilPassword.setError(null);
        binding.tilConfirm.setError(null);
        binding.cardResetError.setVisibility(View.GONE);

        String token = binding.etToken.getText() == null ? "" : binding.etToken.getText().toString().trim();
        String email = binding.etEmail.getText() == null ? "" : binding.etEmail.getText().toString().trim();
        String pass = binding.etPassword.getText() == null ? "" : binding.etPassword.getText().toString();
        String confirm = binding.etConfirm.getText() == null ? "" : binding.etConfirm.getText().toString();

        boolean ok = true;
        if (token.isEmpty()) {
            binding.boxResetToken.setVisibility(View.VISIBLE);
            binding.tilToken.setError("Reset token is required");
            ok = false;
        }
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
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
            if (binding.tilToken.getError() != null) ButtonLoader.shake(binding.tilToken);
            if (binding.tilEmail.getError() != null) ButtonLoader.shake(binding.tilEmail);
            if (binding.tilPassword.getError() != null) ButtonLoader.shake(binding.tilPassword);
            if (binding.tilConfirm.getError() != null) ButtonLoader.shake(binding.tilConfirm);
            return;
        }

        setLoading(true);
        currentCall = repository.resetPassword(token, email, pass, confirm, new AuthRepository.MessageResult() {
            @Override
            public void onSuccess(String message) {
                setLoading(false);
                resetCompleted = true;
                // Revoke local cached session & prefill email on Sign In
                SessionManager session = SessionManager.get(ResetPasswordActivity.this);
                session.logout();
                session.saveRememberMe(true, email);

                binding.cardResetSuccess.setVisibility(View.VISIBLE);
                binding.tvResetSuccess.setText(
                        (message != null && !message.isEmpty() ? message : "Your password has been reset.")
                                + " You can now sign in with your new password.");
                binding.btnResetPassword.setText("Continue to Sign In");
                binding.tilEmail.setEnabled(false);
                binding.tilPassword.setEnabled(false);
                binding.tilConfirm.setEnabled(false);
                binding.tilToken.setEnabled(false);
            }

            @Override
            public void onError(ApiError error) {
                setLoading(false);
                String emailErr = error.fieldErrors.get("email");
                String passErr = error.fieldErrors.get("password");
                String tokenErr = error.fieldErrors.get("token");
                if (tokenErr != null) {
                    binding.boxResetToken.setVisibility(View.VISIBLE);
                    binding.tilToken.setError(tokenErr);
                    ButtonLoader.shake(binding.tilToken);
                }
                if (passErr != null) {
                    binding.tilPassword.setError(passErr);
                    ButtonLoader.shake(binding.tilPassword);
                }
                if (emailErr != null) {
                    binding.tvResetError.setText(emailErr);
                    binding.cardResetError.setVisibility(View.VISIBLE);
                    ButtonLoader.shake(binding.cardResetError);
                } else if (tokenErr == null && passErr == null) {
                    binding.tvResetError.setText(error.message);
                    binding.cardResetError.setVisibility(View.VISIBLE);
                    ButtonLoader.shake(binding.cardResetError);
                }
            }
        });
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

    private void setLoading(boolean loading) {
        if (loading) {
            ButtonLoader.start(binding.btnResetPassword, "Resetting password...");
        } else {
            ButtonLoader.stop(binding.btnResetPassword);
            if (!resetCompleted) {
                binding.btnResetPassword.setText("Reset Password");
            }
        }
        binding.tilToken.setEnabled(!loading);
        binding.tilEmail.setEnabled(!loading);
        binding.tilPassword.setEnabled(!loading);
        binding.tilConfirm.setEnabled(!loading);
        binding.btnBackToSignIn.setEnabled(!loading);
    }

    private void goToSignIn() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        if (currentCall != null) currentCall.cancel();
        super.onDestroy();
    }
}

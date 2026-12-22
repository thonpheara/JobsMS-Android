package com.example.internshipms;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.util.Patterns;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.auth.GoogleAuthHelper;
import com.example.internshipms.databinding.ActivityLoginBinding;
import com.example.internshipms.model.ApiResponse;
import com.example.internshipms.model.GoogleLoginRequest;
import com.example.internshipms.model.GoogleProfile;
import com.example.internshipms.model.LoginResponseData;
import com.example.internshipms.model.User;
import com.example.internshipms.network.ApiError;
import com.example.internshipms.repository.AuthRepository;
import com.example.internshipms.session.SessionManager;
import com.example.internshipms.view.ButtonLoader;

import java.util.Locale;

import retrofit2.Call;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private AuthRepository repository;
    private SessionManager session;
    private Call<ApiResponse<LoginResponseData>> currentCall;
    private CountDownTimer rateLimitTimer;
    private boolean rateLimited = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        session = SessionManager.get(this);
        if (session.isLoggedIn()) {
            Navigator.openDashboard(this, session.getRole());
            return;
        }

        EdgeToEdge.enable(this);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.main, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        repository = new AuthRepository(this);

        // Restore Remember Me preference & saved email
        if (session.isRememberMeEnabled()) {
            binding.cbRememberMe.setChecked(true);
            String savedEmail = session.getRememberedEmail();
            if (!savedEmail.isEmpty()) {
                binding.etEmail.setText(savedEmail);
                binding.etEmail.setSelection(savedEmail.length());
            }
        }

        binding.btnLogin.setOnClickListener(v -> attemptLogin());
        binding.btnGoogleLogin.setOnClickListener(v -> attemptGoogleLogin());
        binding.btnGoRegister.setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));
        binding.btnForgotPassword.setOnClickListener(v -> {
            Intent intent = new Intent(this, ForgotPasswordActivity.class);
            String typedEmail = text(binding.etEmail.getText());
            if (!typedEmail.isEmpty()) {
                intent.putExtra(ForgotPasswordActivity.EXTRA_EMAIL, typedEmail);
            }
            startActivity(intent);
        });
        binding.etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                attemptLogin();
                return true;
            }
            return false;
        });
    }

    private void attemptLogin() {
        if (rateLimited) return;

        binding.tilEmail.setError(null);
        binding.tilPassword.setError(null);
        hideErrorBanner();

        String email = text(binding.etEmail.getText());
        String password = binding.etPassword.getText() == null
                ? "" : binding.etPassword.getText().toString();

        boolean ok = true;
        if (email.isEmpty()) {
            binding.tilEmail.setError(getString(R.string.error_required));
            ok = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError(getString(R.string.error_email));
            ok = false;
        }
        if (password.trim().isEmpty()) {
            binding.tilPassword.setError(getString(R.string.error_required));
            ok = false;
        }
        if (!ok) {
            if (binding.tilEmail.getError() != null) ButtonLoader.shake(binding.tilEmail);
            if (binding.tilPassword.getError() != null) ButtonLoader.shake(binding.tilPassword);
            return;
        }

        setLoading(true);
        currentCall = repository.login(email, password, new AuthRepository.Result() {
            @Override
            public void onSuccess(User user) {
                setLoading(false);
                session.saveRememberMe(binding.cbRememberMe.isChecked(), email);
                Navigator.openDashboard(LoginActivity.this, user.role);
            }

            @Override
            public void onError(ApiError error) {
                setLoading(false);
                if (error.code == 429) {
                    int retrySec = error.retryAfterSeconds();
                    if (retrySec > 0) {
                        startRateLimitCountdown(retrySec);
                    } else {
                        showErrorBanner(error.message);
                    }
                    return;
                }

                String emailError = error.fieldErrors.get("email");
                String passError = error.fieldErrors.get("password");
                if (emailError != null) {
                    binding.tilEmail.setError(emailError);
                    ButtonLoader.shake(binding.tilEmail);
                }
                if (passError != null) {
                    binding.tilPassword.setError(passError);
                    ButtonLoader.shake(binding.tilPassword);
                }
                if (emailError == null && passError == null) {
                    showErrorBanner(error.message);
                    ButtonLoader.shake(binding.cardLoginError);
                }
            }
        });
    }

    private void startRateLimitCountdown(int seconds) {
        if (rateLimitTimer != null) rateLimitTimer.cancel();
        rateLimited = true;
        binding.btnLogin.setEnabled(false);

        rateLimitTimer = new CountDownTimer(seconds * 1000L, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                long sec = Math.max(1L, (millisUntilFinished + 999L) / 1000L);
                showErrorBanner(String.format(Locale.US,
                        "Too many login attempts. Please try again in %d seconds.", sec));
                binding.btnLogin.setText(String.format(Locale.US, "Try again in %ds", sec));
            }

            @Override
            public void onFinish() {
                rateLimited = false;
                hideErrorBanner();
                binding.btnLogin.setEnabled(true);
                binding.btnLogin.setText("Sign In");
            }
        }.start();
    }

    private void showErrorBanner(String message) {
        binding.tvLoginError.setText(message);
        binding.cardLoginError.setVisibility(View.VISIBLE);
    }

    private void hideErrorBanner() {
        binding.cardLoginError.setVisibility(View.GONE);
    }

    private void setLoading(boolean loading) {
        if (loading) {
            ButtonLoader.start(binding.btnLogin, "Signing in...");
        } else {
            ButtonLoader.stop(binding.btnLogin);
            if (!rateLimited) {
                binding.btnLogin.setText("Sign In");
            }
        }
        setInputsEnabled(!loading);
    }

    private void setGoogleLoading(boolean loading) {
        binding.btnLogin.setEnabled(!loading && !rateLimited);
        binding.btnGoogleLogin.setText(loading ? "Connecting to Google..." : getString(R.string.continue_with_google));
        setInputsEnabled(!loading);
    }

    private void setInputsEnabled(boolean enabled) {
        binding.tilEmail.setEnabled(enabled);
        binding.tilPassword.setEnabled(enabled);
        binding.cbRememberMe.setEnabled(enabled);
        binding.btnForgotPassword.setEnabled(enabled);
        binding.btnGoogleLogin.setEnabled(enabled);
        binding.btnGoRegister.setEnabled(enabled);
    }

    private void attemptGoogleLogin() {
        if (rateLimited) return;
        hideErrorBanner();
        setGoogleLoading(true);

        GoogleAuthHelper.launchSignIn(this, new GoogleAuthHelper.TokenCallback() {
            @Override
            public void onToken(String idToken) {
                GoogleLoginRequest req = new GoogleLoginRequest(
                        idToken, null, null, null, null, AuthRepository.DEVICE_NAME);
                currentCall = repository.googleLogin(req, new AuthRepository.GoogleResult() {
                    @Override
                    public void onAuthenticated(User user) {
                        setGoogleLoading(false);
                        session.saveRememberMe(binding.cbRememberMe.isChecked(), user.email);
                        Navigator.openDashboard(LoginActivity.this, user.role);
                    }

                    @Override
                    public void onNeedsRegistration(GoogleProfile profile) {
                        setGoogleLoading(false);
                        GoogleCompleteBottomSheet.show(
                                getSupportFragmentManager(),
                                idToken,
                                profile.email != null ? profile.email : "",
                                profile.name,
                                "student",
                                null,
                                null
                        );
                    }

                    @Override
                    public void onError(ApiError error) {
                        setGoogleLoading(false);
                        showErrorBanner(error.message);
                        ButtonLoader.shake(binding.cardLoginError);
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
                showErrorBanner(message);
                ButtonLoader.shake(binding.cardLoginError);
            }
        });
    }

    private static String text(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    @Override
    protected void onDestroy() {
        if (currentCall != null) currentCall.cancel();
        if (rateLimitTimer != null) rateLimitTimer.cancel();
        super.onDestroy();
    }
}

package com.example.internshipms;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.databinding.ActivityForgotPasswordBinding;
import com.example.internshipms.network.ApiError;
import com.example.internshipms.repository.AuthRepository;
import com.example.internshipms.view.ButtonLoader;
import com.google.gson.JsonObject;

import retrofit2.Call;

public class ForgotPasswordActivity extends AppCompatActivity {

    public static final String EXTRA_EMAIL = "extra_email";

    private ActivityForgotPasswordBinding binding;
    private AuthRepository repository;
    private Call<JsonObject> currentCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityForgotPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.main, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        repository = new AuthRepository(this);

        String prefill = getIntent().getStringExtra(EXTRA_EMAIL);
        if (prefill != null && !prefill.trim().isEmpty()) {
            binding.etEmail.setText(prefill.trim());
            binding.etEmail.setSelection(prefill.trim().length());
        }

        binding.btnSendReset.setOnClickListener(v -> attemptSendReset());
        binding.btnBackToLogin.setOnClickListener(v -> finish());
        binding.tvHaveResetLink.setOnClickListener(v -> {
            Intent intent = new Intent(this, ResetPasswordActivity.class);
            String email = binding.etEmail.getText() == null
                    ? "" : binding.etEmail.getText().toString().trim();
            if (!email.isEmpty()) {
                intent.putExtra(ResetPasswordActivity.EXTRA_EMAIL, email);
            }
            startActivity(intent);
        });
        binding.etEmail.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptSendReset();
                return true;
            }
            return false;
        });
    }

    private void attemptSendReset() {
        binding.tilEmail.setError(null);
        binding.cardForgotError.setVisibility(View.GONE);
        binding.cardForgotSuccess.setVisibility(View.GONE);

        String email = binding.etEmail.getText() == null
                ? "" : binding.etEmail.getText().toString().trim();

        if (email.isEmpty()) {
            binding.tilEmail.setError(getString(R.string.error_required));
            ButtonLoader.shake(binding.tilEmail);
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError(getString(R.string.error_email));
            ButtonLoader.shake(binding.tilEmail);
            return;
        }

        setLoading(true);
        currentCall = repository.forgotPassword(email, new AuthRepository.MessageResult() {
            @Override
            public void onSuccess(String message) {
                setLoading(false);
                binding.cardForgotSuccess.setVisibility(View.VISIBLE);
                binding.tvForgotSuccessTitle.setText(
                        message != null && !message.isEmpty() ? message : "Reset Link Sent");
                binding.tvForgotSuccessBody.setText(
                        "Please check your Gmail inbox (including your Spam folder) for the password reset link sent to "
                                + email + ".");
                binding.btnSendReset.setText("Resend Reset Link");
            }

            @Override
            public void onError(ApiError error) {
                setLoading(false);
                String emailErr = error.fieldErrors.get("email");
                if (emailErr != null) {
                    binding.tilEmail.setError(emailErr);
                    ButtonLoader.shake(binding.tilEmail);
                } else {
                    binding.tvForgotError.setText(error.message);
                    binding.cardForgotError.setVisibility(View.VISIBLE);
                    ButtonLoader.shake(binding.cardForgotError);
                }
            }
        });
    }

    private void setLoading(boolean loading) {
        if (loading) {
            ButtonLoader.start(binding.btnSendReset, "Sending link...");
        } else {
            ButtonLoader.stop(binding.btnSendReset);
        }
        binding.tilEmail.setEnabled(!loading);
        binding.btnBackToLogin.setEnabled(!loading);
        binding.tvHaveResetLink.setEnabled(!loading);
    }

    @Override
    protected void onDestroy() {
        if (currentCall != null) currentCall.cancel();
        super.onDestroy();
    }
}

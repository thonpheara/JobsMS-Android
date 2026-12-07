package com.example.internshipms;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.network.ApiClient;
import com.example.internshipms.network.Json;
import com.example.internshipms.session.SessionManager;
import com.google.gson.JsonObject;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Full Emerald Branded Splash Screen (Grab / ABA style) that validates any stored
 * Sanctum session against GET /api/auth/me and routes first-time users to OnboardingActivity,
 * returning users to LoginActivity, or authenticated users straight to their dashboard.
 */
public class SplashActivity extends AppCompatActivity {

    private static final long MIN_SPLASH_MS = 2000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Call<JsonObject> meCall;
    private boolean navigated = false;
    private long startedAt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // White status bar & navigation bar icons on full emerald gradient
        EdgeToEdge.enable(
                this,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.dark(Color.TRANSPARENT)
        );
        setContentView(R.layout.activity_splash);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        startedAt = System.currentTimeMillis();
        playEntranceAnimation();
        routeNext();
    }

    private void playEntranceAnimation() {
        View logo = findViewById(R.id.cardSplashLogo);
        View text = findViewById(R.id.llSplashText);
        View footer = findViewById(R.id.llSplashFooter);

        if (logo != null) {
            logo.setAlpha(0f);
            logo.setScaleX(0.76f);
            logo.setScaleY(0.76f);
            logo.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(520L)
                    .setInterpolator(new OvershootInterpolator(1.2f))
                    .start();
        }
        if (text != null) {
            text.setAlpha(0f);
            text.setTranslationY(24f);
            text.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(160L)
                    .setDuration(460L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
        if (footer != null) {
            footer.setAlpha(0f);
            footer.animate()
                    .alpha(1f)
                    .setStartDelay(280L)
                    .setDuration(420L)
                    .start();
        }
    }

    private void routeNext() {
        SessionManager session = SessionManager.get(this);
        if (session.isLoggedIn()) {
            // Validate stored Sanctum token with real Laravel API (GET /api/auth/me)
            meCall = ApiClient.get(this).me();
            meCall.enqueue(new Callback<JsonObject>() {
                @Override
                public void onResponse(@NonNull Call<JsonObject> call,
                                       @NonNull Response<JsonObject> response) {
                    if (isFinishing() || isDestroyed()) return;
                    if (response.isSuccessful() && response.body() != null) {
                        JsonObject data = Json.data(response.body());
                        JsonObject userObj = Json.obj(data, "user");
                        String role = session.getRole();
                        if (userObj != null) {
                            String freshName = Json.str(userObj, "", "name");
                            String freshRole = Json.str(userObj, "", "role");
                            String freshAvatar = com.example.internshipms.network.AvatarLoader.extractUrl(userObj, null);
                            if (freshName != null && !freshName.isEmpty()) session.setName(freshName);
                            if (freshAvatar != null && !freshAvatar.isEmpty()) session.setAvatarUrl(freshAvatar);
                            if (freshRole != null && !freshRole.isEmpty()) role = freshRole;
                        }
                        final String finalRole = role;
                        runAfterMinSplash(() -> Navigator.openDashboard(SplashActivity.this, finalRole));
                    } else if (response.code() == 401) {
                        // Token expired or revoked (e.g., after password reset)
                        session.logout();
                        runAfterMinSplash(() -> openTarget(LoginActivity.class));
                    } else {
                        // Non-auth server error: let user enter dashboard with cached session
                        runAfterMinSplash(() -> Navigator.openDashboard(SplashActivity.this, session.getRole()));
                    }
                }

                @Override
                public void onFailure(@NonNull Call<JsonObject> call, @NonNull Throwable t) {
                    if (isFinishing() || isDestroyed() || call.isCanceled()) return;
                    // Offline or server unreachable: enter cached session gracefully
                    runAfterMinSplash(() -> Navigator.openDashboard(SplashActivity.this, session.getRole()));
                }
            });
        } else if (!session.isOnboardingDone()) {
            runAfterMinSplash(() -> openTarget(OnboardingActivity.class));
        } else {
            runAfterMinSplash(() -> openTarget(LoginActivity.class));
        }
    }

    private void runAfterMinSplash(Runnable action) {
        long elapsed = System.currentTimeMillis() - startedAt;
        long delay = Math.max(0L, MIN_SPLASH_MS - elapsed);
        handler.postDelayed(() -> {
            if (navigated || isFinishing() || isDestroyed()) return;
            navigated = true;
            action.run();
        }, delay);
    }

    private void openTarget(Class<?> target) {
        Intent intent = new Intent(this, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (meCall != null) meCall.cancel();
        super.onDestroy();
    }
}

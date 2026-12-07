package com.example.internshipms;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.ScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import com.example.internshipms.network.ApiClient;
import com.example.internshipms.session.SessionManager;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Role-based navigation helpers shared by the auth and dashboard screens. */
public final class Navigator {
    private static int cachedUnreadMessages = 0;
    private static int cachedPendingApplicants = 0;

    private Navigator() {
    }

    public static void openDashboard(Activity from, String role) {
        Class<? extends Activity> target = "company".equalsIgnoreCase(role)
                ? CompanyDashboardActivity.class : StudentDashboardActivity.class;
        Intent intent = new Intent(from, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }

    public static void openLogin(Activity from) {
        Intent intent = new Intent(from, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }

    /** Switches bottom-navigation tabs instantaneously with subtle haptic feedback. */
    public static void switchTab(Activity from, Class<? extends Activity> target, boolean finishCurrent) {
        if (from != null && from.getWindow() != null) {
            from.getWindow().getDecorView().performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        Intent intent = new Intent(from, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        from.startActivity(intent);
        from.overridePendingTransition(0, 0);
        if (finishCurrent) {
            from.finish();
            from.overridePendingTransition(0, 0);
        }
    }

    /**
     * Tapping the currently active bottom-nav tab smoothly scrolls the screen back to top,
     * or triggers {@code onRefreshAtTop} if already at the top.
     */
    public static void attachReselectScrollToTop(@Nullable BottomNavigationView bottomNav,
                                                 @Nullable View scrollTarget,
                                                 @Nullable Runnable onRefreshAtTop) {
        if (bottomNav == null) return;
        bottomNav.setOnItemReselectedListener(item -> {
            bottomNav.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (scrollTarget == null) {
                if (onRefreshAtTop != null) onRefreshAtTop.run();
                return;
            }
            if (scrollTarget instanceof NestedScrollView) {
                NestedScrollView nsv = (NestedScrollView) scrollTarget;
                if (nsv.getScrollY() > 0) {
                    nsv.smoothScrollTo(0, 0);
                } else if (onRefreshAtTop != null) {
                    onRefreshAtTop.run();
                }
            } else if (scrollTarget instanceof ScrollView) {
                ScrollView sv = (ScrollView) scrollTarget;
                if (sv.getScrollY() > 0) {
                    sv.smoothScrollTo(0, 0);
                } else if (onRefreshAtTop != null) {
                    onRefreshAtTop.run();
                }
            } else if (scrollTarget instanceof RecyclerView) {
                RecyclerView rv = (RecyclerView) scrollTarget;
                if (rv.canScrollVertically(-1)) {
                    rv.smoothScrollToPosition(0);
                } else if (onRefreshAtTop != null) {
                    onRefreshAtTop.run();
                }
            } else if (onRefreshAtTop != null) {
                onRefreshAtTop.run();
            }
        });
    }

    public static void confirmLogout(Activity from) {
        com.google.android.material.bottomsheet.BottomSheetDialog dialog =
                new com.google.android.material.bottomsheet.BottomSheetDialog(from);
        android.view.View sheet = android.view.LayoutInflater.from(from)
                .inflate(R.layout.sheet_confirm_sign_out, null);
        dialog.setContentView(sheet);
        if (sheet.getParent() instanceof android.view.View) {
            ((android.view.View) sheet.getParent()).setBackgroundColor(android.graphics.Color.TRANSPARENT);
        }

        android.view.View btnCancel = sheet.findViewById(R.id.btnCancelSignOut);
        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> dialog.dismiss());
        }

        android.view.View btnConfirm = sheet.findViewById(R.id.btnConfirmSignOut);
        if (btnConfirm != null) {
            btnConfirm.setOnClickListener(v -> {
                dialog.dismiss();
                new com.example.internshipms.repository.StudentRepository(from)
                        .logout(new com.example.internshipms.repository.StudentRepository.JsonResult() {
                            @Override
                            public void onSuccess(@androidx.annotation.NonNull com.google.gson.JsonObject body) {
                            }

                            @Override
                            public void onError(@androidx.annotation.NonNull com.example.internshipms.network.ApiError error) {
                            }
                        });
                com.example.internshipms.network.AvatarLoader.invalidateCache();
                cachedUnreadMessages = 0;
                cachedPendingApplicants = 0;
                SessionManager.get(from).logout();
                openLogin(from);
            });
        }

        dialog.show();
    }

    /**
     * Fetches live unread message count (GET /api/auth/me) and, for Company accounts,
     * live pending applicants count (GET /api/company/applicants?status=pending&per_page=1)
     * and updates the Material 3 badges on the given BottomNavigationView.
     */
    public static void syncUnreadMessagesBadge(@Nullable Activity activity,
                                               @Nullable BottomNavigationView bottomNav) {
        if (activity == null || bottomNav == null) return;
        applyUnreadMessagesBadge(bottomNav, cachedUnreadMessages);
        SessionManager session = SessionManager.get(activity);
        if (!session.isLoggedIn()) return;

        boolean isCompanyNav = "company".equalsIgnoreCase(session.getRole())
                && bottomNav.getMenu().findItem(R.id.nav_applicants) != null;
        if (isCompanyNav) {
            applyPendingApplicantsBadge(bottomNav, cachedPendingApplicants);
        }

        ApiClient.get(activity).me().enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(@NonNull Call<JsonObject> call,
                                   @NonNull Response<JsonObject> response) {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (!response.isSuccessful() || response.body() == null) return;
                JsonObject body = response.body();
                JsonObject data = body.has("data") && body.get("data").isJsonObject()
                        ? body.getAsJsonObject("data") : null;
                if (data == null || !data.has("unread_messages")) return;
                JsonElement el = data.get("unread_messages");
                if (el == null || el.isJsonNull()) return;
                try {
                    int unread = Math.max(0, el.getAsInt());
                    cachedUnreadMessages = unread;
                    applyUnreadMessagesBadge(bottomNav, unread);
                } catch (Exception ignored) {
                }
            }

            @Override
            public void onFailure(@NonNull Call<JsonObject> call, @NonNull Throwable t) {
                // Keep last known badge silently on transient network errors
            }
        });

        if (isCompanyNav) {
            ApiClient.get(activity).companyApplicants(null, "pending", 1)
                    .enqueue(new Callback<JsonObject>() {
                        @Override
                        public void onResponse(@NonNull Call<JsonObject> call,
                                               @NonNull Response<JsonObject> response) {
                            if (activity.isFinishing() || activity.isDestroyed()) return;
                            if (!response.isSuccessful() || response.body() == null) return;
                            JsonObject body = response.body();
                            JsonObject data = body.has("data") && body.get("data").isJsonObject()
                                    ? body.getAsJsonObject("data") : null;
                            if (data == null || !data.has("total")) return;
                            JsonElement el = data.get("total");
                            if (el == null || el.isJsonNull()) return;
                            try {
                                int pending = Math.max(0, el.getAsInt());
                                cachedPendingApplicants = pending;
                                applyPendingApplicantsBadge(bottomNav, pending);
                            } catch (Exception ignored) {
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<JsonObject> call, @NonNull Throwable t) {
                            // Keep last known badge silently on transient network errors
                        }
                    });
        }
    }

    /** Updates or hides the live unread count badge on R.id.nav_messages. */
    public static void applyUnreadMessagesBadge(@Nullable BottomNavigationView bottomNav,
                                                int unreadCount) {
        if (bottomNav == null) return;
        int safeCount = Math.max(0, unreadCount);
        cachedUnreadMessages = safeCount;
        if (safeCount <= 0) {
            bottomNav.removeBadge(R.id.nav_messages);
            return;
        }
        BadgeDrawable badge = bottomNav.getOrCreateBadge(R.id.nav_messages);
        badge.setVisible(true);
        badge.setNumber(safeCount);
        badge.setMaxCharacterCount(3);
        badge.setBackgroundColor(Color.parseColor("#EF4444"));
        badge.setBadgeTextColor(Color.WHITE);
        badge.setVerticalOffset(4);
    }

    /** Updates or hides the live pending applicants count badge on R.id.nav_applicants (Company). */
    public static void applyPendingApplicantsBadge(@Nullable BottomNavigationView bottomNav,
                                                   int pendingCount) {
        if (bottomNav == null || bottomNav.getMenu().findItem(R.id.nav_applicants) == null) return;
        int safeCount = Math.max(0, pendingCount);
        cachedPendingApplicants = safeCount;
        if (safeCount <= 0) {
            bottomNav.removeBadge(R.id.nav_applicants);
            return;
        }
        BadgeDrawable badge = bottomNav.getOrCreateBadge(R.id.nav_applicants);
        badge.setVisible(true);
        badge.setNumber(safeCount);
        badge.setMaxCharacterCount(3);
        badge.setBackgroundColor(Color.parseColor("#F59E0B"));
        badge.setBadgeTextColor(Color.WHITE);
        badge.setVerticalOffset(4);
    }
}

package com.example.internshipms;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.network.ApiError;
import com.example.internshipms.network.Json;
import com.example.internshipms.repository.StudentRepository;
import com.example.internshipms.session.SessionManager;
import com.example.internshipms.view.PullRefreshScrollView;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;

public class NotificationsActivity extends AppCompatActivity {

    private static final String KEY_ALL = "all";
    private static final String KEY_UNREAD = "unread";

    private StudentRepository repository;
    private Call<JsonObject> listCall;
    private Call<JsonObject> actionCall;
    private final List<JsonObject> allNotifications = new ArrayList<>();
    private String selectedFilter = KEY_ALL;

    private View layoutEmpty;
    private TextView tvEmptyTitle;
    private TextView tvEmptySubtitle;
    private ViewGroup container;
    private ChipGroup chipGroupFilter;

    public static void launch(Context context) {
        context.startActivity(new Intent(context, NotificationsActivity.class));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!SessionManager.get(this).isLoggedIn()) {
            Navigator.openLogin(this);
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_notifications);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        repository = new StudentRepository(this);
        layoutEmpty = findViewById(R.id.layoutEmpty);
        tvEmptyTitle = findViewById(R.id.tvEmptyTitle);
        tvEmptySubtitle = findViewById(R.id.tvEmptySubtitle);
        container = findViewById(R.id.containerNotifications);
        chipGroupFilter = findViewById(R.id.chipGroupFilter);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnMarkAllRead).setOnClickListener(v -> markAllRead());
        findViewById(R.id.btnClearAll).setOnClickListener(v -> confirmClearAll());
        updateActions(0);

        PullRefreshScrollView scrollRefresh = findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) {
            scrollRefresh.setOnRefreshListener(this::loadNotifications);
        }

        rebuildFilterChips(0);
        chipGroupFilter.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            Chip chip = group.findViewById(ids.get(0));
            if (chip != null && chip.getTag() instanceof String) {
                selectedFilter = (String) chip.getTag();
                render();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadNotifications();
    }

    private void loadNotifications() {
        if (listCall != null) listCall.cancel();
        PullRefreshScrollView scrollRefresh = findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) scrollRefresh.setRefreshing(true);
        listCall = repository.notifications(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                JsonObject d = Json.data(body);
                int unread = Json.integer(d, 0, "unread_count");

                allNotifications.clear();
                JsonArray arr = Json.arr(d, "notifications", "data");
                for (JsonElement el : arr) {
                    if (el.isJsonObject()) allNotifications.add(el.getAsJsonObject());
                }

                updateActions(unread);
                rebuildFilterChips(unread);
                render();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                Snackbar.make(findViewById(R.id.main), error.message, Snackbar.LENGTH_LONG)
                        .setAction("Retry", v -> loadNotifications())
                        .show();
            }
        });
    }

    private void updateActions(int unread) {
        findViewById(R.id.btnMarkAllRead).setVisibility(unread > 0 ? View.VISIBLE : View.GONE);
        findViewById(R.id.btnClearAll).setVisibility(
                allNotifications.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void rebuildFilterChips(int unreadCount) {
        String[][] defs = {
                {KEY_ALL, "All (" + allNotifications.size() + ")"},
                {KEY_UNREAD, "Unread (" + unreadCount + ")"}
        };

        chipGroupFilter.removeAllViews();
        for (String[] def : defs) {
            Chip chip = (Chip) LayoutInflater.from(this)
                    .inflate(R.layout.item_filter_chip, chipGroupFilter, false);
            chip.setId(View.generateViewId());
            chip.setTag(def[0]);
            chip.setText(def[1]);
            chip.setChecked(def[0].equals(selectedFilter));
            chipGroupFilter.addView(chip);
        }
    }

    private void render() {
        container.removeAllViews();
        int shown = 0;
        for (JsonObject notif : allNotifications) {
            boolean isUnread = !notif.has("read_at") || notif.get("read_at").isJsonNull();
            if (KEY_UNREAD.equals(selectedFilter) && !isUnread) {
                continue;
            }
            addNotificationCard(notif, isUnread);
            shown++;
        }

        if (shown == 0) {
            if (KEY_UNREAD.equals(selectedFilter) && !allNotifications.isEmpty()) {
                tvEmptyTitle.setText("No unread notifications");
                tvEmptySubtitle.setText("You've read all your recent updates.");
            } else {
                tvEmptyTitle.setText("You're all caught up!");
                tvEmptySubtitle.setText("Updates on your internship applications and recruiter messages will appear here.");
            }
            layoutEmpty.setVisibility(View.VISIBLE);
        } else {
            layoutEmpty.setVisibility(View.GONE);
        }
    }

    private void addNotificationCard(JsonObject notif, boolean isUnread) {
        View item = LayoutInflater.from(this)
                .inflate(R.layout.item_notification, container, false);

        String id = Json.str(notif, "", "id");
        String createdAt = Json.str(notif, null, "created_at");

        JsonObject payload = Json.obj(notif, "data");
        if (payload == null) payload = notif;

        String rawTitle = Json.str(payload, "Notification", "title", "subject");
        String title = cleanTitle(rawTitle);
        String message = Json.str(payload, "", "message", "body", "description");
        String color = Json.str(payload, "green", "color").toLowerCase(Locale.ROOT);
        String actionUrl = Json.str(payload, "", "action_url", "actionUrl", "url");

        MaterialCardView card = item.findViewById(R.id.cardNotification);
        TextView tvTitle = item.findViewById(R.id.tvNotifTitle);
        TextView tvBody = item.findViewById(R.id.tvNotifBody);
        TextView tvTime = item.findViewById(R.id.tvNotifTime);
        View dotUnread = item.findViewById(R.id.dotUnreadItem);

        int strokePx = Math.round(1f * getResources().getDisplayMetrics().density);
        if (isUnread) {
            card.setCardBackgroundColor(Color.parseColor("#F0FDF4"));
            card.setStrokeColor(Color.parseColor("#BBF7D0"));
            card.setStrokeWidth(strokePx);
            tvTitle.setTextColor(Color.parseColor("#0F172A"));
            dotUnread.setVisibility(View.VISIBLE);
        } else {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.bg_card));
            card.setStrokeColor(ContextCompat.getColor(this, R.color.stroke_soft));
            card.setStrokeWidth(strokePx);
            tvTitle.setTextColor(Color.parseColor("#334155"));
            dotUnread.setVisibility(View.GONE);
        }

        tvTitle.setText(title);
        tvBody.setText(message);
        tvBody.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
        tvTime.setText(StudentDashboardActivity.relativeTime(createdAt));

        styleIcon(item, color, rawTitle);

        item.setOnClickListener(v -> {
            if (isUnread && !id.isEmpty()) {
                repository.markNotificationRead(id, new StudentRepository.JsonResult() {
                    @Override
                    public void onSuccess(@NonNull JsonObject body) {
                    }

                    @Override
                    public void onError(@NonNull ApiError error) {
                    }
                });
            }
            openDestination(actionUrl, rawTitle);
        });

        item.findViewById(R.id.btnDeleteItem).setOnClickListener(v -> {
            if (!id.isEmpty()) deleteOne(id);
        });

        container.addView(item);
    }

    private static String cleanTitle(String raw) {
        if (raw == null || raw.isEmpty()) return "Notification";
        String cleaned = raw
                .replace("📅", "")
                .replace("🗓️", "")
                .replace("🗓", "")
                .replace("✅", "")
                .replace("🎉", "")
                .replace("💬", "")
                .replace("🔔", "")
                .replace("❌", "")
                .replace("⭐", "")
                .trim();
        return cleaned.isEmpty() ? raw.trim() : cleaned;
    }

    private void styleIcon(View item, String color, String title) {
        MaterialCardView iconBox = item.findViewById(R.id.iconBox);
        ImageView ivIcon = item.findViewById(R.id.ivIcon);
        String lowerTitle = title == null ? "" : title.toLowerCase(Locale.ROOT);

        int bgColor;
        int tintColor;
        @DrawableRes int iconRes;

        if (lowerTitle.contains("message") || lowerTitle.contains("chat") || lowerTitle.contains("replied")) {
            bgColor = Color.parseColor("#E0F2FE");
            tintColor = Color.parseColor("#0284C7");
            iconRes = R.drawable.ic_messages;
        } else if (lowerTitle.contains("interview")) {
            bgColor = ContextCompat.getColor(this, R.color.tint_indigo_bg);
            tintColor = ContextCompat.getColor(this, R.color.tint_indigo);
            iconRes = R.drawable.ic_event;
        } else if (lowerTitle.contains("shortlist")) {
            bgColor = ContextCompat.getColor(this, R.color.tint_amber_bg);
            tintColor = ContextCompat.getColor(this, R.color.tint_amber);
            iconRes = R.drawable.ic_star;
        } else if (lowerTitle.contains("review") || lowerTitle.contains("pending")) {
            bgColor = Color.parseColor("#EFF6FF");
            tintColor = Color.parseColor("#2563EB");
            iconRes = R.drawable.ic_schedule;
        } else if (lowerTitle.contains("reject") || lowerTitle.contains("declin")
                || lowerTitle.contains("cancel") || lowerTitle.contains("withdraw")) {
            bgColor = ContextCompat.getColor(this, R.color.tint_red_bg);
            tintColor = ContextCompat.getColor(this, R.color.tint_red);
            iconRes = R.drawable.ic_cancel;
        } else if (lowerTitle.contains("accept") || lowerTitle.contains("approv")
                || lowerTitle.contains("confirm") || lowerTitle.contains("hired")) {
            bgColor = ContextCompat.getColor(this, R.color.tint_green_bg);
            tintColor = ContextCompat.getColor(this, R.color.tint_green);
            iconRes = R.drawable.ic_check_circle;
        } else if (color.contains("red")) {
            bgColor = ContextCompat.getColor(this, R.color.tint_red_bg);
            tintColor = ContextCompat.getColor(this, R.color.tint_red);
            iconRes = R.drawable.ic_cancel;
        } else if (color.contains("amber") || color.contains("yellow")) {
            bgColor = ContextCompat.getColor(this, R.color.tint_amber_bg);
            tintColor = ContextCompat.getColor(this, R.color.tint_amber);
            iconRes = R.drawable.ic_schedule;
        } else if (color.contains("blue") || color.contains("indigo")) {
            bgColor = ContextCompat.getColor(this, R.color.tint_indigo_bg);
            tintColor = ContextCompat.getColor(this, R.color.tint_indigo);
            iconRes = R.drawable.ic_notifications;
        } else {
            bgColor = ContextCompat.getColor(this, R.color.tint_green_bg);
            tintColor = ContextCompat.getColor(this, R.color.tint_green);
            iconRes = R.drawable.ic_check_circle;
        }

        iconBox.setCardBackgroundColor(bgColor);
        ivIcon.setImageResource(iconRes);
        ivIcon.setColorFilter(tintColor);
    }

    private void openDestination(String actionUrl, String title) {
        String lower = (actionUrl + " " + title).toLowerCase(Locale.ROOT);
        boolean isCompany = "company".equalsIgnoreCase(SessionManager.get(this).getRole());

        if (lower.contains("message") || lower.contains("conversation") || lower.contains("chat")) {
            startActivity(new Intent(this, ConversationsActivity.class));
        } else if (isCompany) {
            if (lower.contains("interview")) {
                startActivity(new Intent(this, CompanyInterviewsActivity.class));
            } else if (lower.contains("post") || lower.contains("listing") || lower.contains("job")) {
                startActivity(new Intent(this, CompanyListingsActivity.class));
            } else if (lower.contains("profile")) {
                startActivity(new Intent(this, CompanyProfileActivity.class));
            } else {
                startActivity(new Intent(this, CompanyApplicantsActivity.class));
            }
        } else {
            if (lower.contains("application") || lower.contains("interview")
                    || lower.contains("shortlist") || lower.contains("accept")
                    || lower.contains("reject") || lower.contains("status")) {
                startActivity(new Intent(this, StudentApplicationsActivity.class));
            } else if (lower.contains("profile") || lower.contains("resume")) {
                startActivity(new Intent(this, StudentProfileActivity.class));
            } else if (lower.contains("post") || lower.contains("explore")) {
                startActivity(new Intent(this, StudentExploreActivity.class));
            } else {
                startActivity(new Intent(this, StudentApplicationsActivity.class));
            }
        }
        finish();
    }

    private void markAllRead() {
        if (actionCall != null) actionCall.cancel();
        actionCall = repository.markAllNotificationsRead(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                loadNotifications();
                Toast.makeText(NotificationsActivity.this,
                        "All notifications marked as read.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                Toast.makeText(NotificationsActivity.this, error.message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void deleteOne(String id) {
        if (actionCall != null) actionCall.cancel();
        actionCall = repository.deleteNotification(id, new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                loadNotifications();
                Toast.makeText(NotificationsActivity.this,
                        "Notification removed.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                Toast.makeText(NotificationsActivity.this, error.message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void confirmClearAll() {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Clear All Notifications")
                .setMessage("Are you sure you want to delete all notifications? This cannot be undone.")
                .setPositiveButton("Clear All", (d, w) -> {
                    if (actionCall != null) actionCall.cancel();
                    actionCall = repository.clearAllNotifications(new StudentRepository.JsonResult() {
                        @Override
                        public void onSuccess(@NonNull JsonObject body) {
                            allNotifications.clear();
                            updateActions(0);
                            rebuildFilterChips(0);
                            render();
                            Toast.makeText(NotificationsActivity.this,
                                    "All notifications cleared.", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(@NonNull ApiError error) {
                            Toast.makeText(NotificationsActivity.this,
                                    error.message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setTextColor(ContextCompat.getColor(this, R.color.tint_red));
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE)
                .setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
    }

    @Override
    protected void onDestroy() {
        if (listCall != null) listCall.cancel();
        if (actionCall != null) actionCall.cancel();
        super.onDestroy();
    }
}

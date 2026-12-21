package com.example.internshipms;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.network.ApiError;
import com.example.internshipms.network.Json;
import com.example.internshipms.repository.StudentRepository;
import com.example.internshipms.session.SessionManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

import retrofit2.Call;

public class StudentDashboardActivity extends AppCompatActivity {

    private static final int MAX_FEATURED = 5;

    private StudentRepository repository;
    private Call<JsonObject> dashboardCall;
    private Call<JsonObject> unreadCall;
    private final Set<Integer> appliedPostIds = new HashSet<>();
    private JsonObject lastDashboardData;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager session = SessionManager.get(this);
        if (!session.isLoggedIn()) {
            Navigator.openLogin(this);
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_student_home);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            return insets;
        });

        repository = new StudentRepository(this);
        setGreeting(session.getName());

        // Stat cards matching StudentApiController@dashboard:
        // total_applications, pending, shortlisted, accepted
        bindStat(R.id.statApps, "TOTAL APPS", "–", "Submitted positions",
                R.drawable.ic_send, Color.parseColor("#EFF6FF"), Color.parseColor("#2563EB"),
                false, StudentApplicationsActivity.KEY_ALL);
        bindStat(R.id.statReview, "PENDING", "–", "Awaiting review",
                R.drawable.ic_hourglass, ContextCompat.getColor(this, R.color.tint_amber_bg),
                ContextCompat.getColor(this, R.color.tint_amber),
                false, StudentApplicationsActivity.KEY_IN_REVIEW);
        bindStat(R.id.statInterviews, "SHORTLISTED", "–", "Selected by HR",
                R.drawable.ic_star, ContextCompat.getColor(this, R.color.tint_indigo_bg),
                ContextCompat.getColor(this, R.color.tint_indigo),
                false, StudentApplicationsActivity.KEY_INTERVIEWS);
        bindStat(R.id.statOffers, "ACCEPTED", "–", "Confirmed offers",
                R.drawable.ic_check_circle, ContextCompat.getColor(this, R.color.tint_green_bg),
                ContextCompat.getColor(this, R.color.tint_green),
                true, StudentApplicationsActivity.KEY_ACCEPTED);

        EditText etSearch = findViewById(R.id.etSearch);
        com.example.internshipms.view.SearchBarHelper.attach(etSearch, false);
        ImageButton btnClearSearch = findViewById(R.id.btnClearSearchHome);
        if (btnClearSearch != null) {
            btnClearSearch.setOnClickListener(v -> etSearch.setText(""));
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    btnClearSearch.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                Intent i = new Intent(this, StudentExploreActivity.class);
                i.putExtra("search_query", etSearch.getText().toString().trim());
                startActivity(i);
                overridePendingTransition(0, 0);
                return true;
            }
            return false;
        });

        findViewById(R.id.cardHeaderAvatar).setOnClickListener(v ->
                Navigator.switchTab(this, StudentProfileActivity.class, false));
        View btnCompleteProfile = findViewById(R.id.btnCompleteProfile);
        if (btnCompleteProfile != null) {
            btnCompleteProfile.setOnClickListener(v ->
                    Navigator.switchTab(this, StudentProfileActivity.class, false));
        }
        findViewById(R.id.btnNotifications).setOnClickListener(v ->
                NotificationsActivity.launch(this));
        findViewById(R.id.btnSearchFilter).setOnClickListener(v ->
                FilterCohortsBottomSheet.showFull(
                        getSupportFragmentManager(),
                        "newest", "open", "", 0,
                        "", null, null, "", false,
                        (sort, deadline, stipendMode, minStipend, expLevel,
                         salaryMin, salaryMax, datePosted, verifiedOnly) -> {
                            Intent i = new Intent(this, StudentExploreActivity.class);
                            String q = etSearch.getText() == null ? "" : etSearch.getText().toString().trim();
                            if (!q.isEmpty()) i.putExtra("search_query", q);
                            i.putExtra("sort", sort);
                            i.putExtra("deadline", deadline);
                            i.putExtra("stipend_mode", stipendMode);
                            i.putExtra("min_stipend", minStipend);
                            i.putExtra("experience_level", expLevel);
                            if (salaryMin != null) i.putExtra("salary_min", salaryMin);
                            if (salaryMax != null) i.putExtra("salary_max", salaryMax);
                            i.putExtra("date_posted", datePosted);
                            i.putExtra("verified_only", verifiedOnly);
                            startActivity(i);
                            overridePendingTransition(0, 0);
                        }));
        findViewById(R.id.tvViewAll).setOnClickListener(v ->
                Navigator.switchTab(this, StudentApplicationsActivity.class, false));
        findViewById(R.id.tvSeeMore).setOnClickListener(v ->
                Navigator.switchTab(this, StudentExploreActivity.class, false));

        com.example.internshipms.view.PullRefreshScrollView scrollRefresh =
                findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) {
            scrollRefresh.setOnRefreshListener(this::loadDashboard);
        }

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        nav.setSelectedItemId(R.id.nav_home);
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_profile) {
                Navigator.switchTab(this, StudentProfileActivity.class, false);
                return false;
            }
            if (id == R.id.nav_explore) {
                Navigator.switchTab(this, StudentExploreActivity.class, false);
                return false;
            }
            if (id == R.id.nav_applications) {
                Navigator.switchTab(this, StudentApplicationsActivity.class, false);
                return false;
            }
            if (id == R.id.nav_messages) {
                Navigator.switchTab(this, ConversationsActivity.class, false);
                return false;
            }
            return true;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        SessionManager session = SessionManager.get(this);
        setGreeting(session.getName());
        com.example.internshipms.network.AvatarLoader.bind(
                session.getAvatarUrl(),
                findViewById(R.id.ivHeaderAvatar),
                findViewById(R.id.ivHeaderAvatarIcon));
        if (repository != null) loadDashboard();
        BottomNavigationView nav = findViewById(R.id.bottomNav);
        Navigator.syncUnreadMessagesBadge(this, nav);
        Navigator.attachReselectScrollToTop(nav, findViewById(R.id.scrollRefresh), () -> {
            if (repository != null) loadDashboard();
        });
    }

    // ------------------------------------------------------------------ API

    public void loadDashboard() {
        if (dashboardCall != null) dashboardCall.cancel();
        setLoading(true);
        dashboardCall = repository.dashboard(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                setLoading(false);
                lastDashboardData = Json.data(body);
                renderDashboard(lastDashboardData);
            }

            @Override
            public void onError(@NonNull ApiError error) {
                setLoading(false);
                handleError(error);
            }
        });

        repository.conversations(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                JsonArray arr = Json.list(body, "conversations", "data");
                if (com.example.internshipms.network.AvatarLoader
                        .syncCompanyLogosFromConversations(arr)
                        && lastDashboardData != null) {
                    renderDashboard(lastDashboardData);
                }
            }

            @Override
            public void onError(@NonNull ApiError error) {
            }
        });

        if (unreadCall != null) unreadCall.cancel();
        unreadCall = repository.unreadNotificationCount(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                JsonObject d = Json.data(body);
                int count = Json.integer(d, 0, "unread_count", "count", "unread");
                if (count == 0 && body.has("unread_count")) {
                    count = Json.integer(body, 0, "unread_count");
                }
                com.example.internshipms.view.NotificationBadgeHelper.bind(
                        findViewById(R.id.dotUnread), count);
            }

            @Override
            public void onError(@NonNull ApiError error) {
                com.example.internshipms.view.NotificationBadgeHelper.bind(
                        findViewById(R.id.dotUnread), 0);
            }
        });

        repository.profile(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                JsonObject d = Json.data(body);
                JsonObject user = Json.obj(d, "user");
                JsonObject student = Json.obj(d, "student");
                SessionManager s = SessionManager.get(StudentDashboardActivity.this);
                String name = Json.str(user, null, "name");
                String avatarUrl = com.example.internshipms.network.AvatarLoader.extractUrl(user, student);
                if (name != null) {
                    s.setName(name);
                    setGreeting(name);
                }
                if (avatarUrl != null) {
                    s.setAvatarUrl(avatarUrl);
                    com.example.internshipms.network.AvatarLoader.bind(
                            avatarUrl,
                            findViewById(R.id.ivHeaderAvatar),
                            findViewById(R.id.ivHeaderAvatarIcon));
                }
                bindCareerReadiness(student);
            }

            @Override
            public void onError(@NonNull ApiError error) {
            }
        });
    }

    private void handleError(ApiError error) {
        if (error.code == 401) {
            SessionManager.get(this).logout();
            Toast.makeText(this, "Session expired. Please log in again.", Toast.LENGTH_LONG).show();
            Navigator.openLogin(this);
            return;
        }
        Snackbar.make(findViewById(R.id.main), error.message, Snackbar.LENGTH_INDEFINITE)
                .setAction("Retry", v -> loadDashboard())
                .show();
    }

    private void setLoading(boolean loading) {
        View bar = findViewById(R.id.progressHome);
        if (bar != null) bar.setVisibility(View.GONE);
        com.example.internshipms.view.PullRefreshScrollView scrollRefresh =
                findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) {
            scrollRefresh.setRefreshing(loading);
        }
    }

    // ------------------------------------------------------------- Rendering

    private void renderDashboard(JsonObject data) {
        JsonObject studentObj = Json.obj(data, "student");
        if (studentObj != null) {
            bindCareerReadiness(studentObj);
        }

        // ---- Stats (exact keys from StudentApiController@dashboard) ----
        JsonObject stats = Json.obj(data, "stats");
        if (stats == null) stats = data;
        int totalApps = Json.integer(stats, 0, "total_applications", "total");
        int pendingCount = Json.integer(stats, 0, "pending");
        int shortlistedCount = Json.integer(stats, 0, "shortlisted");
        int acceptedCount = Json.integer(stats, 0, "accepted");

        setStatValue(R.id.statApps, totalApps, false);
        setStatValue(R.id.statReview, pendingCount, false);
        setStatValue(R.id.statInterviews, shortlistedCount, false);
        setStatValue(R.id.statOffers, acceptedCount, true);

        View offersCard = findViewById(R.id.statOffers);
        if (offersCard != null) {
            TextView tvSub = offersCard.findViewById(R.id.tvSub);
            if (acceptedCount <= 0) {
                tvSub.setText("No offers yet");
                tvSub.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
                tvSub.setTypeface(null, android.graphics.Typeface.NORMAL);
            } else {
                tvSub.setText(acceptedCount == 1 ? "1 confirmed offer" : acceptedCount + " confirmed offers");
                tvSub.setTextColor(ContextCompat.getColor(this, R.color.tint_green));
                tvSub.setTypeface(null, android.graphics.Typeface.BOLD);
            }
        }

        // ---- Recent Applications & Upcoming Interview Invitations ----
        appliedPostIds.clear();
        JsonArray recentApps = Json.arr(data, "recent_applications", "applications");
        JsonArray upcomingInterviews = Json.arr(data, "upcoming_interviews");
        int upcomingTotalCount = Json.integer(data, -1, "upcoming_interviews_count");
        ViewGroup appsContainer = findViewById(R.id.containerRecentApps);
        appsContainer.removeAllViews();
        bindUpcomingInterviews(upcomingInterviews, upcomingTotalCount, recentApps);
        int appsShown = 0;
        for (JsonElement e : recentApps) {
            if (!e.isJsonObject()) continue;
            JsonObject app = e.getAsJsonObject();
            int postId = Json.integer(app, 0, "internship_post_id");
            if (postId > 0) appliedPostIds.add(postId);
            addRecentApplication(app, appsContainer);
            appsShown++;
        }
        findViewById(R.id.tvTrackerEmpty).setVisibility(appsShown == 0 ? View.VISIBLE : View.GONE);

        // ---- Featured / Smart Recommended Posts (recommended_posts / featured_posts) ----
        JsonArray posts = Json.arr(data, "recommended_posts", "featured_posts", "posts");
        ViewGroup jobsContainer = findViewById(R.id.containerJobs);
        jobsContainer.removeAllViews();
        int jobsShown = 0;
        for (JsonElement e : posts) {
            if (!e.isJsonObject()) continue;
            addJob(e.getAsJsonObject(), jobsShown);
            if (++jobsShown >= MAX_FEATURED) break;
        }
        findViewById(R.id.tvJobsEmpty).setVisibility(jobsShown == 0 ? View.VISIBLE : View.GONE);
    }

    private void addRecentApplication(JsonObject app, ViewGroup container) {
        View item = LayoutInflater.from(this).inflate(R.layout.item_recent_application, container, false);

        int appId = Json.integer(app, 0, "id");
        JsonObject post = Json.obj(app, "internship_post", "post");
        String title = Json.str(post, Json.str(app, "Internship Position", "title"), "title");
        String company = companyName(post, app);
        String location = Json.str(post, "", "location");
        String status = Json.str(app, "pending", "status").toLowerCase(Locale.ROOT);
        String label = statusLabel(status);
        String appliedAt = Json.str(app, null, "applied_at", "created_at");

        TextView tvInitials = item.findViewById(R.id.tvInitials);
        ImageView ivCompanyLogo = item.findViewById(R.id.ivCompanyLogo);
        tvInitials.setText(initials(company));
        String logoUrl = com.example.internshipms.network.AvatarLoader
                .extractCompanyLogo(post, app, company);
        com.example.internshipms.network.AvatarLoader.bind(logoUrl, ivCompanyLogo, tvInitials);

        ((TextView) item.findViewById(R.id.tvAppTitle)).setText(title);
        ((TextView) item.findViewById(R.id.tvAppCompany)).setText(
                location.isEmpty() ? company : company + " • " + location);
        ((TextView) item.findViewById(R.id.tvAppDate)).setText(
                "Applied " + relativeTime(appliedAt));

        TextView tvStatus = item.findViewById(R.id.tvAppStatus);
        tvStatus.setText(label);
        styleStatusPill(tvStatus, status);
        bindMiniProgress(item, status);

        item.setOnClickListener(v ->
                ApplicationDetailActivity.launch(this, appId, title, company, label));
        container.addView(item);
    }

    private void bindCareerReadiness(@Nullable JsonObject student) {
        View card = findViewById(R.id.cardCareerReadiness);
        if (card == null || student == null) return;

        String major = Json.str(student, "", "major");
        String gpa = Json.str(student, "", "gpa");
        String resumePath = Json.str(student, "", "resume_path", "resume_url");
        boolean hasSkills = false;
        if (student.has("skills") && !student.get("skills").isJsonNull()) {
            JsonElement sk = student.get("skills");
            if (sk.isJsonArray()) hasSkills = sk.getAsJsonArray().size() > 0;
            else if (sk.isJsonPrimitive()) hasSkills = !sk.getAsString().trim().isEmpty();
        }

        java.util.List<String> missing = new java.util.ArrayList<>();
        if (major.trim().isEmpty()) missing.add("Major");
        if (gpa.trim().isEmpty()) missing.add("GPA");
        if (!hasSkills) missing.add("Skills");
        if (resumePath.trim().isEmpty()) missing.add("Resume");

        if (missing.isEmpty()) {
            card.setVisibility(View.GONE);
            return;
        }
        int pct = Math.round(((4 - missing.size()) / 4f) * 100f);
        card.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.tvReadinessPct)).setText(pct + "%");
        ((LinearProgressIndicator) findViewById(R.id.progressReadiness)).setProgress(pct);
        ((TextView) findViewById(R.id.tvReadinessMissing)).setText("Missing: " + String.join(", ", missing));
    }

    private static final int MAX_UPCOMING_INTERVIEWS = 2;
    private static final long EXPIRED_INTERVIEW_GRACE_MS = 2L * 60L * 60L * 1000L;

    private static final class UpcomingInterviewItem {
        final JsonObject app;
        final JsonObject interview;
        @Nullable final Date parsedDate;

        UpcomingInterviewItem(JsonObject app, JsonObject interview, @Nullable Date parsedDate) {
            this.app = app;
            this.interview = interview;
            this.parsedDate = parsedDate;
        }
    }

    private static boolean isTerminalAppStatus(@Nullable String appStatus) {
        if (appStatus == null) return false;
        String s = appStatus.trim().toLowerCase(Locale.ROOT);
        return "offered".equals(s)
                || "accepted".equals(s)
                || "approved".equals(s)
                || "declined".equals(s)
                || "rejected".equals(s)
                || "withdrawn".equals(s);
    }

    private void bindUpcomingInterviews(@NonNull JsonArray upcomingArr,
                                        int upcomingTotalCount,
                                        @NonNull JsonArray recentApps) {
        View section = findViewById(R.id.sectionUpcomingInterviews);
        LinearLayout container = findViewById(R.id.containerUpcomingInterviews);
        TextView tvCountBadge = findViewById(R.id.tvUpcomingInterviewCount);
        TextView btnSeeAll = findViewById(R.id.btnSeeAllUpcomingInterviews);
        if (section == null || container == null) return;
        container.removeAllViews();

        long cutoffMs = System.currentTimeMillis() - EXPIRED_INTERVIEW_GRACE_MS;
        java.util.List<UpcomingInterviewItem> items = new java.util.ArrayList<>();

        if (upcomingArr.size() > 0) {
            for (JsonElement el : upcomingArr) {
                if (!el.isJsonObject()) continue;
                JsonObject interview = el.getAsJsonObject();
                JsonObject app = Json.obj(interview, "application");
                if (app == null) app = new JsonObject();
                if (isEligibleUpcomingInterview(app, interview, cutoffMs)) {
                    items.add(new UpcomingInterviewItem(app, interview,
                            parseDate(Json.str(interview, "", "scheduled_at"))));
                }
            }
        } else if (upcomingTotalCount < 0) {
            // Backwards-compatible fallback when older backend does not send upcoming_interviews
            for (JsonElement el : recentApps) {
                if (!el.isJsonObject()) continue;
                JsonObject app = el.getAsJsonObject();
                JsonObject interview = StudentApplicationsActivity.extractInterview(app);
                if (interview == null) continue;
                if (isEligibleUpcomingInterview(app, interview, cutoffMs)) {
                    items.add(new UpcomingInterviewItem(app, interview,
                            parseDate(Json.str(interview, "", "scheduled_at"))));
                }
            }
        }

        items.sort((a, b) -> {
            long t1 = a.parsedDate != null ? a.parsedDate.getTime() : Long.MAX_VALUE;
            long t2 = b.parsedDate != null ? b.parsedDate.getTime() : Long.MAX_VALUE;
            return Long.compare(t1, t2);
        });

        int totalEligible = upcomingTotalCount >= 0 ? upcomingTotalCount : items.size();
        int shown = 0;
        for (UpcomingInterviewItem item : items) {
            if (shown >= MAX_UPCOMING_INTERVIEWS) break;
            JsonObject app = item.app;
            JsonObject interview = item.interview;
            Date parsedDate = item.parsedDate;
            String intStatus = Json.str(interview, "scheduled", "status");
            int appId = Json.integer(app, Json.integer(interview, 0, "application_id"), "id");
            int interviewId = Json.integer(interview, 0, "id");
            JsonObject post = Json.obj(app, "internship_post", "post");
            String title = post != null ? Json.str(post, "Position", "title") : "Position";
            String company = companyName(post, app);
            String appStatusLabel = statusLabel(Json.str(app, "interviewed", "status").toLowerCase(Locale.ROOT));
            String rawSchedAt = Json.str(interview, "", "scheduled_at");
            String mode = Json.str(interview, "in_person", "meeting_type");
            boolean isOnline = "online".equalsIgnoreCase(mode);
            String locOrLink = Json.str(interview, "", "location_or_link");
            boolean confirmed = interview.has("confirmed_by_student")
                    && !interview.get("confirmed_by_student").isJsonNull()
                    && interview.get("confirmed_by_student").getAsBoolean();
            boolean isConfirmed = confirmed || "confirmed".equalsIgnoreCase(intStatus);
            boolean isRescheduleRequested = "reschedule_requested".equalsIgnoreCase(intStatus)
                    || (interview.has("reschedule_requested")
                    && !interview.get("reschedule_requested").isJsonNull()
                    && interview.get("reschedule_requested").getAsBoolean());

            View card = LayoutInflater.from(this)
                    .inflate(R.layout.item_upcoming_interview, container, false);

            // Date Badge (Month + Day from API scheduled_at)
            TextView tvMonth = card.findViewById(R.id.tvDateMonth);
            TextView tvDay = card.findViewById(R.id.tvDateDay);
            if (parsedDate != null) {
                tvMonth.setText(new SimpleDateFormat("MMM", Locale.US).format(parsedDate).toUpperCase(Locale.US));
                tvDay.setText(new SimpleDateFormat("dd", Locale.US).format(parsedDate));
            } else {
                tvMonth.setText("TBD");
                tvDay.setText("--");
            }

            ((TextView) card.findViewById(R.id.tvInterviewTitle)).setText(title);
            ((TextView) card.findViewById(R.id.tvInterviewCompany)).setText(company);

            // Formatted Time + Mode Pill
            String whenLabel = parsedDate != null
                    ? new SimpleDateFormat("EEE, MMM dd • h:mm a", Locale.US).format(parsedDate)
                    : formatDateTime(rawSchedAt);
            ((TextView) card.findViewById(R.id.tvInterviewWhen)).setText(whenLabel);
            ((TextView) card.findViewById(R.id.tvInterviewMode)).setText(isOnline ? "Online" : "In-Person");

            // Location / Online Meeting Row
            View rowLoc = card.findViewById(R.id.rowInterviewLocation);
            ImageView ivLoc = card.findViewById(R.id.ivLocationIcon);
            TextView tvLoc = card.findViewById(R.id.tvInterviewLocation);
            boolean hasHttpLink = locOrLink.startsWith("http://") || locOrLink.startsWith("https://");
            if (isOnline) {
                rowLoc.setVisibility(View.VISIBLE);
                ivLoc.setImageResource(R.drawable.ic_videocam);
                tvLoc.setText(hasHttpLink ? "Online Video Interview" : (!locOrLink.isEmpty() ? locOrLink : "Online Video"));
            } else if (!locOrLink.isEmpty()) {
                rowLoc.setVisibility(View.VISIBLE);
                ivLoc.setImageResource(R.drawable.ic_location);
                tvLoc.setText(locOrLink);
            } else {
                rowLoc.setVisibility(View.GONE);
            }

            // Footer: Status Badge & Compact Actions
            TextView tvStatus = card.findViewById(R.id.tvInterviewStatus);
            TextView btnReschedule = card.findViewById(R.id.btnInterviewReschedule);
            MaterialButton btnConfirm = card.findViewById(R.id.btnInterviewConfirm);
            TextView btnJoin = card.findViewById(R.id.btnInterviewJoin);
            TextView btnDetails = card.findViewById(R.id.btnInterviewDetails);

            if (isConfirmed) {
                tvStatus.setText("✓ Confirmed");
                tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_green));
                tvStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#ECFDF5")));
            } else if (isRescheduleRequested) {
                tvStatus.setText("↺ Requested");
                tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
                tvStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_amber_bg)));
            } else {
                tvStatus.setText("● Pending");
                tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
                tvStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#EEF2FF")));
            }

            if (!isConfirmed && !isRescheduleRequested && (interviewId > 0 || appId > 0)) {
                btnReschedule.setVisibility(View.VISIBLE);
                btnConfirm.setVisibility(View.VISIBLE);
                btnReschedule.setOnClickListener(v ->
                        ApplicationDetailActivity.showRescheduleSheet(this, interviewId, appId, this::loadDashboard));
                btnConfirm.setOnClickListener(v ->
                        ApplicationDetailActivity.showConfirmDialog(this, interviewId, appId, btnConfirm, this::loadDashboard));
            } else {
                if (isOnline && hasHttpLink) {
                    btnJoin.setVisibility(View.VISIBLE);
                    btnJoin.setOnClickListener(v -> {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(locOrLink)));
                        } catch (Exception ignored) {
                        }
                    });
                }
                if (appId > 0) {
                    btnDetails.setVisibility(View.VISIBLE);
                    btnDetails.setOnClickListener(v ->
                            ApplicationDetailActivity.launch(this, appId, title, company, appStatusLabel));
                }
            }

            if (appId > 0) {
                card.setOnClickListener(v ->
                        ApplicationDetailActivity.launch(this, appId, title, company, appStatusLabel));
            }

            container.addView(card);
            shown++;
        }

        if (tvCountBadge != null) {
            int badgeCount = totalEligible > 0 ? totalEligible : shown;
            tvCountBadge.setText(String.valueOf(badgeCount));
        }
        if (btnSeeAll != null) {
            boolean hasMore = totalEligible > shown;
            btnSeeAll.setVisibility(hasMore ? View.VISIBLE : View.GONE);
            btnSeeAll.setOnClickListener(v -> {
                Intent i = new Intent(this, StudentApplicationsActivity.class);
                i.putExtra(StudentApplicationsActivity.EXTRA_FILTER, StudentApplicationsActivity.KEY_INTERVIEWS);
                startActivity(i);
            });
        }
        section.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
    }

    private boolean isEligibleUpcomingInterview(@NonNull JsonObject app,
                                                @NonNull JsonObject interview,
                                                long cutoffMs) {
        String intStatus = Json.str(interview, "scheduled", "status");
        if ("cancelled".equalsIgnoreCase(intStatus) || "completed".equalsIgnoreCase(intStatus)) {
            return false;
        }
        if (isTerminalAppStatus(Json.str(app, "", "status"))) {
            return false;
        }
        Date parsedDate = parseDate(Json.str(interview, "", "scheduled_at"));
        return parsedDate == null || parsedDate.getTime() >= cutoffMs;
    }

    private void bindMiniProgress(View item, String status) {
        int[] stepIds = {R.id.miniStep1, R.id.miniStep2, R.id.miniStep3, R.id.miniStep4, R.id.miniStep5};
        boolean isRejected = "rejected".equals(status);
        boolean isWithdrawn = "withdrawn".equals(status);
        int reached;
        String stageText;
        switch (status) {
            case "accepted":
            case "approved":
                reached = 5;
                stageText = "Stage 5/5 • Offer Accepted";
                break;
            case "interview":
            case "interviewed":
            case "interviewing":
            case "interview_scheduled":
                reached = 4;
                stageText = "Stage 4/5 • Interview";
                break;
            case "shortlisted":
                reached = 3;
                stageText = "Stage 3/5 • Shortlisted";
                break;
            case "reviewed":
            case "reviewing":
            case "under_review":
                reached = 2;
                stageText = "Stage 2/5 • Under Review";
                break;
            case "rejected":
                reached = 1;
                stageText = "Not Selected";
                break;
            case "withdrawn":
                reached = 1;
                stageText = "Application Withdrawn";
                break;
            default:
                reached = 1;
                stageText = "Stage 1/5 • Applied";
                break;
        }
        int activeColor;
        if (isRejected) {
            activeColor = ContextCompat.getColor(this, R.color.tint_red);
        } else if (isWithdrawn) {
            activeColor = Color.parseColor("#94A3B8");
        } else {
            activeColor = ContextCompat.getColor(this, R.color.tint_green);
        }

        TextView tvStage = item.findViewById(R.id.tvAppStage);
        if (tvStage != null) {
            tvStage.setText(stageText);
            if (isRejected) {
                tvStage.setTextColor(ContextCompat.getColor(this, R.color.tint_red));
            } else if (isWithdrawn) {
                tvStage.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
            } else if (reached == 5) {
                tvStage.setTextColor(ContextCompat.getColor(this, R.color.tint_green));
            } else if (reached >= 3) {
                tvStage.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
            } else {
                tvStage.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
            }
        }

        int inactiveColor = ContextCompat.getColor(this, R.color.stroke_soft);
        for (int i = 0; i < stepIds.length; i++) {
            View seg = item.findViewById(stepIds[i]);
            if (seg != null) {
                seg.setBackgroundTintList(ColorStateList.valueOf(
                        (i < reached) ? activeColor : inactiveColor));
            }
        }
    }

    private void styleStatusPill(TextView pill, String status) {
        int bgColor;
        int textColor;
        switch (status) {
            case "accepted":
            case "approved":
                bgColor = ContextCompat.getColor(this, R.color.tint_green_bg);
                textColor = ContextCompat.getColor(this, R.color.tint_green);
                break;
            case "shortlisted":
            case "interview":
            case "interviewed":
            case "interviewing":
            case "interview_scheduled":
                bgColor = ContextCompat.getColor(this, R.color.tint_indigo_bg);
                textColor = ContextCompat.getColor(this, R.color.tint_indigo);
                break;
            case "rejected":
                bgColor = ContextCompat.getColor(this, R.color.tint_red_bg);
                textColor = ContextCompat.getColor(this, R.color.tint_red);
                break;
            case "withdrawn":
                bgColor = Color.parseColor("#F1F5F9");
                textColor = ContextCompat.getColor(this, R.color.nav_unselected);
                break;
            default:
                bgColor = ContextCompat.getColor(this, R.color.tint_amber_bg);
                textColor = ContextCompat.getColor(this, R.color.tint_amber);
                break;
        }
        pill.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        pill.setTextColor(textColor);
    }

    private void addJob(JsonObject post, int index) {
        ViewGroup container = findViewById(R.id.containerJobs);
        View item = LayoutInflater.from(this).inflate(R.layout.item_job, container, false);

        int postId = Json.integer(post, 0, "id");
        int compId = companyId(post, post);
        String title = Json.str(post, "Internship Position", "title");
        String company = companyName(post, post);
        String location = Json.str(post, "Cambodia", "location");
        String badgeText = formatPostBadge(post);
        String duration = formatTypeOrCategory(post);
        String deadline = formatDeadlineDate(Json.str(post, "—", "deadline"));
        String description = Json.str(post, "", "description");
        String requirements = Json.str(post, "", "requirements");
        boolean hasApplied = appliedPostIds.contains(postId)
                || (post.has("has_applied") && !post.get("has_applied").isJsonNull()
                && post.get("has_applied").getAsBoolean());
        boolean isBookmarked = post.has("is_bookmarked")
                && !post.get("is_bookmarked").isJsonNull()
                && post.get("is_bookmarked").getAsBoolean();

        TextView tvSmartMatch = item.findViewById(R.id.tvSmartMatch);
        String matchLabel = formatSmartMatchBadge(post);
        if (matchLabel != null) {
            tvSmartMatch.setVisibility(View.VISIBLE);
            tvSmartMatch.setText(matchLabel);
        } else {
            tvSmartMatch.setVisibility(View.GONE);
        }

        TextView tvCountdown = item.findViewById(R.id.tvDeadlineCountdown);
        if (tvCountdown != null) {
            String countdown = formatDeadlineCountdown(Json.str(post, null, "deadline"));
            if (countdown != null) {
                tvCountdown.setVisibility(View.VISIBLE);
                tvCountdown.setText("⏳ " + countdown);
            } else {
                tvCountdown.setVisibility(View.GONE);
            }
        }

        boolean indigo = index % 2 == 0;
        ((MaterialCardView) item.findViewById(R.id.jobIconBox)).setCardBackgroundColor(
                ContextCompat.getColor(this, indigo ? R.color.tint_indigo_bg : R.color.tint_green_bg));
        ImageView ivJob = item.findViewById(R.id.ivJobIcon);
        TextView tvInitial = item.findViewById(R.id.tvJobInitial);
        ImageView ivCompanyLogo = item.findViewById(R.id.ivCompanyLogo);
        ivJob.setVisibility(View.GONE);
        tvInitial.setVisibility(View.VISIBLE);
        tvInitial.setText(initials(company));
        tvInitial.setTextColor(indigo
                ? ContextCompat.getColor(this, R.color.tint_indigo)
                : MaterialColors.getColor(item, androidx.appcompat.R.attr.colorPrimary));
        String logoUrl = com.example.internshipms.network.AvatarLoader
                .extractCompanyLogo(post, post, company);
        com.example.internshipms.network.AvatarLoader.bind(logoUrl, ivCompanyLogo, tvInitial);

        ((TextView) item.findViewById(R.id.tvJobTitle)).setText(title);
        TextView tvJobCompany = item.findViewById(R.id.tvJobCompany);
        tvJobCompany.setText(company + " • " + location);
        if (compId > 0) {
            View.OnClickListener openCompany = v ->
                    StudentCompanyProfileActivity.launch(this, compId, company, location);
            tvJobCompany.setOnClickListener(openCompany);
            item.findViewById(R.id.jobIconBox).setOnClickListener(openCompany);
        }
        ((TextView) item.findViewById(R.id.tvSalary)).setText(badgeText);

        TextView tvJobDeadline = item.findViewById(R.id.tvJobDeadline);
        boolean hasDeadline = !"—".equals(deadline) && !deadline.trim().isEmpty();
        if (tvJobDeadline != null) {
            if (hasDeadline) {
                tvJobDeadline.setVisibility(View.VISIBLE);
                tvJobDeadline.setText("📅 Due " + deadline);
            } else {
                tvJobDeadline.setVisibility(View.GONE);
            }
        }

        int primaryGreen = MaterialColors.getColor(item, androidx.appcompat.R.attr.colorPrimary);
        MaterialCardView btnBookmark = item.findViewById(R.id.btnJobBookmark);
        ImageView ivBookmark = item.findViewById(R.id.ivJobBookmark);
        if (btnBookmark != null && ivBookmark != null) {
            styleBookmarkButton(btnBookmark, ivBookmark, isBookmarked, primaryGreen);
            btnBookmark.setOnClickListener(v -> {
                boolean current = post.has("is_bookmarked")
                        && !post.get("is_bookmarked").isJsonNull()
                        && post.get("is_bookmarked").getAsBoolean();
                boolean next = !current;
                post.addProperty("is_bookmarked", next);
                styleBookmarkButton(btnBookmark, ivBookmark, next, primaryGreen);
                repository.toggleBookmark(postId, new StudentRepository.JsonResult() {
                    @Override
                    public void onSuccess(@NonNull JsonObject body) {
                        JsonObject d = Json.data(body);
                        boolean saved = d.has("bookmarked") && !d.get("bookmarked").isJsonNull()
                                ? d.get("bookmarked").getAsBoolean() : next;
                        post.addProperty("is_bookmarked", saved);
                        styleBookmarkButton(btnBookmark, ivBookmark, saved, primaryGreen);
                        Toast.makeText(StudentDashboardActivity.this,
                                saved ? "Saved to bookmarks ★" : "Removed from bookmarks",
                                Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(@NonNull ApiError error) {
                        post.addProperty("is_bookmarked", current);
                        styleBookmarkButton(btnBookmark, ivBookmark, current, primaryGreen);
                        Toast.makeText(StudentDashboardActivity.this,
                                error.message, Toast.LENGTH_SHORT).show();
                    }
                });
            });
        }

        View rowJobBadges = item.findViewById(R.id.rowJobBadges);
        TextView tvJobOppBadge = item.findViewById(R.id.tvJobOppTypeBadge);
        TextView tvJobWorkBadge = item.findViewById(R.id.tvJobWorkModeBadge);
        String oppRaw = Json.str(post, null, "opportunity_type", "job_type");
        String workRaw = Json.str(post, null, "work_mode", "location_type");
        if ((workRaw == null || workRaw.isEmpty())
                && (Json.integer(post, 0, "is_remote") == 1
                || "true".equalsIgnoreCase(Json.str(post, "", "is_remote")))) {
            workRaw = "remote";
        }
        String oppFormatted = formatBadgeText(oppRaw);
        String workFormatted = formatBadgeText(workRaw);
        boolean hasOpp = oppFormatted != null && !oppFormatted.isEmpty();
        boolean hasWork = workFormatted != null && !workFormatted.isEmpty();
        if (tvJobOppBadge != null) {
            tvJobOppBadge.setVisibility(hasOpp ? View.VISIBLE : View.GONE);
            if (hasOpp) tvJobOppBadge.setText(oppFormatted);
        }
        if (tvJobWorkBadge != null) {
            tvJobWorkBadge.setVisibility(hasWork ? View.VISIBLE : View.GONE);
            if (hasWork) tvJobWorkBadge.setText(workFormatted);
        }
        if (rowJobBadges != null) {
            rowJobBadges.setVisibility((hasOpp || hasWork || hasDeadline) ? View.VISIBLE : View.GONE);
        }

        MaterialButton btnApply = item.findViewById(R.id.btnApply);
        if (hasApplied) {
            btnApply.setText("Applied ✓");
            btnApply.setEnabled(false);
        } else {
            btnApply.setText("Apply Now");
            btnApply.setEnabled(true);
            btnApply.setOnClickListener(v ->
                    ApplyInternshipBottomSheet.show(getSupportFragmentManager(),
                            postId, title, company, location, this::loadDashboard));
        }

        item.setOnClickListener(v -> InternshipDetailActivity.launch(
                this, postId, title, company, location, duration, badgeText, deadline,
                description, requirements, hasApplied,
                post.has("is_bookmarked") && !post.get("is_bookmarked").isJsonNull()
                        && post.get("is_bookmarked").getAsBoolean(),
                compId));
        container.addView(item);
    }

    private void styleBookmarkButton(MaterialCardView card, ImageView icon,
                                     boolean bookmarked, int primaryGreen) {
        if (bookmarked) {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.tint_green_bg));
            card.setStrokeColor(primaryGreen);
            icon.setImageResource(R.drawable.ic_bookmark_filled);
            icon.setColorFilter(primaryGreen);
        } else {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.bg_page));
            card.setStrokeColor(ContextCompat.getColor(this, R.color.stroke_soft));
            icon.setImageResource(R.drawable.ic_bookmark_outline);
            icon.setColorFilter(ContextCompat.getColor(this, R.color.nav_unselected));
        }
    }

    // --------------------------------------------------------------- Helpers

    private void setGreeting(@Nullable String name) {
        String first = name == null || name.trim().isEmpty() ? "Student" : name.trim().split("\\s+")[0];
        ((TextView) findViewById(R.id.tvGreeting)).setText("Hello, " + first + " 👋");
    }

    private void setStatValue(int includeId, int value, boolean highlightPositiveGreen) {
        TextView tv = findViewById(includeId).findViewById(R.id.tvValue);
        tv.setText(String.valueOf(value));
        if (value <= 0) {
            tv.setTextColor(Color.parseColor("#94A3B8"));
        } else if (highlightPositiveGreen) {
            tv.setTextColor(ContextCompat.getColor(this, R.color.tint_green));
        } else {
            tv.setTextColor(Color.parseColor("#0F172A"));
        }
    }

    public static String companyName(@Nullable JsonObject post, @Nullable JsonObject fallback) {
        JsonObject company = Json.obj(post, "company_profile", "company");
        String name = Json.str(company, null, "company_name", "name");
        if (name == null) name = Json.str(post, null, "company_name");
        if (name == null) name = Json.str(fallback, "Company", "company_name", "company");
        return name;
    }

    public static int companyId(@Nullable JsonObject post, @Nullable JsonObject fallback) {
        JsonObject company = Json.obj(post, "company_profile", "company");
        int id = Json.integer(company, 0, "id");
        if (id == 0) id = Json.integer(post, 0, "company_profile_id", "company_id");
        if (id == 0 && fallback != null) {
            JsonObject compFallback = Json.obj(fallback, "company_profile", "company");
            id = Json.integer(compFallback, 0, "id");
            if (id == 0) id = Json.integer(fallback, 0, "company_profile_id", "company_id");
        }
        return id;
    }

    @Nullable
    public static String formatSmartMatchBadge(@Nullable JsonObject post) {
        if (post == null) return null;
        boolean hasMatch = post.has("has_smart_match")
                && !post.get("has_smart_match").isJsonNull()
                && post.get("has_smart_match").getAsBoolean();
        boolean majorMatch = post.has("is_major_match")
                && !post.get("is_major_match").isJsonNull()
                && post.get("is_major_match").getAsBoolean();
        JsonArray skillsArr = Json.arr(post, "matched_skills");

        if (!hasMatch && !majorMatch && skillsArr.size() == 0) return null;

        StringBuilder sb = new StringBuilder("✨ ");
        if (majorMatch) {
            sb.append("Major Match");
        }
        if (skillsArr.size() > 0) {
            if (majorMatch) sb.append(" • ");
            else sb.append("Matched: ");
            int count = 0;
            for (JsonElement el : skillsArr) {
                if (!el.isJsonPrimitive()) continue;
                String s = el.getAsString().trim();
                if (s.isEmpty()) continue;
                if (count > 0) sb.append(", ");
                sb.append(s);
                if (++count >= 3) break;
            }
        }
        return sb.length() > 3 ? sb.toString() : "✨ Recommended for You";
    }

    public static boolean isWorkMode(@Nullable String s) {
        if (s == null) return false;
        String lower = s.trim().toLowerCase(Locale.ROOT);
        return lower.contains("onsite")
                || lower.contains("on-site")
                || lower.contains("on site")
                || lower.contains("remote")
                || lower.contains("remode")
                || lower.contains("hybrid");
    }

    public static String formatPostBadge(JsonObject post) {
        String stipend = Json.str(post, null, "stipend", "salary", "allowance", "stipend_amount");
        if (stipend != null && !isWorkMode(stipend)) {
            if (stipend.matches("^\\d+(\\.\\d+)?$")) {
                return "$" + stipend.replaceAll("\\.0+$", "") + "/mo";
            }
            return stipend;
        }
        String category = Json.str(post, null, "category");
        if (isWorkMode(category)) category = null;
        String deadline = formatDeadlineDate(Json.str(post, null, "deadline"));
        if (category != null && deadline != null && !"—".equals(deadline)) {
            return category + " • Due " + deadline;
        }
        if (category != null) return category;
        if (deadline != null && !"—".equals(deadline)) return "Due " + deadline;
        return "Open";
    }

    public static String formatTypeOrCategory(JsonObject post) {
        String duration = Json.str(post, null, "duration", "duration_text");
        if (duration != null && !isWorkMode(duration)) return duration;
        String category = Json.str(post, null, "category");
        if (category != null && !isWorkMode(category)) return category;
        return "Internship";
    }

    public static String capitalizeWords(String s) {
        if (s == null || s.isEmpty()) return "";
        String[] parts = s.replace('_', ' ').split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1));
        }
        return sb.toString();
    }

    public static String statusLabel(String status) {
        if (status == null) return "Pending";
        switch (status.toLowerCase(Locale.ROOT)) {
            case "reviewed":
            case "reviewing":
            case "under_review":
                return "Under Review";
            case "shortlisted":
                return "Shortlisted";
            case "interview":
            case "interviewed":
            case "interviewing":
            case "interview_scheduled":
                return "Interviewed";
            case "offered":
                return "Offer Received";
            case "accepted":
            case "approved":
                return "Accepted";
            case "declined":
                return "Offer Declined";
            case "rejected":
                return "Rejected";
            case "withdrawn":
                return "Withdrawn";
            default:
                return "Pending";
        }
    }

    public static String formatDateTime(@Nullable String iso) {
        if (iso == null || iso.isEmpty()) return "Date & Time TBD";
        Date d = parseDate(iso);
        if (d == null) return iso;
        return new SimpleDateFormat("EEE, MMM dd, yyyy 'at' h:mm a", Locale.US).format(d);
    }

    @Nullable
    public static Date parseDate(@Nullable String iso) {
        if (iso == null) return null;
        try {
            return Date.from(OffsetDateTime.parse(iso).toInstant());
        } catch (Exception ignored) {
        }
        try {
            return Date.from(Instant.parse(iso));
        } catch (Exception ignored) {
        }
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            return f.parse(iso);
        } catch (Exception ignored) {
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso);
        } catch (Exception ignored) {
        }
        return null;
    }

    public static String relativeTime(@Nullable String iso) {
        Date d = parseDate(iso);
        if (d == null) return "recently";
        return DateUtils.getRelativeTimeSpanString(d.getTime(), System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS).toString();
    }

    @Nullable
    private static String formatBadgeText(@Nullable String raw) {
        if (raw == null) return null;
        String clean = raw.trim().replace('_', ' ').replace('-', ' ');
        if (clean.isEmpty()) return null;
        String[] parts = clean.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)))
                    .append(p.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    @Nullable
    public static String formatDeadlineCountdown(@Nullable String iso) {
        Date d = parseDate(iso);
        if (d == null) return null;
        long diffMs = d.getTime() - System.currentTimeMillis();
        long days = (long) Math.ceil(diffMs / 86_400_000.0);
        if (days < 0 || days > 5) return null;
        if (days == 0) return "Closes Today";
        if (days == 1) return "1 day left";
        return days + " days left";
    }

    public static String formatDeadlineDate(@Nullable String iso) {
        if (iso == null) return "—";
        Date d = parseDate(iso);
        if (d == null) return iso;
        return new SimpleDateFormat("MMM d, yyyy", Locale.US).format(d);
    }

    public static String initials(String text) {
        String[] words = text.trim().split("[\\s/(]+");
        String first = words.length > 0 && !words[0].isEmpty() ? words[0].substring(0, 1) : "C";
        String second = words.length > 1 && !words[1].isEmpty() ? words[1].substring(0, 1) : "";
        return (first + second).toUpperCase(Locale.ROOT);
    }

    private void bindStat(int includeId, String label, String value, String sub,
                          @DrawableRes int icon, int boxColor,
                          int iconColor, boolean highlightSubGreen, String filterKey) {
        View root = findViewById(includeId);
        ((TextView) root.findViewById(R.id.tvLabel)).setText(label);
        ((TextView) root.findViewById(R.id.tvValue)).setText(value);
        TextView tvSub = root.findViewById(R.id.tvSub);
        tvSub.setText(sub);
        if (highlightSubGreen) {
            tvSub.setTextColor(ContextCompat.getColor(this, R.color.tint_green));
            tvSub.setTypeface(null, android.graphics.Typeface.BOLD);
        }
        ImageView iv = root.findViewById(R.id.icon);
        iv.setImageResource(icon);
        iv.setColorFilter(iconColor);
        ((MaterialCardView) root.findViewById(R.id.iconBox))
                .setCardBackgroundColor(boxColor);
        root.setOnClickListener(v -> {
            Intent intent = new Intent(this, StudentApplicationsActivity.class);
            intent.putExtra(StudentApplicationsActivity.EXTRA_FILTER, filterKey);
            startActivity(intent);
        });
    }

    @Override
    protected void onDestroy() {
        if (dashboardCall != null) dashboardCall.cancel();
        if (unreadCall != null) unreadCall.cancel();
        super.onDestroy();
    }
}

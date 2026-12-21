package com.example.internshipms;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.network.ApiError;
import com.example.internshipms.network.AvatarLoader;
import com.example.internshipms.network.Json;
import com.example.internshipms.repository.StudentRepository;
import com.example.internshipms.session.SessionManager;
import com.example.internshipms.view.PullRefreshScrollView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;

public class StudentApplicationsActivity extends AppCompatActivity {

    public static final String EXTRA_FILTER = "filter";
    public static final String KEY_ALL = "all";
    public static final String KEY_IN_REVIEW = "in_review";
    public static final String KEY_INTERVIEWS = "interviews";
    public static final String KEY_ACTION_NEEDED = "action_needed";
    public static final String KEY_ACCEPTED = "accepted";
    public static final String KEY_REJECTED = "rejected";

    private StudentRepository repository;
    private Call<JsonObject> appsCall;
    private final List<JsonObject> allApps = new ArrayList<>();
    private String selectedKey = KEY_ALL;
    private String searchQuery = "";
    private ChipGroup chipGroup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!SessionManager.get(this).isLoggedIn()) {
            Navigator.openLogin(this);
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_student_applications);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            return insets;
        });

        repository = new StudentRepository(this);
        chipGroup = findViewById(R.id.chipGroup);

        findViewById(R.id.btnNotifications).setOnClickListener(v ->
                NotificationsActivity.launch(this));

        PullRefreshScrollView scrollRefresh = findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) {
            scrollRefresh.setOnRefreshListener(this::loadApplications);
        }

        EditText etSearch = findViewById(R.id.etSearchApplications);
        com.example.internshipms.view.SearchBarHelper.attach(etSearch);
        ImageButton btnClearSearch = findViewById(R.id.btnClearSearchApps);
        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                    if (btnClearSearch != null) {
                        btnClearSearch.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                    }
                    render();
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }
        if (btnClearSearch != null && etSearch != null) {
            btnClearSearch.setOnClickListener(v -> etSearch.setText(""));
        }

        String incomingFilter = getIntent().getStringExtra(EXTRA_FILTER);
        if (incomingFilter != null && !incomingFilter.isEmpty()) {
            selectedKey = incomingFilter;
        }

        rebuildFilterChips();
        chipGroup.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            Chip chip = group.findViewById(ids.get(0));
            if (chip != null && chip.getTag() instanceof String) {
                selectedKey = (String) chip.getTag();
                render();
            }
        });

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        nav.setSelectedItemId(R.id.nav_applications);
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                Navigator.switchTab(this, StudentDashboardActivity.class, true);
                return true;
            }
            if (id == R.id.nav_explore) {
                Navigator.switchTab(this, StudentExploreActivity.class, true);
                return true;
            }
            if (id == R.id.nav_messages) {
                Navigator.switchTab(this, ConversationsActivity.class, true);
                return true;
            }
            if (id == R.id.nav_profile) {
                Navigator.switchTab(this, StudentProfileActivity.class, true);
                return true;
            }
            return true;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadApplications();
        loadUnreadDot();
        BottomNavigationView nav = findViewById(R.id.bottomNav);
        Navigator.syncUnreadMessagesBadge(this, nav);
        Navigator.attachReselectScrollToTop(nav, findViewById(R.id.scrollRefresh), this::loadApplications);
    }

    private void loadUnreadDot() {
        View dot = findViewById(R.id.dotUnread);
        if (dot == null || repository == null) return;
        repository.unreadNotificationCount(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                JsonObject d = Json.data(body);
                int count = Json.integer(d, 0, "unread_count", "count", "unread");
                if (count == 0 && body.has("unread_count")) {
                    count = Json.integer(body, 0, "unread_count");
                }
                com.example.internshipms.view.NotificationBadgeHelper.bind(dot, count);
            }

            @Override
            public void onError(@NonNull ApiError error) {
                com.example.internshipms.view.NotificationBadgeHelper.bind(dot, 0);
            }
        });
    }

    private void loadApplications() {
        if (appsCall != null) appsCall.cancel();
        PullRefreshScrollView scrollRefresh = findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) scrollRefresh.setRefreshing(true);
        appsCall = repository.applications(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                allApps.clear();
                JsonArray arr = Json.list(body, "applications", "data");
                for (JsonElement e : arr) {
                    if (e.isJsonObject()) allApps.add(e.getAsJsonObject());
                }
                rebuildFilterChips();
                render();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                Snackbar.make(findViewById(R.id.main), error.message, Snackbar.LENGTH_LONG)
                        .setAction("Retry", v -> loadApplications())
                        .show();
            }
        });

        repository.conversations(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                JsonArray arr = Json.list(body, "conversations", "data");
                if (AvatarLoader.syncCompanyLogosFromConversations(arr) && !allApps.isEmpty()) {
                    render();
                }
            }

            @Override
            public void onError(@NonNull ApiError error) {
            }
        });
    }

    private static boolean isInterviewOrShortlisted(String s, @Nullable JsonObject app) {
        if ("shortlisted".equals(s) || "interview".equals(s)
                || "interviewed".equals(s) || "interviewing".equals(s)
                || "interview_scheduled".equals(s) || "offered".equals(s)) {
            return true;
        }
        return app != null && extractInterview(app) != null
                && !"accepted".equals(s) && !"approved".equals(s)
                && !"declined".equals(s) && !"rejected".equals(s) && !"withdrawn".equals(s);
    }

    private static boolean isActionNeeded(String status, @Nullable JsonObject app) {
        if ("offered".equals(status)) {
            return true;
        }
        if ("accepted".equals(status) || "approved".equals(status)
                || "declined".equals(status) || "rejected".equals(status) || "withdrawn".equals(status)) {
            return false;
        }
        JsonObject iv = extractInterview(app);
        if (iv == null) return false;
        String ivStatus = Json.str(iv, "scheduled", "status").toLowerCase(Locale.ROOT);
        return ivStatus.isEmpty() || "scheduled".equals(ivStatus) || "pending".equals(ivStatus);
    }

    private void rebuildFilterChips() {
        int total = allApps.size(), inReview = 0, interviews = 0, actionNeeded = 0, accepted = 0, rejected = 0;
        for (JsonObject app : allApps) {
            String s = Json.str(app, "pending", "status").toLowerCase(Locale.ROOT);
            if ("accepted".equals(s) || "approved".equals(s)) {
                accepted++;
            } else if ("declined".equals(s) || "rejected".equals(s) || "withdrawn".equals(s)) {
                rejected++;
            } else if ("offered".equals(s)) {
                actionNeeded++;
            } else if (isInterviewOrShortlisted(s, app)) {
                interviews++;
                if (isActionNeeded(s, app)) {
                    actionNeeded++;
                }
            } else {
                inReview++;
            }
        }

        String[][] defs = {
                {KEY_ALL, "All (" + total + ")"},
                {KEY_IN_REVIEW, "In Review (" + inReview + ")"},
                {KEY_INTERVIEWS, "Interviews (" + interviews + ")"},
                {KEY_ACTION_NEEDED, "Action Needed (" + actionNeeded + ")"},
                {KEY_ACCEPTED, "Accepted (" + accepted + ")"},
                {KEY_REJECTED, "Rejected/Withdrawn (" + rejected + ")"}
        };

        chipGroup.removeAllViews();
        for (String[] def : defs) {
            Chip chip = (Chip) LayoutInflater.from(this)
                    .inflate(R.layout.item_filter_chip, chipGroup, false);
            chip.setId(View.generateViewId());
            chip.setTag(def[0]);
            chip.setText(def[1]);
            chip.setChecked(def[0].equals(selectedKey));
            chipGroup.addView(chip);
        }
    }

    private void render() {
        ViewGroup container = findViewById(R.id.containerApplications);
        container.removeAllViews();

        int shown = 0;
        for (int i = 0; i < allApps.size(); i++) {
            JsonObject app = allApps.get(i);
            String status = Json.str(app, "pending", "status").toLowerCase(Locale.ROOT);
            if (matchesFilter(status, app) && matchesSearch(app)) {
                container.addView(buildCard(app, i, container));
                shown++;
            }
        }
        findViewById(R.id.tvEmpty).setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
    }

    private boolean matchesSearch(JsonObject app) {
        if (searchQuery.isEmpty()) return true;
        JsonObject post = Json.obj(app, "internship_post", "post");
        String title = Json.str(post, Json.str(app, "", "title"), "title").toLowerCase(Locale.ROOT);
        String company = StudentDashboardActivity.companyName(post, app).toLowerCase(Locale.ROOT);
        return title.contains(searchQuery) || company.contains(searchQuery);
    }

    private boolean matchesFilter(String status, JsonObject app) {
        switch (selectedKey) {
            case KEY_IN_REVIEW:
                return !isInterviewOrShortlisted(status, app)
                        && !"accepted".equals(status) && !"approved".equals(status)
                        && !"declined".equals(status) && !"rejected".equals(status) && !"withdrawn".equals(status);
            case KEY_INTERVIEWS:
                return isInterviewOrShortlisted(status, app);
            case KEY_ACTION_NEEDED:
                return isActionNeeded(status, app);
            case KEY_ACCEPTED:
                return "accepted".equals(status) || "approved".equals(status);
            case KEY_REJECTED:
                return "declined".equals(status) || "rejected".equals(status) || "withdrawn".equals(status);
            default:
                return true;
        }
    }

    @Nullable
    public static JsonObject extractInterview(@Nullable JsonObject app) {
        if (app == null) return null;
        JsonObject interview = Json.obj(app, "interview", "latest_interview", "latestInterview");
        if (interview != null) return interview;
        JsonArray arr = Json.arr(app, "interviews");
        JsonObject latest = null;
        for (JsonElement el : arr) {
            if (el.isJsonObject()) {
                latest = el.getAsJsonObject();
            }
        }
        return latest;
    }

    private View buildCard(JsonObject app, int index, ViewGroup parent) {
        View card = LayoutInflater.from(this).inflate(R.layout.item_application, parent, false);

        int appId = Json.integer(app, 0, "id");
        JsonObject post = Json.obj(app, "internship_post", "post");
        int compId = StudentDashboardActivity.companyId(post, app);
        String title = Json.str(post, Json.str(app, "Internship Position", "title"), "title");
        String company = StudentDashboardActivity.companyName(post, app);
        String location = Json.str(post, "Cambodia", "location");
        String status = Json.str(app, "pending", "status").toLowerCase(Locale.ROOT);
        JsonObject interview = extractInterview(app);
        boolean hasInterview = interview != null
                || "interview".equals(status)
                || "interviewed".equals(status)
                || "interviewing".equals(status)
                || "interview_scheduled".equals(status);

        String effectiveStatus = status;
        if (interview != null && ("pending".equals(status) || "reviewed".equals(status)
                || "under_review".equals(status) || "shortlisted".equals(status))) {
            effectiveStatus = "interviewed";
        }
        String label = StudentDashboardActivity.statusLabel(effectiveStatus);

        String appliedRaw = Json.str(app, null, "applied_at", "created_at");
        String formattedDate = StudentDashboardActivity.formatDeadlineDate(appliedRaw);
        String rel = StudentDashboardActivity.relativeTime(appliedRaw);
        String appliedPretty = "Applied " + formattedDate;
        if (!rel.isEmpty() && !rel.equalsIgnoreCase(formattedDate) && !rel.contains(",")) {
            appliedPretty += " • " + rel;
        }

        // Resume badge
        String resumePath = Json.str(app, null, "custom_resume_path", "resume_path");
        TextView tvCvBadge = card.findViewById(R.id.tvCvBadge);
        boolean hasCv = resumePath != null && !resumePath.isEmpty();
        if (hasCv) {
            int slash = resumePath.lastIndexOf('/');
            String name = slash >= 0 ? resumePath.substring(slash + 1) : resumePath;
            // Strip numeric timestamp prefix if present (e.g. 176234_CV.pdf -> CV.pdf)
            name = name.replaceFirst("^\\d+_", "");
            tvCvBadge.setVisibility(View.VISIBLE);
            tvCvBadge.setText("📄 " + name);
            tvCvBadge.setOnClickListener(v ->
                    startActivity(new Intent(this, StudentResumeActivity.class)));
        } else {
            tvCvBadge.setVisibility(View.GONE);
        }

        // Opportunity Type & Work Mode badges
        View rowPostBadges = card.findViewById(R.id.rowPostBadges);
        TextView tvOppBadge = card.findViewById(R.id.tvAppOppTypeBadge);
        TextView tvWorkBadge = card.findViewById(R.id.tvAppWorkModeBadge);
        String oppRaw = Json.str(post, Json.str(app, null, "opportunity_type"), "opportunity_type", "job_type");
        String workRaw = Json.str(post, Json.str(app, null, "work_mode", "type"), "work_mode", "location_type", "type");
        if ((workRaw == null || workRaw.isEmpty()) && post != null
                && (Json.integer(post, 0, "is_remote") == 1
                || "true".equalsIgnoreCase(Json.str(post, "", "is_remote")))) {
            workRaw = "remote";
        }
        String oppFormatted = formatBadgeLabel(oppRaw);
        String workFormatted = formatBadgeLabel(workRaw);
        boolean hasOpp = oppFormatted != null && !oppFormatted.isEmpty();
        boolean hasWork = workFormatted != null && !workFormatted.isEmpty();
        if (tvOppBadge != null) {
            tvOppBadge.setVisibility(hasOpp ? View.VISIBLE : View.GONE);
            if (hasOpp) tvOppBadge.setText(oppFormatted);
        }
        if (tvWorkBadge != null) {
            tvWorkBadge.setVisibility(hasWork ? View.VISIBLE : View.GONE);
            if (hasWork) tvWorkBadge.setText(workFormatted);
        }
        if (rowPostBadges != null) {
            rowPostBadges.setVisibility((hasOpp || hasWork || hasCv) ? View.VISIBLE : View.GONE);
        }

        if ("withdrawn".equals(status)) {
            card.setAlpha(0.82f);
        }

        // Company Logo
        int[] bgColors = {
                Color.parseColor("#059669"),
                Color.parseColor("#312E81"),
                Color.parseColor("#16A34A")
        };
        int[] icons = {R.drawable.ic_code, R.drawable.ic_work, R.drawable.ic_chart};

        MaterialCardView logoBox = card.findViewById(R.id.logoBox);
        logoBox.setCardBackgroundColor(bgColors[index % bgColors.length]);
        ImageView ivLogo = card.findViewById(R.id.ivLogo);
        ImageView ivCompanyLogo = card.findViewById(R.id.ivCompanyLogo);
        ivLogo.setImageResource(icons[index % icons.length]);
        String logoUrl = AvatarLoader.extractCompanyLogo(post, app, company);
        AvatarLoader.bind(logoUrl, ivCompanyLogo, ivLogo);
        if (compId > 0) {
            logoBox.setOnClickListener(v ->
                    StudentCompanyProfileActivity.launch(this, compId, company, location));
        }

        ((TextView) card.findViewById(R.id.tvTitle)).setText(title);
        ((TextView) card.findViewById(R.id.tvCompany)).setText(company + " • " + location);
        ((TextView) card.findViewById(R.id.tvAppliedDate)).setText(appliedPretty);

        // Status Pill
        TextView tvStatus = card.findViewById(R.id.tvStatusPill);
        int primaryGreen = MaterialColors.getColor(card, androidx.appcompat.R.attr.colorPrimary);
        tvStatus.setText("• " + label);
        if ("accepted".equals(effectiveStatus) || "approved".equals(effectiveStatus)) {
            tvStatus.setText("Accepted 🎉");
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_green_bg)));
            tvStatus.setTextColor(primaryGreen);
        } else if ("offered".equals(effectiveStatus)) {
            tvStatus.setText("📩 Offer Received");
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_indigo_bg)));
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
        } else if ("declined".equals(effectiveStatus) || "rejected".equals(effectiveStatus) || "withdrawn".equals(effectiveStatus)) {
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_red_bg)));
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_red));
        } else if (isInterviewOrShortlisted(effectiveStatus, app)) {
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_indigo_bg)));
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
        } else {
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_amber_bg)));
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
        }

        // 2. Bind JOB OFFER Summary Box (when offered or offer accepted)
        bindOfferSummaryBox(card, app, post, effectiveStatus, primaryGreen);

        // 3. Bind INTERVIEW INVITATION Box (when interview exists or status is interview/interviewed)
        bindInterviewBox(card, app, interview, hasInterview, location, appId, title, company, label, primaryGreen);

        // 4. Bind RECRUITER FEEDBACK Box (only shown when recruiter actually left notes)
        View boxUpdate = card.findViewById(R.id.boxUpdate);
        String feedback = Json.str(app, null,
                "company_notes", "recruiter_feedback", "feedback", "reviewer_notes", "notes");
        if (feedback != null && !feedback.trim().isEmpty()) {
            boxUpdate.setVisibility(View.VISIBLE);
            ((TextView) card.findViewById(R.id.tvUpdateTitle)).setText("RECRUITER FEEDBACK");
            ((TextView) card.findViewById(R.id.tvUpdateBody)).setText(feedback.trim());
        } else {
            boxUpdate.setVisibility(View.GONE);
        }

        // 5. Bind Bottom Action Row
        View btnWithdraw = card.findViewById(R.id.btnWithdraw);
        if ("pending".equals(status) || "applied".equals(status)) {
            btnWithdraw.setVisibility(View.VISIBLE);
            btnWithdraw.setOnClickListener(v ->
                    confirmWithdrawApplication(appId, title, company));
        } else {
            btnWithdraw.setVisibility(View.GONE);
        }

        MaterialButton btnViewDetails = card.findViewById(R.id.btnViewDetails);
        if ("offered".equals(effectiveStatus)) {
            int indigo = ContextCompat.getColor(this, R.color.tint_indigo);
            btnViewDetails.setText("Review Offer");
            btnViewDetails.setIconResource(R.drawable.ic_mail);
            btnViewDetails.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_indigo_bg)));
            btnViewDetails.setTextColor(indigo);
            btnViewDetails.setIconTint(ColorStateList.valueOf(indigo));
        } else {
            btnViewDetails.setText("View Details");
            btnViewDetails.setIconResource(R.drawable.ic_visibility);
            btnViewDetails.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_green_bg)));
            btnViewDetails.setTextColor(primaryGreen);
            btnViewDetails.setIconTint(ColorStateList.valueOf(primaryGreen));
        }
        btnViewDetails.setOnClickListener(v ->
                ApplicationDetailActivity.launch(this, appId, title, company, label));
        card.findViewById(R.id.btnChat).setOnClickListener(v ->
                ChatActivity.launchFromApplication(this, appId, company, title));
        card.findViewById(R.id.headerRow).setOnClickListener(v ->
                ApplicationDetailActivity.launch(this, appId, title, company, label));

        return card;
    }

    private void bindOfferSummaryBox(View card, JsonObject app, @Nullable JsonObject post,
                                     String effectiveStatus, int primaryGreen) {
        MaterialCardView box = card.findViewById(R.id.cardOfferSummary);
        if (box == null) return;

        boolean isOffered = "offered".equals(effectiveStatus);
        boolean isAccepted = "accepted".equals(effectiveStatus);
        boolean hasOffer = Json.str(app, null, "offer_sent_at") != null
                || Json.str(app, null, "offer_salary") != null
                || Json.str(app, null, "offer_start_date") != null;

        if (!isOffered && !(isAccepted && hasOffer)) {
            box.setVisibility(View.GONE);
            return;
        }

        box.setVisibility(View.VISIBLE);
        ImageView ivIcon = card.findViewById(R.id.ivOfferBannerIcon);
        TextView tvTitle = card.findViewById(R.id.tvOfferBannerTitle);
        TextView tvBody = card.findViewById(R.id.tvOfferBannerBody);

        if (isAccepted) {
            box.setCardBackgroundColor(ContextCompat.getColor(this, R.color.tint_green_bg));
            box.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#A7F3D0")));
            ivIcon.setImageResource(R.drawable.ic_check_circle);
            ivIcon.setColorFilter(primaryGreen);
            tvTitle.setText("OFFER ACCEPTED");
            tvTitle.setTextColor(primaryGreen);
        } else {
            int indigo = ContextCompat.getColor(this, R.color.tint_indigo);
            box.setCardBackgroundColor(Color.parseColor("#F5F7FF"));
            box.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#C7D2FE")));
            ivIcon.setImageResource(R.drawable.ic_mail);
            ivIcon.setColorFilter(indigo);
            tvTitle.setText("JOB OFFER RECEIVED • ACTION NEEDED");
            tvTitle.setTextColor(indigo);
        }

        String salaryText = "As discussed";
        String salaryRaw = Json.str(app, null, "offer_salary");
        if (salaryRaw != null && !salaryRaw.isEmpty()) {
            try {
                double val = Double.parseDouble(salaryRaw);
                salaryText = val > 0 ? "$" + Math.round(val) + "/mo" : "Unpaid / Experience";
            } catch (Exception e) {
                salaryText = "$" + salaryRaw + "/mo";
            }
        } else if (post != null) {
            salaryText = Json.str(post, "As discussed", "compensation_display");
        }

        String startRaw = Json.str(app, null, "offer_start_date");
        String startText = startRaw != null ? StudentDashboardActivity.formatDeadlineDate(startRaw) : "TBD";
        tvBody.setText(salaryText + " • Start " + startText);
    }

    private void bindInterviewBox(View card, JsonObject app, @Nullable JsonObject interview,
                                  boolean hasInterview, String fallbackLocation,
                                  int appId, String title, String company, String statusLabel,
                                  int primaryGreen) {
        View box = card.findViewById(R.id.cardInterviewInvitation);
        if (!hasInterview) {
            box.setVisibility(View.GONE);
            return;
        }
        box.setVisibility(View.VISIBLE);

        int interviewId = interview != null ? Json.integer(interview, 0, "id") : 0;
        String schedRaw = interview != null
                ? Json.str(interview, null, "scheduled_at", "interview_date", "date")
                : Json.str(app, null, "interview_scheduled_at", "interview_date", "reviewed_at");
        String schedText = schedRaw != null
                ? StudentDashboardActivity.formatDateTime(schedRaw)
                : "Scheduled by Host Company";

        String modeRaw = interview != null
                ? Json.str(interview, "In-Person Office", "type", "mode", "format")
                : "In-Person Office";
        String modeLabel = formatInterviewMode(modeRaw);

        String loc = interview != null
                ? Json.str(interview, fallbackLocation, "location", "meeting_link", "venue")
                : fallbackLocation;
        String notes = interview != null
                ? Json.str(interview, null, "notes", "instructions")
                : Json.str(app, null, "company_notes");
        String rescheduleReason = interview != null
                ? Json.str(interview, null, "reschedule_reason")
                : null;
        String intStatus = interview != null
                ? Json.str(interview, "scheduled", "status").toLowerCase(Locale.ROOT)
                : "scheduled";
        boolean confirmed = interview != null
                && interview.has("confirmed_by_student")
                && !interview.get("confirmed_by_student").isJsonNull()
                && interview.get("confirmed_by_student").getAsBoolean();

        ((TextView) card.findViewById(R.id.tvInterviewDateTime))
                .setText("📅 " + schedText + "  •  " + modeLabel);
        ((TextView) card.findViewById(R.id.tvInterviewLocationLine))
                .setText("Location:  " + loc);

        TextView tvNotes = card.findViewById(R.id.tvInterviewNotesLine);
        StringBuilder notesDisplay = new StringBuilder();
        if (notes != null && !notes.isEmpty()) {
            notesDisplay.append("Notes:  \"").append(notes).append("\"");
        }
        if (rescheduleReason != null && !rescheduleReason.isEmpty()) {
            if (notesDisplay.length() > 0) notesDisplay.append("\n");
            notesDisplay.append("Reschedule Request:  \"").append(rescheduleReason).append("\"");
        }
        if (notesDisplay.length() > 0) {
            tvNotes.setVisibility(View.VISIBLE);
            tvNotes.setText(notesDisplay.toString());
        } else {
            tvNotes.setVisibility(View.GONE);
        }

        TextView badge = card.findViewById(R.id.tvInterviewActionBadge);
        View rowButtons = card.findViewById(R.id.rowInterviewButtons);
        MaterialButton btnConfirm = card.findViewById(R.id.btnCardConfirmInterview);
        MaterialButton btnReschedule = card.findViewById(R.id.btnCardRescheduleInterview);

        boolean isClosedState = confirmed
                || "confirmed".equals(intStatus)
                || "completed".equals(intStatus)
                || "cancelled".equals(intStatus);

        if (confirmed || "confirmed".equals(intStatus)) {
            badge.setText("✓ Confirmed");
            badge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_green_bg)));
            badge.setTextColor(primaryGreen);
        } else if ("completed".equals(intStatus)) {
            badge.setText("✓ Completed");
            badge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_green_bg)));
            badge.setTextColor(primaryGreen);
        } else if ("cancelled".equals(intStatus)) {
            badge.setText("✕ Cancelled");
            badge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_red_bg)));
            badge.setTextColor(ContextCompat.getColor(this, R.color.tint_red));
        } else if ("reschedule_requested".equals(intStatus)) {
            badge.setText("↺ Reschedule Requested");
            badge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_amber_bg)));
            badge.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
            btnConfirm.setText("✓ Confirm");
            btnConfirm.setEnabled(true);
            btnConfirm.setBackgroundTintList(ColorStateList.valueOf(primaryGreen));
            btnConfirm.setTextColor(Color.WHITE);
            btnReschedule.setText("Requested ↺");
            btnReschedule.setEnabled(false);
            btnReschedule.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_amber_bg)));
            btnReschedule.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
            btnReschedule.setStrokeColor(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_amber_bg)));
        } else {
            badge.setText("• Action Required");
            badge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_indigo_bg)));
            badge.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
            btnConfirm.setText("✓ Confirm");
            btnConfirm.setEnabled(true);
            btnConfirm.setBackgroundTintList(ColorStateList.valueOf(primaryGreen));
            btnConfirm.setTextColor(Color.WHITE);
            btnReschedule.setText("↺ Reschedule");
            btnReschedule.setEnabled(true);
            btnReschedule.setBackgroundTintList(ColorStateList.valueOf(Color.WHITE));
            btnReschedule.setTextColor(Color.parseColor("#334155"));
            btnReschedule.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#CBD5E1")));
        }

        if (rowButtons != null) {
            rowButtons.setVisibility(isClosedState ? View.GONE : View.VISIBLE);
        }

        btnConfirm.setOnClickListener(v -> {
            if (interviewId > 0 || appId > 0) {
                confirmInterviewAttendance(interviewId, appId, btnConfirm);
            }
        });

        btnReschedule.setOnClickListener(v -> {
            if (interviewId > 0 || appId > 0) {
                promptRescheduleInterview(interviewId, appId);
            }
        });
    }

    public static String formatInterviewMode(@Nullable String mode) {
        if (mode == null || mode.isEmpty()) return "In-Person Office";
        String lower = mode.toLowerCase(Locale.ROOT);
        if (lower.contains("online") || lower.contains("video") || lower.contains("virtual")
                || lower.contains("remote")) {
            return "Online Video";
        }
        if (lower.contains("phone") || lower.contains("call")) {
            return "Phone Interview";
        }
        return "In-Person Office";
    }

    public static String defaultFeedbackForStatus(String status) {
        switch (status) {
            case "accepted":
            case "approved":
                return "Congratulations! Your application has been accepted by the recruitment team.";
            case "rejected":
                return "Thank you for applying. The recruitment team has decided not to move forward.";
            case "withdrawn":
                return "You withdrew this application.";
            case "reviewed":
            case "reviewing":
            case "under_review":
            case "shortlisted":
            case "interview":
            case "interviewed":
            case "interviewing":
            case "interview_scheduled":
                return "Application under evaluation by recruitment team.";
            default:
                return "Application submitted and awaiting initial review by the recruitment team.";
        }
    }

    private void confirmInterviewAttendance(int interviewId, int appId, MaterialButton btnConfirm) {
        ApplicationDetailActivity.showConfirmDialog(this, interviewId, appId, btnConfirm, this::loadApplications);
    }

    private void promptRescheduleInterview(int interviewId, int appId) {
        ApplicationDetailActivity.showRescheduleSheet(this, interviewId, appId, this::loadApplications);
    }

    private void confirmWithdrawApplication(int appId, String title, String company) {
        if (appId <= 0) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle("Withdraw Application?")
                .setMessage("Are you sure you want to withdraw your application for \""
                        + title + "\" at " + company + "?")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Withdraw", (d, w) ->
                        repository.withdrawApplication(appId, new StudentRepository.JsonResult() {
                            @Override
                            public void onSuccess(@NonNull JsonObject body) {
                                Toast.makeText(StudentApplicationsActivity.this,
                                        "Application withdrawn successfully.",
                                        Toast.LENGTH_SHORT).show();
                                loadApplications();
                            }

                            @Override
                            public void onError(@NonNull ApiError error) {
                                Toast.makeText(StudentApplicationsActivity.this,
                                        error.message, Toast.LENGTH_LONG).show();
                            }
                        }))
                .show();
    }

    @Nullable
    private static String formatBadgeLabel(@Nullable String raw) {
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

    @Override
    protected void onDestroy() {
        if (appsCall != null) appsCall.cancel();
        super.onDestroy();
    }
}

package com.example.internshipms;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.net.Uri;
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
import com.example.internshipms.view.PullRefreshScrollView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;

import retrofit2.Call;

public class StudentProfileActivity extends AppCompatActivity {

    private StudentRepository repository;
    private Call<JsonObject> profileCall;
    private boolean skillsExpanded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager session = SessionManager.get(this);
        if (!session.isLoggedIn()) {
            Navigator.openLogin(this);
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_student_profile);
        View topBar = findViewById(R.id.topBarStudentProfileMain);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, 0, bars.right, 0);
            if (topBar != null) {
                topBar.setPadding(0, bars.top, 0, 0);
            }
            return insets;
        });

        repository = new StudentRepository(this);

        String sessionName = session.getName();
        if (sessionName != null && !sessionName.isEmpty()) {
            ((TextView) findViewById(R.id.tvHeaderName)).setText(sessionName);
        }

        View.OnClickListener openEditor = v ->
                startActivity(new Intent(this, EditStudentProfileActivity.class));
        View.OnClickListener openResume = v ->
                startActivity(new Intent(this, StudentResumeActivity.class));

        findViewById(R.id.btnNotifications).setOnClickListener(v ->
                NotificationsActivity.launch(this));
        findViewById(R.id.btnBottomLogout).setOnClickListener(v -> Navigator.confirmLogout(this));
        findViewById(R.id.btnChangeAvatar).setOnClickListener(openEditor);
        findViewById(R.id.btnEditProfile).setOnClickListener(openEditor);
        findViewById(R.id.cardResume).setOnClickListener(openResume);
        findViewById(R.id.cardTranscript).setOnClickListener(openResume);
        findViewById(R.id.btnDownloadTranscript).setOnClickListener(openResume);
        findViewById(R.id.btnChangePassword).setOnClickListener(v ->
                ChangePasswordBottomSheet.show(getSupportFragmentManager()));

        PullRefreshScrollView scrollRefresh = findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) {
            scrollRefresh.setOnRefreshListener(() -> {
                fetchLiveProfile();
                loadUnreadDot();
            });
        }

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        nav.setSelectedItemId(R.id.nav_profile);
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
            if (id == R.id.nav_applications) {
                Navigator.switchTab(this, StudentApplicationsActivity.class, true);
                return true;
            }
            if (id == R.id.nav_messages) {
                Navigator.switchTab(this, ConversationsActivity.class, true);
                return true;
            }
            return true;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshProfileData();
        fetchLiveProfile();
        loadUnreadDot();
        BottomNavigationView nav = findViewById(R.id.bottomNav);
        Navigator.syncUnreadMessagesBadge(this, nav);
        Navigator.attachReselectScrollToTop(nav, findViewById(R.id.scrollRefresh), this::fetchLiveProfile);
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

    private void fetchLiveProfile() {
        if (profileCall != null) profileCall.cancel();
        PullRefreshScrollView scrollRefresh = findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) scrollRefresh.setRefreshing(true);
        profileCall = repository.profile(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                JsonObject d = Json.data(body);
                JsonObject user = Json.obj(d, "user");
                JsonObject student = Json.obj(d, "student");
                if (student == null) student = d;

                SessionManager session = SessionManager.get(StudentProfileActivity.this);
                String name = Json.str(user, session.getName(), "name");
                String email = Json.str(user, session.getEmail(), "email");
                String avatarUrl = com.example.internshipms.network.AvatarLoader.extractUrl(user, student);
                if (name != null) session.setName(name);
                if (avatarUrl != null) session.setAvatarUrl(avatarUrl);
                String studentId = Json.str(student, "—", "student_id_number");
                String department = Json.str(student, "—", "department");
                String major = Json.str(student, "Student Intern", "major");
                String cohortYear = Json.str(student, "—", "cohort_year");
                String gpa = Json.str(student, "0.00", "gpa");
                String phone = Json.str(student, "—", "phone");
                String bio = Json.str(student, "—", "bio");
                String skillsCsv = extractSkillsCsv(student);
                String resumePath = Json.str(student, "", "resume_path", "cv_path", "resume_url");

                getSharedPreferences(EditStudentProfileActivity.PREF_PROFILE, MODE_PRIVATE)
                        .edit()
                        .putString(EditStudentProfileActivity.KEY_FULL_NAME, name)
                        .putString(EditStudentProfileActivity.KEY_EMAIL, email)
                        .putString(EditStudentProfileActivity.KEY_HEADLINE, major)
                        .putString(EditStudentProfileActivity.KEY_UNIVERSITY, department)
                        .putString(EditStudentProfileActivity.KEY_GPA, gpa)
                        .putString(EditStudentProfileActivity.KEY_PHONE, phone)
                        .putString(EditStudentProfileActivity.KEY_LANGUAGES, skillsCsv)
                        .putString("student_id_number", studentId)
                        .putString("cohort_year", cohortYear)
                        .putString("bio", bio)
                        .putString("resume_path", resumePath)
                        .apply();

                refreshProfileData();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                // Keep cached display
            }
        });
    }

    public static String extractSkillsCsv(@Nullable JsonObject student) {
        if (student == null || !student.has("skills") || student.get("skills").isJsonNull()) {
            return "";
        }
        JsonElement el = student.get("skills");
        if (el.isJsonPrimitive()) {
            return el.getAsString();
        }
        if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            StringBuilder sb = new StringBuilder();
            for (JsonElement item : arr) {
                if (!item.isJsonPrimitive()) continue;
                String s = item.getAsString().trim();
                if (s.isEmpty()) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append(s);
            }
            return sb.toString();
        }
        return "";
    }

    private void refreshProfileData() {
        SharedPreferences prefs = getSharedPreferences(
                EditStudentProfileActivity.PREF_PROFILE, MODE_PRIVATE);
        SessionManager session = SessionManager.get(this);
        String defaultName = session.getName() != null && !session.getName().isEmpty()
                ? session.getName() : "Student";
        String defaultEmail = session.getEmail() != null && !session.getEmail().isEmpty()
                ? session.getEmail() : "—";

        String fullName = prefs.getString(EditStudentProfileActivity.KEY_FULL_NAME, defaultName);
        String major = prefs.getString(EditStudentProfileActivity.KEY_HEADLINE, "Student Intern");
        String department = prefs.getString(EditStudentProfileActivity.KEY_UNIVERSITY, "—");
        String gpa = prefs.getString(EditStudentProfileActivity.KEY_GPA, "0.00");
        String email = prefs.getString(EditStudentProfileActivity.KEY_EMAIL, defaultEmail);
        String phone = prefs.getString(EditStudentProfileActivity.KEY_PHONE, "—");
        String studentId = prefs.getString("student_id_number", "—");
        String cohortYear = prefs.getString("cohort_year", "—");
        String bio = prefs.getString("bio", "—");
        String skills = prefs.getString(EditStudentProfileActivity.KEY_LANGUAGES, "");
        String resumePath = prefs.getString("resume_path", "");

        updateProfileCompleteness(session.getAvatarUrl(), studentId, cohortYear, major, gpa, skills, bio, resumePath);

        ((TextView) findViewById(R.id.tvHeaderName)).setText(fullName);
        ((TextView) findViewById(R.id.tvAvatarInitials)).setText(initials(fullName));
        com.example.internshipms.network.AvatarLoader.bind(
                session.getAvatarUrl(),
                findViewById(R.id.ivAvatar),
                findViewById(R.id.tvAvatarInitials));
        ((TextView) findViewById(R.id.tvHeaderRole)).setText(major);
        ((TextView) findViewById(R.id.tvHeaderUniversity)).setText(
                "—".equals(cohortYear) ? department : department + " • Cohort " + cohortYear);
        TextView tvCohortBadge = findViewById(R.id.tvHeaderCohortBadge);
        if (tvCohortBadge != null) {
            if (!isBlankOrDash(cohortYear)) {
                String deptShort = !isBlankOrDash(department) ? initials(department) : "";
                tvCohortBadge.setText(deptShort.isEmpty()
                        ? "Cohort " + cohortYear
                        : "Cohort " + cohortYear + " • " + deptShort);
                tvCohortBadge.setVisibility(View.VISIBLE);
            } else {
                tvCohortBadge.setVisibility(View.GONE);
            }
        }
        ((TextView) findViewById(R.id.tvGpaScore)).setText(gpa);

        LinearProgressIndicator progressGpa = findViewById(R.id.progressGpa);
        TextView tvGpaTier = findViewById(R.id.tvGpaTierBadge);
        TextView tvGpaSub = findViewById(R.id.tvGpaSubtitle);
        float gpaVal = 0f;
        try {
            gpaVal = Float.parseFloat(gpa);
        } catch (NumberFormatException ignored) {
        }
        if (progressGpa != null) {
            int pct = Math.max(0, Math.min(100, Math.round((gpaVal / 4.0f) * 100f)));
            progressGpa.setProgress(pct);
        }
        if (tvGpaTier != null) {
            if (gpaVal >= 3.6f) {
                tvGpaTier.setText("★ HONORS TIER");
                tvGpaTier.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_green_bg)));
                tvGpaTier.setTextColor(MaterialColors.getColor(tvGpaTier, androidx.appcompat.R.attr.colorPrimary));
            } else if (gpaVal >= 3.0f) {
                tvGpaTier.setText("GOOD STANDING");
                tvGpaTier.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_indigo_bg)));
                tvGpaTier.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
            } else if (gpaVal > 0f) {
                tvGpaTier.setText("ACADEMIC RECORD");
                tvGpaTier.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_amber_bg)));
                tvGpaTier.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
            } else {
                tvGpaTier.setText("NOT SET");
                tvGpaTier.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.bg_page)));
                tvGpaTier.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
            }
        }
        if (tvGpaSub != null) {
            tvGpaSub.setText(gpaVal > 0f
                    ? "Cumulative GPA on 4.00 scale"
                    : "Add your GPA in Edit Profile");
        }

        TextView tvResumeBadge = findViewById(R.id.tvResumeBadge);
        TextView tvResumeSub = findViewById(R.id.tvResumeSubtitle);
        TextView tvDocsBadge = findViewById(R.id.tvDocumentsStatusBadge);
        if (tvResumeSub != null) {
            if (!isBlankOrDash(resumePath)) {
                int slash = resumePath.lastIndexOf('/');
                String fileName = slash >= 0 ? resumePath.substring(slash + 1) : resumePath;
                fileName = fileName.replaceFirst("^\\d+_", "");
                tvResumeSub.setText(fileName + " • Tap to manage");
                if (tvResumeBadge != null) {
                    tvResumeBadge.setText("Active");
                    tvResumeBadge.setTextColor(MaterialColors.getColor(tvResumeBadge, androidx.appcompat.R.attr.colorPrimary));
                }
                if (tvDocsBadge != null) {
                    tvDocsBadge.setText("1 Uploaded");
                    tvDocsBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_green_bg)));
                    tvDocsBadge.setTextColor(MaterialColors.getColor(tvDocsBadge, androidx.appcompat.R.attr.colorPrimary));
                }
            } else {
                tvResumeSub.setText("No resume uploaded yet • Tap to upload");
                if (tvResumeBadge != null) {
                    tvResumeBadge.setText("Missing");
                    tvResumeBadge.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
                }
                if (tvDocsBadge != null) {
                    tvDocsBadge.setText("Required");
                    tvDocsBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_amber_bg)));
                    tvDocsBadge.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
                }
            }
        }

        View tvVerifiedId = findViewById(R.id.tvVerifiedIdBadge);
        if (tvVerifiedId != null) {
            tvVerifiedId.setVisibility(!isBlankOrDash(studentId) ? View.VISIBLE : View.GONE);
        }

        ViewGroup container = findViewById(R.id.containerPersonalFields);
        container.removeAllViews();
        addPersonalField(R.drawable.ic_profile, "Full Name", fullName, false, false, null);
        addPersonalField(R.drawable.ic_person_check, "Student ID Number", studentId, false, false,
                !isBlankOrDash(studentId) ? v -> copyToClipboard("Student ID", studentId) : null);
        addPersonalField(R.drawable.ic_work, "Department", department, false, false, null);
        addPersonalField(R.drawable.ic_logo_cap, "Major", major, false, false, null);
        addPersonalField(R.drawable.ic_event, "Cohort Year", cohortYear, false, false, null);
        addPersonalField(R.drawable.ic_mail, "Email", email, !isBlankOrDash(email), false,
                !isBlankOrDash(email) ? v -> openSafeUri("mailto:" + email, "Email: " + email) : null);
        addPersonalField(R.drawable.ic_phone, "Phone Number", phone, !isBlankOrDash(phone), true,
                !isBlankOrDash(phone) ? v -> openSafeUri("tel:" + phone.replaceAll("\\s+", ""), "Dialing " + phone) : null);

        View boxBio = findViewById(R.id.boxBio);
        TextView tvBioBody = findViewById(R.id.tvBioBody);
        if (boxBio != null && tvBioBody != null) {
            if (!isBlankOrDash(bio)) {
                boxBio.setVisibility(View.VISIBLE);
                tvBioBody.setText(bio.trim());
            } else {
                boxBio.setVisibility(View.GONE);
            }
        }

        renderSkillsSection(cleanSkills(skills));
        populateSkillChips(findViewById(R.id.chipGroupFrameworks), new String[0]);
    }

    private void updateProfileCompleteness(@Nullable String avatarUrl,
                                           @Nullable String studentId,
                                           @Nullable String cohortYear,
                                           @Nullable String major,
                                           @Nullable String gpa,
                                           @Nullable String skills,
                                           @Nullable String bio,
                                           @Nullable String resumePath) {
        boolean hasAvatar = avatarUrl != null && !avatarUrl.trim().isEmpty();
        boolean hasStudentId = !isBlankOrDash(studentId);
        boolean hasCohortYear = !isBlankOrDash(cohortYear);
        boolean hasMajor = !isBlankOrDash(major) && !"Student Intern".equalsIgnoreCase(major.trim());
        boolean hasGpa = false;
        if (!isBlankOrDash(gpa)) {
            try {
                hasGpa = Float.parseFloat(gpa.trim()) > 0f;
            } catch (NumberFormatException ignored) {
            }
        }
        boolean hasSkills = !isBlankOrDash(skills);
        boolean hasBio = !isBlankOrDash(bio);
        boolean hasResume = !isBlankOrDash(resumePath);

        String[] labels = {"Avatar", "Student ID", "Cohort Year", "Major", "GPA", "Skills", "Bio", "Resume"};
        boolean[] checks = {hasAvatar, hasStudentId, hasCohortYear, hasMajor, hasGpa, hasSkills, hasBio, hasResume};

        int completed = 0;
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            if (checks[i]) completed++;
            else missing.add(labels[i]);
        }

        int pct = Math.round(completed * 100f / labels.length);
        TextView tvPct = findViewById(R.id.tvCompletenessPercent);
        LinearProgressIndicator progress = findViewById(R.id.progressCompleteness);
        TextView tvHint = findViewById(R.id.tvCompletenessMissingHint);
        ChipGroup chipGroupMissing = findViewById(R.id.chipGroupMissing);

        if (tvPct != null) tvPct.setText(pct + "% Complete");
        if (progress != null) progress.setProgress(pct);

        if (chipGroupMissing != null && tvHint != null) {
            chipGroupMissing.removeAllViews();
            if (missing.isEmpty()) {
                tvHint.setVisibility(View.GONE);
                chipGroupMissing.setVisibility(View.GONE);
            } else {
                tvHint.setVisibility(View.VISIBLE);
                chipGroupMissing.setVisibility(View.VISIBLE);
                int strokeAmber = ContextCompat.getColor(this, R.color.tint_amber);
                int bgAmber = ContextCompat.getColor(this, R.color.tint_amber_bg);
                int textAmber = ContextCompat.getColor(this, R.color.tint_amber);
                for (String item : missing) {
                    Chip chip = new Chip(this);
                    chip.setText("+ " + item);
                    chip.setTextSize(11f);
                    chip.setEnsureMinTouchTargetSize(false);
                    chip.setChipBackgroundColor(ColorStateList.valueOf(bgAmber));
                    chip.setChipStrokeColor(ColorStateList.valueOf(strokeAmber));
                    chip.setChipStrokeWidth(getResources().getDisplayMetrics().density * 1f);
                    chip.setTextColor(textAmber);
                    chip.setOnClickListener(v -> {
                        if ("Resume".equals(item)) {
                            startActivity(new Intent(this, StudentResumeActivity.class));
                        } else {
                            startActivity(new Intent(this, EditStudentProfileActivity.class));
                        }
                    });
                    chipGroupMissing.addView(chip);
                }
            }
        }
    }

    private static boolean isBlankOrDash(@Nullable String s) {
        if (s == null) return true;
        String t = s.trim();
        return t.isEmpty() || "—".equals(t) || "-".equals(t) || "null".equalsIgnoreCase(t);
    }

    private void addPersonalField(@DrawableRes int iconRes, String label, String value,
                                  boolean isLink, boolean isLast,
                                  @Nullable View.OnClickListener clickListener) {
        ViewGroup container = findViewById(R.id.containerPersonalFields);
        View row = LayoutInflater.from(this).inflate(R.layout.item_profile_field, container, false);
        ((ImageView) row.findViewById(R.id.ivFieldIcon)).setImageResource(iconRes);
        ((TextView) row.findViewById(R.id.tvFieldLabel)).setText(label);
        TextView tvValue = row.findViewById(R.id.tvFieldValue);
        tvValue.setText(value);
        if (isLink) {
            tvValue.setTextColor(MaterialColors.getColor(tvValue, androidx.appcompat.R.attr.colorPrimary));
        }
        View divider = row.findViewById(R.id.fieldDivider);
        if (divider != null) {
            divider.setVisibility(isLast ? View.GONE : View.VISIBLE);
        }
        if (clickListener != null) {
            row.setOnClickListener(clickListener);
        } else {
            row.setClickable(false);
            row.setFocusable(false);
        }
        container.addView(row);
    }

    private void copyToClipboard(String label, String text) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text));
            toast(label + " copied ✓");
        }
    }

    private void openSafeUri(String uriString, String fallbackMsg) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uriString));
            startActivity(intent);
        } catch (Exception e) {
            toast(fallbackMsg);
        }
    }

    private static java.util.List<String> cleanSkills(@Nullable String skillsCsv) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (skillsCsv == null || skillsCsv.trim().isEmpty()) return out;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String raw : skillsCsv.split(",")) {
            String label = raw.trim()
                    .replaceFirst("(?i)^(or|and)\\s+", "")
                    .replaceAll("[.;]+$", "")
                    .trim();
            if (label.isEmpty()) continue;
            String key = label.toLowerCase(Locale.ROOT).replaceAll("[\\s._-]+", "");
            if (seen.add(key)) {
                out.add(label);
            }
        }
        return out;
    }

    private void renderSkillsSection(java.util.List<String> skills) {
        ChipGroup group = findViewById(R.id.chipGroupLanguages);
        TextView tvBadge = findViewById(R.id.tvSkillsCountBadge);
        if (tvBadge != null) {
            tvBadge.setText(skills.isEmpty() ? "+ Add Skills" : skills.size() + " Skills • Edit");
            tvBadge.setOnClickListener(v ->
                    startActivity(new Intent(this, EditStudentProfileActivity.class)));
        }
        if (group == null) return;
        group.removeAllViews();

        if (skills.isEmpty()) {
            populateSkillChips(group, new String[]{"No skills listed yet"});
            return;
        }

        final int maxCollapsed = 8;
        boolean canCollapse = skills.size() > maxCollapsed + 1;
        int limit = (canCollapse && !skillsExpanded) ? maxCollapsed : skills.size();

        float density = getResources().getDisplayMetrics().density;
        float radiusPx = 14f * density;
        int softBg = android.graphics.Color.parseColor("#F0FDF4");
        int softStroke = android.graphics.Color.parseColor("#BBF7D0");
        int textGreen = android.graphics.Color.parseColor("#047857");

        for (int i = 0; i < limit; i++) {
            Chip chip = new Chip(this);
            chip.setText(skills.get(i));
            chip.setTextSize(11.5f);
            chip.setTypeface(chip.getTypeface(), android.graphics.Typeface.BOLD);
            chip.setChipBackgroundColor(ColorStateList.valueOf(softBg));
            chip.setChipStrokeColor(ColorStateList.valueOf(softStroke));
            chip.setChipStrokeWidth(1f * density);
            chip.setTextColor(textGreen);
            chip.setChipCornerRadius(radiusPx);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setClickable(false);
            group.addView(chip);
        }

        if (canCollapse) {
            int remaining = skills.size() - maxCollapsed;
            Chip toggle = new Chip(this);
            toggle.setText(skillsExpanded ? "Show less ▴" : "+" + remaining + " more ▾");
            toggle.setTextSize(11.5f);
            toggle.setTypeface(toggle.getTypeface(), android.graphics.Typeface.BOLD);
            toggle.setChipBackgroundColor(ColorStateList.valueOf(android.graphics.Color.parseColor("#F1F5F9")));
            toggle.setChipStrokeColor(ColorStateList.valueOf(android.graphics.Color.parseColor("#CBD5E1")));
            toggle.setChipStrokeWidth(1f * density);
            toggle.setTextColor(android.graphics.Color.parseColor("#334155"));
            toggle.setChipCornerRadius(radiusPx);
            toggle.setEnsureMinTouchTargetSize(false);
            toggle.setOnClickListener(v -> {
                skillsExpanded = !skillsExpanded;
                renderSkillsSection(skills);
            });
            group.addView(toggle);
        }
    }

    private void populateSkillChips(ChipGroup group, String[] labels) {
        group.removeAllViews();
        int greenBg = ContextCompat.getColor(this, R.color.tint_green_bg);
        int greenText = MaterialColors.getColor(group, androidx.appcompat.R.attr.colorPrimary);
        float radiusPx = 16f * getResources().getDisplayMetrics().density;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String raw : labels) {
            String label = raw.trim();
            if (label.isEmpty()) continue;
            if (!seen.add(label.toLowerCase(Locale.ROOT))) continue;
            Chip chip = new Chip(this);
            chip.setText("✦ " + label);
            chip.setTextSize(11.5f);
            chip.setTypeface(chip.getTypeface(), android.graphics.Typeface.BOLD);
            chip.setChipBackgroundColor(ColorStateList.valueOf(greenBg));
            chip.setTextColor(greenText);
            chip.setChipCornerRadius(radiusPx);
            chip.setChipStrokeWidth(0f);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setClickable(false);
            group.addView(chip);
        }
    }

    private static String initials(String text) {
        String[] words = text.trim().split("\\s+");
        String first = words.length > 0 && !words[0].isEmpty() ? words[0].substring(0, 1) : "S";
        String second = words.length > 1 && !words[1].isEmpty() ? words[1].substring(0, 1) : "";
        return (first + second).toUpperCase(Locale.ROOT);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        if (profileCall != null) profileCall.cancel();
        super.onDestroy();
    }
}

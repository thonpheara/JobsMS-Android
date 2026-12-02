package com.example.internshipms;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Html;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.gson.JsonObject;

import java.util.Locale;

import retrofit2.Call;

public class InternshipDetailActivity extends AppCompatActivity {

    public static final String EXTRA_POST_ID = "extra_post_id";
    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_COMPANY = "extra_company";
    public static final String EXTRA_LOCATION = "extra_location";
    public static final String EXTRA_DURATION = "extra_duration";
    public static final String EXTRA_STIPEND = "extra_stipend";
    public static final String EXTRA_CUTOFF = "extra_cutoff";
    public static final String EXTRA_DESC = "extra_desc";
    public static final String EXTRA_REQS = "extra_reqs";
    public static final String EXTRA_APPLIED = "extra_applied";
    public static final String EXTRA_BOOKMARKED = "extra_bookmarked";
    public static final String EXTRA_COMPANY_ID = "extra_company_id";

    private Call<JsonObject> detailCall;
    private int postId;
    private int companyId;
    private String title, company, location;
    private boolean hasApplied;
    private boolean isBookmarked;

    public static void launch(Context context, String title, String company,
                              String location, String duration, String stipend, String cutoff) {
        launch(context, 0, title, company, location, duration, stipend, cutoff, "", "", false, false, 0);
    }

    public static void launch(Context context, int postId, String title, String company,
                              String location, String duration, String stipend, String cutoff,
                              String description, String requirements, boolean hasApplied) {
        launch(context, postId, title, company, location, duration, stipend, cutoff,
                description, requirements, hasApplied, false, 0);
    }

    public static void launch(Context context, int postId, String title, String company,
                              String location, String duration, String stipend, String cutoff,
                              String description, String requirements, boolean hasApplied,
                              boolean isBookmarked, int companyId) {
        Intent intent = new Intent(context, InternshipDetailActivity.class);
        intent.putExtra(EXTRA_POST_ID, postId);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_COMPANY, company);
        intent.putExtra(EXTRA_LOCATION, location);
        intent.putExtra(EXTRA_DURATION, duration);
        intent.putExtra(EXTRA_STIPEND, stipend);
        intent.putExtra(EXTRA_CUTOFF, cutoff);
        intent.putExtra(EXTRA_DESC, description);
        intent.putExtra(EXTRA_REQS, requirements);
        intent.putExtra(EXTRA_APPLIED, hasApplied);
        intent.putExtra(EXTRA_BOOKMARKED, isBookmarked);
        intent.putExtra(EXTRA_COMPANY_ID, companyId);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_internship_detail);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        Intent intent = getIntent();
        postId = intent != null ? intent.getIntExtra(EXTRA_POST_ID, 0) : 0;
        title = getOrDefault(intent, EXTRA_TITLE, "Internship Position");
        company = getOrDefault(intent, EXTRA_COMPANY, "Company");
        location = getOrDefault(intent, EXTRA_LOCATION, "Cambodia");
        String duration = getOrDefault(intent, EXTRA_DURATION, "Full-Time");
        String stipend = getOrDefault(intent, EXTRA_STIPEND, "Open");
        String cutoff = getOrDefault(intent, EXTRA_CUTOFF, "—");
        String desc = getOrDefault(intent, EXTRA_DESC, "");
        String reqs = getOrDefault(intent, EXTRA_REQS, "");
        hasApplied = intent != null && intent.getBooleanExtra(EXTRA_APPLIED, false);
        isBookmarked = intent != null && intent.getBooleanExtra(EXTRA_BOOKMARKED, false);
        companyId = intent != null ? intent.getIntExtra(EXTRA_COMPANY_ID, 0) : 0;

        renderHeader(title, company, location, duration, stipend, cutoff);
        renderBody(desc, reqs, null);
        updateApplyButton();
        updateBookmarkIcon();

        findViewById(R.id.btnBookmark).setOnClickListener(v -> toggleBookmark());
        View rowCompany = findViewById(R.id.rowCompanyProfile);
        if (rowCompany != null) {
            rowCompany.setOnClickListener(v -> {
                if (companyId > 0) {
                    StudentCompanyProfileActivity.launch(this, companyId, company, location);
                }
            });
        }

        if (postId > 0) {
            fetchLivePost(postId);
        }
    }

    private void toggleBookmark() {
        if (postId <= 0) return;
        boolean prev = isBookmarked;
        isBookmarked = !prev;
        updateBookmarkIcon();
        new StudentRepository(this).toggleBookmark(postId, new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                JsonObject d = Json.data(body);
                if (d.has("bookmarked") && !d.get("bookmarked").isJsonNull()) {
                    isBookmarked = d.get("bookmarked").getAsBoolean();
                }
                updateBookmarkIcon();
                Toast.makeText(InternshipDetailActivity.this,
                        isBookmarked ? "Saved to bookmarks ★" : "Removed from bookmarks",
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                isBookmarked = prev;
                updateBookmarkIcon();
                Toast.makeText(InternshipDetailActivity.this, error.message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateBookmarkIcon() {
        ImageButton btn = findViewById(R.id.btnBookmark);
        if (btn == null) return;
        int primaryGreen = MaterialColors.getColor(btn, androidx.appcompat.R.attr.colorPrimary);
        if (isBookmarked) {
            btn.setImageResource(R.drawable.ic_bookmark_filled);
            btn.setColorFilter(primaryGreen);
        } else {
            btn.setImageResource(R.drawable.ic_bookmark_outline);
            btn.setColorFilter(ContextCompat.getColor(this, R.color.nav_unselected));
        }
    }

    private void fetchLivePost(int id) {
        StudentRepository repo = new StudentRepository(this);
        detailCall = repo.showPost(id, new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                JsonObject d = Json.data(body);
                JsonObject post = Json.obj(d, "post");
                if (post == null) post = d;

                title = Json.str(post, title, "title");
                company = StudentDashboardActivity.companyName(post, post);
                int liveCompId = StudentDashboardActivity.companyId(post, d);
                if (liveCompId > 0) companyId = liveCompId;
                location = Json.str(post, location, "location");
                String duration = StudentDashboardActivity.formatTypeOrCategory(post);
                String badge = StudentDashboardActivity.formatPostBadge(post);
                String deadline = StudentDashboardActivity.formatDeadlineDate(
                        Json.str(post, null, "deadline"));
                String desc = Json.str(post, "", "description");
                String reqs = Json.str(post, "", "requirements");

                if (d.has("has_applied") && !d.get("has_applied").isJsonNull()) {
                    hasApplied = d.get("has_applied").getAsBoolean();
                }
                if (d.has("is_bookmarked") && !d.get("is_bookmarked").isJsonNull()) {
                    isBookmarked = d.get("is_bookmarked").getAsBoolean();
                } else if (post.has("is_bookmarked") && !post.get("is_bookmarked").isJsonNull()) {
                    isBookmarked = post.get("is_bookmarked").getAsBoolean();
                }

                renderHeader(title, company, location, duration, badge, deadline);
                bindBadges(post);
                String logoUrl = com.example.internshipms.network.AvatarLoader
                        .extractCompanyLogo(post, d, company);
                com.example.internshipms.network.AvatarLoader.bind(
                        logoUrl,
                        findViewById(R.id.ivCompanyLogo),
                        findViewById(R.id.tvInitials));
                renderBody(desc, reqs, post);
                updateApplyButton();
                updateBookmarkIcon();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                // Keep intent data if offline
            }
        });
    }

    private void renderHeader(String title, String company, String location,
                              String duration, String stipend, String cutoff) {
        ((TextView) findViewById(R.id.tvTitle)).setText(title);
        ((TextView) findViewById(R.id.tvCompany)).setText(company);
        TextView tvInitials = findViewById(R.id.tvInitials);
        tvInitials.setText(initials(company));
        String cachedLogo = com.example.internshipms.network.AvatarLoader
                .extractCompanyLogo(null, null, company);
        com.example.internshipms.network.AvatarLoader.bind(
                cachedLogo,
                findViewById(R.id.ivCompanyLogo),
                tvInitials);
        ((TextView) findViewById(R.id.tvLocation)).setText(location);
        String safeDuration = (duration == null || StudentDashboardActivity.isWorkMode(duration))
                ? "Internship" : duration;
        ((TextView) findViewById(R.id.tvDuration)).setText(safeDuration);
        String shortBadge = stipend.contains("•") ? stipend.split("•")[0].trim() : stipend;
        if (StudentDashboardActivity.isWorkMode(shortBadge)) shortBadge = "Open";
        ((TextView) findViewById(R.id.tvStipend)).setText(
                shortBadge.replace(" / mo", "").replace("/mo", "").trim());
        TextView tvStipendSub = findViewById(R.id.tvStipendSub);
        if (tvStipendSub != null) {
            boolean perMonth = stipend.contains("/mo") || stipend.contains("/ mo") || stipend.contains("$");
            tvStipendSub.setVisibility(perMonth ? View.VISIBLE : View.GONE);
            if (perMonth) tvStipendSub.setText("Per month");
        }
        ((TextView) findViewById(R.id.tvCutoff)).setText(cutoff);
    }

    private void bindBadges(@Nullable JsonObject post) {
        if (post == null) return;
        View row = findViewById(R.id.rowDetailBadges);
        TextView tvOpp = findViewById(R.id.tvDetailOppType);
        TextView tvWork = findViewById(R.id.tvDetailWorkMode);
        TextView tvOpen = findViewById(R.id.tvDetailOpenings);
        TextView tvDurLabel = findViewById(R.id.tvDurationLabel);
        TextView tvDurVal = findViewById(R.id.tvDuration);
        TextView tvDurSub = findViewById(R.id.tvDurationSub);
        TextView tvStipendLabel = findViewById(R.id.tvStipendLabel);

        String oppRaw = Json.str(post, null, "opportunity_type", "job_type");
        String oppFormatted = formatBadge(oppRaw);
        boolean hasOpp = oppFormatted != null && !oppFormatted.isEmpty();
        if (tvOpp != null) {
            tvOpp.setVisibility(hasOpp ? View.VISIBLE : View.GONE);
            if (hasOpp) tvOpp.setText(oppFormatted);
        }

        if (tvStipendLabel != null) {
            boolean isIntern = !hasOpp || oppFormatted.toLowerCase(Locale.ROOT).contains("intern");
            tvStipendLabel.setText(isIntern ? "STIPEND" : "SALARY");
        }

        String workRaw = Json.str(post, null, "work_mode", "location_type");
        if ((workRaw == null || workRaw.isEmpty())
                && (Json.integer(post, 0, "is_remote") == 1
                || "true".equalsIgnoreCase(Json.str(post, "", "is_remote")))) {
            workRaw = "remote";
        }
        String workFormatted = formatBadge(workRaw);
        boolean hasWork = workFormatted != null && !workFormatted.isEmpty();

        String explicitDuration = Json.str(post, null, "duration", "duration_text");
        boolean hasExplicitDuration = explicitDuration != null && !explicitDuration.trim().isEmpty()
                && !StudentDashboardActivity.isWorkMode(explicitDuration);

        if (hasExplicitDuration) {
            if (tvDurLabel != null) tvDurLabel.setText("DURATION");
            if (tvDurVal != null) tvDurVal.setText(explicitDuration.trim());
            if (tvDurSub != null) tvDurSub.setText(hasWork ? workFormatted : (hasOpp ? oppFormatted : "Placement"));
            if (tvWork != null) {
                tvWork.setVisibility(hasWork ? View.VISIBLE : View.GONE);
                if (hasWork) tvWork.setText(workFormatted);
            }
        } else if (hasWork) {
            if (tvDurLabel != null) tvDurLabel.setText("WORK MODE");
            if (tvDurVal != null) tvDurVal.setText(workFormatted);
            if (tvDurSub != null) tvDurSub.setText(hasOpp ? oppFormatted : "Placement");
            if (tvWork != null) tvWork.setVisibility(View.GONE);
        } else if (hasOpp) {
            if (tvDurLabel != null) tvDurLabel.setText("TYPE");
            if (tvDurVal != null) tvDurVal.setText(oppFormatted);
            if (tvDurSub != null) tvDurSub.setText("Open");
            if (tvWork != null) tvWork.setVisibility(View.GONE);
        }

        int openings = Json.integer(post, 0, "positions_available", "openings", "slots");
        boolean hasOpen = openings > 0;
        if (tvOpen != null) {
            tvOpen.setVisibility(hasOpen ? View.VISIBLE : View.GONE);
            if (hasOpen) tvOpen.setText(openings == 1 ? "1 Opening" : openings + " Openings");
        }
        if (row != null) {
            row.setVisibility((hasOpp || hasWork || hasOpen) ? View.VISIBLE : View.GONE);
        }

        TextView tvCutoffSub = findViewById(R.id.tvCutoffSub);
        if (tvCutoffSub != null) {
            java.util.Date d = StudentDashboardActivity.parseDate(Json.str(post, null, "deadline"));
            if (d != null) {
                long days = (long) Math.ceil((d.getTime() - System.currentTimeMillis()) / 86_400_000.0);
                tvCutoffSub.setVisibility(View.VISIBLE);
                if (days < 0) tvCutoffSub.setText("Closed");
                else if (days == 0) tvCutoffSub.setText("Closes Today");
                else if (days == 1) tvCutoffSub.setText("1 day left");
                else tvCutoffSub.setText(days + " days left");
            } else {
                tvCutoffSub.setVisibility(View.GONE);
            }
        }
    }

    @Nullable
    private static String formatBadge(@Nullable String raw) {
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

    private void renderBody(String description, String requirements, @Nullable JsonObject post) {
        View cardOverview = findViewById(R.id.cardOverview);
        TextView tvOverview = findViewById(R.id.tvOverview);
        if (description != null && !description.trim().isEmpty()) {
            if (cardOverview != null) cardOverview.setVisibility(View.VISIBLE);
            if (tvOverview != null) tvOverview.setText(description.trim());
        } else if (cardOverview != null) {
            cardOverview.setVisibility(View.GONE);
        }

        View cardResp = findViewById(R.id.cardResponsibilities);
        ViewGroup bulletsContainer = findViewById(R.id.containerBullets);
        bulletsContainer.removeAllViews();
        String responsibilities = post != null ? Json.str(post, "", "responsibilities") : "";
        if (!responsibilities.trim().isEmpty()) {
            if (cardResp != null) cardResp.setVisibility(View.VISIBLE);
            for (String line : responsibilities.split("\\r?\\n")) {
                String clean = line.trim().replaceFirst("^[•\\-*]+\\s*", "");
                if (!clean.isEmpty()) addBullet(clean);
            }
        } else if (cardResp != null) {
            cardResp.setVisibility(View.GONE);
        }

        View cardReqs = findViewById(R.id.cardRequirements);
        ViewGroup reqContainer = findViewById(R.id.containerRequirements);
        reqContainer.removeAllViews();
        if (requirements != null && !requirements.trim().isEmpty()) {
            if (cardReqs != null) cardReqs.setVisibility(View.VISIBLE);
            String[] lines = requirements.split("\\r?\\n");
            int idx = 0;
            int[] icons = {R.drawable.ic_logo_cap, R.drawable.ic_code, R.drawable.ic_star};
            for (String line : lines) {
                String clean = line.trim().replaceFirst("^[•\\-*]+\\s*", "");
                if (!clean.isEmpty()) {
                    addRequirement(icons[idx % icons.length], null, clean);
                    idx++;
                }
            }
        } else if (cardReqs != null) {
            cardReqs.setVisibility(View.GONE);
        }
    }

    private void updateApplyButton() {
        View btn = findViewById(R.id.btnApply);
        if (btn instanceof MaterialButton) {
            MaterialButton mb = (MaterialButton) btn;
            int primaryGreen = MaterialColors.getColor(mb, androidx.appcompat.R.attr.colorPrimary);
            if (hasApplied) {
                mb.setText("Already Applied ✓");
                mb.setIcon(null);
                mb.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.tint_green_bg)));
                mb.setTextColor(primaryGreen);
                mb.setEnabled(false);
                return;
            }
            mb.setText("Apply for This Opportunity");
            mb.setIconResource(R.drawable.ic_arrow_forward);
            mb.setBackgroundTintList(android.content.res.ColorStateList.valueOf(primaryGreen));
            mb.setTextColor(android.graphics.Color.WHITE);
            mb.setEnabled(true);
        }
        btn.setOnClickListener(v -> ApplyInternshipBottomSheet.show(
                getSupportFragmentManager(), postId, title, company, location, () -> {
                    hasApplied = true;
                    updateApplyButton();
                }));
    }

    private void addBullet(String htmlText) {
        ViewGroup container = findViewById(R.id.containerBullets);
        View view = LayoutInflater.from(this).inflate(R.layout.item_bullet, container, false);
        TextView tv = view.findViewById(R.id.tvBullet);
        tv.setText(Html.fromHtml(htmlText, Html.FROM_HTML_MODE_COMPACT));
        container.addView(view);
    }

    private void addRequirement(@DrawableRes int iconRes, @Nullable String title, String desc) {
        ViewGroup container = findViewById(R.id.containerRequirements);
        View view = LayoutInflater.from(this).inflate(R.layout.item_requirement, container, false);
        ((ImageView) view.findViewById(R.id.icon)).setImageResource(iconRes);
        TextView tvTitle = view.findViewById(R.id.tvReqTitle);
        TextView tvDesc = view.findViewById(R.id.tvReqDesc);
        if (title == null || title.trim().isEmpty()) {
            tvTitle.setVisibility(View.GONE);
            tvDesc.setTextColor(MaterialColors.getColor(tvDesc, com.google.android.material.R.attr.colorOnSurface));
            tvDesc.setTextSize(13f);
        } else {
            tvTitle.setVisibility(View.VISIBLE);
            tvTitle.setText(title);
        }
        tvDesc.setText(desc);
        container.addView(view);
    }

    private static String getOrDefault(Intent intent, String key, String fallback) {
        if (intent == null) return fallback;
        String val = intent.getStringExtra(key);
        return (val == null || val.isEmpty()) ? fallback : val;
    }

    private static String initials(String text) {
        String[] words = text.trim().split("[\\s/(]+");
        String first = words.length > 0 && !words[0].isEmpty() ? words[0].substring(0, 1) : "I";
        String second = words.length > 1 && !words[1].isEmpty() ? words[1].substring(0, 1) : "";
        return (first + second).toUpperCase(Locale.ROOT);
    }

    @Override
    protected void onDestroy() {
        if (detailCall != null) detailCall.cancel();
        super.onDestroy();
    }
}

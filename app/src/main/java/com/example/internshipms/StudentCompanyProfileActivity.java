package com.example.internshipms;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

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
import com.example.internshipms.view.PullRefreshScrollView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;

import retrofit2.Call;

public class StudentCompanyProfileActivity extends AppCompatActivity {

    private static final String EXTRA_COMPANY_ID = "extra_company_id";
    private static final String EXTRA_COMPANY_NAME = "extra_company_name";
    private static final String EXTRA_LOCATION = "extra_location";

    private int companyId;
    private StudentRepository repository;
    private Call<JsonObject> companyCall;
    private JsonArray cachedActivePosts = new JsonArray();
    private int cachedTotalPositions = 0;
    private String cachedCompanyName = "Company";
    private String selectedOpeningFilter = "all";

    public static void launch(Context ctx, int companyId,
                              @Nullable String companyName,
                              @Nullable String location) {
        Intent i = new Intent(ctx, StudentCompanyProfileActivity.class);
        i.putExtra(EXTRA_COMPANY_ID, companyId);
        if (companyName != null) i.putExtra(EXTRA_COMPANY_NAME, companyName);
        if (location != null) i.putExtra(EXTRA_LOCATION, location);
        ctx.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_student_company_profile);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        companyId = getIntent().getIntExtra(EXTRA_COMPANY_ID, 0);
        String fallbackName = getIntent().getStringExtra(EXTRA_COMPANY_NAME);
        if (fallbackName == null || fallbackName.trim().isEmpty()) fallbackName = "Company";
        String fallbackLoc = getIntent().getStringExtra(EXTRA_LOCATION);
        if (fallbackLoc == null || fallbackLoc.trim().isEmpty()) fallbackLoc = "Cambodia";

        repository = new StudentRepository(this);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tvToolbarTitle)).setText(fallbackName);
        ((TextView) findViewById(R.id.tvCompanyName)).setText(fallbackName);
        ((TextView) findViewById(R.id.tvLocation)).setText("\uD83D\uDCCD " + fallbackLoc);

        TextView tvInitials = findViewById(R.id.tvCompanyInitials);
        ImageView ivLogo = findViewById(R.id.ivCompanyLogo);
        tvInitials.setText(StudentDashboardActivity.initials(fallbackName));
        AvatarLoader.bind(AvatarLoader.extractCompanyLogo(null, null, fallbackName), ivLogo, tvInitials);

        TabLayout tabLayout = findViewById(R.id.tabLayout);
        View sectionOpenings = findViewById(R.id.sectionOpenings);
        View sectionAbout = findViewById(R.id.sectionAbout);
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                boolean isOpenings = tab.getPosition() == 0;
                sectionOpenings.setVisibility(isOpenings ? View.VISIBLE : View.GONE);
                sectionAbout.setVisibility(isOpenings ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        PullRefreshScrollView scrollRefresh = findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) {
            scrollRefresh.setOnRefreshListener(this::fetchCompany);
        }

        if (companyId > 0) {
            fetchCompany();
        }
    }

    private void fetchCompany() {
        if (companyId <= 0) return;
        PullRefreshScrollView scrollRefresh = findViewById(R.id.scrollRefresh);
        if (companyCall != null) companyCall.cancel();

        companyCall = repository.showCompany(companyId, new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (isFinishing()) return;
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);

                JsonObject d = Json.data(body);
                JsonObject company = Json.obj(d, "company");
                if (company == null) company = d;

                if (!company.has("is_verified") && d.has("is_verified")) {
                    company.add("is_verified", d.get("is_verified"));
                }
                int totalPositions = Json.integer(d, 0, "total_positions");
                JsonArray activePosts = Json.arr(d, "active_posts");
                bindCompany(company, totalPositions, activePosts);
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (isFinishing()) return;
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                Snackbar.make(findViewById(R.id.main), error.message, Snackbar.LENGTH_LONG)
                        .setAction("Retry", v -> fetchCompany())
                        .show();
            }
        });
    }

    private void bindCompany(@NonNull JsonObject company, int totalPositions,
                             @NonNull JsonArray activePosts) {
        String name = Json.str(company, "Company", "company_name", "name");
        String industry = Json.str(company, "Technology & Operations", "industry", "sector");
        String address = Json.str(company, "Cambodia", "address", "location", "city");
        String description = Json.str(company,
                "Registered host organization offering hands-on internship & job placements.",
                "description", "bio", "about");
        String website = Json.str(company, null, "website", "website_url");
        boolean isVerified = company.has("is_verified") && !company.get("is_verified").isJsonNull()
                ? company.get("is_verified").getAsBoolean()
                : "verified".equalsIgnoreCase(Json.str(company, "pending", "verification_status"));

        ((TextView) findViewById(R.id.tvToolbarTitle)).setText(name);
        ((TextView) findViewById(R.id.tvCompanyName)).setText(name);
        ((TextView) findViewById(R.id.tvIndustry)).setText(industry);
        ((TextView) findViewById(R.id.tvLocation)).setText("\uD83D\uDCCD " + address);
        ((TextView) findViewById(R.id.tvCompanyBio)).setText(description);

        StringBuilder meta = new StringBuilder();
        meta.append("Industry: ").append(industry)
                .append("\nLocation: ").append(address)
                .append("\nStatus: ").append(isVerified ? "Verified Partner" : "Registered Organization");
        if (website != null && !website.isEmpty()) {
            meta.append("\nWebsite: ").append(website);
        }
        ((TextView) findViewById(R.id.tvAboutMeta)).setText(meta.toString());

        TextView tvInitials = findViewById(R.id.tvCompanyInitials);
        ImageView ivLogo = findViewById(R.id.ivCompanyLogo);
        tvInitials.setText(StudentDashboardActivity.initials(name));

        ImageView ivCover = findViewById(R.id.ivCompanyCover);
        if (ivCover != null) {
            String coverUrl = AvatarLoader.extractCoverUrl(company);
            if (coverUrl != null && !coverUrl.isEmpty()) {
                AvatarLoader.bind(coverUrl, ivCover, null);
            } else {
                ivCover.setImageDrawable(null);
            }
        }

        String logoUrl = AvatarLoader.extractUrl(Json.obj(company, "user"), company);
        if (logoUrl != null) {
            AvatarLoader.rememberCompanyLogo(name, logoUrl);
        } else {
            logoUrl = AvatarLoader.extractCompanyLogo(null, null, name);
        }
        AvatarLoader.bind(logoUrl, ivLogo, tvInitials);

        findViewById(R.id.tvVerifiedBadge)
                .setVisibility(isVerified ? View.VISIBLE : View.GONE);

        MaterialButton btnWebsite = findViewById(R.id.btnWebsite);
        if (website != null && !website.isEmpty()) {
            btnWebsite.setVisibility(View.VISIBLE);
            btnWebsite.setOnClickListener(v -> {
                try {
                    String url = website.startsWith("http") ? website : "https://" + website;
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                }
            });
        } else {
            btnWebsite.setVisibility(View.GONE);
        }

        int displayActive = Math.max(totalPositions, activePosts.size());
        ((TextView) findViewById(R.id.tvActiveCount)).setText(String.valueOf(displayActive));
        ((TextView) findViewById(R.id.tvTotalPositions)).setText(String.valueOf(displayActive));

        TabLayout tabLayout = findViewById(R.id.tabLayout);
        TabLayout.Tab openingsTab = tabLayout.getTabAt(0);
        if (openingsTab != null) {
            openingsTab.setText("Openings (" + activePosts.size() + ")");
        }

        cachedCompanyName = name;
        cachedTotalPositions = totalPositions;
        cachedActivePosts = activePosts;
        rebuildOpeningFilterChips();
        renderOpenings();
    }

    private void rebuildOpeningFilterChips() {
        ChipGroup group = findViewById(R.id.chipGroupCompanyOpenings);
        if (group == null) return;
        group.setOnCheckedStateChangeListener(null);
        group.removeAllViews();

        int all = 0, internships = 0, jobs = 0, contract = 0;
        for (JsonElement el : cachedActivePosts) {
            if (!el.isJsonObject()) continue;
            all++;
            String opp = Json.str(el.getAsJsonObject(), "", "opportunity_type", "job_type")
                    .toLowerCase(Locale.ROOT);
            if (opp.contains("intern")) internships++;
            else if (opp.contains("contract")) contract++;
            else jobs++;
        }

        String[][] defs = {
                {"all", "All (" + all + ")"},
                {"internship", "Internships (" + internships + ")"},
                {"job", "Jobs (" + jobs + ")"},
                {"contract", "Contract (" + contract + ")"}
        };
        for (String[] def : defs) {
            Chip chip = (Chip) LayoutInflater.from(this)
                    .inflate(R.layout.item_filter_chip, group, false);
            chip.setId(View.generateViewId());
            chip.setTag(def[0]);
            chip.setText(def[1]);
            chip.setChecked(def[0].equals(selectedOpeningFilter));
            group.addView(chip);
        }

        group.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            Chip picked = g.findViewById(ids.get(0));
            if (picked != null && picked.getTag() instanceof String) {
                selectedOpeningFilter = (String) picked.getTag();
                renderOpenings();
            }
        });
    }

    private void renderOpenings() {
        ViewGroup container = findViewById(R.id.containerCompanyPosts);
        container.removeAllViews();
        int shown = 0;
        for (JsonElement el : cachedActivePosts) {
            if (!el.isJsonObject()) continue;
            JsonObject post = el.getAsJsonObject();
            String opp = Json.str(post, "", "opportunity_type", "job_type").toLowerCase(Locale.ROOT);
            if ("internship".equals(selectedOpeningFilter) && !opp.contains("intern")) continue;
            if ("contract".equals(selectedOpeningFilter) && !opp.contains("contract")) continue;
            if ("job".equals(selectedOpeningFilter) && (opp.contains("intern") || opp.contains("contract"))) continue;
            addOpeningRow(post, cachedCompanyName, container);
            shown++;
        }
        TextView tvNoOpenings = findViewById(R.id.tvNoOpenings);
        if (shown == 0 && cachedActivePosts.size() == 0 && cachedTotalPositions > 0) {
            tvNoOpenings.setVisibility(View.VISIBLE);
            tvNoOpenings.setText(cachedTotalPositions + " active opening(s) visible to students.");
        } else {
            tvNoOpenings.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
            tvNoOpenings.setText("No openings match this filter.");
        }
    }

    private void addOpeningRow(JsonObject post, String companyName, ViewGroup container) {
        View item = LayoutInflater.from(this)
                .inflate(R.layout.item_company_opening, container, false);

        int postId = Json.integer(post, 0, "id");
        String title = Json.str(post, "Opportunity", "title");
        String location = Json.str(post, "Cambodia", "location");
        String badge = StudentDashboardActivity.formatPostBadge(post);
        String duration = StudentDashboardActivity.formatTypeOrCategory(post);
        String deadline = StudentDashboardActivity.formatDeadlineDate(Json.str(post, "\u2014", "deadline"));
        String desc = Json.str(post, "", "description");
        String reqs = Json.str(post, "", "requirements");
        boolean hasApplied = post.has("has_applied") && !post.get("has_applied").isJsonNull()
                && post.get("has_applied").getAsBoolean();
        boolean isBookmarked = post.has("is_bookmarked") && !post.get("is_bookmarked").isJsonNull()
                && post.get("is_bookmarked").getAsBoolean();

        ((TextView) item.findViewById(R.id.tvOpeningTitle)).setText(title);
        ((TextView) item.findViewById(R.id.tvOpeningMeta))
                .setText("\uD83D\uDCCD " + location + " \u2022 Due " + deadline);

        TextView tvApplied = item.findViewById(R.id.tvOpeningApplied);
        View ivArrow = item.findViewById(R.id.ivOpeningArrow);
        tvApplied.setVisibility(hasApplied ? View.VISIBLE : View.GONE);
        ivArrow.setVisibility(hasApplied ? View.GONE : View.VISIBLE);

        TextView tvOppType = item.findViewById(R.id.tvOpeningOppType);
        String oppRaw = Json.str(post, null, "opportunity_type", "job_type");
        String oppLabel = formatLabel(oppRaw);
        if (oppLabel != null) {
            tvOppType.setVisibility(View.VISIBLE);
            tvOppType.setText(oppLabel);
        } else {
            tvOppType.setVisibility(View.GONE);
        }

        TextView tvWorkMode = item.findViewById(R.id.tvOpeningWorkMode);
        String workRaw = Json.str(post, null, "work_mode", "location_type", "type");
        if ((workRaw == null || workRaw.isEmpty())
                && (Json.integer(post, 0, "is_remote") == 1
                || "true".equalsIgnoreCase(Json.str(post, "", "is_remote")))) {
            workRaw = "remote";
        }
        String workLabel = formatLabel(workRaw);
        if (workLabel != null) {
            tvWorkMode.setVisibility(View.VISIBLE);
            tvWorkMode.setText(workLabel);
        } else {
            tvWorkMode.setVisibility(View.GONE);
        }

        ((TextView) item.findViewById(R.id.tvOpeningPay)).setText(badge);

        item.setOnClickListener(v ->
                InternshipDetailActivity.launch(this, postId, title, companyName,
                        location, duration, badge, deadline, desc, reqs, hasApplied, isBookmarked,
                        companyId > 0 ? companyId : StudentDashboardActivity.companyId(post, null)));
        container.addView(item);
    }

    @Nullable
    private static String formatLabel(@Nullable String raw) {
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
        if (companyCall != null) companyCall.cancel();
        super.onDestroy();
    }
}


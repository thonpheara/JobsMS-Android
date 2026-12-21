package com.example.internshipms;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.network.ApiError;
import com.example.internshipms.network.Json;
import com.example.internshipms.repository.CompanyRepository;
import com.example.internshipms.session.SessionManager;
import com.example.internshipms.view.PullRefreshScrollView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class CompanyListingsActivity extends AppCompatActivity {

    private static final String FILTER_ALL = "all";
    private static final String FILTER_ACTIVE = "active";
    private static final String FILTER_PENDING = "pending";
    private static final String FILTER_CLOSED = "closed";
    private static final String FILTER_EXPIRED = "expired";
    private static final String FILTER_DRAFT = "draft";
    private static final String FILTER_REJECTED = "rejected";

    private static final int SORT_NEWEST = 0;
    private static final int SORT_MOST_APPLICANTS = 1;
    private static final int SORT_DEADLINE = 2;

    private CompanyRepository repo;
    private PullRefreshScrollView scrollRefresh;
    private LinearLayout containerListings;
    private LinearLayout loadingContainer;
    private LinearLayout emptyContainer;
    private TextView tvEmptyTitle;
    private TextView tvEmptySubtitle;
    private View dotUnread;

    private MaterialCardView pillAll, pillActive, pillPending, pillClosed, pillExpired, pillDraft, pillRejected;
    private TextView tvPillAll, tvPillActive, tvPillPending, tvPillClosed, tvPillExpired, tvPillDraft, tvPillRejected;
    private View rowActiveModeBadge;
    private View dotModeFilterActive;
    private TextView tvModeFilterLabel;
    private EditText etSearch;

    private final List<JsonObject> allPosts = new ArrayList<>();
    private final List<JsonObject> filteredPosts = new ArrayList<>();
    private final Set<Integer> selectedPostIds = new HashSet<>();
    private boolean isSelectionMode = false;
    private boolean bulkActionRunning = false;

    private FloatingActionButton fabNewListing;
    private View boxBulkActions;
    private TextView tvBulkCount;
    private TextView btnBulkSelectAll;
    private MaterialButton btnBulkSubmit, btnBulkToggleClose, btnBulkDelete;

    private String currentFilter = FILTER_ALL;
    private String selectedOpportunityType = null; // null = All, "internship", "job"
    private String selectedWorkMode = null;
    private String searchQuery = "";
    private int currentSort = SORT_NEWEST;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager session = SessionManager.get(this);
        if (!session.isLoggedIn()) {
            Navigator.openLogin(this);
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_company_listings);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            return insets;
        });

        repo = new CompanyRepository(this);

        // ── Bind Views ───────────────────────────────────────────────────────
        scrollRefresh = findViewById(R.id.scrollRefresh);
        containerListings = findViewById(R.id.containerListings);
        loadingContainer = findViewById(R.id.loadingContainer);
        emptyContainer = findViewById(R.id.emptyContainer);
        tvEmptyTitle = findViewById(R.id.tvEmptyTitle);
        tvEmptySubtitle = findViewById(R.id.tvEmptySubtitle);
        dotUnread = findViewById(R.id.dotUnread);
        etSearch = findViewById(R.id.etSearch);
        com.example.internshipms.view.SearchBarHelper.attach(etSearch);

        pillAll = findViewById(R.id.pillAll);
        pillActive = findViewById(R.id.pillActive);
        pillPending = findViewById(R.id.pillPending);
        pillClosed = findViewById(R.id.pillClosed);
        pillExpired = findViewById(R.id.pillExpired);
        pillDraft = findViewById(R.id.pillDraft);
        pillRejected = findViewById(R.id.pillRejected);

        tvPillAll = findViewById(R.id.tvPillAll);
        tvPillActive = findViewById(R.id.tvPillActive);
        tvPillPending = findViewById(R.id.tvPillPending);
        tvPillClosed = findViewById(R.id.tvPillClosed);
        tvPillExpired = findViewById(R.id.tvPillExpired);
        tvPillDraft = findViewById(R.id.tvPillDraft);
        tvPillRejected = findViewById(R.id.tvPillRejected);

        rowActiveModeBadge = findViewById(R.id.rowActiveModeBadge);
        dotModeFilterActive = findViewById(R.id.dotModeFilterActive);
        tvModeFilterLabel = findViewById(R.id.tvModeFilterLabel);
        View btnClearModeFilter = findViewById(R.id.btnClearModeFilter);
        if (btnClearModeFilter != null) {
            btnClearModeFilter.setOnClickListener(v -> {
                selectedOpportunityType = null;
                selectedWorkMode = null;
                currentSort = SORT_NEWEST;
                updateActiveFilterBadge();
                applyFilterAndRender();
            });
        }

        // ── Header, Selection Mode & Create Actions ──────────────────────────
        findViewById(R.id.btnNotifications).setOnClickListener(v ->
                NotificationsActivity.launch(this));

        View.OnClickListener createAction = v -> PostInternshipActivity.launch(this);
        fabNewListing = findViewById(R.id.btnNewListing);
        fabNewListing.setOnClickListener(createAction);
        findViewById(R.id.btnEmptyCreate).setOnClickListener(createAction);

        boxBulkActions = findViewById(R.id.boxBulkActions);
        tvBulkCount = findViewById(R.id.tvBulkCount);
        btnBulkSelectAll = findViewById(R.id.btnBulkSelectAll);
        btnBulkSubmit = findViewById(R.id.btnBulkSubmit);
        btnBulkToggleClose = findViewById(R.id.btnBulkToggleClose);
        btnBulkDelete = findViewById(R.id.btnBulkDelete);

        if (btnBulkSelectAll != null) {
            btnBulkSelectAll.setOnClickListener(v -> toggleSelectAllFiltered());
        }
        View btnBulkClear = findViewById(R.id.btnBulkClear);
        if (btnBulkClear != null) {
            btnBulkClear.setOnClickListener(v -> exitSelectionMode());
        }
        if (btnBulkSubmit != null) {
            btnBulkSubmit.setOnClickListener(v -> confirmBulkSubmit());
        }
        if (btnBulkToggleClose != null) {
            btnBulkToggleClose.setOnClickListener(v -> confirmBulkToggleClose());
        }
        if (btnBulkDelete != null) {
            btnBulkDelete.setOnClickListener(v -> confirmBulkDelete());
        }

        if (scrollRefresh != null) {
            scrollRefresh.setOnScrollChangeListener((View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) -> {
                if (isSelectionMode) {
                    fabNewListing.hide();
                    return;
                }
                int dy = scrollY - oldScrollY;
                if (scrollY <= 12) {
                    fabNewListing.show();
                } else if (dy > 12 && fabNewListing.isShown()) {
                    fabNewListing.hide();
                } else if (dy < -12 && !fabNewListing.isShown()) {
                    fabNewListing.show();
                }
            });
        }

        // ── Search & Sort ────────────────────────────────────────────────────
        View btnClearSearch = findViewById(R.id.btnClearSearch);
        if (btnClearSearch != null) {
            btnClearSearch.setOnClickListener(v -> etSearch.setText(""));
        }
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim();
                if (btnClearSearch != null) {
                    btnClearSearch.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                }
                applyFilterAndRender();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        findViewById(R.id.btnSortFilter).setOnClickListener(this::showSortMenu);

        // ── Filter Pills ─────────────────────────────────────────────────────
        pillAll.setOnClickListener(v -> selectFilter(FILTER_ALL));
        pillActive.setOnClickListener(v -> selectFilter(FILTER_ACTIVE));
        pillPending.setOnClickListener(v -> selectFilter(FILTER_PENDING));
        pillClosed.setOnClickListener(v -> selectFilter(FILTER_CLOSED));
        if (pillExpired != null) {
            pillExpired.setOnClickListener(v -> selectFilter(FILTER_EXPIRED));
        }
        pillDraft.setOnClickListener(v -> selectFilter(FILTER_DRAFT));
        if (pillRejected != null) {
            pillRejected.setOnClickListener(v -> selectFilter(FILTER_REJECTED));
        }

        // ── Pull-to-Refresh ──────────────────────────────────────────────────
        if (scrollRefresh != null) {
            scrollRefresh.setOnRefreshListener(this::loadListings);
        }

        // ── Bottom Navigation ────────────────────────────────────────────────
        BottomNavigationView nav = findViewById(R.id.bottomNav);
        nav.setSelectedItemId(R.id.nav_listings);
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_listings) return true;
            if (id == R.id.nav_home) {
                Navigator.switchTab(this, CompanyDashboardActivity.class, false);
                return false;
            }
            if (id == R.id.nav_applicants) {
                Navigator.switchTab(this, CompanyApplicantsActivity.class, false);
                return false;
            }
            if (id == R.id.nav_messages) {
                Navigator.switchTab(this, ConversationsActivity.class, false);
                return false;
            }
            if (id == R.id.nav_profile) {
                Navigator.switchTab(this, CompanyProfileActivity.class, false);
                return false;
            }
            return false;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        BottomNavigationView nav = findViewById(R.id.bottomNav);
        if (nav != null && nav.getSelectedItemId() != R.id.nav_listings) {
            nav.setSelectedItemId(R.id.nav_listings);
        }
        Navigator.syncUnreadMessagesBadge(this, nav);
        Navigator.attachReselectScrollToTop(nav, findViewById(R.id.scrollRefresh), this::loadListings);
        loadListings();
    }

    // ── API Calls ────────────────────────────────────────────────────────────

    private void loadUnreadBadge() {
        repo.unreadNotificationCount(new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                int count = Json.integer(Json.data(body), 0, "unread_count");
                com.example.internshipms.view.NotificationBadgeHelper.bind(dotUnread, count);
            }

            @Override
            public void onError(@NonNull ApiError error) {
            }
        });
    }

    public void loadListings() {
        showLoading(true);
        loadUnreadBadge();
        repo.listPosts(null, new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                JsonArray list = Json.list(body, "posts", "data");
                allPosts.clear();
                Set<Integer> validIds = new HashSet<>();
                for (JsonElement el : list) {
                    if (el.isJsonObject()) {
                        JsonObject obj = el.getAsJsonObject();
                        allPosts.add(obj);
                        int pid = Json.integer(obj, 0, "id");
                        if (pid > 0) validIds.add(pid);
                    }
                }
                for (Iterator<Integer> it = selectedPostIds.iterator(); it.hasNext(); ) {
                    if (!validIds.contains(it.next())) {
                        it.remove();
                    }
                }
                showLoading(false);
                updatePillCounts();
                updateBulkActionBar();
                applyFilterAndRender();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                showLoading(false);
                toast(error.message);
                applyFilterAndRender();
            }
        });
    }

    // ── Filter & Sort Logic ──────────────────────────────────────────────────

    private void selectFilter(String filter) {
        currentFilter = filter;
        styleFilterPill(pillAll, tvPillAll, FILTER_ALL.equals(filter));
        styleFilterPill(pillActive, tvPillActive, FILTER_ACTIVE.equals(filter));
        styleFilterPill(pillPending, tvPillPending, FILTER_PENDING.equals(filter));
        styleFilterPill(pillClosed, tvPillClosed, FILTER_CLOSED.equals(filter));
        if (pillExpired != null && tvPillExpired != null) {
            styleFilterPill(pillExpired, tvPillExpired, FILTER_EXPIRED.equals(filter));
        }
        styleFilterPill(pillDraft, tvPillDraft, FILTER_DRAFT.equals(filter));
        if (pillRejected != null && tvPillRejected != null) {
            styleFilterPill(pillRejected, tvPillRejected, FILTER_REJECTED.equals(filter));
        }
        applyFilterAndRender();
    }

    private void selectOpportunityType(String oppType) {
        selectedOpportunityType = oppType;
        updateActiveFilterBadge();
        applyFilterAndRender();
    }

    private void selectWorkMode(String mode) {
        selectedWorkMode = mode;
        updateActiveFilterBadge();
        applyFilterAndRender();
    }

    private void updateActiveFilterBadge() {
        int activeCount = 0;
        if (selectedOpportunityType != null) activeCount++;
        if (selectedWorkMode != null) activeCount++;
        if (currentSort != SORT_NEWEST) activeCount++;

        if (activeCount > 0) {
            if (rowActiveModeBadge != null) rowActiveModeBadge.setVisibility(View.VISIBLE);
            if (dotModeFilterActive != null) {
                dotModeFilterActive.setVisibility(View.VISIBLE);
                if (dotModeFilterActive instanceof TextView) {
                    ((TextView) dotModeFilterActive).setText(String.valueOf(activeCount));
                }
            }
            StringBuilder label = new StringBuilder();
            if ("internship".equals(selectedOpportunityType)) label.append("Internships");
            else if ("job".equals(selectedOpportunityType)) label.append("Jobs");

            if ("remote".equals(selectedWorkMode)) {
                if (label.length() > 0) label.append(" • ");
                label.append("Remote");
            } else if ("hybrid".equals(selectedWorkMode)) {
                if (label.length() > 0) label.append(" • ");
                label.append("Hybrid");
            } else if ("on_site".equals(selectedWorkMode)) {
                if (label.length() > 0) label.append(" • ");
                label.append("On-Site");
            }

            if (currentSort == SORT_MOST_APPLICANTS) {
                if (label.length() > 0) label.append(" • ");
                label.append("Most Applicants");
            } else if (currentSort == SORT_DEADLINE) {
                if (label.length() > 0) label.append(" • ");
                label.append("Closing Soon");
            }
            if (tvModeFilterLabel != null) {
                tvModeFilterLabel.setText(label.toString());
            }
        } else {
            if (rowActiveModeBadge != null) rowActiveModeBadge.setVisibility(View.GONE);
            if (dotModeFilterActive != null) dotModeFilterActive.setVisibility(View.GONE);
        }
    }

    private void styleFilterPill(MaterialCardView card, TextView tv, boolean selected) {
        int primaryGreen = MaterialColors.getColor(card, androidx.appcompat.R.attr.colorPrimary);
        if (selected) {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.tint_green_bg));
            card.setStrokeColor(ColorStateList.valueOf(primaryGreen));
            tv.setTextColor(primaryGreen);
            tv.setTypeface(null, Typeface.BOLD);
        } else {
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.bg_card));
            card.setStrokeColor(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.stroke_soft)));
            tv.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
            tv.setTypeface(null, Typeface.NORMAL);
        }
    }

    private void updatePillCounts() {
        int total = allPosts.size();
        int active = 0;
        int pending = 0;
        int closed = 0;
        int expired = 0;
        int draft = 0;
        int rejected = 0;

        for (JsonObject p : allPosts) {
            String st = resolveFilterBucket(p);
            switch (st) {
                case FILTER_ACTIVE:
                    active++;
                    break;
                case FILTER_PENDING:
                    pending++;
                    break;
                case FILTER_CLOSED:
                    closed++;
                    break;
                case FILTER_EXPIRED:
                    expired++;
                    break;
                case FILTER_DRAFT:
                    draft++;
                    break;
                case FILTER_REJECTED:
                    rejected++;
                    break;
            }
        }

        tvPillAll.setText("All (" + total + ")");
        tvPillActive.setText("Active (" + active + ")");
        tvPillPending.setText("Pending (" + pending + ")");
        tvPillClosed.setText("Closed (" + closed + ")");
        if (pillExpired != null && tvPillExpired != null) {
            tvPillExpired.setText("Expired (" + expired + ")");
            pillExpired.setVisibility(expired > 0 || FILTER_EXPIRED.equals(currentFilter)
                    ? View.VISIBLE : View.GONE);
        }
        tvPillDraft.setText("Drafts (" + draft + ")");
        pillDraft.setVisibility(draft > 0 || FILTER_DRAFT.equals(currentFilter)
                ? View.VISIBLE : View.GONE);
        if (pillRejected != null && tvPillRejected != null) {
            tvPillRejected.setText("Rejected (" + rejected + ")");
            pillRejected.setVisibility(rejected > 0 || FILTER_REJECTED.equals(currentFilter)
                    ? View.VISIBLE : View.GONE);
        }
    }

    private static String resolveFilterBucket(JsonObject post) {
        String st = normalizeStatus(Json.str(post, "pending_approval", "status"));
        if (FILTER_ACTIVE.equals(st) && isDeadlineExpired(Json.str(post, null, "deadline"))) {
            return FILTER_EXPIRED;
        }
        return st;
    }

    private static String normalizeStatus(String raw) {
        if (raw == null) return FILTER_PENDING;
        switch (raw.toLowerCase(Locale.ROOT)) {
            case "approved":
            case "active":
                return FILTER_ACTIVE;
            case "pending":
            case "pending_approval":
                return FILTER_PENDING;
            case "draft":
                return FILTER_DRAFT;
            case "rejected":
                return FILTER_REJECTED;
            case "closed":
            default:
                return FILTER_CLOSED;
        }
    }

    private void showSortMenu(View anchor) {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_filter_company_listings, null);
        sheet.setContentView(view);
        View sheetContainer = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheetContainer != null) {
            sheetContainer.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        }

        com.google.android.material.chip.ChipGroup typeGroup = view.findViewById(R.id.chipGroupCompanyOppType);
        com.google.android.material.chip.ChipGroup modeGroup = view.findViewById(R.id.chipGroupCompanyWorkMode);
        com.google.android.material.chip.ChipGroup sortGroup = view.findViewById(R.id.chipGroupCompanySort);
        com.google.android.material.button.MaterialButton btnApply = view.findViewById(R.id.btnApplyCompanyFilters);
        View btnClose = view.findViewById(R.id.btnCloseCompanyFilter);
        if (btnClose != null) btnClose.setOnClickListener(v -> sheet.dismiss());

        // Restore current selections
        if ("internship".equals(selectedOpportunityType)) typeGroup.check(R.id.chipTypeInternships);
        else if ("job".equals(selectedOpportunityType)) typeGroup.check(R.id.chipTypeJobs);
        else typeGroup.check(R.id.chipTypeAll);

        if ("remote".equals(selectedWorkMode)) modeGroup.check(R.id.chipModeRemote);
        else if ("hybrid".equals(selectedWorkMode)) modeGroup.check(R.id.chipModeHybrid);
        else if ("on_site".equals(selectedWorkMode)) modeGroup.check(R.id.chipModeOnSite);
        else modeGroup.check(R.id.chipModeAll);

        if (currentSort == SORT_MOST_APPLICANTS) sortGroup.check(R.id.chipCompanySortApplicants);
        else if (currentSort == SORT_DEADLINE) sortGroup.check(R.id.chipCompanySortDeadline);
        else sortGroup.check(R.id.chipCompanySortNewest);

        Runnable updateApplyText = () -> {
            int count = 0;
            if (typeGroup.getCheckedChipId() != R.id.chipTypeAll) count++;
            if (modeGroup.getCheckedChipId() != R.id.chipModeAll) count++;
            if (sortGroup.getCheckedChipId() != R.id.chipCompanySortNewest) count++;
            btnApply.setText(count > 0 ? "Apply Filters (" + count + ")" : "Apply Filters");
        };
        typeGroup.setOnCheckedStateChangeListener((g, ids) -> updateApplyText.run());
        modeGroup.setOnCheckedStateChangeListener((g, ids) -> updateApplyText.run());
        sortGroup.setOnCheckedStateChangeListener((g, ids) -> updateApplyText.run());
        updateApplyText.run();

        view.findViewById(R.id.btnResetCompanyFilters).setOnClickListener(v -> {
            selectedOpportunityType = null;
            selectedWorkMode = null;
            currentSort = SORT_NEWEST;
            updateActiveFilterBadge();
            applyFilterAndRender();
            sheet.dismiss();
        });

        btnApply.setOnClickListener(v -> {
            int checkedType = typeGroup.getCheckedChipId();
            if (checkedType == R.id.chipTypeInternships) selectedOpportunityType = "internship";
            else if (checkedType == R.id.chipTypeJobs) selectedOpportunityType = "job";
            else selectedOpportunityType = null;

            int checkedMode = modeGroup.getCheckedChipId();
            if (checkedMode == R.id.chipModeRemote) selectedWorkMode = "remote";
            else if (checkedMode == R.id.chipModeHybrid) selectedWorkMode = "hybrid";
            else if (checkedMode == R.id.chipModeOnSite) selectedWorkMode = "on_site";
            else selectedWorkMode = null;

            int checkedSort = sortGroup.getCheckedChipId();
            if (checkedSort == R.id.chipCompanySortApplicants) currentSort = SORT_MOST_APPLICANTS;
            else if (checkedSort == R.id.chipCompanySortDeadline) currentSort = SORT_DEADLINE;
            else currentSort = SORT_NEWEST;

            updateActiveFilterBadge();
            applyFilterAndRender();
            sheet.dismiss();
        });

        sheet.show();
    }

    private void applyFilterAndRender() {
        List<JsonObject> filtered = new ArrayList<>();
        String q = searchQuery.toLowerCase(Locale.ROOT);

        for (JsonObject post : allPosts) {
            String st = resolveFilterBucket(post);
            if (!FILTER_ALL.equals(currentFilter) && !currentFilter.equals(st)) {
                continue;
            }
            if (selectedOpportunityType != null) {
                String oppType = Json.str(post, "internship", "opportunity_type").toLowerCase(Locale.ROOT);
                boolean isInternship = "internship".equals(oppType);
                if ("internship".equals(selectedOpportunityType) && !isInternship) continue;
                if ("job".equals(selectedOpportunityType) && isInternship) continue;
            }
            if (selectedWorkMode != null) {
                String mode = Json.str(post, "", "work_mode", "type").toLowerCase(Locale.ROOT);
                if ("on_site".equals(selectedWorkMode)) {
                    if (!mode.contains("site") && !mode.contains("office")) continue;
                } else if (!mode.contains(selectedWorkMode)) {
                    continue;
                }
            }
            if (!q.isEmpty()) {
                String title = Json.str(post, "", "title").toLowerCase(Locale.ROOT);
                String cat = Json.str(post, "", "category").toLowerCase(Locale.ROOT);
                String loc = Json.str(post, "", "location").toLowerCase(Locale.ROOT);
                if (!title.contains(q) && !cat.contains(q) && !loc.contains(q)) {
                    continue;
                }
            }
            filtered.add(post);
        }

        if (currentSort == SORT_MOST_APPLICANTS) {
            Collections.sort(filtered, (a, b) -> Integer.compare(
                    Json.integer(b, 0, "applications_count"),
                    Json.integer(a, 0, "applications_count")));
        } else if (currentSort == SORT_DEADLINE) {
            Collections.sort(filtered, Comparator.comparing(
                    p -> Json.str(p, "9999-12-31", "deadline")));
        }

        filteredPosts.clear();
        filteredPosts.addAll(filtered);

        containerListings.removeAllViews();

        if (filtered.isEmpty()) {
            emptyContainer.setVisibility(View.VISIBLE);
            if (!allPosts.isEmpty()) {
                tvEmptyTitle.setText("No matching jobs");
                tvEmptySubtitle.setText("Try adjusting your search or filter.");
            } else {
                tvEmptyTitle.setText("No job postings yet");
                tvEmptySubtitle.setText("Create your first internship cohort position to start receiving applications from students.");
            }
        } else {
            emptyContainer.setVisibility(View.GONE);
            for (JsonObject post : filtered) {
                addListingCard(post);
            }
        }
        updateBulkActionBar();
    }

    // ── Render Single Listing Card ───────────────────────────────────────────

    private void addListingCard(JsonObject post) {
        View card = LayoutInflater.from(this)
                .inflate(R.layout.item_company_listing, containerListings, false);

        MaterialCardView cardRoot = card.findViewById(R.id.cardListingRoot);
        MaterialCheckBox cbSelect = card.findViewById(R.id.cbSelectPost);
        TextView tvTitle = card.findViewById(R.id.tvTitle);
        TextView tvOpportunityTypeBadge = card.findViewById(R.id.tvOpportunityTypeBadge);
        TextView tvCategoryLocation = card.findViewById(R.id.tvCategoryLocation);
        TextView tvStatusBadge = card.findViewById(R.id.tvStatusBadge);
        View boxRejectionReason = card.findViewById(R.id.boxRejectionReason);
        TextView tvRejectionReason = card.findViewById(R.id.tvRejectionReason);
        TextView tvSlots = card.findViewById(R.id.tvSlots);
        ImageView ivStipendIcon = card.findViewById(R.id.ivStipendIcon);
        TextView tvStipend = card.findViewById(R.id.tvStipend);
        TextView tvWorkModeBadge = card.findViewById(R.id.tvWorkModeBadge);
        TextView tvApplicantsCount = card.findViewById(R.id.tvApplicantsCount);
        View btnViewApplicants = card.findViewById(R.id.btnViewApplicants);
        TextView tvDeadline = card.findViewById(R.id.tvDeadline);
        View btnMore = card.findViewById(R.id.btnMore);

        int postId = Json.integer(post, 0, "id");
        String title = Json.str(post, "Internship Position", "title");
        String category = Json.str(post, null, "category", "department");
        String location = Json.str(post, null, "location");
        String workMode = Json.str(post, "on_site", "work_mode", "type");
        String oppType = Json.str(post, "internship", "opportunity_type");
        String expLevel = Json.str(post, null, "experience_level");
        int durationWeeks = Json.integer(post, 12, "duration_weeks");
        String rawStatus = Json.str(post, "pending_approval", "status");
        String rejectionReason = Json.str(post, null, "rejection_reason", "admin_notes");
        int slots = Math.max(1, Json.integer(post, 1, "slots"));
        int appsCount = Math.max(0, Json.integer(post, 0, "applications_count"));
        int acceptedCount = Json.integer(post, -1, "accepted_count", "filled_slots");

        tvTitle.setText(title);

        boolean isInternship = "internship".equalsIgnoreCase(oppType);
        if (tvOpportunityTypeBadge != null) {
            if (isInternship) {
                tvOpportunityTypeBadge.setText("Internship");
                tvOpportunityTypeBadge.setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.tint_green_bg)));
                tvOpportunityTypeBadge.setTextColor(ContextCompat.getColor(this, R.color.tint_green));
            } else {
                String oppLabel;
                if ("full_time".equalsIgnoreCase(oppType)) oppLabel = "Full-Time";
                else if ("part_time".equalsIgnoreCase(oppType)) oppLabel = "Part-Time";
                else if ("contract".equalsIgnoreCase(oppType)) oppLabel = "Contract";
                else {
                    String rawOpp = Json.str(post, "Job", "opportunity_type_label");
                    oppLabel = rawOpp.replace("💼", "").replace("🕒", "").replace("📄", "")
                            .replace("🎓", "").replace(" Job", "").trim();
                    if (oppLabel.isEmpty()) oppLabel = "Job";
                }
                tvOpportunityTypeBadge.setText(oppLabel);
                tvOpportunityTypeBadge.setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.tint_indigo_bg)));
                tvOpportunityTypeBadge.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
            }
        }

        if (tvCategoryLocation != null) {
            String catPart = (category != null && !category.trim().isEmpty()) ? category.trim() : "General IT";
            String locPart = (location != null && !location.trim().isEmpty()) ? location.trim() : "Cambodia";
            String extraPart;
            if (isInternship) {
                extraPart = durationWeeks + " wks";
            } else {
                extraPart = formatExperienceLevel(expLevel);
            }
            tvCategoryLocation.setText(catPart + " • " + locPart + " • " + extraPart);
        }

        boolean isExpired = isDeadlineExpired(Json.str(post, null, "deadline"));
        boolean isFilled = (acceptedCount >= 0 ? acceptedCount : 0) >= slots && slots > 0;
        bindStatusBadge(tvStatusBadge, rawStatus, isExpired, isFilled);
        if (tvWorkModeBadge != null) {
            bindWorkModeBadge(tvWorkModeBadge, workMode);
        }

        // Rejection Reason banner if status is rejected
        if (boxRejectionReason != null && tvRejectionReason != null) {
            if ("rejected".equalsIgnoreCase(rawStatus) && rejectionReason != null && !rejectionReason.trim().isEmpty()) {
                boxRejectionReason.setVisibility(View.VISIBLE);
                tvRejectionReason.setText("⚠ Rejected: " + rejectionReason.trim());
            } else {
                boxRejectionReason.setVisibility(View.GONE);
            }
        }

        // Slots label: "1 / 2 Accepted" or "2 / 2 Filled ✓"
        int filled = acceptedCount >= 0 ? acceptedCount : 0;
        if (filled >= slots) {
            tvSlots.setText(filled + " / " + slots + " Filled ✓");
            tvSlots.setTextColor(ContextCompat.getColor(this, R.color.tint_green));
            tvSlots.setTypeface(null, Typeface.BOLD);
        } else {
            tvSlots.setText(filled + " / " + slots + " Accepted");
            tvSlots.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
            tvSlots.setTypeface(null, Typeface.NORMAL);
        }

        // Compensation / Stipend display (supports compensation_display & salary_max range)
        String compDisplay = Json.str(post, null, "compensation_display");
        double stipendVal = 0;
        double salaryMaxVal = 0;
        try {
            String s = Json.str(post, null, "stipend");
            if (s != null) stipendVal = Double.parseDouble(s.replaceAll("[^0-9.]", ""));
        } catch (Exception ignored) {
        }
        try {
            String sm = Json.str(post, null, "salary_max");
            if (sm != null) salaryMaxVal = Double.parseDouble(sm.replaceAll("[^0-9.]", ""));
        } catch (Exception ignored) {
        }
        boolean disclosed = !post.has("is_stipend_disclosed")
                || post.get("is_stipend_disclosed").isJsonNull()
                || (post.get("is_stipend_disclosed").isJsonPrimitive()
                && ("1".equals(post.get("is_stipend_disclosed").getAsString())
                || post.get("is_stipend_disclosed").getAsBoolean()));

        if (compDisplay != null && !compDisplay.trim().isEmpty()) {
            ivStipendIcon.setImageResource(disclosed ? R.drawable.ic_payments : R.drawable.ic_lock_outline);
            tvStipend.setText(compDisplay.trim());
        } else if (stipendVal > 0 && disclosed) {
            ivStipendIcon.setImageResource(R.drawable.ic_payments);
            String minFmt = stipendVal == (long) stipendVal
                    ? String.valueOf((long) stipendVal)
                    : String.format(Locale.US, "%.0f", stipendVal);
            if (salaryMaxVal > stipendVal) {
                String maxFmt = salaryMaxVal == (long) salaryMaxVal
                        ? String.valueOf((long) salaryMaxVal)
                        : String.format(Locale.US, "%.0f", salaryMaxVal);
                tvStipend.setText("$" + minFmt + " - $" + maxFmt + "/mo");
            } else {
                tvStipend.setText("$" + minFmt + " / mo");
            }
        } else if (!disclosed) {
            ivStipendIcon.setImageResource(R.drawable.ic_lock_outline);
            tvStipend.setText(isInternship ? "Unpaid / Experience" : "Negotiable");
        } else {
            ivStipendIcon.setImageResource(R.drawable.ic_payments);
            tvStipend.setText(isInternship ? "Unpaid / Experience" : "Competitive");
        }

        // Applicants count + Deadline with Expired / Expiring Soon coloring
        ImageView ivApplicantsIcon = card.findViewById(R.id.ivApplicantsIcon);
        if (appsCount > 0) {
            tvApplicantsCount.setText(appsCount + (appsCount == 1 ? " Candidate ›" : " Candidates ›"));
            int green = ContextCompat.getColor(this, R.color.tint_green);
            tvApplicantsCount.setTextColor(green);
            if (ivApplicantsIcon != null) ivApplicantsIcon.setColorFilter(green);
        } else {
            tvApplicantsCount.setText("0 Candidates");
            int muted = ContextCompat.getColor(this, R.color.nav_unselected);
            tvApplicantsCount.setTextColor(muted);
            if (ivApplicantsIcon != null) ivApplicantsIcon.setColorFilter(muted);
        }
        if (btnViewApplicants != null) {
            btnViewApplicants.setOnClickListener(v ->
                    CompanyApplicantsActivity.launchForPost(this, postId, title));
        }
        bindDeadlineLabel(tvDeadline, Json.str(post, null, "deadline"));

        // Selection Mode Checkbox & Highlighting
        boolean isChecked = postId > 0 && selectedPostIds.contains(postId);
        if (cbSelect != null) {
            cbSelect.setVisibility(isSelectionMode ? View.VISIBLE : View.GONE);
            cbSelect.setOnCheckedChangeListener(null);
            cbSelect.setChecked(isChecked);
            cbSelect.setOnCheckedChangeListener((btn, checked) -> {
                if (postId <= 0) return;
                if (checked) {
                    selectedPostIds.add(postId);
                } else {
                    selectedPostIds.remove(postId);
                }
                styleSelectedListingCard(cardRoot, checked);
                updateBulkActionBar();
            });
        }
        styleSelectedListingCard(cardRoot, isSelectionMode && isChecked);

        // Overflow menu (Edit / Submit / Duplicate / Close / Delete)
        btnMore.setOnClickListener(v -> {
            if (isSelectionMode && cbSelect != null) {
                cbSelect.setChecked(!cbSelect.isChecked());
                return;
            }
            showPostActionsMenu(v, post);
        });

        // Card click: toggles selection in Selection Mode, or opens Post Detail normally
        card.setOnClickListener(v -> {
            if (isSelectionMode && cbSelect != null) {
                cbSelect.setChecked(!cbSelect.isChecked());
                return;
            }
            CompanyPostDetailActivity.launch(this, postId, post);
        });

        // Long-press on any card activates Selection Mode immediately (matching CompanyApplicantsActivity)
        card.setOnLongClickListener(v -> {
            if (!isSelectionMode) {
                enterSelectionMode(postId);
                return true;
            }
            return false;
        });

        containerListings.addView(card);
    }

    private static String formatExperienceLevel(String raw) {
        if (raw == null) return "All Levels";
        switch (raw.toLowerCase(Locale.ROOT)) {
            case "no_experience":
                return "No Exp";
            case "entry_level":
                return "Entry Level";
            case "junior":
                return "Junior";
            case "mid_level":
                return "Mid-Level";
            default:
                return "All Levels";
        }
    }

    private void bindDeadlineLabel(TextView tv, String raw) {
        if (raw == null || raw.isEmpty()) {
            tv.setText("No deadline");
            tv.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
            tv.setTypeface(null, Typeface.NORMAL);
            return;
        }
        try {
            String datePart = raw.length() >= 10 ? raw.substring(0, 10) : raw;
            LocalDate date = LocalDate.parse(datePart);
            LocalDate today = LocalDate.now();
            String formatted = date.format(DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US));
            if (date.isBefore(today)) {
                tv.setText("! Expired " + formatted);
                tv.setTextColor(ContextCompat.getColor(this, R.color.tint_red));
                tv.setTypeface(null, Typeface.BOLD);
            } else if (!date.isAfter(today.plusDays(5))) {
                tv.setText("Due " + formatted);
                tv.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
                tv.setTypeface(null, Typeface.BOLD);
            } else {
                tv.setText("Due " + formatted);
                tv.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
                tv.setTypeface(null, Typeface.NORMAL);
            }
        } catch (Exception e) {
            tv.setText(raw);
            tv.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
        }
    }

    private void bindWorkModeBadge(TextView badge, String rawMode) {
        String m = rawMode == null ? "" : rawMode.toLowerCase(Locale.ROOT);
        int bgColor;
        int textColor;
        String label;
        if (m.contains("remote")) {
            label = "Remote";
            bgColor = ContextCompat.getColor(this, R.color.tint_green_bg);
            textColor = ContextCompat.getColor(this, R.color.tint_green);
        } else if (m.contains("hybrid")) {
            label = "Hybrid";
            bgColor = ContextCompat.getColor(this, R.color.tint_amber_bg);
            textColor = ContextCompat.getColor(this, R.color.tint_amber);
        } else {
            label = "On-Site";
            bgColor = ContextCompat.getColor(this, R.color.tint_indigo_bg);
            textColor = ContextCompat.getColor(this, R.color.tint_indigo);
        }
        badge.setText(label);
        badge.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        badge.setTextColor(textColor);
    }

    private void bindStatusBadge(TextView badge, String rawStatus, boolean isExpired, boolean isFilled) {
        String s = rawStatus == null ? "" : rawStatus.toLowerCase(Locale.ROOT);
        int bgColor;
        int textColor;
        String label;

        switch (s) {
            case "approved":
            case "active":
                if (isExpired) {
                    label = "● Expired";
                    bgColor = ContextCompat.getColor(this, R.color.tint_red_bg);
                    textColor = ContextCompat.getColor(this, R.color.tint_red);
                } else if (isFilled) {
                    label = "● Filled";
                    bgColor = ContextCompat.getColor(this, R.color.tint_indigo_bg);
                    textColor = ContextCompat.getColor(this, R.color.tint_indigo);
                } else {
                    label = "● Active";
                    bgColor = ContextCompat.getColor(this, R.color.tint_green_bg);
                    textColor = ContextCompat.getColor(this, R.color.tint_green);
                }
                break;
            case "draft":
                label = "● Draft";
                bgColor = ContextCompat.getColor(this, R.color.tint_indigo_bg);
                textColor = ContextCompat.getColor(this, R.color.tint_indigo);
                break;
            case "closed":
                label = "● Closed";
                bgColor = android.graphics.Color.parseColor("#F1F5F9");
                textColor = ContextCompat.getColor(this, R.color.nav_unselected);
                break;
            case "rejected":
                label = "● Rejected";
                bgColor = ContextCompat.getColor(this, R.color.tint_red_bg);
                textColor = ContextCompat.getColor(this, R.color.tint_red);
                break;
            case "pending":
            case "pending_approval":
            default:
                label = "● Pending";
                bgColor = ContextCompat.getColor(this, R.color.tint_amber_bg);
                textColor = ContextCompat.getColor(this, R.color.tint_amber);
                break;
        }

        badge.setText(label);
        badge.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        badge.setTextColor(textColor);
    }

    private static boolean isDeadlineExpired(String raw) {
        if (raw == null || raw.isEmpty()) return false;
        try {
            String datePart = raw.length() >= 10 ? raw.substring(0, 10) : raw;
            LocalDate date = LocalDate.parse(datePart);
            return date.isBefore(LocalDate.now());
        } catch (Exception e) {
            return false;
        }
    }

    private static String formatDeadline(String raw) {
        if (raw == null || raw.isEmpty()) return "No deadline";
        try {
            String datePart = raw.length() >= 10 ? raw.substring(0, 10) : raw;
            LocalDate date = LocalDate.parse(datePart);
            return date.format(DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US));
        } catch (Exception e) {
            return raw;
        }
    }

    // ── Overflow Actions Menu (Edit, Submit, Duplicate, Close, Delete) ───────

    private void showPostActionsMenu(View anchor, JsonObject post) {
        int postId = Json.integer(post, 0, "id");
        String status = Json.str(post, "", "status").toLowerCase(Locale.ROOT);
        String title = Json.str(post, "this job", "title");
        int appsCount = Math.max(0, Json.integer(post, 0, "applications_count"));

        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_post_actions, null);
        sheet.setContentView(view);
        View sheetContainer = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheetContainer != null) {
            sheetContainer.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        }

        ((TextView) view.findViewById(R.id.tvActionSheetTitle)).setText(title);
        View btnClose = view.findViewById(R.id.btnClosePostActions);
        if (btnClose != null) btnClose.setOnClickListener(v -> sheet.dismiss());

        TextView tvAppsBadge = view.findViewById(R.id.tvActionApplicantsBadge);
        if (tvAppsBadge != null) {
            tvAppsBadge.setText(String.valueOf(appsCount));
            if (appsCount <= 0) {
                tvAppsBadge.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.parseColor("#F1F5F9")));
                tvAppsBadge.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
            }
        }

        view.findViewById(R.id.actionViewDetails).setOnClickListener(v -> {
            sheet.dismiss();
            CompanyPostDetailActivity.launch(this, postId, post);
        });

        view.findViewById(R.id.actionViewApplicants).setOnClickListener(v -> {
            sheet.dismiss();
            CompanyApplicantsActivity.launchForPost(this, postId, title);
        });

        view.findViewById(R.id.actionEditJob).setOnClickListener(v -> {
            sheet.dismiss();
            PostInternshipActivity.launchEdit(this, post);
        });

        View actionSubmit = view.findViewById(R.id.actionSubmitReview);
        if ("draft".equals(status) && postId > 0) {
            actionSubmit.setVisibility(View.VISIBLE);
            actionSubmit.setOnClickListener(v -> {
                sheet.dismiss();
                submitDraftPost(postId);
            });
        }

        view.findViewById(R.id.actionDuplicate).setOnClickListener(v -> {
            sheet.dismiss();
            if (postId > 0) duplicatePost(postId);
        });

        View actionToggleClose = view.findViewById(R.id.actionToggleClose);
        TextView tvToggleClose = view.findViewById(R.id.tvActionToggleClose);
        if ("closed".equals(status) && postId > 0) {
            actionToggleClose.setVisibility(View.VISIBLE);
            tvToggleClose.setText("Reopen Posting");
            actionToggleClose.setOnClickListener(v -> {
                sheet.dismiss();
                toggleClosePost(postId);
            });
        } else if (("approved".equals(status) || "active".equals(status)) && postId > 0) {
            actionToggleClose.setVisibility(View.VISIBLE);
            tvToggleClose.setText("Close Posting");
            actionToggleClose.setOnClickListener(v -> {
                sheet.dismiss();
                toggleClosePost(postId);
            });
        }

        view.findViewById(R.id.actionDeleteJob).setOnClickListener(v -> {
            sheet.dismiss();
            if (postId > 0) confirmDeletePost(postId, title);
        });

        sheet.show();
    }

    private void submitDraftPost(int postId) {
        repo.submitPost(postId, new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                toast("Submitted for admin review!");
                loadListings();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                toast(error.message);
            }
        });
    }

    private void duplicatePost(int postId) {
        repo.duplicatePost(postId, new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                toast("Duplicated as draft!");
                loadListings();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                toast(error.message);
            }
        });
    }

    private void toggleClosePost(int postId) {
        repo.toggleClosePost(postId, new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                toast(Json.str(body, "Listing status updated!", "message"));
                loadListings();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                toast(error.message);
            }
        });
    }

    private void confirmDeletePost(int postId, String title) {
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Delete Posting")
                .setMessage("Are you sure you want to delete \"" + title + "\"? This action cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> repo.deletePost(postId, new CompanyRepository.JsonResult() {
                    @Override
                    public void onSuccess(@NonNull JsonObject body) {
                        toast("Listing deleted.");
                        loadListings();
                    }

                    @Override
                    public void onError(@NonNull ApiError error) {
                        toast(error.message);
                    }
                }))
                .setNegativeButton("Cancel", null)
                .show();
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                .setTextColor(ContextCompat.getColor(this, R.color.tint_red));
        dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE)
                .setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
    }

    // ── Bulk Selection & Batch Actions ───────────────────────────────────────

    private void enterSelectionMode(int initialPostId) {
        if (allPosts.isEmpty()) {
            toast("No job postings to select.");
            return;
        }
        isSelectionMode = true;
        if (initialPostId > 0) {
            selectedPostIds.add(initialPostId);
        }
        updateBulkActionBar();
        applyFilterAndRender();
    }

    private void exitSelectionMode() {
        isSelectionMode = false;
        selectedPostIds.clear();
        updateBulkActionBar();
        applyFilterAndRender();
    }

    private void styleSelectedListingCard(MaterialCardView cardRoot, boolean selected) {
        if (cardRoot == null) return;
        int primaryGreen = MaterialColors.getColor(cardRoot, androidx.appcompat.R.attr.colorPrimary);
        if (selected) {
            cardRoot.setStrokeColor(ColorStateList.valueOf(primaryGreen));
            cardRoot.setStrokeWidth(dp(1.5f));
        } else {
            cardRoot.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.stroke_soft)));
            cardRoot.setStrokeWidth(dp(1f));
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toggleSelectAllFiltered() {
        if (filteredPosts.isEmpty()) return;
        boolean allSelected = true;
        for (JsonObject post : filteredPosts) {
            int id = Json.integer(post, 0, "id");
            if (id > 0 && !selectedPostIds.contains(id)) {
                allSelected = false;
                break;
            }
        }
        if (allSelected) {
            for (JsonObject post : filteredPosts) {
                selectedPostIds.remove(Json.integer(post, 0, "id"));
            }
        } else {
            isSelectionMode = true;
            for (JsonObject post : filteredPosts) {
                int id = Json.integer(post, 0, "id");
                if (id > 0) selectedPostIds.add(id);
            }
        }
        updateBulkActionBar();
        applyFilterAndRender();
    }

    private List<JsonObject> getSelectedPostObjects() {
        List<JsonObject> list = new ArrayList<>();
        for (JsonObject post : allPosts) {
            int id = Json.integer(post, 0, "id");
            if (id > 0 && selectedPostIds.contains(id)) {
                list.add(post);
            }
        }
        return list;
    }

    private List<Integer> getSelectedIdsByRawStatus(String... statuses) {
        List<Integer> ids = new ArrayList<>();
        for (JsonObject post : getSelectedPostObjects()) {
            int id = Json.integer(post, 0, "id");
            String st = Json.str(post, "", "status").toLowerCase(Locale.ROOT);
            for (String target : statuses) {
                if (target.equals(st)) {
                    ids.add(id);
                    break;
                }
            }
        }
        return ids;
    }

    private void updateBulkActionBar() {
        if (boxBulkActions == null) return;
        int count = selectedPostIds.size();
        if (isSelectionMode || count > 0) {
            boxBulkActions.setVisibility(View.VISIBLE);
            if (fabNewListing != null) fabNewListing.hide();

            if (tvBulkCount != null) {
                if (count == 0) {
                    tvBulkCount.setText("0 Jobs Selected");
                    tvBulkCount.setAlpha(0.75f);
                } else {
                    tvBulkCount.setText(count + (count == 1 ? " Job Selected" : " Jobs Selected"));
                    tvBulkCount.setAlpha(1.0f);
                }
            }

            if (btnBulkSelectAll != null) {
                boolean allSelected = !filteredPosts.isEmpty();
                for (JsonObject post : filteredPosts) {
                    int id = Json.integer(post, 0, "id");
                    if (id <= 0 || !selectedPostIds.contains(id)) {
                        allSelected = false;
                        break;
                    }
                }
                btnBulkSelectAll.setText(allSelected
                        ? "Deselect All"
                        : "Select All (" + filteredPosts.size() + ")");
                btnBulkSelectAll.setVisibility(filteredPosts.isEmpty() ? View.GONE : View.VISIBLE);
            }

            int draftCount = getSelectedIdsByRawStatus("draft").size();
            int approvedCount = getSelectedIdsByRawStatus("approved", "active").size();
            int closedCount = getSelectedIdsByRawStatus("closed").size();

            if (btnBulkSubmit != null) {
                btnBulkSubmit.setText(draftCount > 0 ? "Submit (" + draftCount + ")" : "Submit");
                setBulkButtonState(btnBulkSubmit, !bulkActionRunning && draftCount > 0);
            }

            if (btnBulkToggleClose != null) {
                if (closedCount > 0 && approvedCount == 0) {
                    btnBulkToggleClose.setText("Reopen (" + closedCount + ")");
                    setBulkButtonState(btnBulkToggleClose, !bulkActionRunning);
                } else if (approvedCount > 0) {
                    btnBulkToggleClose.setText("Close (" + approvedCount + ")");
                    setBulkButtonState(btnBulkToggleClose, !bulkActionRunning);
                } else {
                    btnBulkToggleClose.setText("Close");
                    setBulkButtonState(btnBulkToggleClose, false);
                }
            }

            if (btnBulkDelete != null) {
                btnBulkDelete.setText(count > 0 ? "Delete (" + count + ")" : "Delete");
                setBulkButtonState(btnBulkDelete, !bulkActionRunning && count > 0);
            }
        } else {
            boxBulkActions.setVisibility(View.GONE);
            if (fabNewListing != null) fabNewListing.show();
        }
    }

    private void setBulkButtonState(MaterialButton btn, boolean enabled) {
        if (btn == null) return;
        btn.setEnabled(enabled);
        btn.setAlpha(enabled ? 1.0f : 0.42f);
    }

    private void confirmBulkSubmit() {
        List<Integer> draftIds = getSelectedIdsByRawStatus("draft");
        if (draftIds.isEmpty()) {
            toast("Select at least one Draft posting to submit.");
            return;
        }
        String noun = draftIds.size() == 1 ? "1 draft posting" : (draftIds.size() + " draft postings");
        new MaterialAlertDialogBuilder(this)
                .setTitle("Submit " + noun + "?")
                .setMessage("Selected draft listings will be submitted for university administrator review.")
                .setPositiveButton("Submit All", (d, w) -> executeBulkAction(draftIds, "submit"))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmBulkToggleClose() {
        List<Integer> approvedIds = getSelectedIdsByRawStatus("approved", "active");
        List<Integer> closedIds = getSelectedIdsByRawStatus("closed");
        boolean reopening = approvedIds.isEmpty() && !closedIds.isEmpty();
        List<Integer> targetIds = reopening ? closedIds : approvedIds;

        if (targetIds.isEmpty()) {
            toast("Select at least one Active or Closed posting.");
            return;
        }
        String verb = reopening ? "Reopen" : "Close";
        String noun = targetIds.size() == 1 ? "1 posting" : (targetIds.size() + " postings");
        new MaterialAlertDialogBuilder(this)
                .setTitle(verb + " " + noun + "?")
                .setMessage(reopening
                        ? "Selected closed postings will become active again."
                        : "Selected active postings will be closed and hidden from new student applications.")
                .setPositiveButton("Yes, " + verb, (d, w) -> executeBulkAction(targetIds, reopening ? "reopen" : "close"))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmBulkDelete() {
        List<Integer> targetIds = new ArrayList<>();
        for (JsonObject post : getSelectedPostObjects()) {
            int id = Json.integer(post, 0, "id");
            if (id > 0) targetIds.add(id);
        }
        if (targetIds.isEmpty()) {
            toast("Select at least one posting to delete.");
            return;
        }
        String noun = targetIds.size() == 1 ? "1 posting" : (targetIds.size() + " postings");
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Delete " + noun + "?")
                .setMessage("Are you sure you want to delete the selected " + noun + "? This action cannot be undone.")
                .setPositiveButton("Delete All", (d, w) -> executeBulkAction(targetIds, "delete"))
                .setNegativeButton("Cancel", null)
                .show();
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                .setTextColor(ContextCompat.getColor(this, R.color.tint_red));
        dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE)
                .setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
    }

    private void executeBulkAction(List<Integer> targetIds, String action) {
        if (bulkActionRunning || targetIds.isEmpty()) return;
        bulkActionRunning = true;
        updateBulkActionBar();
        showLoading(true);
        runNextBulkItem(targetIds, 0, 0, 0, action, null);
    }

    private void runNextBulkItem(List<Integer> ids,
                                 int index,
                                 int successCount,
                                 int failCount,
                                 String action,
                                 String lastError) {
        if (isFinishing() || isDestroyed()) return;
        if (index >= ids.size()) {
            bulkActionRunning = false;
            showLoading(false);
            String verbPast = "submit".equals(action)
                    ? "Submitted"
                    : ("reopen".equals(action)
                    ? "Reopened"
                    : ("close".equals(action) ? "Closed" : "Deleted"));

            if (successCount > 0 && failCount == 0) {
                Toast.makeText(this,
                        verbPast + " " + successCount + (successCount == 1 ? " posting!" : " postings!"),
                        Toast.LENGTH_LONG).show();
            } else if (successCount > 0) {
                Toast.makeText(this,
                        verbPast + " " + successCount + " of " + ids.size() + " postings (" + failCount + " failed).",
                        Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this,
                        lastError != null && !lastError.isEmpty() ? lastError : "Bulk action failed.",
                        Toast.LENGTH_LONG).show();
            }
            exitSelectionMode();
            loadListings();
            return;
        }

        int postId = ids.get(index);
        CompanyRepository.JsonResult callback = new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                runNextBulkItem(ids, index + 1, successCount + 1, failCount, action, lastError);
            }

            @Override
            public void onError(@NonNull ApiError error) {
                runNextBulkItem(ids, index + 1, successCount, failCount + 1, action, error.message);
            }
        };

        if ("submit".equals(action)) {
            repo.submitPost(postId, callback);
        } else if ("delete".equals(action)) {
            repo.deletePost(postId, callback);
        } else {
            repo.toggleClosePost(postId, callback);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void showLoading(boolean show) {
        if (loadingContainer != null) loadingContainer.setVisibility(View.GONE);
        if (containerListings != null) containerListings.setVisibility(View.VISIBLE);
        if (scrollRefresh != null) {
            scrollRefresh.setRefreshing(show);
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}


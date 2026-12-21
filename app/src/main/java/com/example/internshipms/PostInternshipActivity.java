package com.example.internshipms;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.internshipms.network.ApiError;
import com.example.internshipms.network.Json;
import com.example.internshipms.repository.CompanyRepository;
import com.example.internshipms.session.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PostInternshipActivity extends AppCompatActivity {

    private static final String EXTRA_POST_JSON = "extra_post_json";

    private static final String[] CATEGORIES = {
            "IT Support & Helpdesk",
            "Web Development",
            "Mobile Development",
            "Java / Spring Boot",
            "Backend Engineering",
            "Frontend Engineering",
            "Full-Stack Development",
            "Data Science & Analytics",
            "Cybersecurity",
            "DevOps & Cloud",
            "UI/UX Design",
            "Network Engineering",
            "Database Administration",
            "Quality Assurance",
            "Business Analysis",
            "General IT"
    };

    private static final String[] OPP_TYPE_VALUES = {
            "internship", "full_time", "part_time", "contract"
    };

    private static final String[] OPP_TYPE_LABELS = {
            "Internship (Student Practicum)",
            "Full-Time Job (Permanent Role)",
            "Part-Time Job (Flexible Hours)",
            "Contract Job (Project Based)"
    };

    private static final String[] EXP_LEVEL_VALUES = {
            "no_experience", "entry_level", "junior", "mid_level"
    };

    private static final String[] EXP_LEVEL_LABELS = {
            "No Experience (Any Student / Beginner)",
            "Entry Level (0 - 1 yr)",
            "Junior (1 - 2 yrs)",
            "Mid-Level (3+ yrs)"
    };

    public static void launch(Context context) {
        Intent intent = new Intent(context, PostInternshipActivity.class);
        context.startActivity(intent);
    }

    public static void launchEdit(Context context, @NonNull JsonObject post) {
        Intent intent = new Intent(context, PostInternshipActivity.class);
        intent.putExtra(EXTRA_POST_JSON, post.toString());
        context.startActivity(intent);
    }

    private CompanyRepository repo;
    private JsonObject editingPost;
    private String companyHqAddress = null;

    private TextView tvHeaderTitle;
    private MaterialButton btnSaveDraft;
    private TextView tvSelectedOppType;
    private EditText etJobTitle;
    private TextView tvSelectedCategory;
    private EditText etLocation;
    private MaterialCardView cardModeOnSite, cardModeRemote, cardModeHybrid;
    private TextView tvModeOnSite, tvModeRemote, tvModeHybrid;
    private TextView tvSlotsCount;
    private TextView tvDeadlineDisplay;
    private View boxDurationSection;
    private View boxExperienceLevelSection;
    private TextView tvSelectedExpLevel;
    private MaterialCardView cardDur3Months, cardDur6Months, cardDurFlexible;
    private TextView tvDur3Months, tvDur6Months, tvDurFlexible;
    private EditText etStipend;
    private EditText etSalaryMax;
    private MaterialSwitch switchDiscloseStipend;
    private EditText etDescription;
    private LinearLayout containerResponsibilities;
    private LinearLayout containerQualifications;
    private MaterialButton btnSubmitApproval;

    private String selectedOpportunityType = "internship";
    private String selectedCategory = "General IT";
    private String selectedWorkMode = "on_site";
    private String selectedExperienceLevel = "entry_level";
    private int openSlots = 1;
    private int durationWeeks = 12; // 3 Months = 12w, 6 Months = 24w, Flexible = 16w
    private LocalDate selectedDeadline = LocalDate.now().plusMonths(1);

    private final List<String> responsibilities = new ArrayList<>();
    private final List<String> qualifications = new ArrayList<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager session = SessionManager.get(this);
        if (!session.isLoggedIn()) {
            Navigator.openLogin(this);
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_post_internship);
        View topBarPost = findViewById(R.id.topBarPost);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            if (topBarPost != null) {
                topBarPost.setPadding(0, bars.top, 0, 0);
                v.setPadding(bars.left, 0, bars.right, bars.bottom);
            } else {
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            }
            return insets;
        });

        repo = new CompanyRepository(this);

        // Ensure default deadline is in the future
        if (!selectedDeadline.isAfter(LocalDate.now())) {
            selectedDeadline = LocalDate.now().plusDays(30);
        }

        // ── Bind Views ───────────────────────────────────────────────────────
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        btnSaveDraft = findViewById(R.id.btnSaveDraft);
        tvSelectedOppType = findViewById(R.id.tvSelectedOppType);
        etJobTitle = findViewById(R.id.etJobTitle);
        tvSelectedCategory = findViewById(R.id.tvSelectedCategory);
        etLocation = findViewById(R.id.etLocation);
        cardModeOnSite = findViewById(R.id.cardModeOnSite);
        cardModeRemote = findViewById(R.id.cardModeRemote);
        cardModeHybrid = findViewById(R.id.cardModeHybrid);
        tvModeOnSite = findViewById(R.id.tvModeOnSite);
        tvModeRemote = findViewById(R.id.tvModeRemote);
        tvModeHybrid = findViewById(R.id.tvModeHybrid);
        tvSlotsCount = findViewById(R.id.tvSlotsCount);
        tvDeadlineDisplay = findViewById(R.id.tvDeadlineDisplay);
        boxDurationSection = findViewById(R.id.boxDurationSection);
        boxExperienceLevelSection = findViewById(R.id.boxExperienceLevelSection);
        tvSelectedExpLevel = findViewById(R.id.tvSelectedExpLevel);
        cardDur3Months = findViewById(R.id.cardDur3Months);
        cardDur6Months = findViewById(R.id.cardDur6Months);
        cardDurFlexible = findViewById(R.id.cardDurFlexible);
        tvDur3Months = findViewById(R.id.tvDur3Months);
        tvDur6Months = findViewById(R.id.tvDur6Months);
        tvDurFlexible = findViewById(R.id.tvDurFlexible);
        etStipend = findViewById(R.id.etStipend);
        etSalaryMax = findViewById(R.id.etSalaryMax);
        switchDiscloseStipend = findViewById(R.id.switchDiscloseStipend);
        etDescription = findViewById(R.id.etDescription);
        containerResponsibilities = findViewById(R.id.containerResponsibilities);
        containerQualifications = findViewById(R.id.containerQualifications);
        btnSubmitApproval = findViewById(R.id.btnSubmitApproval);

        tvSelectedCategory.setText(selectedCategory);

        // ── Check if Editing ─────────────────────────────────────────────────
        String rawJson = getIntent().getStringExtra(EXTRA_POST_JSON);
        if (rawJson != null && !rawJson.isEmpty()) {
            try {
                editingPost = JsonParser.parseString(rawJson).getAsJsonObject();
            } catch (Exception ignored) {
            }
        }

        if (editingPost != null) {
            populateFromExistingPost(editingPost);
        } else {
            // Keep empty, waiting for company input
            responsibilities.clear();
            qualifications.clear();
            selectOpportunityType("internship");
            selectWorkMode("on_site");
        }

        updateDeadlineLabel();
        renderBullets(containerResponsibilities, responsibilities, "Responsibility");
        renderBullets(containerQualifications, qualifications, "Qualification");

        // ── Wire Interactions ────────────────────────────────────────────────
        findViewById(R.id.btnClose).setOnClickListener(v -> handleCloseRequest());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleCloseRequest();
            }
        });

        View cardOppTypePicker = findViewById(R.id.cardOppTypePicker);
        if (cardOppTypePicker != null) {
            cardOppTypePicker.setOnClickListener(v -> showOppTypePicker());
        }

        findViewById(R.id.cardCategoryPicker).setOnClickListener(v -> showCategoryPicker());

        findViewById(R.id.tvUseCompanyHq).setOnClickListener(v -> useCompanyHqAddress());

        if (cardModeOnSite != null) cardModeOnSite.setOnClickListener(v -> selectWorkMode("on_site"));
        if (cardModeRemote != null) cardModeRemote.setOnClickListener(v -> selectWorkMode("remote"));
        if (cardModeHybrid != null) cardModeHybrid.setOnClickListener(v -> selectWorkMode("hybrid"));

        View cardExpLevelPicker = findViewById(R.id.cardExpLevelPicker);
        if (cardExpLevelPicker != null) {
            cardExpLevelPicker.setOnClickListener(v -> showExpLevelPicker());
        }

        findViewById(R.id.btnSlotsMinus).setOnClickListener(v -> {
            int minSlots = editingPost != null
                    ? Math.max(1, Json.integer(editingPost, 0, "accepted_count", "filled_slots"))
                    : 1;
            if (openSlots > minSlots) {
                openSlots--;
                tvSlotsCount.setText(String.valueOf(openSlots));
            } else if (minSlots > 1) {
                toast("Cannot lower slots below already accepted candidates (" + minSlots + ").");
            }
        });

        findViewById(R.id.btnSlotsPlus).setOnClickListener(v -> {
            if (openSlots < 100) {
                openSlots++;
                tvSlotsCount.setText(String.valueOf(openSlots));
            }
        });

        findViewById(R.id.cardDeadlinePicker).setOnClickListener(v -> showDeadlinePicker());

        cardDur3Months.setOnClickListener(v -> selectDuration(12));
        cardDur6Months.setOnClickListener(v -> selectDuration(24));
        cardDurFlexible.setOnClickListener(v -> selectDuration(16));

        findViewById(R.id.tvAddResponsibility).setOnClickListener(v ->
                showAddBulletDialog("Add Responsibility", responsibilities, containerResponsibilities));

        findViewById(R.id.tvAddQualification).setOnClickListener(v ->
                showAddBulletDialog("Add Qualification", qualifications, containerQualifications));

        btnSaveDraft.setOnClickListener(v -> submitListing(true));
        btnSubmitApproval.setOnClickListener(v -> submitListing(false));

        // Fetch company profile in background so "+ Use Company HQ Address" has real data
        preloadCompanyProfile();
    }

    // ── Pre-populate when editing ────────────────────────────────────────────

    private void populateFromExistingPost(@NonNull JsonObject post) {
        String existingStatus = Json.str(post, "", "status").toLowerCase(Locale.ROOT);
        tvHeaderTitle.setText("Edit Opportunity");
        TextView tvSub = findViewById(R.id.tvHeaderSubtitle);
        if (tvSub != null) tvSub.setText("Update opportunity details");
        TextView tvCaption = findViewById(R.id.tvSubmitCaption);
        if ("rejected".equals(existingStatus) || "draft".equals(existingStatus)) {
            btnSubmitApproval.setText("Save & Submit");
            btnSubmitApproval.setIconResource(R.drawable.ic_send);
            btnSaveDraft.setVisibility(View.VISIBLE);
            if (tvCaption != null) {
                tvCaption.setText("Submitting will send this posting for admin review.");
            }
        } else {
            btnSubmitApproval.setText("Save Changes");
            btnSubmitApproval.setIconResource(R.drawable.ic_check);
            btnSaveDraft.setVisibility(View.GONE);
            if (tvCaption != null) {
                tvCaption.setText("Changes will update your posting immediately.");
            }
        }

        etJobTitle.setText(Json.str(post, "", "title"));
        selectedCategory = Json.str(post, "General IT", "category");
        tvSelectedCategory.setText(selectedCategory);
        etLocation.setText(Json.str(post, "Phnom Penh, Cambodia", "location"));

        String oppType = Json.str(post, "internship", "opportunity_type");
        selectOpportunityType(oppType);

        String workMode = Json.str(post, "on_site", "type", "work_mode");
        selectWorkMode(workMode);

        String expLevel = Json.str(post, "entry_level", "experience_level");
        selectExperienceLevel(expLevel);

        openSlots = Math.max(1, Json.integer(post, 3, "slots"));
        tvSlotsCount.setText(String.valueOf(openSlots));

        durationWeeks = Math.max(1, Json.integer(post, 12, "duration_weeks"));
        if (durationWeeks >= 20) {
            selectDuration(24);
        } else if (durationWeeks != 12) {
            selectDuration(16);
        } else {
            selectDuration(12);
        }

        String rawDeadline = Json.str(post, null, "deadline");
        if (rawDeadline != null && rawDeadline.length() >= 10) {
            try {
                selectedDeadline = LocalDate.parse(rawDeadline.substring(0, 10));
            } catch (Exception ignored) {
            }
        }

        String rawStipend = Json.str(post, "", "stipend").replaceAll("[^0-9.]", "");
        if (rawStipend.endsWith(".00")) {
            rawStipend = rawStipend.substring(0, rawStipend.length() - 3);
        }
        etStipend.setText(rawStipend);

        if (etSalaryMax != null) {
            String rawMax = Json.str(post, "", "salary_max").replaceAll("[^0-9.]", "");
            if (rawMax.endsWith(".00")) {
                rawMax = rawMax.substring(0, rawMax.length() - 3);
            }
            etSalaryMax.setText(rawMax);
        }

        if (switchDiscloseStipend != null) {
            boolean disclosed = !post.has("is_stipend_disclosed")
                    || post.get("is_stipend_disclosed").isJsonNull()
                    || (post.get("is_stipend_disclosed").isJsonPrimitive()
                    && ("1".equals(post.get("is_stipend_disclosed").getAsString())
                    || post.get("is_stipend_disclosed").getAsBoolean()));
            switchDiscloseStipend.setChecked(disclosed);
        }

        etDescription.setText(Json.str(post, "", "description"));

        parseBulletLines(Json.str(post, "", "responsibilities"), responsibilities);
        parseBulletLines(Json.str(post, "", "requirements"), qualifications);
    }

    private static void parseBulletLines(String text, List<String> target) {
        target.clear();
        if (text == null || text.trim().isEmpty()) return;
        String[] lines = text.split("\\r?\\n");
        for (String line : lines) {
            String cleaned = line.replaceFirst("^[•\\-*\\d.]+\\s*", "").trim();
            if (!cleaned.isEmpty()) {
                target.add(cleaned);
            }
        }
    }

    // ── Category, HQ Address, Deadline, Duration ──────────────────────────────

    private void showOppTypePicker() {
        int checked = 0;
        for (int i = 0; i < OPP_TYPE_VALUES.length; i++) {
            if (OPP_TYPE_VALUES[i].equalsIgnoreCase(selectedOpportunityType)) {
                checked = i;
                break;
            }
        }
        showOptionPickerSheet("Select Listing Type", OPP_TYPE_LABELS, checked,
                which -> selectOpportunityType(OPP_TYPE_VALUES[which]));
    }

    private void selectOpportunityType(String oppType) {
        if (oppType == null || oppType.isEmpty()) oppType = "internship";
        selectedOpportunityType = oppType.toLowerCase(Locale.ROOT);
        int idx = 0;
        for (int i = 0; i < OPP_TYPE_VALUES.length; i++) {
            if (OPP_TYPE_VALUES[i].equals(selectedOpportunityType)) {
                idx = i;
                break;
            }
        }
        if (tvSelectedOppType != null) {
            tvSelectedOppType.setText(OPP_TYPE_LABELS[idx]);
        }
        boolean isInternship = "internship".equals(selectedOpportunityType);
        if (boxDurationSection != null) {
            boxDurationSection.setVisibility(isInternship ? View.VISIBLE : View.GONE);
        }
        if (boxExperienceLevelSection != null) {
            boxExperienceLevelSection.setVisibility(isInternship ? View.GONE : View.VISIBLE);
        }
    }

    private void selectWorkMode(String mode) {
        if (mode == null || mode.isEmpty()) mode = "on_site";
        selectedWorkMode = mode.toLowerCase(Locale.ROOT);
        if (cardModeOnSite != null && tvModeOnSite != null) {
            styleDurationCard(cardModeOnSite, tvModeOnSite, "on_site".equals(selectedWorkMode));
        }
        if (cardModeRemote != null && tvModeRemote != null) {
            styleDurationCard(cardModeRemote, tvModeRemote, "remote".equals(selectedWorkMode));
        }
        if (cardModeHybrid != null && tvModeHybrid != null) {
            styleDurationCard(cardModeHybrid, tvModeHybrid, "hybrid".equals(selectedWorkMode));
        }
    }

    private void showExpLevelPicker() {
        int checked = 1;
        for (int i = 0; i < EXP_LEVEL_VALUES.length; i++) {
            if (EXP_LEVEL_VALUES[i].equalsIgnoreCase(selectedExperienceLevel)) {
                checked = i;
                break;
            }
        }
        showOptionPickerSheet("Select Experience Level", EXP_LEVEL_LABELS, checked,
                which -> selectExperienceLevel(EXP_LEVEL_VALUES[which]));
    }

    private void selectExperienceLevel(String level) {
        if (level == null || level.isEmpty()) level = "entry_level";
        selectedExperienceLevel = level.toLowerCase(Locale.ROOT);
        int idx = 1;
        for (int i = 0; i < EXP_LEVEL_VALUES.length; i++) {
            if (EXP_LEVEL_VALUES[i].equals(selectedExperienceLevel)) {
                idx = i;
                break;
            }
        }
        if (tvSelectedExpLevel != null) {
            tvSelectedExpLevel.setText(EXP_LEVEL_LABELS[idx]);
        }
    }

    private void showCategoryPicker() {
        int checked = 0;
        for (int i = 0; i < CATEGORIES.length; i++) {
            if (CATEGORIES[i].equalsIgnoreCase(selectedCategory)) {
                checked = i;
                break;
            }
        }
        showOptionPickerSheet("Select Position Category", CATEGORIES, checked, which -> {
            selectedCategory = CATEGORIES[which];
            tvSelectedCategory.setText(selectedCategory);
        });
    }

    private void showOptionPickerSheet(String title, String[] options, int selectedIndex,
                                       java.util.function.IntConsumer onSelect) {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_option_picker, null);
        sheet.setContentView(view);
        View sheetContainer = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheetContainer != null) {
            sheetContainer.setBackgroundColor(Color.TRANSPARENT);
        }

        ((TextView) view.findViewById(R.id.tvPickerTitle)).setText(title);
        View btnClose = view.findViewById(R.id.btnClosePicker);
        if (btnClose != null) btnClose.setOnClickListener(v -> sheet.dismiss());

        LinearLayout list = view.findViewById(R.id.containerPickerOptions);
        float density = getResources().getDisplayMetrics().density;
        int padH = Math.round(14 * density);
        int padV = Math.round(13 * density);
        int marginB = Math.round(6 * density);

        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            boolean isSelected = (i == selectedIndex);

            MaterialCardView rowCard = new MaterialCardView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = marginB;
            rowCard.setLayoutParams(lp);
            rowCard.setRadius(12 * density);
            rowCard.setCardElevation(0f);
            rowCard.setStrokeWidth(Math.round(density));
            rowCard.setCardBackgroundColor(isSelected ? Color.parseColor("#F0FDF4") : Color.WHITE);
            rowCard.setStrokeColor(isSelected
                    ? Color.parseColor("#BBF7D0")
                    : ContextCompat.getColor(this, R.color.stroke_soft));
            rowCard.setClickable(true);
            rowCard.setFocusable(true);

            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.HORIZONTAL);
            inner.setGravity(android.view.Gravity.CENTER_VERTICAL);
            inner.setPadding(padH, padV, padH, padV);

            TextView tv = new TextView(this);
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tv.setText(options[i]);
            tv.setTextSize(13.5f);
            tv.setTypeface(null, isSelected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            tv.setTextColor(isSelected
                    ? ContextCompat.getColor(this, R.color.tint_green)
                    : Color.parseColor("#0F172A"));
            inner.addView(tv);

            if (isSelected) {
                android.widget.ImageView check = new android.widget.ImageView(this);
                int sz = Math.round(18 * density);
                check.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
                check.setImageResource(R.drawable.ic_check_circle);
                check.setColorFilter(ContextCompat.getColor(this, R.color.tint_green));
                inner.addView(check);
            }

            rowCard.addView(inner);
            rowCard.setOnClickListener(v -> {
                onSelect.accept(idx);
                sheet.dismiss();
            });
            list.addView(rowCard);
        }

        sheet.show();
    }

    private void preloadCompanyProfile() {
        repo.profile(new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                JsonObject data = Json.data(body);
                String addr = Json.str(data, null, "address", "location");
                if (addr != null && !addr.isEmpty()) {
                    companyHqAddress = addr;
                }
            }

            @Override
            public void onError(@NonNull ApiError error) {
            }
        });
    }

    private void useCompanyHqAddress() {
        String addr = companyHqAddress != null && !companyHqAddress.isEmpty()
                ? companyHqAddress : "Phnom Penh, Cambodia";
        etLocation.setText(addr);
        etLocation.setSelection(addr.length());
        toast("Applied company HQ address");
    }

    private void showDeadlinePicker() {
        long tomorrowUtc = LocalDate.now().plusDays(1)
                .atStartOfDay(java.time.ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli();
        long initialMillis = selectedDeadline
                .atStartOfDay(java.time.ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli();
        com.google.android.material.datepicker.CalendarConstraints constraints =
                new com.google.android.material.datepicker.CalendarConstraints.Builder()
                        .setValidator(com.google.android.material.datepicker.DateValidatorPointForward.from(tomorrowUtc))
                        .build();

        com.google.android.material.datepicker.MaterialDatePicker<Long> picker =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.datePicker()
                        .setTitleText("Select Application Deadline")
                        .setSelection(Math.max(initialMillis, tomorrowUtc))
                        .setCalendarConstraints(constraints)
                        .build();

        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection != null) {
                selectedDeadline = java.time.Instant.ofEpochMilli(selection)
                        .atZone(java.time.ZoneOffset.UTC)
                        .toLocalDate();
                updateDeadlineLabel();
            }
        });
        picker.show(getSupportFragmentManager(), "post_deadline_material_picker");
    }

    private void updateDeadlineLabel() {
        tvDeadlineDisplay.setText(selectedDeadline.format(
                DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US)));
    }

    private void selectDuration(int weeks) {
        durationWeeks = weeks;
        styleDurationCard(cardDur3Months, tvDur3Months, weeks == 12);
        styleDurationCard(cardDur6Months, tvDur6Months, weeks == 24);
        styleDurationCard(cardDurFlexible, tvDurFlexible, weeks == 16);
    }

    private void styleDurationCard(MaterialCardView card, TextView tv, boolean selected) {
        int primaryGreen = MaterialColors.getColor(card, androidx.appcompat.R.attr.colorPrimary);
        int onSurface = MaterialColors.getColor(card, com.google.android.material.R.attr.colorOnSurface);
        if (selected) {
            card.setCardBackgroundColor(primaryGreen);
            card.setStrokeColor(ColorStateList.valueOf(primaryGreen));
            tv.setTextColor(Color.WHITE);
        } else {
            card.setCardBackgroundColor(Color.parseColor("#FFF8FAFC"));
            card.setStrokeColor(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.stroke_soft)));
            tv.setTextColor(onSurface);
        }
    }

    // ── Dynamic Responsibilities & Qualifications Lists ──────────────────────

    private void renderBullets(LinearLayout container, List<String> items, String label) {
        container.removeAllViews();
        boolean isResp = "Responsibility".equalsIgnoreCase(label);
        TextView tvSectionLabel = findViewById(isResp ? R.id.tvResponsibilitiesLabel : R.id.tvQualificationsLabel);
        if (tvSectionLabel != null) {
            String base = isResp ? "Responsibilities" : "Qualifications";
            tvSectionLabel.setText(items.isEmpty() ? base : base + " (" + items.size() + ")");
        }
        if (items.isEmpty()) {
            TextView emptyView = new TextView(this);
            String plural = isResp ? "responsibilities" : "qualifications";
            emptyView.setText("No " + plural + " added yet. Tap '+ Add " + label + "' above.");
            emptyView.setTextColor(ContextCompat.getColor(this, R.color.nav_unselected));
            emptyView.setTextSize(12f);
            int padV = (int) (6 * getResources().getDisplayMetrics().density);
            emptyView.setPadding(0, padV, 0, padV);
            container.addView(emptyView);
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            String text = items.get(i);
            View row = inflater.inflate(R.layout.item_post_bullet, container, false);
            TextView tvText = row.findViewById(R.id.tvBulletText);
            View btnRemove = row.findViewById(R.id.btnRemoveBullet);

            tvText.setText(text);
            btnRemove.setOnClickListener(v -> {
                items.remove(index);
                renderBullets(container, items, label);
            });
            row.setOnClickListener(v -> showEditBulletDialog("Edit " + label, items, index, container, label));
            container.addView(row);
        }
    }

    private void showAddBulletDialog(String title, List<String> items, LinearLayout container) {
        String label = title.replace("Add ", "");
        showBulletBottomSheet(title, "", "Add", label, val -> {
            items.add(val);
            renderBullets(container, items, label);
        });
    }

    private void showEditBulletDialog(String title, List<String> items, int index,
                                      LinearLayout container, String label) {
        showBulletBottomSheet(title, items.get(index), "Save Changes", label, val -> {
            items.set(index, val);
            renderBullets(container, items, label);
        });
    }

    private void showBulletBottomSheet(String title, String initialText, String confirmText,
                                       String label, java.util.function.Consumer<String> onSave) {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_bullet_input, null);
        sheet.setContentView(view);
        View sheetContainer = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheetContainer != null) {
            sheetContainer.setBackgroundColor(Color.TRANSPARENT);
        }

        boolean isResp = "Responsibility".equalsIgnoreCase(label);
        ((TextView) view.findViewById(R.id.tvBulletSheetTitle)).setText(title);
        ((TextView) view.findViewById(R.id.tvBulletSheetSubtitle)).setText(
                isResp ? "Describe a key day-to-day duty for this role"
                        : "Specify a skill, tool, or academic requirement");

        android.widget.ImageView ivIcon = view.findViewById(R.id.ivBulletIcon);
        if (ivIcon != null) {
            ivIcon.setImageResource(isResp ? R.drawable.ic_checklist : R.drawable.ic_check_circle);
        }

        com.google.android.material.textfield.TextInputLayout til = view.findViewById(R.id.tilBulletInput);
        com.google.android.material.textfield.TextInputEditText et = view.findViewById(R.id.etBulletInput);
        et.setHint(isResp
                ? "e.g. Build REST APIs and collaborate with the mobile team..."
                : "e.g. Basic experience with Java, Kotlin, or Laravel...");
        if (initialText != null && !initialText.isEmpty()) {
            et.setText(initialText);
            et.setSelection(initialText.length());
        }
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (til.getError() != null) til.setError(null);
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        View btnClose = view.findViewById(R.id.btnCloseBulletSheet);
        if (btnClose != null) btnClose.setOnClickListener(v -> sheet.dismiss());
        view.findViewById(R.id.btnCancelBullet).setOnClickListener(v -> sheet.dismiss());

        MaterialButton btnSave = view.findViewById(R.id.btnSaveBullet);
        btnSave.setText(confirmText);
        btnSave.setOnClickListener(v -> {
            String val = et.getText() == null ? "" : et.getText().toString().trim();
            if (val.isEmpty()) {
                til.setError("Please enter details first.");
                et.requestFocus();
                return;
            }
            onSave.accept(val);
            sheet.dismiss();
        });

        sheet.show();
    }

    // ── Submit to CompanyApiController@storePost / updatePost ────────────────

    private void submitListing(boolean asDraft) {
        String title = textOf(etJobTitle);
        String location = textOf(etLocation);
        String stipendRaw = textOf(etStipend).replaceAll("[^0-9.]", "");
        String description = textOf(etDescription);

        if (title.isEmpty()) {
            etJobTitle.setError("Job title is required");
            etJobTitle.requestFocus();
            return;
        }
        if (!asDraft) {
            if (location.isEmpty()) {
                etLocation.setError("Work location is required");
                etLocation.requestFocus();
                return;
            }
            if (description.length() < 30) {
                etDescription.setError("Description must be at least 30 characters");
                etDescription.requestFocus();
                return;
            }
            if (qualifications.isEmpty()) {
                toast("Please add at least one qualification");
                return;
            }
        }

        StringBuilder respBuilder = new StringBuilder();
        for (int i = 0; i < responsibilities.size(); i++) {
            if (i > 0) respBuilder.append("\n");
            respBuilder.append("• ").append(responsibilities.get(i));
        }

        StringBuilder reqBuilder = new StringBuilder();
        for (int i = 0; i < qualifications.size(); i++) {
            if (i > 0) reqBuilder.append("\n");
            reqBuilder.append("• ").append(qualifications.get(i));
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("title", title);
        payload.addProperty("category", selectedCategory);
        payload.addProperty("opportunity_type", selectedOpportunityType);
        payload.addProperty("type", selectedWorkMode);
        payload.addProperty("location", location);
        if ("internship".equals(selectedOpportunityType)) {
            payload.addProperty("duration_weeks", durationWeeks);
        } else {
            payload.addProperty("experience_level", selectedExperienceLevel);
        }
        payload.addProperty("slots", openSlots);
        payload.addProperty("deadline", selectedDeadline.toString());
        payload.addProperty("description", description);
        payload.addProperty("responsibilities", respBuilder.toString());
        payload.addProperty("requirements", reqBuilder.toString());

        boolean disclosed = switchDiscloseStipend == null || switchDiscloseStipend.isChecked();
        payload.addProperty("is_stipend_disclosed", disclosed);

        String salaryMaxRaw = etSalaryMax != null ? textOf(etSalaryMax).replaceAll("[^0-9.]", "") : "";
        Double stipendNum = null;
        Double salaryMaxNum = null;
        if (!stipendRaw.isEmpty()) {
            try {
                stipendNum = Double.parseDouble(stipendRaw);
            } catch (Exception ignored) {
            }
        }
        if (!salaryMaxRaw.isEmpty()) {
            try {
                salaryMaxNum = Double.parseDouble(salaryMaxRaw);
            } catch (Exception ignored) {
            }
        }
        if (stipendNum != null && salaryMaxNum != null && salaryMaxNum > 0 && stipendNum > salaryMaxNum) {
            if (etSalaryMax != null) {
                etSalaryMax.setError("Max salary must be ≥ Min salary");
                etSalaryMax.requestFocus();
            } else {
                toast("Max salary must be greater than or equal to Min salary");
            }
            return;
        }

        if (stipendNum != null) {
            payload.addProperty("stipend", stipendNum);
        } else if (editingPost != null) {
            payload.add("stipend", com.google.gson.JsonNull.INSTANCE);
        }
        if (salaryMaxNum != null) {
            payload.addProperty("salary_max", salaryMaxNum);
        } else if (editingPost != null) {
            payload.add("salary_max", com.google.gson.JsonNull.INSTANCE);
        }

        if (editingPost == null) {
            payload.addProperty("status", asDraft ? "draft" : "pending_approval");
        } else if (asDraft) {
            payload.addProperty("status", "draft");
        } else {
            String prevStatus = Json.str(editingPost, "", "status").toLowerCase(Locale.ROOT);
            if ("draft".equals(prevStatus) || "rejected".equals(prevStatus)) {
                payload.addProperty("status", "pending_approval");
            }
        }

        final CharSequence previousSubmitLabel = btnSubmitApproval.getText();
        final CharSequence previousDraftLabel = btnSaveDraft.getText();
        btnSubmitApproval.setEnabled(false);
        btnSaveDraft.setEnabled(false);
        if (asDraft) {
            btnSaveDraft.setText("Saving…");
        } else {
            btnSubmitApproval.setText(editingPost != null ? "Saving…" : "Submitting…");
        }

        CompanyRepository.JsonResult callback = new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                String msg = editingPost != null
                        ? "Opportunity updated!"
                        : (asDraft ? "Saved as draft!" : "Submitted for admin approval!");
                toast(msg);
                setResult(RESULT_OK);
                finish();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                btnSubmitApproval.setEnabled(true);
                btnSaveDraft.setEnabled(true);
                btnSubmitApproval.setText(previousSubmitLabel);
                btnSaveDraft.setText(previousDraftLabel);
                toast(error.message);
            }
        };

        if (editingPost != null && editingPost.has("id")) {
            repo.updatePost(editingPost.get("id").getAsInt(), payload, callback);
        } else {
            repo.storePost(payload, callback);
        }
    }

    private void handleCloseRequest() {
        boolean hasDraftInput = editingPost == null
                && (!textOf(etJobTitle).isEmpty() || !textOf(etDescription).isEmpty());
        if (!hasDraftInput) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Save as Draft?")
                .setMessage("You have unsaved details in this opportunity. Save as a draft before leaving?")
                .setNegativeButton("Discard", (d, w) -> finish())
                .setNeutralButton(android.R.string.cancel, null)
                .setPositiveButton("Save Draft", (d, w) -> submitListing(true))
                .show();
    }

    private static String textOf(EditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}


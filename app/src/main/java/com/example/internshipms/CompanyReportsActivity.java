package com.example.internshipms;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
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
import com.example.internshipms.repository.CompanyRepository;
import com.example.internshipms.session.SessionManager;
import com.example.internshipms.view.PullRefreshScrollView;
import com.google.android.material.button.MaterialButton;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CompanyReportsActivity extends AppCompatActivity {

    public static void launch(Context context) {
        context.startActivity(new Intent(context, CompanyReportsActivity.class));
    }

    private CompanyRepository repo;
    private PullRefreshScrollView scrollRefresh;
    private LinearLayout containerReportItems;
    private LinearLayout loadingContainer;
    private LinearLayout emptyContainer;

    private TextView tvReportTotalApps;
    private TextView tvReportShortlisted;
    private TextView tvReportAccepted;
    private TextView tvReportHireRate;

    private EditText etSearchReports;
    private MaterialButton btnFilterRole;
    private MaterialButton btnFilterStatus;

    private final List<JsonObject> allReportApplications = new ArrayList<>();
    private final Map<String, String> rolesMap = new LinkedHashMap<>();

    private String selectedPostId = null;
    private String selectedStatus = null;
    private String searchQuery = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager session = SessionManager.get(this);
        if (!session.isLoggedIn()) {
            Navigator.openLogin(this);
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_company_reports);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        repo = new CompanyRepository(this);

        scrollRefresh = findViewById(R.id.scrollRefresh);
        containerReportItems = findViewById(R.id.containerReportItems);
        loadingContainer = findViewById(R.id.loadingContainer);
        emptyContainer = findViewById(R.id.emptyContainer);

        tvReportTotalApps = findViewById(R.id.tvReportTotalApps);
        tvReportShortlisted = findViewById(R.id.tvReportShortlisted);
        tvReportAccepted = findViewById(R.id.tvReportAccepted);
        tvReportHireRate = findViewById(R.id.tvReportHireRate);

        etSearchReports = findViewById(R.id.etSearchReports);
        com.example.internshipms.view.SearchBarHelper.attach(etSearchReports);
        btnFilterRole = findViewById(R.id.btnFilterRole);
        btnFilterStatus = findViewById(R.id.btnFilterStatus);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnNotifications).setOnClickListener(v -> NotificationsActivity.launch(this));
        View btnExport = findViewById(R.id.btnExportReport);
        if (btnExport != null) {
            btnExport.setOnClickListener(v -> exportReportPdf());
        }

        btnFilterRole.setOnClickListener(v -> showRoleFilterDialog());
        btnFilterStatus.setOnClickListener(v -> showStatusFilterDialog());

        etSearchReports.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim();
                renderReportItems();
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        if (scrollRefresh != null) {
            scrollRefresh.setOnRefreshListener(this::loadReports);
        }

        loadReports();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadUnreadDot();
    }

    private void loadUnreadDot() {
        View dot = findViewById(R.id.dotUnread);
        if (dot == null) return;
        new com.example.internshipms.repository.StudentRepository(this)
                .unreadNotificationCount(new com.example.internshipms.repository.StudentRepository.JsonResult() {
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

    private void loadReports() {
        boolean showCenterLoader = allReportApplications.isEmpty();
        if (loadingContainer != null) {
            loadingContainer.setVisibility(showCenterLoader ? View.VISIBLE : View.GONE);
        }
        if (emptyContainer != null) emptyContainer.setVisibility(View.GONE);

        repo.hiringReports(selectedPostId, selectedStatus, null, null, null, new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (loadingContainer != null) loadingContainer.setVisibility(View.GONE);
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                JsonObject data = Json.data(body);

                // Parse KPIs
                JsonObject kpis = Json.obj(data, "stats", "kpis", "summary");
                int totalApps = Json.integer(kpis != null ? kpis : data, 0, "total_applications", "total");
                int shortlisted = Json.integer(kpis != null ? kpis : data, 0, "total_shortlisted", "shortlisted");
                int accepted = Json.integer(kpis != null ? kpis : data, 0, "total_accepted", "accepted", "hired");

                String hireRateStr = Json.str(kpis != null ? kpis : data, null, "hire_rate", "conversion_rate");
                if (hireRateStr == null) {
                    float rate = totalApps > 0 ? (accepted * 100f / totalApps) : 0f;
                    hireRateStr = String.format(Locale.US, "%.1f%%", rate);
                } else if (!hireRateStr.endsWith("%")) {
                    hireRateStr += "%";
                }

                tvReportTotalApps.setText(String.valueOf(totalApps));
                tvReportShortlisted.setText(String.valueOf(shortlisted));
                tvReportAccepted.setText(String.valueOf(accepted));
                tvReportHireRate.setText(hireRateStr);

                // Parse Applications & Role list
                JsonArray arr = Json.list(data, "applications", "report_data", "data");
                allReportApplications.clear();
                rolesMap.clear();
                rolesMap.put("", "All Roles");

                JsonArray postsArr = Json.arr(data, "posts");
                for (JsonElement pEl : postsArr) {
                    if (!pEl.isJsonObject()) continue;
                    JsonObject pObj = pEl.getAsJsonObject();
                    int pid = Json.integer(pObj, 0, "id");
                    String title = Json.str(pObj, null, "title");
                    if (pid > 0 && title != null && !title.isEmpty()) {
                        rolesMap.put(String.valueOf(pid), title);
                    }
                }

                for (JsonElement el : arr) {
                    if (el.isJsonObject()) {
                        JsonObject app = el.getAsJsonObject();
                        allReportApplications.add(app);
                        JsonObject post = Json.obj(app, "internship_post", "post");
                        int pid = post != null ? Json.integer(post, 0, "id") : Json.integer(app, 0, "internship_post_id");
                        String title = post != null ? Json.str(post, null, "title") : Json.str(app, null, "post_title");
                        if (pid > 0 && title != null && !title.isEmpty() && !rolesMap.containsKey(String.valueOf(pid))) {
                            rolesMap.put(String.valueOf(pid), title);
                        }
                    }
                }

                // If empty summary fallback, compute from applications array
                if (totalApps == 0 && !allReportApplications.isEmpty()) {
                    totalApps = allReportApplications.size();
                    for (JsonObject a : allReportApplications) {
                        String st = Json.str(a, "", "status").toLowerCase(Locale.ROOT);
                        if ("shortlisted".equals(st)) shortlisted++;
                        if ("accepted".equals(st)) accepted++;
                    }
                    float rate = totalApps > 0 ? (accepted * 100f / totalApps) : 0f;
                    tvReportTotalApps.setText(String.valueOf(totalApps));
                    tvReportShortlisted.setText(String.valueOf(shortlisted));
                    tvReportAccepted.setText(String.valueOf(accepted));
                    tvReportHireRate.setText(String.format(Locale.US, "%.1f%%", rate));
                }

                renderReportItems();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (loadingContainer != null) loadingContainer.setVisibility(View.GONE);
                if (scrollRefresh != null) scrollRefresh.setRefreshing(false);
                Toast.makeText(CompanyReportsActivity.this, error.message, Toast.LENGTH_SHORT).show();
                renderReportItems();
            }
        });
    }

    private void showRoleFilterDialog() {
        if (rolesMap.isEmpty()) {
            Toast.makeText(this, "No vacancies found in report data", Toast.LENGTH_SHORT).show();
            return;
        }

        // Count applications per role from live report data
        Map<String, Integer> roleCounts = new LinkedHashMap<>();
        int totalCount = allReportApplications.size();
        for (JsonObject app : allReportApplications) {
            JsonObject post = Json.obj(app, "internship_post", "post");
            int pid = post != null ? Json.integer(post, 0, "id") : Json.integer(app, 0, "internship_post_id");
            if (pid > 0) {
                String k = String.valueOf(pid);
                roleCounts.put(k, roleCounts.getOrDefault(k, 0) + 1);
            }
        }

        final List<String> ids = new ArrayList<>(rolesMap.keySet());
        final List<String> labels = new ArrayList<>();
        final List<Integer> counts = new ArrayList<>();
        final List<Integer> dotColors = new ArrayList<>();
        for (String id : ids) {
            labels.add(rolesMap.get(id));
            counts.add(id.isEmpty() ? totalCount : roleCounts.getOrDefault(id, 0));
            dotColors.add(0);
        }

        String currentKey = selectedPostId != null ? selectedPostId : "";
        showFilterBottomSheet(
                "Filter by Role",
                "Choose a job posting to view its hiring report",
                ids, labels, counts, dotColors, currentKey,
                (chosenId, chosenLabel) -> {
                    selectedPostId = chosenId.isEmpty() ? null : chosenId;
                    btnFilterRole.setText(chosenLabel + " ▾");
                    styleFilterButton(btnFilterRole, selectedPostId != null);
                    loadReports();
                }
        );
    }

    private void showStatusFilterDialog() {
        final List<String> values = java.util.Arrays.asList(
                "", "pending", "under_review", "shortlisted",
                "interviewed", "offered", "accepted", "declined",
                "rejected", "withdrawn"
        );
        final List<String> labels = java.util.Arrays.asList(
                "All Statuses", "Pending", "Under Review", "Shortlisted",
                "Interviewed", "Offer Sent", "Accepted", "Offer Declined",
                "Rejected", "Withdrawn"
        );
        final List<Integer> dotColors = java.util.Arrays.asList(
                0,
                Color.parseColor("#D97706"),
                Color.parseColor("#D97706"),
                Color.parseColor("#4F46E5"),
                Color.parseColor("#4F46E5"),
                Color.parseColor("#4F46E5"),
                Color.parseColor("#059669"),
                Color.parseColor("#DC2626"),
                Color.parseColor("#DC2626"),
                Color.parseColor("#64748B")
        );

        Map<String, Integer> statusCounts = new LinkedHashMap<>();
        for (JsonObject app : allReportApplications) {
            String st = Json.str(app, "pending", "status").toLowerCase(Locale.ROOT);
            statusCounts.put(st, statusCounts.getOrDefault(st, 0) + 1);
        }
        final List<Integer> counts = new ArrayList<>();
        for (String v : values) {
            counts.add(v.isEmpty() ? allReportApplications.size() : statusCounts.getOrDefault(v, 0));
        }

        String currentKey = selectedStatus != null ? selectedStatus : "";
        showFilterBottomSheet(
                "Filter by Status",
                "Filter applications by recruitment stage",
                values, labels, counts, dotColors, currentKey,
                (chosenVal, chosenLabel) -> {
                    selectedStatus = chosenVal.isEmpty() ? null : chosenVal;
                    btnFilterStatus.setText(chosenLabel + " ▾");
                    styleFilterButton(btnFilterStatus, selectedStatus != null);
                    loadReports();
                }
        );
    }

    private interface OnFilterPicked {
        void onPicked(String value, String label);
    }

    private void showFilterBottomSheet(String title,
                                       String subtitle,
                                       List<String> values,
                                       List<String> labels,
                                       List<Integer> counts,
                                       List<Integer> dotColors,
                                       String selectedValue,
                                       OnFilterPicked callback) {
        com.google.android.material.bottomsheet.BottomSheetDialog dialog =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        View sheet = LayoutInflater.from(this).inflate(R.layout.sheet_report_filter_picker, null);
        dialog.setContentView(sheet);
        if (sheet.getParent() instanceof View) {
            ((View) sheet.getParent()).setBackgroundColor(Color.TRANSPARENT);
        }

        ((TextView) sheet.findViewById(R.id.tvPickerTitle)).setText(title);
        ((TextView) sheet.findViewById(R.id.tvPickerSubtitle)).setText(subtitle);
        sheet.findViewById(R.id.btnClosePicker).setOnClickListener(v -> dialog.dismiss());

        LinearLayout container = sheet.findViewById(R.id.containerPickerOptions);
        float d = getResources().getDisplayMetrics().density;
        int emerald = ContextCompat.getColor(this, R.color.tint_green);
        int emeraldBg = ContextCompat.getColor(this, R.color.tint_green_bg);
        int strokeSoft = ContextCompat.getColor(this, R.color.stroke_soft);

        for (int i = 0; i < values.size(); i++) {
            final String val = values.get(i);
            final String lbl = labels.get(i);
            final int count = counts.get(i);
            final int dotColor = dotColors.get(i);
            final boolean isSelected = val.equals(selectedValue);

            com.google.android.material.card.MaterialCardView card =
                    new com.google.android.material.card.MaterialCardView(this);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = Math.round(8 * d);
            card.setLayoutParams(cardLp);
            card.setRadius(14 * d);
            card.setCardElevation(0f);
            card.setStrokeWidth(Math.round((isSelected ? 1.5f : 1f) * d));
            card.setStrokeColor(isSelected ? emerald : strokeSoft);
            card.setCardBackgroundColor(isSelected ? emeraldBg : Color.WHITE);
            card.setClickable(true);
            card.setFocusable(true);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));

            if (dotColor != 0) {
                View dot = new View(this);
                int dotSize = Math.round(9 * d);
                LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dotSize, dotSize);
                dotLp.setMarginEnd(Math.round(10 * d));
                dot.setLayoutParams(dotLp);
                android.graphics.drawable.GradientDrawable dotBg = new android.graphics.drawable.GradientDrawable();
                dotBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                dotBg.setColor(dotColor);
                dot.setBackground(dotBg);
                row.addView(dot);
            }

            TextView tvLabel = new TextView(this);
            tvLabel.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvLabel.setText(lbl);
            tvLabel.setTextSize(14f);
            tvLabel.setTypeface(null, isSelected ? Typeface.BOLD : Typeface.NORMAL);
            tvLabel.setTextColor(isSelected ? emerald : Color.parseColor("#1E293B"));
            row.addView(tvLabel);

            TextView tvCount = new TextView(this);
            tvCount.setText(String.valueOf(count));
            tvCount.setTextSize(11.5f);
            tvCount.setTypeface(null, Typeface.BOLD);
            tvCount.setBackgroundResource(R.drawable.bg_chip);
            tvCount.setBackgroundTintList(ColorStateList.valueOf(
                    isSelected ? Color.WHITE : Color.parseColor("#F1F5F9")));
            tvCount.setTextColor(isSelected ? emerald : Color.parseColor("#64748B"));
            tvCount.setPadding(Math.round(8 * d), Math.round(2 * d), Math.round(8 * d), Math.round(2 * d));
            row.addView(tvCount);

            if (isSelected) {
                ImageView ivCheck = new ImageView(this);
                int checkSize = Math.round(18 * d);
                LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(checkSize, checkSize);
                checkLp.setMarginStart(Math.round(8 * d));
                ivCheck.setLayoutParams(checkLp);
                ivCheck.setImageResource(R.drawable.ic_check);
                ivCheck.setColorFilter(emerald);
                row.addView(ivCheck);
            }

            card.addView(row);
            card.setOnClickListener(v -> {
                dialog.dismiss();
                callback.onPicked(val, lbl);
            });
            container.addView(card);
        }

        dialog.show();
    }

    private void styleFilterButton(MaterialButton btn, boolean active) {
        if (active) {
            btn.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_green_bg)));
            btn.setTextColor(ContextCompat.getColor(this, R.color.tint_green));
            btn.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_green)));
        } else {
            btn.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.white)));
            btn.setTextColor(android.graphics.Color.parseColor("#0F172A"));
            btn.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.stroke_soft)));
        }
    }

    private void exportReportPdf() {
        List<JsonObject> rows = getFilteredApplications();
        if (rows.isEmpty()) {
            Toast.makeText(this, "No report data to export", Toast.LENGTH_SHORT).show();
            return;
        }

        final int pageWidth = 595;   // A4 width in pt
        final int pageHeight = 842;  // A4 height in pt
        final int margin = 32;
        final int contentWidth = pageWidth - margin * 2;

        PdfDocument pdf = new PdfDocument();
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(Color.parseColor("#E2E8F0"));
        linePaint.setStrokeWidth(1f);

        String companyName = SessionManager.get(this).getName();
        if (companyName == null || companyName.trim().isEmpty()) companyName = "Company";
        String generatedDate = java.time.LocalDate.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US));
        String fileStamp = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US));
        String fileName = "JobHub_Hiring_Report_" + fileStamp + ".pdf";

        int pageNumber = 1;
        PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create());
        Canvas canvas = page.getCanvas();

        // ── Emerald Header Banner ──
        bgPaint.setColor(Color.parseColor("#059669"));
        canvas.drawRoundRect(new RectF(margin, margin, pageWidth - margin, margin + 74), 12f, 12f, bgPaint);

        titlePaint.setColor(Color.WHITE);
        titlePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        titlePaint.setTextSize(18f);
        canvas.drawText("JobHub — Hiring Report", margin + 18, margin + 30, titlePaint);

        textPaint.setColor(Color.parseColor("#D1FAE5"));
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        textPaint.setTextSize(10.5f);
        canvas.drawText(companyName + "  •  Generated " + generatedDate, margin + 18, margin + 52, textPaint);

        // ── 4 Summary KPI Boxes ──
        float y = margin + 92;
        float kpiGap = 8f;
        float kpiW = (contentWidth - kpiGap * 3) / 4f;
        float kpiH = 54f;
        String[][] kpiItems = {
                {"APPLICATIONS", tvReportTotalApps.getText().toString(), "#0F172A"},
                {"SHORTLISTED", tvReportShortlisted.getText().toString(), "#4F46E5"},
                {"TOTAL HIRED", tvReportAccepted.getText().toString(), "#059669"},
                {"HIRE RATE", tvReportHireRate.getText().toString(), "#D97706"}
        };
        for (int i = 0; i < kpiItems.length; i++) {
            float x = margin + i * (kpiW + kpiGap);
            bgPaint.setColor(Color.parseColor("#F8FAFC"));
            canvas.drawRoundRect(new RectF(x, y, x + kpiW, y + kpiH), 8f, 8f, bgPaint);
            bgPaint.setStyle(Paint.Style.STROKE);
            bgPaint.setColor(Color.parseColor("#E2E8F0"));
            bgPaint.setStrokeWidth(1f);
            canvas.drawRoundRect(new RectF(x, y, x + kpiW, y + kpiH), 8f, 8f, bgPaint);
            bgPaint.setStyle(Paint.Style.FILL);

            textPaint.setColor(Color.parseColor("#64748B"));
            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            textPaint.setTextSize(8f);
            canvas.drawText(kpiItems[i][0], x + 10, y + 18, textPaint);

            titlePaint.setColor(Color.parseColor(kpiItems[i][2]));
            titlePaint.setTextSize(16f);
            canvas.drawText(kpiItems[i][1], x + 10, y + 40, titlePaint);
        }

        // ── Candidate Applications Table Header ──
        y += kpiH + 22;
        y = drawPdfTableHeader(canvas, margin, y, contentWidth, bgPaint, textPaint);

        final float rowH = 26f;
        for (int i = 0; i < rows.size(); i++) {
            if (y + rowH > pageHeight - 44) {
                drawPdfFooter(canvas, pageWidth, pageHeight, margin, pageNumber, textPaint);
                pdf.finishPage(page);
                pageNumber++;
                page = pdf.startPage(new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create());
                canvas = page.getCanvas();
                y = drawPdfTableHeader(canvas, margin, margin, contentWidth, bgPaint, textPaint);
            }

            if (i % 2 == 1) {
                bgPaint.setColor(Color.parseColor("#F8FAFC"));
                canvas.drawRect(margin, y, margin + contentWidth, y + rowH, bgPaint);
            }

            JsonObject app = rows.get(i);
            JsonObject student = Json.obj(app, "student_profile", "student");
            JsonObject user = student != null ? Json.obj(student, "user") : null;
            JsonObject post = Json.obj(app, "internship_post", "post");
            String name = user != null ? Json.str(user, "Candidate", "name") : Json.str(student, "Candidate", "name");
            String role = post != null ? Json.str(post, "Position", "title") : "Position";
            String major = student != null ? Json.str(student, "-", "major", "department") : "-";
            String statusRaw = Json.str(app, "pending", "status").toLowerCase(Locale.ROOT);
            String statusLabel = statusRaw.replace('_', ' ').toUpperCase(Locale.ROOT);
            String applied = formatAppliedDate(Json.str(app, "", "applied_at", "created_at"));

            float textY = y + 16.5f;
            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
            textPaint.setTextSize(9f);
            textPaint.setColor(Color.parseColor("#0F172A"));
            canvas.drawText(String.valueOf(i + 1), margin + 8, textY, textPaint);
            canvas.drawText(ellipsize(name, 19), margin + 28, textY, textPaint);
            textPaint.setColor(Color.parseColor("#334155"));
            canvas.drawText(ellipsize(role, 26), margin + 140, textY, textPaint);
            textPaint.setColor(Color.parseColor("#64748B"));
            canvas.drawText(ellipsize(major, 16), margin + 290, textY, textPaint);

            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            textPaint.setColor(pdfStatusColor(statusRaw));
            canvas.drawText(ellipsize(statusLabel, 13), margin + 390, textY, textPaint);

            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
            textPaint.setColor(Color.parseColor("#64748B"));
            canvas.drawText(applied, margin + 462, textY, textPaint);

            canvas.drawLine(margin, y + rowH, margin + contentWidth, y + rowH, linePaint);
            y += rowH;
        }

        drawPdfFooter(canvas, pageWidth, pageHeight, margin, pageNumber, textPaint);
        pdf.finishPage(page);

        try {
            Uri savedUri = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                savedUri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (savedUri == null) throw new java.io.IOException("Could not create file in Downloads");
                try (java.io.OutputStream out = getContentResolver().openOutputStream(savedUri)) {
                    if (out == null) throw new java.io.IOException("Could not open output stream");
                    pdf.writeTo(out);
                }
            } else {
                java.io.File dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (dir != null && !dir.exists()) dir.mkdirs();
                java.io.File file = new java.io.File(dir, fileName);
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
                    pdf.writeTo(out);
                }
                Toast.makeText(this, "Saved PDF: " + file.getName(), Toast.LENGTH_LONG).show();
            }

            if (savedUri != null) {
                final Uri openUri = savedUri;
                com.google.android.material.snackbar.Snackbar
                        .make(findViewById(R.id.main), "Saved " + fileName + " to Downloads",
                                com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                        .setAction("Open", v -> {
                            Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                            viewIntent.setDataAndType(openUri, "application/pdf");
                            viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            try {
                                startActivity(Intent.createChooser(viewIntent, "Open PDF Report"));
                            } catch (Exception e) {
                                Toast.makeText(this, "No PDF viewer app installed", Toast.LENGTH_SHORT).show();
                            }
                        })
                        .show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Failed to export PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        } finally {
            pdf.close();
        }
    }

    private static float drawPdfTableHeader(Canvas canvas, int margin, float y, int contentWidth,
                                            Paint bgPaint, Paint textPaint) {
        float headerH = 26f;
        bgPaint.setColor(Color.parseColor("#ECFDF5"));
        canvas.drawRoundRect(new RectF(margin, y, margin + contentWidth, y + headerH), 6f, 6f, bgPaint);

        textPaint.setColor(Color.parseColor("#059669"));
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        textPaint.setTextSize(8.5f);
        float textY = y + 16.5f;
        canvas.drawText("#", margin + 8, textY, textPaint);
        canvas.drawText("CANDIDATE", margin + 28, textY, textPaint);
        canvas.drawText("JOB ROLE", margin + 140, textY, textPaint);
        canvas.drawText("MAJOR", margin + 290, textY, textPaint);
        canvas.drawText("STATUS", margin + 390, textY, textPaint);
        canvas.drawText("APPLIED", margin + 462, textY, textPaint);
        return y + headerH + 2;
    }

    private static void drawPdfFooter(Canvas canvas, int pageWidth, int pageHeight,
                                      int margin, int pageNumber, Paint textPaint) {
        textPaint.setColor(Color.parseColor("#94A3B8"));
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        textPaint.setTextSize(8.5f);
        canvas.drawText("Generated by JobHub", margin, pageHeight - 18, textPaint);
        String pageLbl = "Page " + pageNumber;
        float w = textPaint.measureText(pageLbl);
        canvas.drawText(pageLbl, pageWidth - margin - w, pageHeight - 18, textPaint);
    }

    private static int pdfStatusColor(String status) {
        if ("accepted".equals(status)) return Color.parseColor("#059669");
        if ("rejected".equals(status) || "declined".equals(status)) return Color.parseColor("#DC2626");
        if ("shortlisted".equals(status) || "interviewed".equals(status)) return Color.parseColor("#4F46E5");
        if ("withdrawn".equals(status)) return Color.parseColor("#64748B");
        return Color.parseColor("#D97706");
    }

    private static String ellipsize(String s, int maxChars) {
        if (s == null) return "";
        if (s.length() <= maxChars) return s;
        return s.substring(0, Math.max(0, maxChars - 1)) + "…";
    }

    private List<JsonObject> getFilteredApplications() {
        List<JsonObject> filtered = new ArrayList<>();
        String q = searchQuery.toLowerCase(Locale.ROOT);

        for (JsonObject app : allReportApplications) {
            String st = Json.str(app, "pending", "status").toLowerCase(Locale.ROOT);
            if (selectedStatus != null && !st.equals(selectedStatus)) {
                continue;
            }

            JsonObject student = Json.obj(app, "student_profile", "student");
            JsonObject user = student != null ? Json.obj(student, "user") : null;
            String name = user != null ? Json.str(user, "", "name") : Json.str(student, "", "name");
            JsonObject post = Json.obj(app, "internship_post", "post");
            String role = post != null ? Json.str(post, "", "title") : "";

            if (!q.isEmpty()) {
                if (!name.toLowerCase(Locale.ROOT).contains(q) && !role.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
            }
            filtered.add(app);
        }
        return filtered;
    }

    private void renderReportItems() {
        containerReportItems.removeAllViews();
        List<JsonObject> filtered = getFilteredApplications();

        if (filtered.isEmpty()) {
            if (emptyContainer != null) emptyContainer.setVisibility(View.VISIBLE);
        } else {
            if (emptyContainer != null) emptyContainer.setVisibility(View.GONE);
            for (JsonObject app : filtered) {
                addReportRow(app);
            }
        }
    }

    private void addReportRow(JsonObject app) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_company_report_row, containerReportItems, false);

        JsonObject student = Json.obj(app, "student_profile", "student");
        JsonObject user = student != null ? Json.obj(student, "user") : null;
        JsonObject post = Json.obj(app, "internship_post", "post");

        String name = user != null ? Json.str(user, null, "name") : null;
        if (name == null) name = Json.str(student, null, "full_name", "name");
        if (name == null) name = "Candidate";

        String role = post != null ? Json.str(post, "Position", "title") : "Position";
        String major = student != null ? Json.str(student, null, "major", "department") : null;
        String cohort = student != null ? Json.str(student, null, "cohort_year") : null;
        String meta = (major != null && !major.isEmpty())
                ? major
                : (cohort != null && !cohort.isEmpty() ? "Cohort " + cohort : "");
        String status = Json.str(app, "pending", "status");
        String appliedAt = Json.str(app, "Recently", "applied_at", "created_at");

        TextView tvInitials = row.findViewById(R.id.tvReportInitials);
        ImageView ivAvatar = row.findViewById(R.id.ivReportAvatar);
        TextView tvName = row.findViewById(R.id.tvReportCandidateName);
        TextView tvRoleAndUni = row.findViewById(R.id.tvReportRoleAndUni);
        TextView tvDate = row.findViewById(R.id.tvReportAppliedDate);
        TextView tvStatusBadge = row.findViewById(R.id.tvReportStatusBadge);

        tvName.setText(name);
        tvInitials.setText(initials(name));
        AvatarLoader.bind(AvatarLoader.extractUrl(user, student), ivAvatar, tvInitials);

        tvRoleAndUni.setText(meta.isEmpty() ? role : role + " • " + meta);
        tvDate.setText("Applied " + formatAppliedDate(appliedAt));

        applyStatusBadge(tvStatusBadge, status);

        int studentId = student != null ? Json.integer(student, 0, "id", "user_id") : Json.integer(app, 0, "student_id");
        final int finalStudentId = studentId;
        final String finalName = name;
        row.setOnClickListener(v -> {
            if (finalStudentId > 0) {
                CompanyStudentProfileActivity.launch(this, finalStudentId, finalName);
            }
        });

        containerReportItems.addView(row);
    }

    private static String formatAppliedDate(String raw) {
        if (raw == null || raw.length() < 10) return raw != null ? raw : "Recently";
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(raw.substring(0, 10));
            return d.format(java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US));
        } catch (Exception e) {
            return raw.substring(0, 10);
        }
    }

    private void applyStatusBadge(TextView tv, String status) {
        String s = status == null ? "pending" : status.toLowerCase(Locale.ROOT);
        tv.setText(s.replace('_', ' ').toUpperCase(Locale.ROOT));
        if ("accepted".equals(s)) {
            tv.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_green_bg)));
            tv.setTextColor(ContextCompat.getColor(this, R.color.tint_green));
        } else if ("rejected".equals(s) || "declined".equals(s)) {
            tv.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_red_bg)));
            tv.setTextColor(ContextCompat.getColor(this, R.color.tint_red));
        } else if ("offered".equals(s) || "shortlisted".equals(s) || "interviewed".equals(s)) {
            if ("offered".equals(s)) {
                tv.setText("OFFER SENT");
            }
            tv.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_indigo_bg)));
            tv.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
        } else if ("withdrawn".equals(s)) {
            tv.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.parseColor("#F1F5F9")));
            tv.setTextColor(android.graphics.Color.parseColor("#64748B"));
        } else {
            tv.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_amber_bg)));
            tv.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
        }
    }

    private static String initials(String name) {
        if (name == null || name.isEmpty()) return "ST";
        String[] parts = name.trim().split("\\s+");
        if (parts.length > 1) {
            return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase(Locale.ROOT);
        }
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
    }
}

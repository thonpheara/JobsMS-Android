package com.example.internshipms;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ApplicationDetailActivity extends AppCompatActivity {

    public static final String EXTRA_APP_ID = "extra_app_id";
    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_COMPANY = "extra_company";
    public static final String EXTRA_STATUS = "extra_status";

    private enum StepState {
        COMPLETED, CURRENT, PENDING, FAILED
    }

    private Call<JsonObject> detailCall;
    private Call<ResponseBody> resumeCall;
    private int currentAppId;
    private String currentTitle = "Internship Position";
    private String currentCompany = "Company";

    public static void launch(Context context, String title, String company, String status) {
        launch(context, 0, title, company, status);
    }

    public static void launch(Context context, int appId, String title, String company, String status) {
        Intent intent = new Intent(context, ApplicationDetailActivity.class);
        intent.putExtra(EXTRA_APP_ID, appId);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_COMPANY, company);
        intent.putExtra(EXTRA_STATUS, status);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_application_detail);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        Intent intent = getIntent();
        currentAppId = intent != null ? intent.getIntExtra(EXTRA_APP_ID, 0) : 0;
        currentTitle = getOrDefault(intent, EXTRA_TITLE, "Internship Position");
        currentCompany = getOrDefault(intent, EXTRA_COMPANY, "Company");
        String status = getOrDefault(intent, EXTRA_STATUS, "Pending");

        renderHeader(currentTitle, currentCompany, status, null, null, currentAppId);
        renderTimeline(status, null, null, null, null, false);
        updateWithdrawButton(status);

        View btnMsg = findViewById(R.id.btnMessageRecruiter);
        if (btnMsg != null) {
            btnMsg.setOnClickListener(v ->
                    ChatActivity.launchFromApplication(this, currentAppId, currentCompany, currentTitle));
        }

        com.example.internshipms.view.PullRefreshScrollView scrollRefresh =
                findViewById(R.id.scrollRefresh);
        if (scrollRefresh != null) {
            scrollRefresh.setOnRefreshListener(() -> {
                if (currentAppId > 0) fetchApplication(currentAppId);
                else scrollRefresh.setRefreshing(false);
            });
        }

        if (currentAppId > 0) {
            fetchApplication(currentAppId);
        }
    }

    private void fetchApplication(int appId) {
        com.example.internshipms.view.PullRefreshScrollView sr = findViewById(R.id.scrollRefresh);
        if (sr != null) sr.setRefreshing(true);
        StudentRepository repo = new StudentRepository(this);
        detailCall = repo.showApplication(appId, new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (sr != null) sr.setRefreshing(false);
                JsonObject app = Json.data(body);
                JsonObject post = Json.obj(app, "internship_post", "post");
                currentTitle = Json.str(post, currentTitle, "title");
                currentCompany = StudentDashboardActivity.companyName(post, app);
                int compId = StudentDashboardActivity.companyId(post, app);
                int postId = Json.integer(post, Json.integer(app, 0, "internship_post_id", "post_id"), "id");
                String statusRaw = Json.str(app, "pending", "status").toLowerCase(Locale.ROOT);
                String statusLabel = StudentDashboardActivity.statusLabel(statusRaw);
                String appliedAt = formatOptionalDate(Json.str(app, null, "applied_at", "created_at"));
                String reviewedAt = formatOptionalDate(Json.str(app, null, "reviewed_at"));
                String updatedAt = formatOptionalDate(Json.str(app, null, "updated_at"));
                JsonObject interview = StudentApplicationsActivity.extractInterview(app);
                String interviewAt = interview != null
                        ? formatOptionalDate(Json.str(interview, null, "scheduled_at", "interview_date", "date"))
                        : null;
                boolean hasInterview = interview != null
                        || Json.str(app, null, "interview_scheduled_at", "interview_date") != null;
                String resumePath = Json.str(app, null, "custom_resume_path", "resume_path");
                String coverLetter = Json.str(app, "", "cover_letter", "statement_of_intent");
                String feedback = Json.str(app, "", "company_notes", "feedback", "notes");

                renderHeader(currentTitle, currentCompany, statusLabel, resumePath, appliedAt, appId);
                if (compId > 0) {
                    String compLoc = Json.str(post, "Cambodia", "location");
                    findViewById(R.id.tvCompany).setOnClickListener(v ->
                            StudentCompanyProfileActivity.launch(ApplicationDetailActivity.this,
                                    compId, currentCompany, compLoc));
                }
                View tvViewJob = findViewById(R.id.tvViewJob);
                if (postId > 0 && post != null) {
                    View.OnClickListener openPost = v ->
                            InternshipDetailActivity.launch(ApplicationDetailActivity.this,
                                    postId, currentTitle, currentCompany,
                                    Json.str(post, "Cambodia", "location"),
                                    StudentDashboardActivity.formatTypeOrCategory(post),
                                    StudentDashboardActivity.formatPostBadge(post),
                                    StudentDashboardActivity.formatDeadlineDate(Json.str(post, "—", "deadline")),
                                    Json.str(post, "", "description"),
                                    Json.str(post, "", "requirements"),
                                    true, false, compId);
                    findViewById(R.id.tvTitle).setOnClickListener(openPost);
                    if (tvViewJob != null) {
                        tvViewJob.setVisibility(View.VISIBLE);
                        tvViewJob.setOnClickListener(openPost);
                    }
                } else if (tvViewJob != null) {
                    tvViewJob.setVisibility(View.GONE);
                }
                String logoUrl = com.example.internshipms.network.AvatarLoader
                        .extractCompanyLogo(post, app, currentCompany);
                com.example.internshipms.network.AvatarLoader.bind(
                        logoUrl,
                        findViewById(R.id.ivCompanyLogo),
                        findViewById(R.id.tvInitials));
                renderOfferCard(app, post, statusRaw);
                renderInterviewCard(app);
                renderCoverAndFeedback(coverLetter, feedback);
                renderTimeline(statusLabel, appliedAt, reviewedAt, interviewAt, updatedAt, hasInterview);
                updateWithdrawButton(statusRaw);
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (sr != null) sr.setRefreshing(false);
                Toast.makeText(ApplicationDetailActivity.this,
                        error.message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateWithdrawButton(String status) {
        MaterialButton btn = findViewById(R.id.btnSubmitUpdates);
        MaterialButton btnMsg = findViewById(R.id.btnMessageRecruiter);
        if (btn == null) return;
        String lower = status == null ? "" : status.replace("•", "").trim().toLowerCase(Locale.ROOT);
        if ("pending".equals(lower) || "applied".equals(lower)) {
            btn.setVisibility(View.VISIBLE);
            btn.setText("Withdraw");
            btn.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_red_bg)));
            btn.setTextColor(ContextCompat.getColor(this, R.color.tint_red));
            btn.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_red)));
            btn.setOnClickListener(v -> confirmWithdraw());
            if (btnMsg != null) btnMsg.setText("Message");
        } else {
            btn.setVisibility(View.GONE);
            if (btnMsg != null) btnMsg.setText("Message Recruiter");
        }
    }

    private void confirmWithdraw() {
        if (currentAppId <= 0) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle("Withdraw Application?")
                .setMessage("Are you sure you want to withdraw your application for \""
                        + currentTitle + "\" at " + currentCompany + "?")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Withdraw", (d, w) ->
                        new StudentRepository(this).withdrawApplication(currentAppId,
                                new StudentRepository.JsonResult() {
                                    @Override
                                    public void onSuccess(@NonNull JsonObject body) {
                                        Toast.makeText(ApplicationDetailActivity.this,
                                                "Application withdrawn successfully.",
                                                Toast.LENGTH_SHORT).show();
                                        fetchApplication(currentAppId);
                                    }

                                    @Override
                                    public void onError(@NonNull ApiError error) {
                                        Toast.makeText(ApplicationDetailActivity.this,
                                                error.message, Toast.LENGTH_LONG).show();
                                    }
                                }))
                .show();
    }

    private void renderOfferCard(JsonObject app, @Nullable JsonObject post, String statusRaw) {
        View card = findViewById(R.id.cardJobOffer);
        if (card == null) return;

        boolean isOffered = "offered".equals(statusRaw);
        boolean isDeclined = "declined".equals(statusRaw);
        boolean hasOfferSent = Json.str(app, null, "offer_sent_at") != null
                || Json.str(app, null, "offer_start_date") != null
                || Json.str(app, null, "offer_salary") != null;

        if (!isOffered && !isDeclined && !("accepted".equals(statusRaw) && hasOfferSent)) {
            card.setVisibility(View.GONE);
            return;
        }

        card.setVisibility(View.VISIBLE);
        TextView tvBadge = findViewById(R.id.tvOfferBadge);
        TextView tvSalary = findViewById(R.id.tvOfferSalary);
        TextView tvStart = findViewById(R.id.tvOfferStartDate);
        TextView tvExpiry = findViewById(R.id.tvOfferExpiry);
        TextView tvNotes = findViewById(R.id.tvOfferNotes);
        TextView tvDeclineReason = findViewById(R.id.tvOfferDeclineReason);
        View rowActions = findViewById(R.id.rowOfferActions);
        MaterialButton btnAccept = findViewById(R.id.btnAcceptOffer);
        MaterialButton btnDecline = findViewById(R.id.btnDeclineOffer);

        int primaryGreen = MaterialColors.getColor(card, androidx.appcompat.R.attr.colorPrimary);
        if ("accepted".equals(statusRaw)) {
            tvBadge.setText("Accepted ✓");
            tvBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_green_bg)));
            tvBadge.setTextColor(primaryGreen);
        } else if (isDeclined) {
            tvBadge.setText("Declined");
            tvBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_red_bg)));
            tvBadge.setTextColor(ContextCompat.getColor(this, R.color.tint_red));
        } else {
            tvBadge.setText("Response Needed");
            tvBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.tint_indigo_bg)));
            tvBadge.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
        }

        String salaryRaw = Json.str(app, null, "offer_salary");
        if (salaryRaw != null && !salaryRaw.isEmpty()) {
            try {
                double val = Double.parseDouble(salaryRaw);
                tvSalary.setText(val > 0 ? "$" + Math.round(val) + "/mo" : "Unpaid / Experience");
            } catch (Exception e) {
                tvSalary.setText("$" + salaryRaw + "/mo");
            }
        } else if (post != null) {
            tvSalary.setText(Json.str(post, "As discussed", "compensation_display"));
        } else {
            tvSalary.setText("As discussed");
        }

        String startFormatted = formatOptionalDate(Json.str(app, null, "offer_start_date"));
        tvStart.setText(startFormatted != null ? startFormatted : "To be coordinated");

        String expiryFormatted = formatOptionalDate(Json.str(app, null, "offer_expires_at"));
        if (expiryFormatted != null && isOffered) {
            tvExpiry.setVisibility(View.VISIBLE);
            tvExpiry.setText("⏳ Respond by " + expiryFormatted);
        } else {
            tvExpiry.setVisibility(View.GONE);
        }

        String notes = Json.str(app, null, "offer_notes");
        if (notes != null && !notes.trim().isEmpty()) {
            tvNotes.setVisibility(View.VISIBLE);
            tvNotes.setText("Terms: " + notes.trim());
        } else {
            tvNotes.setVisibility(View.GONE);
        }

        String declineReason = Json.str(app, null, "offer_decline_reason");
        if (isDeclined && declineReason != null && !declineReason.trim().isEmpty()) {
            tvDeclineReason.setVisibility(View.VISIBLE);
            tvDeclineReason.setText("Your decline reason: \"" + declineReason.trim() + "\"");
        } else {
            tvDeclineReason.setVisibility(View.GONE);
        }

        if (rowActions != null) {
            rowActions.setVisibility(isOffered ? View.VISIBLE : View.GONE);
        }
        if (isOffered && btnAccept != null && btnDecline != null) {
            btnAccept.setEnabled(true);
            btnAccept.setText("Accept Offer ✓");
            btnDecline.setEnabled(true);
            btnDecline.setText("Decline");
            btnAccept.setOnClickListener(v -> confirmAcceptOffer(btnAccept, btnDecline));
            btnDecline.setOnClickListener(v -> promptDeclineOffer(btnAccept, btnDecline));
        }
    }

    private void confirmAcceptOffer(MaterialButton btnAccept, MaterialButton btnDecline) {
        if (currentAppId <= 0) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle("Accept Job Offer?")
                .setMessage("Confirm that you accept the job offer for \"" + currentTitle + "\" at " + currentCompany + "?")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Accept Offer", (d, w) -> {
                    btnAccept.setEnabled(false);
                    btnDecline.setEnabled(false);
                    btnAccept.setText("Accepting...");
                    new StudentRepository(this).acceptOffer(currentAppId, new StudentRepository.JsonResult() {
                        @Override
                        public void onSuccess(@NonNull JsonObject body) {
                            Toast.makeText(ApplicationDetailActivity.this,
                                    "Job offer accepted! 🎉", Toast.LENGTH_SHORT).show();
                            fetchApplication(currentAppId);
                        }

                        @Override
                        public void onError(@NonNull ApiError error) {
                            btnAccept.setEnabled(true);
                            btnDecline.setEnabled(true);
                            btnAccept.setText("Accept Offer ✓");
                            Toast.makeText(ApplicationDetailActivity.this, error.message, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .show();
    }

    private void promptDeclineOffer(MaterialButton btnAccept, MaterialButton btnDecline) {
        if (currentAppId <= 0) return;
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);
        EditText etReason = new EditText(this);
        etReason.setHint("Reason for declining (optional)...");
        etReason.setMinLines(2);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, (int) (8 * density), pad, 0);
        container.addView(etReason);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Decline Job Offer?")
                .setMessage("Declining will release your slot for \"" + currentTitle + "\" at " + currentCompany + ".")
                .setView(container)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Confirm Decline", (d, w) -> {
                    String reason = etReason.getText() == null ? "" : etReason.getText().toString().trim();
                    btnAccept.setEnabled(false);
                    btnDecline.setEnabled(false);
                    btnDecline.setText("Declining...");
                    new StudentRepository(this).declineOffer(currentAppId, reason, new StudentRepository.JsonResult() {
                        @Override
                        public void onSuccess(@NonNull JsonObject body) {
                            Toast.makeText(ApplicationDetailActivity.this,
                                    "Job offer declined.", Toast.LENGTH_SHORT).show();
                            fetchApplication(currentAppId);
                        }

                        @Override
                        public void onError(@NonNull ApiError error) {
                            btnAccept.setEnabled(true);
                            btnDecline.setEnabled(true);
                            btnDecline.setText("Decline");
                            Toast.makeText(ApplicationDetailActivity.this, error.message, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .show();
    }

    private void renderInterviewCard(JsonObject app) {
        View card = findViewById(R.id.cardInterview);
        if (card == null) return;

        JsonObject interview = StudentApplicationsActivity.extractInterview(app);
        String appStatus = Json.str(app, "pending", "status").toLowerCase(Locale.ROOT);
        boolean statusHasInterview = "interview".equals(appStatus)
                || "interviewed".equals(appStatus)
                || "interviewing".equals(appStatus)
                || "interview_scheduled".equals(appStatus);

        if (interview == null && !statusHasInterview) {
            card.setVisibility(View.GONE);
            return;
        }

        card.setVisibility(View.VISIBLE);
        JsonObject post = Json.obj(app, "internship_post", "post");
        String postLoc = Json.str(post, "To be announced by recruiter", "location");

        int interviewId = interview != null ? Json.integer(interview, 0, "id") : 0;
        String schedRaw = interview != null
                ? Json.str(interview, null, "scheduled_at", "interview_date", "date")
                : Json.str(app, null, "interview_scheduled_at", "interview_date", "reviewed_at");
        String modeRaw = interview != null
                ? Json.str(interview, "In-Person Office", "type", "mode", "format")
                : "In-Person Office";
        String schedFormatted = schedRaw != null
                ? StudentDashboardActivity.formatDateTime(schedRaw)
                + " • " + StudentApplicationsActivity.formatInterviewMode(modeRaw)
                : "Scheduled by Host Company • " + StudentApplicationsActivity.formatInterviewMode(modeRaw);
        String locationOrLink = interview != null
                ? Json.str(interview, postLoc, "location", "meeting_link", "venue")
                : postLoc;
        String notes = interview != null
                ? Json.str(interview, null, "notes", "instructions")
                : Json.str(app, null, "company_notes");
        String rescheduleReason = interview != null
                ? Json.str(interview, null, "reschedule_reason")
                : null;
        String status = interview != null
                ? Json.str(interview, "scheduled", "status").toLowerCase(Locale.ROOT)
                : "scheduled";
        boolean confirmed = interview != null
                && interview.has("confirmed_by_student")
                && !interview.get("confirmed_by_student").isJsonNull()
                && interview.get("confirmed_by_student").getAsBoolean();

        TextView tvStatus = findViewById(R.id.tvInterviewStatus);
        int primaryGreen = MaterialColors.getColor(card, androidx.appcompat.R.attr.colorPrimary);
        if (confirmed || "confirmed".equals(status)) {
            tvStatus.setText("Confirmed ✓");
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_green_bg)));
            tvStatus.setTextColor(primaryGreen);
        } else if ("completed".equals(status)) {
            tvStatus.setText("Completed ✓");
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_green_bg)));
            tvStatus.setTextColor(primaryGreen);
        } else if ("cancelled".equals(status)) {
            tvStatus.setText("Cancelled");
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_red_bg)));
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_red));
        } else if ("reschedule_requested".equals(status)) {
            tvStatus.setText("Reschedule Requested ↺");
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_amber_bg)));
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
        } else {
            tvStatus.setText("Action Required");
            tvStatus.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_indigo_bg)));
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
        }

        ((TextView) findViewById(R.id.tvInterviewDate)).setText("📅 " + schedFormatted);
        ((TextView) findViewById(R.id.tvInterviewLocation)).setText("📍 Location: " + locationOrLink);

        TextView tvNotes = findViewById(R.id.tvInterviewNotes);
        StringBuilder notesDisplay = new StringBuilder();
        if (notes != null && !notes.isEmpty()) {
            notesDisplay.append("Notes: \"").append(notes).append("\"");
        }
        if (rescheduleReason != null && !rescheduleReason.isEmpty()) {
            if (notesDisplay.length() > 0) notesDisplay.append("\n");
            notesDisplay.append("Reschedule Request: \"").append(rescheduleReason).append("\"");
        }
        if (notesDisplay.length() > 0) {
            tvNotes.setVisibility(View.VISIBLE);
            tvNotes.setText(notesDisplay.toString());
        } else {
            tvNotes.setVisibility(View.GONE);
        }

        View rowActions = findViewById(R.id.rowInterviewActions);
        MaterialButton btnConfirm = findViewById(R.id.btnConfirmInterview);
        MaterialButton btnReschedule = findViewById(R.id.btnRescheduleInterview);

        boolean canAct = interviewId > 0 || currentAppId > 0;
        boolean isClosedState = confirmed
                || "confirmed".equals(status)
                || "completed".equals(status)
                || "cancelled".equals(status);

        if (rowActions != null) {
            rowActions.setVisibility(isClosedState ? View.GONE : View.VISIBLE);
        }

        if (!isClosedState) {
            btnConfirm.setText("✓ Confirm");
            btnConfirm.setEnabled(canAct);
            btnConfirm.setBackgroundTintList(ColorStateList.valueOf(primaryGreen));
            btnConfirm.setTextColor(Color.WHITE);
            btnConfirm.setOnClickListener(v -> confirmInterviewAttendance(interviewId));

            if ("reschedule_requested".equals(status)) {
                btnReschedule.setText("Requested ↺");
                btnReschedule.setEnabled(false);
                btnReschedule.setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.tint_amber_bg)));
                btnReschedule.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
                btnReschedule.setStrokeColor(ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.tint_amber_bg)));
            } else {
                btnReschedule.setText("↺ Reschedule");
                btnReschedule.setEnabled(canAct);
                btnReschedule.setBackgroundTintList(ColorStateList.valueOf(Color.WHITE));
                btnReschedule.setTextColor(Color.parseColor("#334155"));
                btnReschedule.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#CBD5E1")));
                btnReschedule.setOnClickListener(v -> promptRescheduleInterview(interviewId));
            }
        }

        View btnJoinCall = findViewById(R.id.btnJoinCall);
        if (btnJoinCall != null) {
            boolean isUrl = locationOrLink != null
                    && (locationOrLink.startsWith("http://") || locationOrLink.startsWith("https://"));
            btnJoinCall.setVisibility(isUrl ? View.VISIBLE : View.GONE);
            if (isUrl) {
                btnJoinCall.setOnClickListener(v -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                android.net.Uri.parse(locationOrLink)));
                    } catch (Exception ignored) {
                    }
                });
            }
        }
    }

    private void confirmInterviewAttendance(int interviewId) {
        showConfirmDialog(this, interviewId, currentAppId, findViewById(R.id.btnConfirmInterview), () -> {
            if (currentAppId > 0) fetchApplication(currentAppId);
        });
    }

    public static void showConfirmDialog(@NonNull Context context,
                                         int interviewId,
                                         @Nullable MaterialButton btnConfirm,
                                         @Nullable Runnable onSuccess) {
        showConfirmDialog(context, interviewId, 0, btnConfirm, onSuccess);
    }

    /**
     * Prompts the student to confirm interview attendance, shows loading state
     * on the button while submitting, and invokes {@code onSuccess} afterward.
     */
    public static void showConfirmDialog(@NonNull Context context,
                                         int interviewId,
                                         int applicationId,
                                         @Nullable MaterialButton btnConfirm,
                                         @Nullable Runnable onSuccess) {
        if (interviewId <= 0 && applicationId <= 0) return;
        new MaterialAlertDialogBuilder(context)
                .setTitle("Confirm Interview Attendance?")
                .setMessage("Are you sure you want to confirm that you will attend this interview session?")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("✓ Confirm", (d, w) -> {
                    if (btnConfirm != null) {
                        btnConfirm.setEnabled(false);
                        btnConfirm.setText("Confirming...");
                    }
                    StudentRepository repo = new StudentRepository(context);
                    StudentRepository.JsonResult callback = new StudentRepository.JsonResult() {
                        @Override
                        public void onSuccess(@NonNull JsonObject body) {
                            Toast.makeText(context,
                                    "Interview attendance confirmed ✓",
                                    Toast.LENGTH_SHORT).show();
                            if (onSuccess != null) onSuccess.run();
                        }

                        @Override
                        public void onError(@NonNull ApiError error) {
                            if (btnConfirm != null) {
                                btnConfirm.setEnabled(true);
                                btnConfirm.setText("✓ Confirm");
                            }
                            Toast.makeText(context,
                                    error.message, Toast.LENGTH_LONG).show();
                        }
                    };
                    if (interviewId > 0) {
                        repo.confirmInterview(interviewId, callback);
                    } else {
                        repo.confirmApplicationInterview(applicationId, callback);
                    }
                })
                .show();
    }

    private void promptRescheduleInterview(int interviewId) {
        showRescheduleSheet(this, interviewId, currentAppId, () -> {
            if (currentAppId > 0) fetchApplication(currentAppId);
        });
    }

    public static void showRescheduleSheet(@NonNull Context context,
                                           int interviewId,
                                           @Nullable Runnable onSuccess) {
        showRescheduleSheet(context, interviewId, 0, onSuccess);
    }

    /**
     * Displays the shared Reschedule Interview bottom sheet with quick reasons,
     * date/time picker, and live API submission.
     */
    public static void showRescheduleSheet(@NonNull Context context,
                                           int interviewId,
                                           int applicationId,
                                           @Nullable Runnable onSuccess) {
        if (interviewId <= 0 && applicationId <= 0) return;

        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_reschedule_interview, null);
        sheet.setContentView(view);
        View sheetContainer = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheetContainer != null) {
            sheetContainer.setBackgroundColor(Color.TRANSPARENT);
        }

        com.google.android.material.chip.ChipGroup chipGroup = view.findViewById(R.id.chipGroupRescheduleReasons);
        com.google.android.material.textfield.TextInputLayout tilReason = view.findViewById(R.id.tilRescheduleReason);
        com.google.android.material.textfield.TextInputEditText etReason = view.findViewById(R.id.etRescheduleReason);
        MaterialButton btnPickDateTime = view.findViewById(R.id.btnPickRescheduleDateTime);
        MaterialButton btnClearDateTime = view.findViewById(R.id.btnClearRescheduleDateTime);
        View btnCancel = view.findViewById(R.id.btnCancelReschedule);
        MaterialButton btnSubmit = view.findViewById(R.id.btnSubmitReschedule);
        View btnClose = view.findViewById(R.id.btnCloseReschedule);
        if (btnClose != null) {
            btnClose.setOnClickListener(v -> sheet.dismiss());
        }

        java.util.List<String> presets = java.util.Arrays.asList(
                "Class / Exam Conflict", "Schedule Overlap", "Personal Reason");

        Runnable refreshChipStyles = () -> {
            for (int i = 0; i < chipGroup.getChildCount(); i++) {
                View child = chipGroup.getChildAt(i);
                if (child instanceof com.google.android.material.chip.Chip) {
                    com.google.android.material.chip.Chip chip = (com.google.android.material.chip.Chip) child;
                    boolean checked = chip.isChecked();
                    chip.setChipBackgroundColor(ColorStateList.valueOf(
                            Color.parseColor(checked ? "#ECFDF5" : "#F8FAFC")));
                    chip.setChipStrokeColor(ColorStateList.valueOf(
                            Color.parseColor(checked ? "#10B981" : "#E2E8F0")));
                    chip.setTextColor(Color.parseColor(checked ? "#059669" : "#334155"));
                }
            }
        };
        refreshChipStyles.run();

        for (int i = 0; i < chipGroup.getChildCount(); i++) {
            View child = chipGroup.getChildAt(i);
            if (child instanceof com.google.android.material.chip.Chip) {
                com.google.android.material.chip.Chip chip = (com.google.android.material.chip.Chip) child;
                chip.setOnClickListener(v -> {
                    refreshChipStyles.run();
                    tilReason.setError(null);
                    String label = chip.getText() == null ? "" : chip.getText().toString();
                    String current = etReason.getText() == null ? "" : etReason.getText().toString().trim();
                    if (chip.isChecked() && (current.isEmpty() || presets.contains(current))) {
                        etReason.setText(label);
                        etReason.setSelection(label.length());
                    } else if (!chip.isChecked() && current.equals(label)) {
                        etReason.setText("");
                    }
                });
            }
        }

        etReason.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (tilReason.getError() != null) tilReason.setError(null);
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        final String[] pickedSlot = {""};
        final java.time.LocalDate[] lastPickedDate = {java.time.LocalDate.now()};
        final int[] lastPickedHour = {9};
        final int[] lastPickedMinute = {0};

        btnPickDateTime.setOnClickListener(v -> {
            if (!(context instanceof androidx.fragment.app.FragmentActivity)) return;
            androidx.fragment.app.FragmentManager fm =
                    ((androidx.fragment.app.FragmentActivity) context).getSupportFragmentManager();

            long initialMillis = lastPickedDate[0]
                    .atStartOfDay(java.time.ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli();
            com.google.android.material.datepicker.CalendarConstraints constraints =
                    new com.google.android.material.datepicker.CalendarConstraints.Builder()
                            .setValidator(com.google.android.material.datepicker.DateValidatorPointForward.now())
                            .build();

            com.google.android.material.datepicker.MaterialDatePicker<Long> datePicker =
                    com.google.android.material.datepicker.MaterialDatePicker.Builder.datePicker()
                            .setTitleText("Select Preferred Date")
                            .setSelection(initialMillis)
                            .setCalendarConstraints(constraints)
                            .build();

            datePicker.addOnPositiveButtonClickListener(selection -> {
                if (selection == null) return;
                java.time.LocalDate chosenDate = java.time.Instant.ofEpochMilli(selection)
                        .atZone(java.time.ZoneOffset.UTC)
                        .toLocalDate();
                lastPickedDate[0] = chosenDate;

                com.google.android.material.timepicker.MaterialTimePicker timePicker =
                        new com.google.android.material.timepicker.MaterialTimePicker.Builder()
                                .setTimeFormat(com.google.android.material.timepicker.TimeFormat.CLOCK_12H)
                                .setHour(lastPickedHour[0])
                                .setMinute(lastPickedMinute[0])
                                .setTitleText("Select Preferred Time")
                                .build();

                timePicker.addOnPositiveButtonClickListener(tv -> {
                    lastPickedHour[0] = timePicker.getHour();
                    lastPickedMinute[0] = timePicker.getMinute();
                    java.time.LocalDateTime dt = java.time.LocalDateTime.of(
                            chosenDate, java.time.LocalTime.of(lastPickedHour[0], lastPickedMinute[0]));
                    String formatted = dt.format(
                            java.time.format.DateTimeFormatter.ofPattern("EEE, MMM dd, yyyy 'at' h:mm a", Locale.US));
                    pickedSlot[0] = formatted;
                    tilReason.setError(null);
                    btnPickDateTime.setText("Preferred: " + formatted);
                    btnPickDateTime.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#ECFDF5")));
                    btnPickDateTime.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#10B981")));
                    btnPickDateTime.setTextColor(Color.parseColor("#059669"));
                    btnPickDateTime.setIconTint(ColorStateList.valueOf(Color.parseColor("#059669")));
                    btnClearDateTime.setVisibility(View.VISIBLE);
                });
                timePicker.show(fm, "reschedule_material_time");
            });
            datePicker.show(fm, "reschedule_material_date");
        });

        btnClearDateTime.setOnClickListener(v -> {
            pickedSlot[0] = "";
            btnPickDateTime.setText("Pick Preferred Date & Time");
            btnPickDateTime.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#F8FAFC")));
            btnPickDateTime.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#E2E8F0")));
            btnPickDateTime.setTextColor(Color.parseColor("#334155"));
            btnPickDateTime.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(context, R.color.tint_indigo)));
            btnClearDateTime.setVisibility(View.GONE);
        });

        btnCancel.setOnClickListener(v -> sheet.dismiss());

        btnSubmit.setOnClickListener(v -> {
            String reasonText = etReason.getText() == null ? "" : etReason.getText().toString().trim();
            if (reasonText.isEmpty() && pickedSlot[0].isEmpty()) {
                tilReason.setError("Please enter a reason or pick a preferred time.");
                etReason.requestFocus();
                return;
            }
            String combined = reasonText;
            if (!pickedSlot[0].isEmpty()) {
                combined = (reasonText.isEmpty() ? "Preferred time: " : reasonText + " | Preferred: ")
                        + pickedSlot[0];
            }

            btnSubmit.setEnabled(false);
            btnSubmit.setText("Sending...");
            StudentRepository repo = new StudentRepository(context);
            StudentRepository.JsonResult callback = new StudentRepository.JsonResult() {
                @Override
                public void onSuccess(@NonNull JsonObject body) {
                    sheet.dismiss();
                    Toast.makeText(context,
                            "Reschedule request sent to recruiter.",
                            Toast.LENGTH_SHORT).show();
                    if (onSuccess != null) onSuccess.run();
                }

                @Override
                public void onError(@NonNull ApiError error) {
                    btnSubmit.setEnabled(true);
                    btnSubmit.setText("Submit Request");
                    Toast.makeText(context,
                            error.message, Toast.LENGTH_LONG).show();
                }
            };
            if (interviewId > 0) {
                repo.rescheduleInterview(interviewId, combined, callback);
            } else {
                repo.rescheduleApplicationInterview(applicationId, combined, callback);
            }
        });

        sheet.show();
    }

    private void renderCoverAndFeedback(String coverLetter, String feedback) {
        View cardCover = findViewById(R.id.cardCoverLetter);
        TextView tvCover = findViewById(R.id.tvCoverLetterBody);
        if (cardCover != null && tvCover != null) {
            if (coverLetter != null && !coverLetter.trim().isEmpty()) {
                cardCover.setVisibility(View.VISIBLE);
                String cleanLetter = coverLetter.trim();
                tvCover.setText(cleanLetter);
                TextView tvCopy = findViewById(R.id.tvCopyCoverLetter);
                if (tvCopy != null) {
                    tvCopy.setText("Copy");
                    tvCopy.setOnClickListener(v -> {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                getSystemService(CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(android.content.ClipData.newPlainText(
                                    "Cover Letter", cleanLetter));
                            tvCopy.setText("Copied ✓");
                            Toast.makeText(this, "Cover letter copied", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            } else {
                cardCover.setVisibility(View.GONE);
            }
        }

        View cardFeedback = findViewById(R.id.cardRecruiterFeedback);
        TextView tvFeedback = findViewById(R.id.tvRecruiterFeedbackBody);
        if (cardFeedback != null && tvFeedback != null) {
            if (feedback != null && !feedback.trim().isEmpty()) {
                cardFeedback.setVisibility(View.VISIBLE);
                tvFeedback.setText(feedback.trim());
            } else {
                cardFeedback.setVisibility(View.GONE);
            }
        }
    }

    private void renderHeader(String title, String company, String status,
                              @Nullable String resumePath, @Nullable String appliedAt, int appId) {
        ((TextView) findViewById(R.id.tvTitle)).setText(title);
        ((TextView) findViewById(R.id.tvCompany)).setText(company);
        TextView tvMeta = findViewById(R.id.tvAppliedMeta);
        if (tvMeta != null) {
            if (appliedAt != null && !appliedAt.isEmpty() && !"—".equals(appliedAt)) {
                tvMeta.setText("Applied on " + appliedAt + (appId > 0 ? " • ID: #" + appId : ""));
            } else if (appId > 0) {
                tvMeta.setText("Application ID: #" + appId);
            } else {
                tvMeta.setText("");
            }
        }

        TextView tvInitials = findViewById(R.id.tvInitials);
        tvInitials.setText(initials(company));
        String cachedLogo = com.example.internshipms.network.AvatarLoader
                .extractCompanyLogo(null, null, company);
        com.example.internshipms.network.AvatarLoader.bind(
                cachedLogo,
                findViewById(R.id.ivCompanyLogo),
                tvInitials);

        String cleanStatus = status.replace("•", "").trim();
        TextView tvStatusBadge = findViewById(R.id.tvStatusBadge);
        tvStatusBadge.setText(cleanStatus);
        String lower = cleanStatus.toLowerCase(Locale.ROOT);
        if (lower.contains("declined") || lower.contains("reject") || lower.contains("withdrawn")) {
            tvStatusBadge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_red_bg)));
            tvStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.tint_red));
        } else if (lower.contains("accept") || lower.contains("approved")) {
            tvStatusBadge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_green_bg)));
            tvStatusBadge.setTextColor(MaterialColors.getColor(tvStatusBadge, androidx.appcompat.R.attr.colorPrimary));
        } else if (lower.contains("offer") || lower.contains("interview") || lower.contains("shortlist")) {
            tvStatusBadge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_indigo_bg)));
            tvStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.tint_indigo));
        } else {
            tvStatusBadge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.tint_amber_bg)));
            tvStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.tint_amber));
        }

        View cardCv = findViewById(R.id.cardCv);
        TextView tvCv = findViewById(R.id.tvCvFilename);
        TextView tvCvSub = findViewById(R.id.tvCvSub);
        if (resumePath != null && !resumePath.trim().isEmpty()) {
            if (cardCv != null) cardCv.setVisibility(View.VISIBLE);
            int slash = resumePath.lastIndexOf('/');
            String name = slash >= 0 ? resumePath.substring(slash + 1) : resumePath;
            name = name.replaceFirst("^\\d+_", "");
            tvCv.setText(name);
            if (tvCvSub != null) {
                tvCvSub.setText(fileTypeLabel(name) + " • Attached at submission");
            }
            final String finalResumeName = name;
            findViewById(R.id.btnViewPdf).setOnClickListener(v -> openAttachedResume(appId, finalResumeName));
        } else if (cardCv != null) {
            cardCv.setVisibility(View.GONE);
        }
    }

    private void openAttachedResume(int appId, String fileName) {
        if (appId <= 0) {
            startActivity(new Intent(this, StudentResumeActivity.class));
            return;
        }
        String mime = mimeForFileName(fileName);
        Toast.makeText(this, "Opening " + fileName + "...", Toast.LENGTH_SHORT).show();
        if (resumeCall != null) resumeCall.cancel();
        resumeCall = new StudentRepository(this).downloadApplicationResume(appId);
        resumeCall.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(@NonNull Call<ResponseBody> call, @NonNull Response<ResponseBody> response) {
                if (!response.isSuccessful() || response.body() == null) {
                    startActivity(new Intent(ApplicationDetailActivity.this, StudentResumeActivity.class));
                    return;
                }
                Uri savedUri = saveFileToDownloads(response.body(), fileName, mime);
                if (savedUri == null) {
                    Toast.makeText(ApplicationDetailActivity.this,
                            "Unable to save resume file.", Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                    viewIntent.setDataAndType(savedUri, mime);
                    viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(viewIntent);
                } catch (Exception e) {
                    Toast.makeText(ApplicationDetailActivity.this,
                            "Saved to Downloads: " + fileName, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<ResponseBody> call, @NonNull Throwable t) {
                if (!call.isCanceled()) {
                    Toast.makeText(ApplicationDetailActivity.this,
                            "Network error while opening resume.", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Nullable
    private Uri saveFileToDownloads(ResponseBody body, String fileName, String mimeType) {
        try (InputStream in = body.byteStream()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) return null;
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) return null;
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    return uri;
                }
            } else {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                File outFile = new File(dir, fileName);
                try (OutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    return Uri.fromFile(outFile);
                }
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static String fileTypeLabel(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".docx")) return "DOCX Document";
        if (lower.endsWith(".doc")) return "DOC Document";
        if (lower.endsWith(".pdf")) return "PDF Document";
        return "Resume File";
    }

    private static String mimeForFileName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".docx")) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        if (lower.endsWith(".doc")) return "application/msword";
        return "application/pdf";
    }

    @Nullable
    private static String formatOptionalDate(@Nullable String iso) {
        if (iso == null || iso.trim().isEmpty()) return null;
        String formatted = StudentDashboardActivity.formatDeadlineDate(iso);
        return "—".equals(formatted) ? null : formatted;
    }

    private void renderTimeline(String statusLabel, @Nullable String appliedDate,
                                @Nullable String reviewedDate, @Nullable String interviewDate,
                                @Nullable String updatedDate, boolean hasInterview) {
        ViewGroup container = findViewById(R.id.containerTimeline);
        container.removeAllViews();

        String clean = statusLabel.replace("•", "").trim().toLowerCase(Locale.ROOT);
        boolean isPending = clean.isEmpty() || clean.contains("pending") || clean.contains("applied");
        boolean isReviewed = clean.contains("review");
        boolean isShortlisted = clean.contains("shortlist");
        boolean isInterviewed = clean.contains("interview");
        boolean isDeclined = clean.contains("declined");
        boolean isOffered = clean.contains("offer received") || "offered".equals(clean);
        boolean isAccepted = !isDeclined && !isOffered && (clean.contains("accept") || clean.contains("approved"));
        boolean isWithdrawn = clean.contains("withdrawn");
        boolean isRejected = clean.contains("reject");
        boolean isClosed = isWithdrawn || isRejected || isDeclined;

        addTimelineStep(
                StepState.COMPLETED,
                R.drawable.ic_check,
                "Applied",
                appliedDate != null ? appliedDate : "Submitted",
                "Your resume and cover letter have been sent to the employer.",
                false);

        StepState reviewState;
        if (isShortlisted || isInterviewed || isOffered || isAccepted || isRejected || isDeclined) {
            reviewState = StepState.COMPLETED;
        } else if (isWithdrawn) {
            reviewState = reviewedDate != null ? StepState.COMPLETED : StepState.PENDING;
        } else {
            reviewState = StepState.CURRENT;
        }
        addTimelineStep(
                reviewState,
                reviewState == StepState.COMPLETED ? R.drawable.ic_check : R.drawable.ic_hourglass,
                "Under Review",
                reviewedDate,
                isPending
                        ? "Awaiting initial review from the recruiting team."
                        : "Recruiting team is reviewing your profile and qualifications.",
                false);

        StepState shortlistState;
        if (isInterviewed || isOffered || isAccepted || ((isRejected || isDeclined) && hasInterview)) {
            shortlistState = StepState.COMPLETED;
        } else if (isShortlisted) {
            shortlistState = StepState.CURRENT;
        } else {
            shortlistState = StepState.PENDING;
        }
        addTimelineStep(
                shortlistState,
                shortlistState == StepState.COMPLETED ? R.drawable.ic_check : R.drawable.ic_checklist,
                "Shortlisted",
                null,
                "Candidate shortlisted by the company for further evaluation.",
                false);

        StepState interviewState;
        if (isOffered || isAccepted || ((isRejected || isDeclined) && hasInterview)) {
            interviewState = StepState.COMPLETED;
        } else if (isInterviewed) {
            interviewState = StepState.CURRENT;
        } else {
            interviewState = StepState.PENDING;
        }
        addTimelineStep(
                interviewState,
                interviewState == StepState.COMPLETED ? R.drawable.ic_check : R.drawable.ic_event,
                "Interviewed",
                interviewState != StepState.PENDING ? interviewDate : null,
                "Interview session scheduled with the host company.",
                false);

        addTimelineStep(
                isAccepted ? StepState.COMPLETED
                        : (isOffered ? StepState.CURRENT
                        : (isClosed ? StepState.FAILED : StepState.PENDING)),
                isAccepted ? R.drawable.ic_check_circle
                        : (isOffered ? R.drawable.ic_mail
                        : (isClosed ? R.drawable.ic_close : R.drawable.ic_schedule)),
                isOffered ? "Offer Pending Response"
                        : (isDeclined ? "Offer Declined"
                        : (isWithdrawn ? "Application Withdrawn"
                        : (isRejected ? "Application Not Selected" : "Accepted"))),
                (isAccepted || isClosed) ? updatedDate : null,
                isOffered ? "Job offer received! Accept or decline above."
                        : (isDeclined ? "You declined the job offer."
                        : (isAccepted ? "Congratulations! Your application has been accepted."
                        : (isWithdrawn ? "You withdrew this application."
                        : (isRejected ? "Thank you for applying. Keep exploring other open positions."
                        : "Awaiting final placement decision from employer.")))),
                true);
    }

    private void addTimelineStep(StepState state, @DrawableRes int iconRes, String title,
                                 String time, String desc, boolean isLast) {
        ViewGroup container = findViewById(R.id.containerTimeline);
        View step = LayoutInflater.from(this).inflate(R.layout.item_timeline_step, container, false);

        MaterialCardView outerRing = step.findViewById(R.id.outerRing);
        MaterialCardView stepCircle = step.findViewById(R.id.stepCircle);
        ImageView ivIcon = step.findViewById(R.id.ivStepIcon);
        View stepLine = step.findViewById(R.id.stepLine);
        TextView tvTitle = step.findViewById(R.id.tvStepTitle);
        TextView tvBadge = step.findViewById(R.id.tvStepBadge);
        TextView tvTime = step.findViewById(R.id.tvStepTime);
        TextView tvDesc = step.findViewById(R.id.tvStepDesc);

        tvTitle.setText(title);
        ivIcon.setImageResource(iconRes);

        int primaryGreen = MaterialColors.getColor(step, androidx.appcompat.R.attr.colorPrimary);
        int greenBg = ContextCompat.getColor(this, R.color.tint_green_bg);
        int strokeSoft = ContextCompat.getColor(this, R.color.stroke_soft);
        int pageBg = ContextCompat.getColor(this, R.color.bg_page);

        switch (state) {
            case COMPLETED:
                outerRing.setCardBackgroundColor(Color.TRANSPARENT);
                stepCircle.setCardBackgroundColor(primaryGreen);
                ivIcon.setColorFilter(Color.WHITE);
                stepLine.setBackgroundColor(primaryGreen);
                break;

            case CURRENT:
                outerRing.setCardBackgroundColor(greenBg);
                stepCircle.setCardBackgroundColor(primaryGreen);
                ivIcon.setColorFilter(Color.WHITE);
                stepLine.setBackgroundColor(strokeSoft);
                tvBadge.setVisibility(View.VISIBLE);
                tvTime.setTextColor(primaryGreen);
                tvTime.setTypeface(tvTime.getTypeface(), android.graphics.Typeface.BOLD);
                break;

            case PENDING:
                outerRing.setCardBackgroundColor(Color.TRANSPARENT);
                stepCircle.setCardBackgroundColor(pageBg);
                ivIcon.setColorFilter(Color.parseColor("#64748B"));
                tvTitle.setTextColor(Color.parseColor("#64748B"));
                stepLine.setBackgroundColor(strokeSoft);
                break;

            case FAILED:
                int redBg = ContextCompat.getColor(this, R.color.tint_red_bg);
                int redText = ContextCompat.getColor(this, R.color.tint_red);
                outerRing.setCardBackgroundColor(redBg);
                stepCircle.setCardBackgroundColor(redText);
                ivIcon.setColorFilter(Color.WHITE);
                tvTitle.setTextColor(redText);
                stepLine.setBackgroundColor(strokeSoft);
                break;
        }

        if (isLast) stepLine.setVisibility(View.INVISIBLE);

        if (time == null || time.isEmpty()) {
            tvTime.setVisibility(View.GONE);
        } else {
            tvTime.setVisibility(View.VISIBLE);
            tvTime.setText(time);
        }

        if (desc == null || desc.isEmpty()) {
            tvDesc.setVisibility(View.GONE);
        } else {
            tvDesc.setVisibility(View.VISIBLE);
            tvDesc.setText(desc);
        }

        container.addView(step);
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
        if (resumeCall != null) resumeCall.cancel();
        super.onDestroy();
    }
}

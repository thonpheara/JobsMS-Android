package com.example.internshipms;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentManager;

import com.example.internshipms.network.ApiError;
import com.example.internshipms.network.AvatarLoader;
import com.example.internshipms.network.Json;
import com.example.internshipms.repository.CompanyRepository;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.LocalDate;
import java.util.Locale;

public class ReviewApplicantBottomSheet extends BottomSheetDialogFragment {

    public interface OnApplicantUpdatedListener {
        void onApplicantUpdated();
    }

    private static final String ARG_NAME = "name";
    private static final String ARG_ROLE = "role";
    private static final String ARG_APP_JSON = "app_json";

    private OnApplicantUpdatedListener listener;
    private JsonObject appJson;
    private String selectedOption = "pending";

    private MaterialCardView cardOptPending, cardOptUnderReview, cardOptShortlisted,
            cardOptInterview, cardOptOffered, cardOptAccept, cardOptReject;
    private MaterialCardView radioOptPending, radioOptUnderReview, radioOptShortlisted,
            radioOptInterview, radioOptOffered, radioOptAccept, radioOptReject;
    private View checkOptPending, checkOptUnderReview, checkOptShortlisted,
            checkOptInterview, checkOptOffered, checkOptAccept, checkOptReject;
    private View boxOfferTerms;
    private View boxInterviewPrompt;
    private TextView tvInterviewPromptTitle, tvInterviewPromptDesc, btnInterviewPromptSecondary;
    private MaterialButton btnQuickScheduleInSheet;
    private JsonObject existingInterview;
    private EditText etOfferSalary, etOfferNotes;
    private TextView tvOfferStartDate, tvOfferExpiryDate;
    private LocalDate selectedOfferStartDate = LocalDate.now().plusDays(14);
    private @Nullable LocalDate selectedOfferExpiryDate = null;
    private TextView tvInterviewSub;
    private EditText etCompanyNotes;
    private MaterialButton btnSaveStatus;

    public static void show(FragmentManager fm, String name, String role) {
        ReviewApplicantBottomSheet sheet = new ReviewApplicantBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_NAME, name);
        args.putString(ARG_ROLE, role);
        sheet.setArguments(args);
        sheet.show(fm, "review_applicant_sheet");
    }

    public static void show(FragmentManager fm,
                            @NonNull JsonObject application,
                            @Nullable OnApplicantUpdatedListener listener) {
        ReviewApplicantBottomSheet sheet = new ReviewApplicantBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_APP_JSON, application.toString());
        sheet.setArguments(args);
        sheet.listener = listener;
        sheet.show(fm, "review_applicant_sheet");
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_review_applicant, container, false);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null) {
            View sheet = getDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.setBackgroundColor(Color.TRANSPARENT);
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        if (args != null && args.containsKey(ARG_APP_JSON)) {
            try {
                appJson = JsonParser.parseString(args.getString(ARG_APP_JSON, "{}")).getAsJsonObject();
            } catch (Exception ignored) {
            }
        }

        int appId = appJson != null ? Json.integer(appJson, 0, "id") : 0;

        // Resolve student & post details
        JsonObject student = appJson != null ? Json.obj(appJson, "student_profile", "student") : null;
        JsonObject studentUser = student != null ? Json.obj(student, "user") : null;
        JsonObject post = appJson != null ? Json.obj(appJson, "internship_post", "post") : null;

        String name = Json.str(studentUser, null, "name");
        if (name == null) name = Json.str(student, null, "full_name", "name");
        if (name == null && args != null) name = args.getString(ARG_NAME, "Candidate");
        if (name == null || name.isEmpty()) name = "Candidate";

        String role = Json.str(post, null, "title", "position");
        if (role == null && args != null) role = args.getString(ARG_ROLE, "Android Developer Intern");
        if (role == null || role.isEmpty()) role = "Android Developer Intern";

        String status = appJson != null ? Json.str(appJson, "pending", "status") : "pending";
        String avatarUrl = AvatarLoader.extractUrl(studentUser, student);

        // Header & Candidate Summary Banner
        view.findViewById(R.id.btnClose).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.btnCancel).setOnClickListener(v -> dismiss());

        TextView tvInitials = view.findViewById(R.id.tvCandidateInitials);
        ImageView ivAvatar = view.findViewById(R.id.ivCandidateAvatar);
        TextView tvName = view.findViewById(R.id.tvCandidateName);
        TextView tvRole = view.findViewById(R.id.tvCandidateRole);
        TextView tvMeta = view.findViewById(R.id.tvCandidateMeta);
        View btnViewFullProfile = view.findViewById(R.id.btnViewFullProfile);
        View cardRescheduleAlert = view.findViewById(R.id.cardRescheduleAlert);
        TextView tvRescheduleReason = view.findViewById(R.id.tvRescheduleReason);
        etCompanyNotes = view.findViewById(R.id.etCompanyNotes);

        tvInitials.setText(initials(name));
        AvatarLoader.bind(avatarUrl, ivAvatar, tvInitials);
        tvName.setText(name);
        tvRole.setText("Applied for " + role);

        // Candidate Major + GPA metadata line
        if (tvMeta != null && student != null) {
            String major = Json.str(student, null, "major", "department");
            String gpa = Json.str(student, null, "gpa", "cgpa");
            StringBuilder sb = new StringBuilder();
            if (major != null && !major.isEmpty()) sb.append(major);
            if (gpa != null && !gpa.isEmpty()) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append("GPA ").append(gpa);
            }
            if (sb.length() > 0) {
                tvMeta.setText(sb.toString());
                tvMeta.setVisibility(View.VISIBLE);
            }
        }

        // Open Full Student Profile button
        int studentId = appJson != null ? Json.integer(appJson, 0, "student_profile_id", "student_id") : 0;
        if (studentId == 0 && student != null) {
            studentId = Json.integer(student, 0, "id");
        }
        if (studentId == 0 && studentUser != null) {
            studentId = Json.integer(studentUser, 0, "id");
        }
        final int finalStudentId = studentId;
        final String finalStudentName = name;
        if (btnViewFullProfile != null) {
            if (finalStudentId > 0) {
                btnViewFullProfile.setVisibility(View.VISIBLE);
                btnViewFullProfile.setOnClickListener(v ->
                        CompanyStudentProfileActivity.launch(requireContext(), finalStudentId, finalStudentName));
            } else {
                btnViewFullProfile.setVisibility(View.GONE);
            }
        }

        // Populate existing Company Notes
        if (etCompanyNotes != null && appJson != null) {
            String existingNotes = Json.str(appJson, null, "company_notes");
            if (existingNotes != null && !existingNotes.isEmpty()) {
                etCompanyNotes.setText(existingNotes);
            }
        }

        // 6 Option Cards
        cardOptPending = view.findViewById(R.id.cardOptPending);
        radioOptPending = view.findViewById(R.id.radioOptPending);
        checkOptPending = view.findViewById(R.id.checkOptPending);

        cardOptUnderReview = view.findViewById(R.id.cardOptUnderReview);
        radioOptUnderReview = view.findViewById(R.id.radioOptUnderReview);
        checkOptUnderReview = view.findViewById(R.id.checkOptUnderReview);

        cardOptShortlisted = view.findViewById(R.id.cardOptShortlisted);
        radioOptShortlisted = view.findViewById(R.id.radioOptShortlisted);
        checkOptShortlisted = view.findViewById(R.id.checkOptShortlisted);

        cardOptInterview = view.findViewById(R.id.cardOptInterview);
        radioOptInterview = view.findViewById(R.id.radioOptInterview);
        checkOptInterview = view.findViewById(R.id.checkOptInterview);
        tvInterviewSub = view.findViewById(R.id.tvInterviewSub);

        cardOptOffered = view.findViewById(R.id.cardOptOffered);
        radioOptOffered = view.findViewById(R.id.radioOptOffered);
        checkOptOffered = view.findViewById(R.id.checkOptOffered);
        boxOfferTerms = view.findViewById(R.id.boxOfferTerms);
        boxInterviewPrompt = view.findViewById(R.id.boxInterviewPrompt);
        tvInterviewPromptTitle = view.findViewById(R.id.tvInterviewPromptTitle);
        tvInterviewPromptDesc = view.findViewById(R.id.tvInterviewPromptDesc);
        btnInterviewPromptSecondary = view.findViewById(R.id.btnInterviewPromptSecondary);
        btnQuickScheduleInSheet = view.findViewById(R.id.btnQuickScheduleInSheet);
        etOfferSalary = view.findViewById(R.id.etOfferSalary);
        etOfferNotes = view.findViewById(R.id.etOfferNotes);
        tvOfferStartDate = view.findViewById(R.id.tvOfferStartDate);
        tvOfferExpiryDate = view.findViewById(R.id.tvOfferExpiryDate);

        cardOptAccept = view.findViewById(R.id.cardOptAccept);
        radioOptAccept = view.findViewById(R.id.radioOptAccept);
        checkOptAccept = view.findViewById(R.id.checkOptAccept);

        cardOptReject = view.findViewById(R.id.cardOptReject);
        radioOptReject = view.findViewById(R.id.radioOptReject);
        checkOptReject = view.findViewById(R.id.checkOptReject);

        btnSaveStatus = view.findViewById(R.id.btnSaveStatus);

        // Show existing scheduled interview subtitle if present
        JsonObject interview = appJson != null ? StudentApplicationsActivity.extractInterview(appJson) : null;
        existingInterview = interview;
        if (interview != null) {
            String schedAt = Json.str(interview, null, "scheduled_at");
            if (schedAt != null && !schedAt.isEmpty()) {
                tvInterviewSub.setText("Scheduled: " + schedAt);
            }
            String intStatus = Json.str(interview, "", "status");
            if ("reschedule_requested".equalsIgnoreCase(intStatus) && cardRescheduleAlert != null) {
                cardRescheduleAlert.setVisibility(View.VISIBLE);
                String reason = Json.str(interview, "Candidate requested a different time slot.", "reschedule_reason");
                if (tvRescheduleReason != null) {
                    tvRescheduleReason.setText("Reason: " + reason);
                }
            }
        }

        final String finalName = name;
        final String finalRole = role;
        final String defaultLoc = Json.str(post, "Phnom Penh Office", "location");
        final int existingInterviewId = interview != null ? Json.integer(interview, 0, "id") : 0;

        Runnable openScheduleSheet = () -> {
            FragmentManager parentFm = getParentFragmentManager();
            OnApplicantUpdatedListener savedListener = this.listener;
            dismissAllowingStateLoss();
            ScheduleInterviewBottomSheet.show(
                    parentFm,
                    appId,
                    existingInterviewId,
                    finalName,
                    finalRole,
                    defaultLoc,
                    interview,
                    () -> {
                        if (savedListener != null) savedListener.onApplicantUpdated();
                    }
            );
        };

        String statusLower = status == null ? "" : status.toLowerCase(Locale.ROOT);
        boolean canScheduleFromSheet = appId > 0
                && !"accepted".equals(statusLower)
                && !"offered".equals(statusLower)
                && !"declined".equals(statusLower)
                && !"rejected".equals(statusLower)
                && !"withdrawn".equals(statusLower);
        if (btnQuickScheduleInSheet != null) {
            btnQuickScheduleInSheet.setVisibility(canScheduleFromSheet ? View.VISIBLE : View.GONE);
            btnQuickScheduleInSheet.setText(existingInterview != null
                    ? "Edit / Reschedule Interview"
                    : "Set Interview Schedule Now");
            btnQuickScheduleInSheet.setOnClickListener(v -> openScheduleSheet.run());
        }

        if (boxInterviewPrompt != null) {
            if (existingInterview != null) {
                if (tvInterviewPromptTitle != null) tvInterviewPromptTitle.setText("INTERVIEW SCHEDULED");
                String schedHuman = Json.str(existingInterview, "Session attached", "scheduled_at");
                if (tvInterviewPromptDesc != null) {
                    tvInterviewPromptDesc.setText("Current schedule: " + schedHuman);
                }
                if (btnInterviewPromptSecondary != null) {
                    btnInterviewPromptSecondary.setText("Edit / Reschedule Interview ›");
                    btnInterviewPromptSecondary.setOnClickListener(v -> openScheduleSheet.run());
                }
            } else if (btnInterviewPromptSecondary != null) {
                btnInterviewPromptSecondary.setText("Mark Interviewed without schedule ›");
                btnInterviewPromptSecondary.setOnClickListener(v ->
                        saveStatusChange(appId, "interviewed", finalName, defaultLoc, finalName + " marked as Interviewed!"));
            }
        }

        // Pre-fill offer defaults from existing offer or post stipend
        if (etOfferSalary != null) {
            String offerSal = appJson != null ? Json.str(appJson, null, "offer_salary") : null;
            if (offerSal == null || offerSal.isEmpty()) {
                offerSal = post != null ? Json.str(post, "", "stipend") : "";
            }
            if (!offerSal.isEmpty()) {
                etOfferSalary.setText(offerSal.replaceAll("\\.00$", ""));
            }
        }
        if (etOfferNotes != null && appJson != null) {
            String notes = Json.str(appJson, "", "offer_notes");
            if (!notes.isEmpty()) etOfferNotes.setText(notes);
        }
        if (appJson != null) {
            String startRaw = Json.str(appJson, null, "offer_start_date");
            if (startRaw != null && startRaw.length() >= 10) {
                try {
                    selectedOfferStartDate = LocalDate.parse(startRaw.substring(0, 10));
                } catch (Exception ignored) {
                }
            }
            String expRaw = Json.str(appJson, null, "offer_expires_at");
            if (expRaw != null && expRaw.length() >= 10) {
                try {
                    selectedOfferExpiryDate = LocalDate.parse(expRaw.substring(0, 10));
                } catch (Exception ignored) {
                }
            }
        }
        updateOfferDateLabels();
        View cardOfferStartDate = view.findViewById(R.id.cardOfferStartDate);
        if (cardOfferStartDate != null) {
            cardOfferStartDate.setOnClickListener(v -> pickOfferDate(true));
        }
        View cardOfferExpiryDate = view.findViewById(R.id.cardOfferExpiryDate);
        if (cardOfferExpiryDate != null) {
            cardOfferExpiryDate.setOnClickListener(v -> pickOfferDate(false));
        }

        // Pre-select current status among the options
        selectOption(mapStatusToOption(status));

        cardOptPending.setOnClickListener(v -> selectOption("pending"));
        cardOptUnderReview.setOnClickListener(v -> selectOption("under_review"));
        cardOptShortlisted.setOnClickListener(v -> selectOption("shortlisted"));
        cardOptInterview.setOnClickListener(v -> selectOption("interviewed"));
        if (cardOptOffered != null) cardOptOffered.setOnClickListener(v -> selectOption("offered"));
        cardOptAccept.setOnClickListener(v -> selectOption("accepted"));
        cardOptReject.setOnClickListener(v -> selectOption("rejected"));

        btnSaveStatus.setOnClickListener(v -> {
            if ("interviewed".equals(selectedOption) && existingInterview == null && appId > 0) {
                openScheduleSheet.run();
                return;
            }
            String msg;
            switch (selectedOption) {
                case "pending":
                    msg = finalName + " moved to Pending.";
                    break;
                case "under_review":
                    msg = finalName + " moved to Under Review.";
                    break;
                case "shortlisted":
                    msg = finalName + " marked as Shortlisted!";
                    break;
                case "interviewed":
                    msg = finalName + " marked as Interviewed!";
                    break;
                case "offered":
                    msg = "Job offer sent to " + finalName + "! 📩";
                    break;
                case "accepted":
                    msg = finalName + " marked as Accepted! 🎉";
                    break;
                case "rejected":
                    msg = "Application marked as Rejected.";
                    break;
                default:
                    msg = "Status updated.";
                    break;
            }
            saveStatusChange(appId, selectedOption, finalName, defaultLoc, msg);
        });
    }

    private String mapStatusToOption(String status) {
        if (status == null) return "pending";
        switch (status.toLowerCase(Locale.ROOT)) {
            case "pending":
                return "pending";
            case "under_review":
            case "reviewed":
                return "under_review";
            case "shortlisted":
                return "shortlisted";
            case "interview":
            case "interviewed":
            case "interview_scheduled":
                return "interviewed";
            case "offered":
                return "offered";
            case "accepted":
                return "accepted";
            case "rejected":
                return "rejected";
            default:
                return "pending";
        }
    }

    private void selectOption(String option) {
        selectedOption = option;
        styleOptionCard(cardOptPending, radioOptPending, checkOptPending, "pending".equals(option));
        styleOptionCard(cardOptUnderReview, radioOptUnderReview, checkOptUnderReview, "under_review".equals(option));
        styleOptionCard(cardOptShortlisted, radioOptShortlisted, checkOptShortlisted, "shortlisted".equals(option));
        styleOptionCard(cardOptInterview, radioOptInterview, checkOptInterview, "interviewed".equals(option));
        if (cardOptOffered != null) {
            styleOptionCard(cardOptOffered, radioOptOffered, checkOptOffered, "offered".equals(option));
        }
        styleOptionCard(cardOptAccept, radioOptAccept, checkOptAccept, "accepted".equals(option));
        styleOptionCard(cardOptReject, radioOptReject, checkOptReject, "rejected".equals(option));
        if (boxOfferTerms != null) {
            boxOfferTerms.setVisibility("offered".equals(option) ? View.VISIBLE : View.GONE);
        }
        if (boxInterviewPrompt != null) {
            boxInterviewPrompt.setVisibility("interviewed".equals(option) ? View.VISIBLE : View.GONE);
        }
        if (btnSaveStatus != null) {
            if ("offered".equals(option)) {
                btnSaveStatus.setText("Send Job Offer");
                btnSaveStatus.setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), R.color.tint_indigo)));
            } else if ("interviewed".equals(option) && existingInterview == null) {
                btnSaveStatus.setText("Set Interview Schedule");
                btnSaveStatus.setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), R.color.tint_indigo)));
            } else {
                btnSaveStatus.setText("Save Status Change");
                btnSaveStatus.setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), R.color.tint_green)));
            }
        }
    }

    private void updateOfferDateLabels() {
        java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US);
        if (tvOfferStartDate != null && selectedOfferStartDate != null) {
            tvOfferStartDate.setText(selectedOfferStartDate.format(fmt));
        }
        if (tvOfferExpiryDate != null) {
            if (selectedOfferExpiryDate != null) {
                tvOfferExpiryDate.setText(selectedOfferExpiryDate.format(fmt));
                tvOfferExpiryDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.tint_indigo));
            } else {
                tvOfferExpiryDate.setText("Optional — tap to pick expiry date");
                tvOfferExpiryDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.nav_unselected));
            }
        }
    }

    private void pickOfferDate(boolean isStartDate) {
        LocalDate initial = isStartDate
                ? selectedOfferStartDate
                : (selectedOfferExpiryDate != null ? selectedOfferExpiryDate : LocalDate.now().plusDays(7));
        long initialMillis = initial.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
        com.google.android.material.datepicker.CalendarConstraints constraints =
                new com.google.android.material.datepicker.CalendarConstraints.Builder()
                        .setValidator(com.google.android.material.datepicker.DateValidatorPointForward.now())
                        .build();
        com.google.android.material.datepicker.MaterialDatePicker<Long> picker =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.datePicker()
                        .setTitleText(isStartDate ? "Select Start Date" : "Select Offer Expiry Date")
                        .setSelection(initialMillis)
                        .setCalendarConstraints(constraints)
                        .build();
        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection == null) return;
            LocalDate chosen = java.time.Instant.ofEpochMilli(selection)
                    .atZone(java.time.ZoneOffset.UTC).toLocalDate();
            if (isStartDate) {
                selectedOfferStartDate = chosen;
            } else {
                selectedOfferExpiryDate = chosen;
            }
            updateOfferDateLabels();
        });
        picker.show(getChildFragmentManager(), isStartDate ? "offer_start_picker" : "offer_expiry_picker");
    }

    private void styleOptionCard(MaterialCardView card, MaterialCardView radio, View check, boolean selected) {
        int primaryGreen = ContextCompat.getColor(requireContext(), R.color.tint_green);
        if (selected) {
            card.setCardBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FFECFDF5")));
            card.setStrokeColor(ColorStateList.valueOf(primaryGreen));
            card.setStrokeWidth(dp(1.5f));
            radio.setCardBackgroundColor(ColorStateList.valueOf(primaryGreen));
            radio.setStrokeColor(ColorStateList.valueOf(primaryGreen));
            check.setVisibility(View.VISIBLE);
        } else {
            card.setCardBackgroundColor(ColorStateList.valueOf(Color.WHITE));
            card.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#FFE2E8F0")));
            card.setStrokeWidth(dp(1f));
            radio.setCardBackgroundColor(ColorStateList.valueOf(Color.WHITE));
            radio.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#FFCBD5E1")));
            check.setVisibility(View.GONE);
        }
    }

    private void saveStatusChange(int appId, String newStatus, String candidateName,
                                  String defaultLocation, String successMsg) {
        if (appId <= 0) {
            Toast.makeText(requireContext(), successMsg, Toast.LENGTH_SHORT).show();
            dismiss();
            return;
        }
        btnSaveStatus.setEnabled(false);
        btnSaveStatus.setText("Saving…");

        String typedNotes = etCompanyNotes != null && etCompanyNotes.getText() != null
                ? etCompanyNotes.getText().toString().trim()
                : null;
        String existingNotes = (typedNotes != null && !typedNotes.isEmpty())
                ? typedNotes
                : (appJson != null ? Json.str(appJson, null, "company_notes") : null);

        JsonObject payload = new JsonObject();
        payload.addProperty("status", newStatus);
        if (existingNotes != null && !existingNotes.isEmpty()) {
            payload.addProperty("company_notes", existingNotes);
        }
        if ("offered".equals(newStatus)) {
            if (etOfferSalary != null && etOfferSalary.getText() != null) {
                String sal = etOfferSalary.getText().toString().trim();
                if (!sal.isEmpty()) {
                    try {
                        payload.addProperty("offer_salary", Double.parseDouble(sal));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            if (selectedOfferStartDate != null) {
                payload.addProperty("offer_start_date", selectedOfferStartDate.toString());
            }
            if (selectedOfferExpiryDate != null) {
                payload.addProperty("offer_expires_at", selectedOfferExpiryDate.toString());
            }
            if (etOfferNotes != null && etOfferNotes.getText() != null) {
                String offerNotes = etOfferNotes.getText().toString().trim();
                if (!offerNotes.isEmpty()) {
                    payload.addProperty("offer_notes", offerNotes);
                }
            }
        }

        CompanyRepository repo = new CompanyRepository(requireContext());
        repo.updateApplicantStatus(appId, payload, new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (!isAdded()) return;
                Toast.makeText(requireContext(), successMsg, Toast.LENGTH_SHORT).show();
                if (listener != null) listener.onApplicantUpdated();
                dismissAllowingStateLoss();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (!isAdded()) return;
                btnSaveStatus.setEnabled(true);
                btnSaveStatus.setText("Save Status Change");
                if (error.message != null && error.message.toLowerCase(Locale.ROOT).contains("slots")) {
                    new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                            .setTitle("Posting Slots Full")
                            .setMessage(error.message)
                            .setPositiveButton("OK", null)
                            .show();
                } else {
                    Toast.makeText(requireContext(), error.message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void showScheduleInterviewDialog(int appId, String candidateName, String defaultLocation) {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        long initialMillis = tomorrow
                .atStartOfDay(java.time.ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli();
        com.google.android.material.datepicker.CalendarConstraints constraints =
                new com.google.android.material.datepicker.CalendarConstraints.Builder()
                        .setValidator(com.google.android.material.datepicker.DateValidatorPointForward.now())
                        .build();

        com.google.android.material.datepicker.MaterialDatePicker<Long> datePicker =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.datePicker()
                        .setTitleText("Select Interview Date")
                        .setSelection(initialMillis)
                        .setCalendarConstraints(constraints)
                        .build();

        datePicker.addOnPositiveButtonClickListener(selection -> {
            if (selection == null) return;
            LocalDate chosenDate = java.time.Instant.ofEpochMilli(selection)
                    .atZone(java.time.ZoneOffset.UTC)
                    .toLocalDate();

            com.google.android.material.timepicker.MaterialTimePicker timePicker =
                    new com.google.android.material.timepicker.MaterialTimePicker.Builder()
                            .setTimeFormat(com.google.android.material.timepicker.TimeFormat.CLOCK_12H)
                            .setHour(10)
                            .setMinute(0)
                            .setTitleText("Select Interview Time")
                            .build();

            timePicker.addOnPositiveButtonClickListener(v -> {
                String scheduledAt = String.format(Locale.US,
                        "%04d-%02d-%02d %02d:%02d:00",
                        chosenDate.getYear(), chosenDate.getMonthValue(), chosenDate.getDayOfMonth(),
                        timePicker.getHour(), timePicker.getMinute());
                showInterviewDetailsDialog(appId, candidateName, scheduledAt, defaultLocation);
            });
            timePicker.show(getChildFragmentManager(), "review_interview_material_time");
        });
        datePicker.show(getChildFragmentManager(), "review_interview_material_date");
    }

    private void showInterviewDetailsDialog(int appId, String candidateName,
                                            String scheduledAt, String defaultLocation) {
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);

        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(pad, (int) (12 * density), pad, 0);

        RadioGroup rgMode = new RadioGroup(requireContext());
        rgMode.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton rbInPerson = new RadioButton(requireContext());
        rbInPerson.setId(View.generateViewId());
        rbInPerson.setText("In-Person Office");
        rbInPerson.setChecked(true);
        RadioButton rbOnline = new RadioButton(requireContext());
        rbOnline.setId(View.generateViewId());
        rbOnline.setText("Online Video");
        rgMode.addView(rbInPerson);
        rgMode.addView(rbOnline);
        layout.addView(rgMode);

        EditText etLocLink = new EditText(requireContext());
        etLocLink.setHint("Office Location or Google Meet / Zoom Link");
        etLocLink.setText(defaultLocation);
        etLocLink.setInputType(InputType.TYPE_CLASS_TEXT);
        layout.addView(etLocLink);

        EditText etNotes = new EditText(requireContext());
        etNotes.setHint("Interview instructions / notes for student...");
        etNotes.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        layout.addView(etNotes);

        rgMode.setOnCheckedChangeListener((g, id) -> {
            if (id == rbOnline.getId()) {
                etLocLink.setText("https://meet.google.com/new");
            } else {
                etLocLink.setText(defaultLocation);
            }
        });

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Schedule Interview • " + scheduledAt.substring(0, 16))
                .setView(layout)
                .setPositiveButton("Send Invitation", (d, w) -> {
                    String mode = rgMode.getCheckedRadioButtonId() == rbOnline.getId()
                            ? "online" : "in_person";
                    String locOrLink = etLocLink.getText() == null ? "" : etLocLink.getText().toString().trim();
                    if (locOrLink.isEmpty()) locOrLink = defaultLocation;
                    String notes = etNotes.getText() == null ? "" : etNotes.getText().toString().trim();

                    JsonObject payload = new JsonObject();
                    payload.addProperty("scheduled_at", scheduledAt);
                    payload.addProperty("meeting_type", mode);
                    payload.addProperty("location_or_link", locOrLink);
                    if (!notes.isEmpty()) payload.addProperty("notes", notes);

                    btnSaveStatus.setEnabled(false);
                    btnSaveStatus.setText("Scheduling…");

                    new CompanyRepository(requireContext()).scheduleInterview(appId, payload,
                            new CompanyRepository.JsonResult() {
                                @Override
                                public void onSuccess(@NonNull JsonObject body) {
                                    if (!isAdded()) return;
                                    Toast.makeText(requireContext(),
                                            "Interview scheduled with " + candidateName + "! 🎉",
                                            Toast.LENGTH_SHORT).show();
                                    if (listener != null) listener.onApplicantUpdated();
                                    dismissAllowingStateLoss();
                                }

                                @Override
                                public void onError(@NonNull ApiError error) {
                                    if (!isAdded()) return;
                                    btnSaveStatus.setEnabled(true);
                                    btnSaveStatus.setText("Save Status Change  →");
                                    Toast.makeText(requireContext(), error.message, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String shortenUniversity(String uni) {
        if (uni == null || uni.trim().isEmpty()) return "";
        String trimmed = uni.trim();
        if (trimmed.length() <= 8) return trimmed.toUpperCase(Locale.ROOT);
        String[] parts = trimmed.split("\\s+");
        StringBuilder acronym = new StringBuilder();
        for (String p : parts) {
            if (!p.isEmpty() && Character.isUpperCase(p.charAt(0)) && !"of".equalsIgnoreCase(p) && !"and".equalsIgnoreCase(p)) {
                acronym.append(p.charAt(0));
            }
        }
        return acronym.length() >= 2 ? acronym.toString() : trimmed.substring(0, Math.min(6, trimmed.length())).toUpperCase(Locale.ROOT);
    }

    private static String initials(String text) {
        String[] words = text.trim().split("\\s+");
        String first = words.length > 0 && !words[0].isEmpty() ? words[0].substring(0, 1) : "S";
        String second = words.length > 1 && !words[1].isEmpty() ? words[1].substring(0, 1) : "";
        return (first + second).toUpperCase(Locale.ROOT);
    }
}

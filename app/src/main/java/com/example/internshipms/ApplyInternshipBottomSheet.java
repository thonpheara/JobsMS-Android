package com.example.internshipms;

import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.Html;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.example.internshipms.network.ApiError;
import com.example.internshipms.repository.StudentRepository;
import com.example.internshipms.session.SessionManager;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.JsonObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;

import retrofit2.Call;

public class ApplyInternshipBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_POST_ID = "arg_post_id";
    private static final String ARG_TITLE = "arg_title";
    private static final String ARG_COMPANY = "arg_company";
    private static final String ARG_LOCATION = "arg_location";
    private static final int MIN_CHARS = 20;

    private TextView tvCvFilename;
    private TextView tvCvBadge;
    private TextView tvCvMeta;
    private byte[] attachedPdfBytes;
    private String attachedPdfName;
    private Call<JsonObject> applyCall;
    @Nullable
    private Runnable onAppliedListener;

    private final ActivityResultLauncher<String[]> resumePicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onResumePicked);

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null) {
            View sheet = getDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            }
        }
    }

    public static void show(FragmentManager fm, String title, String company, String location) {
        show(fm, 0, title, company, location, null);
    }

    public static void show(FragmentManager fm, int postId, String title, String company,
                            String location, @Nullable Runnable onApplied) {
        ApplyInternshipBottomSheet sheet = new ApplyInternshipBottomSheet();
        sheet.onAppliedListener = onApplied;
        Bundle args = new Bundle();
        args.putInt(ARG_POST_ID, postId);
        args.putString(ARG_TITLE, title);
        args.putString(ARG_COMPANY, company);
        args.putString(ARG_LOCATION, location);
        sheet.setArguments(args);
        sheet.show(fm, "apply_internship_sheet");
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_apply_internship, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        Bundle args = getArguments();
        int postId = args != null ? args.getInt(ARG_POST_ID, 0) : 0;
        String title = args != null ? args.getString(ARG_TITLE, "Internship Position")
                : "Internship Position";
        String company = args != null ? args.getString(ARG_COMPANY, "Company")
                : "Company";
        String location = args != null ? args.getString(ARG_LOCATION, "Cambodia")
                : "Cambodia";

        TextView tvInitials = view.findViewById(R.id.tvInitials);
        tvInitials.setText(initials(company));
        String logoUrl = com.example.internshipms.network.AvatarLoader
                .extractCompanyLogo(null, null, company);
        com.example.internshipms.network.AvatarLoader.bind(
                logoUrl,
                view.findViewById(R.id.ivCompanyLogo),
                tvInitials);
        ((TextView) view.findViewById(R.id.tvRoleTitle)).setText(title);
        ((TextView) view.findViewById(R.id.tvCompanyInfo)).setText(company + " • " + location);

        TextView tvProTip = view.findViewById(R.id.tvProTip);
        tvProTip.setText(Html.fromHtml(
                "<b>Pro-tip:</b> Highlight specific GitHub repo links or semester coursework.",
                Html.FROM_HTML_MODE_COMPACT));

        ((TextView) view.findViewById(R.id.tvPrivacyNotice)).setText(
                "Shared exclusively with " + company
                        + " recruiting team under Internship Data Privacy standards.");

        tvCvFilename = view.findViewById(R.id.tvCvFilename);
        tvCvBadge = view.findViewById(R.id.tvCvBadge);
        tvCvMeta = view.findViewById(R.id.tvCvMeta);

        TextView tvCohortBadge = view.findViewById(R.id.tvCohortBadge);
        android.content.SharedPreferences prefs = requireContext().getSharedPreferences(
                EditStudentProfileActivity.PREF_PROFILE, android.content.Context.MODE_PRIVATE);
        bindProfileResumeUi(
                prefs.getString("resume_path", ""),
                prefs.getString(EditStudentProfileActivity.KEY_HEADLINE, ""),
                prefs.getString(EditStudentProfileActivity.KEY_UNIVERSITY, ""),
                prefs.getString("cohort_year", ""),
                tvCohortBadge);

        new StudentRepository(requireContext()).profile(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (!isAdded() || attachedPdfBytes != null) return;
                com.google.gson.JsonObject d = com.example.internshipms.network.Json.data(body);
                com.google.gson.JsonObject student = com.example.internshipms.network.Json.obj(d, "student");
                if (student == null) student = d;
                String resumePath = com.example.internshipms.network.Json.str(student, "", "resume_path", "cv_path", "resume_url");
                String major = com.example.internshipms.network.Json.str(student, "", "major");
                String dept = com.example.internshipms.network.Json.str(student, "", "department");
                String cohort = com.example.internshipms.network.Json.str(student, "", "cohort_year");
                bindProfileResumeUi(resumePath, major, dept, cohort, tvCohortBadge);
            }

            @Override
            public void onError(@NonNull ApiError error) {
            }
        });

        TextView tvCharCounter = view.findViewById(R.id.tvCharCounter);
        TextInputLayout tilCoverLetter = view.findViewById(R.id.tilCoverLetter);
        TextInputEditText etCoverLetter = view.findViewById(R.id.etCoverLetter);
        tvCharCounter.setText("0 / " + MIN_CHARS + " chars min");

        etCoverLetter.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                int len = s == null ? 0 : s.toString().trim().length();
                if (len >= MIN_CHARS) {
                    tilCoverLetter.setError(null);
                    tvCharCounter.setText("✓ " + len + " chars");
                    tvCharCounter.setTextColor(androidx.core.content.ContextCompat.getColor(
                            requireContext(), R.color.tint_green));
                    tvCharCounter.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            android.graphics.Color.parseColor("#ECFDF5")));
                } else {
                    tvCharCounter.setText(len + " / " + MIN_CHARS + " chars min");
                    tvCharCounter.setTextColor(androidx.core.content.ContextCompat.getColor(
                            requireContext(), R.color.nav_unselected));
                    tvCharCounter.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            android.graphics.Color.parseColor("#F1F5F9")));
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        view.findViewById(R.id.btnAttachCv).setOnClickListener(v -> resumePicker.launch(new String[]{
                "application/pdf",
                "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        }));
        view.findViewById(R.id.btnClose).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.btnCancel).setOnClickListener(v -> dismiss());

        MaterialButton btnSubmit = view.findViewById(R.id.btnSubmitApplication);
        btnSubmit.setOnClickListener(v -> {
            String letter = etCoverLetter.getText() == null ? "" : etCoverLetter.getText().toString().trim();
            if (letter.length() < MIN_CHARS) {
                tilCoverLetter.setError("Please enter at least " + MIN_CHARS + " characters.");
                return;
            }
            if (postId <= 0) {
                Toast.makeText(requireContext(), "Application sent to " + company + "!", Toast.LENGTH_SHORT).show();
                dismiss();
                return;
            }

            btnSubmit.setEnabled(false);
            btnSubmit.setText("Submitting...");
            StudentRepository repo = new StudentRepository(requireContext());
            applyCall = repo.applyPost(postId, letter, attachedPdfBytes, attachedPdfName,
                    new StudentRepository.JsonResult() {
                        @Override
                        public void onSuccess(@NonNull JsonObject body) {
                            if (!isAdded()) return;
                            Toast.makeText(requireContext(),
                                    "Application submitted to " + company + "!",
                                    Toast.LENGTH_SHORT).show();
                            if (onAppliedListener != null) onAppliedListener.run();
                            dismiss();
                        }

                        @Override
                        public void onError(@NonNull ApiError error) {
                            if (!isAdded()) return;
                            btnSubmit.setEnabled(true);
                            btnSubmit.setText("Confirm & Send Application");
                            Toast.makeText(requireContext(), error.message, Toast.LENGTH_LONG).show();
                        }
                    });
        });
    }

    private void onResumePicked(@Nullable Uri uri) {
        if (uri == null || !isAdded()) return;
        String displayName = "Custom_Resume.pdf";
        long sizeBytes = -1;
        try (Cursor cursor = requireContext().getContentResolver()
                .query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0) {
                    String n = cursor.getString(nameIndex);
                    if (n != null && !n.isEmpty()) displayName = n;
                }
                int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    sizeBytes = cursor.getLong(sizeIndex);
                }
            }
        } catch (Exception ignored) {
        }

        if (sizeBytes > 5L * 1024L * 1024L) {
            Toast.makeText(requireContext(),
                    "File exceeds 5MB limit. Please choose a smaller PDF or DOCX.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        try (InputStream in = requireContext().getContentResolver().openInputStream(uri)) {
            if (in != null) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int n;
                while ((n = in.read(chunk)) != -1) {
                    buffer.write(chunk, 0, n);
                }
                byte[] bytes = buffer.toByteArray();
                if (bytes.length > 5 * 1024 * 1024) {
                    Toast.makeText(requireContext(),
                            "File exceeds 5MB limit. Please choose a smaller PDF or DOCX.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                attachedPdfBytes = bytes;
                attachedPdfName = displayName;
            }
        } catch (Exception ignored) {
        }

        tvCvFilename.setText(displayName);
        tvCvBadge.setText("✓ Custom attached");
        String ext = "PDF";
        int dot = displayName.lastIndexOf('.');
        if (dot >= 0 && dot < displayName.length() - 1) {
            ext = displayName.substring(dot + 1).toUpperCase(Locale.US);
        }
        String sizeText = sizeBytes > 0
                ? String.format(Locale.US, "%s • %.1f MB • Just attached", ext, sizeBytes / (1024f * 1024f))
                : ext + " • Just attached";
        tvCvMeta.setText(sizeText);
    }

    @Override
    public void onDestroyView() {
        if (applyCall != null) applyCall.cancel();
        super.onDestroyView();
    }

    private void bindProfileResumeUi(String resumePath, String major, String dept,
                                     String cohort, @Nullable TextView tvCohortBadge) {
        if (tvCohortBadge != null) {
            if (cohort != null && !cohort.trim().isEmpty() && !"—".equals(cohort.trim())) {
                tvCohortBadge.setVisibility(View.VISIBLE);
                tvCohortBadge.setText("Cohort " + cohort.trim());
            } else {
                tvCohortBadge.setVisibility(View.GONE);
            }
        }
        if (attachedPdfBytes != null) return;

        if (resumePath != null && !resumePath.trim().isEmpty()) {
            int slash = resumePath.lastIndexOf('/');
            String name = slash >= 0 ? resumePath.substring(slash + 1) : resumePath;
            name = name.replaceFirst("^\\d+_", "");
            tvCvFilename.setText(name);
            tvCvBadge.setText("✓ Ready from profile");
            StringBuilder meta = new StringBuilder();
            if (dept != null && !dept.trim().isEmpty() && !"—".equals(dept.trim())) {
                meta.append(dept.trim());
            }
            if (major != null && !major.trim().isEmpty() && !"—".equals(major.trim())
                    && !"Student Intern".equalsIgnoreCase(major.trim())) {
                if (meta.length() > 0) meta.append(" • ");
                meta.append(major.trim());
            }
            tvCvMeta.setText(meta.length() > 0 ? meta.toString() : "Saved in your student profile");
        } else {
            tvCvFilename.setText("No profile resume uploaded");
            tvCvBadge.setText("Attach PDF below");
            tvCvMeta.setText("Upload a PDF resume in Profile or attach one below.");
        }
    }

    private static String initials(String text) {
        String[] words = text.trim().split("[\\s/(]+");
        String first = words.length > 0 && !words[0].isEmpty() ? words[0].substring(0, 1) : "I";
        String second = words.length > 1 && !words[1].isEmpty() ? words[1].substring(0, 1) : "";
        return (first + second).toUpperCase(Locale.ROOT);
    }
}

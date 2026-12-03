package com.example.internshipms;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.JsonObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import retrofit2.Call;

public class EditStudentProfileActivity extends AppCompatActivity {

    public static final String PREF_PROFILE = "student_profile_prefs";
    public static final String KEY_HEADLINE = "headline";
    public static final String KEY_UNIVERSITY = "university";
    public static final String KEY_GPA = "gpa";
    public static final String KEY_FULL_NAME = "full_name";
    public static final String KEY_EMAIL = "email";
    public static final String KEY_PHONE = "phone";
    public static final String KEY_ADDRESS = "address";
    public static final String KEY_LANGUAGES = "languages";

    private StudentRepository repository;
    private Call<JsonObject> profileCall;
    private Call<JsonObject> saveCall;

    private TextInputEditText etHeadline, etUniversity, etCohortYear, etGpa,
            etFullName, etStudentId, etEmail, etPhone, etAddress, etLanguages;
    private TextInputLayout tilFullName, tilGpa, tilCohortYear;
    private TextView tvAvatarInitials, btnTopSave;
    private MaterialButton btnSave;
    private ImageView ivAvatarPreview;
    private ChipGroup chipGroupPreviewLanguages;
    private final List<String> currentSkills = new ArrayList<>();

    private final ActivityResultLauncher<String> photoPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::onPhotoPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_edit_student_profile);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        repository = new StudentRepository(this);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnCancel).setOnClickListener(v -> finish());

        ivAvatarPreview = findViewById(R.id.ivAvatarPreview);
        tvAvatarInitials = findViewById(R.id.tvAvatarInitials);
        chipGroupPreviewLanguages = findViewById(R.id.chipGroupPreviewLanguages);
        btnTopSave = findViewById(R.id.btnTopSave);
        btnSave = findViewById(R.id.btnSave);

        tilFullName = findViewById(R.id.tilFullName);
        tilGpa = findViewById(R.id.tilGpa);
        tilCohortYear = findViewById(R.id.tilCohortYear);

        etHeadline = findViewById(R.id.etHeadline);
        etUniversity = findViewById(R.id.etUniversity);
        etCohortYear = findViewById(R.id.etCohortYear);
        etGpa = findViewById(R.id.etGpa);
        etFullName = findViewById(R.id.etFullName);
        etStudentId = findViewById(R.id.etStudentId);
        etEmail = findViewById(R.id.etEmail);
        etPhone = findViewById(R.id.etPhone);
        etAddress = findViewById(R.id.etAddress);
        etLanguages = findViewById(R.id.etLanguages);

        loadCachedFields();
        fetchLiveProfile();

        etFullName.addTextChangedListener(new SimpleWatcher(() -> {
            tilFullName.setError(null);
            tvAvatarInitials.setText(initials(text(etFullName)));
        }));
        etGpa.addTextChangedListener(new SimpleWatcher(() -> tilGpa.setError(null)));
        etCohortYear.addTextChangedListener(new SimpleWatcher(() -> tilCohortYear.setError(null)));
        etLanguages.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && event.getAction() == android.view.KeyEvent.ACTION_DOWN)) {
                commitSkillInput();
                return true;
            }
            return false;
        });
        View btnAddSkill = findViewById(R.id.btnAddSkill);
        if (btnAddSkill != null) {
            btnAddSkill.setOnClickListener(v -> commitSkillInput());
        }

        View.OnClickListener pickPhoto = v -> photoPicker.launch("image/*");
        findViewById(R.id.btnChangePhoto).setOnClickListener(pickPhoto);
        findViewById(R.id.btnUploadPhotoPill).setOnClickListener(pickPhoto);
        btnSave.setOnClickListener(v -> saveChanges());
        btnTopSave.setOnClickListener(v -> saveChanges());
    }

    private void loadCachedFields() {
        SharedPreferences prefs = getSharedPreferences(PREF_PROFILE, MODE_PRIVATE);
        SessionManager session = SessionManager.get(this);

        String fullName = cleanVal(prefs.getString(KEY_FULL_NAME, session.getName()));
        String email = cleanVal(prefs.getString(KEY_EMAIL, session.getEmail()));
        String major = cleanVal(prefs.getString(KEY_HEADLINE, ""));
        String dept = cleanVal(prefs.getString(KEY_UNIVERSITY, ""));
        String cohort = cleanVal(prefs.getString("cohort_year", ""));
        String studentId = cleanVal(prefs.getString("student_id_number", ""));
        String gpa = cleanVal(prefs.getString(KEY_GPA, ""));
        String phone = cleanVal(prefs.getString(KEY_PHONE, ""));
        String bio = cleanVal(prefs.getString("bio", ""));
        String skills = cleanSkillsCsv(prefs.getString(KEY_LANGUAGES, ""));

        bindFields(fullName, email, major, dept, cohort, studentId, gpa, phone, bio, skills,
                session.getAvatarUrl());
    }

    private void fetchLiveProfile() {
        if (profileCall != null) profileCall.cancel();
        profileCall = repository.profile(new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (isFinishing() || isDestroyed()) return;
                JsonObject d = Json.data(body);
                JsonObject user = Json.obj(d, "user");
                JsonObject student = Json.obj(d, "student");
                if (student == null) student = d;

                SessionManager session = SessionManager.get(EditStudentProfileActivity.this);
                String name = cleanVal(Json.str(user, session.getName(), "name"));
                String email = cleanVal(Json.str(user, session.getEmail(), "email"));
                String avatarUrl = AvatarLoader.extractUrl(user, student);
                if (avatarUrl != null) session.setAvatarUrl(avatarUrl);

                String major = cleanVal(Json.str(student, "", "major"));
                String dept = cleanVal(Json.str(student, "", "department"));
                String cohort = cleanVal(Json.str(student, "", "cohort_year"));
                String studentId = cleanVal(Json.str(student, "", "student_id_number"));
                String gpa = cleanVal(Json.str(student, "", "gpa"));
                String phone = cleanVal(Json.str(student, "", "phone"));
                String bio = cleanVal(Json.str(student, "", "bio"));
                String skills = cleanSkillsCsv(StudentProfileActivity.extractSkillsCsv(student));

                bindFields(name, email, major, dept, cohort, studentId, gpa, phone, bio, skills,
                        avatarUrl != null ? avatarUrl : session.getAvatarUrl());
            }

            @Override
            public void onError(@NonNull ApiError error) {
                // Keep cached display
            }
        });
    }

    private void bindFields(String fullName, String email, String major, String dept,
                            String cohort, String studentId, String gpa, String phone,
                            String bio, String skills, @Nullable String avatarUrl) {
        etFullName.setText(fullName);
        etEmail.setText(email);
        etHeadline.setText(major);
        etUniversity.setText(dept);
        etCohortYear.setText(cohort);
        etStudentId.setText(studentId);
        etGpa.setText("0.00".equals(gpa) ? "" : gpa);
        etPhone.setText(phone);
        etAddress.setText(bio);
        etLanguages.setText("");

        currentSkills.clear();
        currentSkills.addAll(parseCleanSkills(skills));

        tvAvatarInitials.setText(initials(fullName));
        AvatarLoader.bind(avatarUrl, ivAvatarPreview, tvAvatarInitials);
        renderSkillPreview();
        renderSuggestedSkills();
    }

    private void commitSkillInput() {
        String raw = text(etLanguages);
        if (raw.isEmpty()) return;
        boolean added = false;
        for (String item : parseCleanSkills(raw)) {
            if (!hasSkill(item)) {
                currentSkills.add(item);
                added = true;
            }
        }
        etLanguages.setText("");
        if (added) {
            renderSkillPreview();
            renderSuggestedSkills();
        }
    }

    private boolean hasSkill(String skill) {
        String key = normalizeSkillKey(skill);
        for (String existing : currentSkills) {
            if (normalizeSkillKey(existing).equals(key)) return true;
        }
        return false;
    }

    private void renderSkillPreview() {
        TextView tvCount = findViewById(R.id.tvEditSkillsCountBadge);
        if (tvCount != null) {
            tvCount.setText(currentSkills.size() + (currentSkills.size() == 1 ? " Skill" : " Skills"));
        }
        if (chipGroupPreviewLanguages == null) return;
        chipGroupPreviewLanguages.removeAllViews();

        float density = getResources().getDisplayMetrics().density;
        float radiusPx = 14f * density;
        int softBg = Color.parseColor("#F0FDF4");
        int softStroke = Color.parseColor("#BBF7D0");
        int textGreen = Color.parseColor("#047857");

        for (String label : currentSkills) {
            Chip chip = new Chip(this);
            chip.setText(label);
            chip.setTextSize(11.5f);
            chip.setTypeface(chip.getTypeface(), android.graphics.Typeface.BOLD);
            chip.setChipBackgroundColor(ColorStateList.valueOf(softBg));
            chip.setChipStrokeColor(ColorStateList.valueOf(softStroke));
            chip.setChipStrokeWidth(1f * density);
            chip.setTextColor(textGreen);
            chip.setChipCornerRadius(radiusPx);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setCloseIconVisible(true);
            chip.setCloseIconTint(ColorStateList.valueOf(textGreen));
            chip.setOnCloseIconClickListener(v -> removeSkill(label));
            chipGroupPreviewLanguages.addView(chip);
        }
    }

    private void renderSuggestedSkills() {
        ChipGroup group = findViewById(R.id.chipGroupSuggestedSkills);
        View labelView = findViewById(R.id.tvSuggestionsLabel);
        if (group == null) return;
        group.removeAllViews();

        String[] suggestions = {
                "PHP", "Laravel", "JavaScript", "TypeScript", "React", "Python",
                "Node.js", "Flutter", "MySQL", "PostgreSQL", "Docker", "REST API", "Figma", "Git"
        };
        int idleBg = ContextCompat.getColor(this, R.color.bg_page);
        int idleText = ContextCompat.getColor(this, R.color.nav_unselected);
        int strokeSoft = ContextCompat.getColor(this, R.color.stroke_soft);
        float density = getResources().getDisplayMetrics().density;

        int shown = 0;
        for (String skill : suggestions) {
            if (hasSkill(skill)) continue;
            if (shown >= 8) break;
            Chip chip = new Chip(this);
            chip.setText("+ " + skill);
            chip.setTextSize(11f);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setChipCornerRadius(14f * density);
            chip.setChipBackgroundColor(ColorStateList.valueOf(idleBg));
            chip.setTextColor(idleText);
            chip.setChipStrokeColor(ColorStateList.valueOf(strokeSoft));
            chip.setChipStrokeWidth(density * 1f);
            chip.setOnClickListener(v -> addSkill(skill));
            group.addView(chip);
            shown++;
        }

        int vis = shown > 0 ? View.VISIBLE : View.GONE;
        group.setVisibility(vis);
        if (labelView != null) labelView.setVisibility(vis);
    }

    private void addSkill(String skill) {
        if (!hasSkill(skill)) {
            currentSkills.add(skill);
            renderSkillPreview();
            renderSuggestedSkills();
        }
    }

    private void removeSkill(String skill) {
        String targetKey = normalizeSkillKey(skill);
        for (int i = currentSkills.size() - 1; i >= 0; i--) {
            if (normalizeSkillKey(currentSkills.get(i)).equals(targetKey)) {
                currentSkills.remove(i);
            }
        }
        renderSkillPreview();
        renderSuggestedSkills();
    }

    private void onPhotoPicked(@Nullable Uri uri) {
        if (uri == null) return;
        ivAvatarPreview.setVisibility(View.VISIBLE);
        tvAvatarInitials.setVisibility(View.GONE);
        ivAvatarPreview.setImageURI(uri);

        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return;
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = in.read(chunk)) != -1) buf.write(chunk, 0, n);
            String mime = getContentResolver().getType(uri);
            repository.updateAvatar(buf.toByteArray(), "avatar.jpg", mime,
                    new StudentRepository.JsonResult() {
                        @Override
                        public void onSuccess(@NonNull JsonObject body) {
                            JsonObject d = Json.data(body);
                            JsonObject u = Json.obj(d, "user");
                            String url = AvatarLoader.extractUrl(u, d);
                            if (url != null) {
                                AvatarLoader.invalidateCache();
                                SessionManager.get(EditStudentProfileActivity.this).setAvatarUrl(url);
                            }
                            Toast.makeText(EditStudentProfileActivity.this,
                                    "Profile photo updated!", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(@NonNull ApiError error) {
                            Toast.makeText(EditStudentProfileActivity.this,
                                    error.message, Toast.LENGTH_LONG).show();
                        }
                    });
        } catch (Exception ignored) {
        }
    }

    private void saveChanges() {
        tilFullName.setError(null);
        tilGpa.setError(null);
        tilCohortYear.setError(null);

        String fullName = text(etFullName);
        String major = text(etHeadline);
        String department = text(etUniversity);
        String cohortYear = text(etCohortYear);
        String studentId = text(etStudentId);
        String gpaStr = text(etGpa);
        commitSkillInput();
        String phone = text(etPhone);
        String bio = text(etAddress);
        String skillsClean = TextUtils.join(", ", currentSkills);

        boolean ok = true;
        if (fullName.isEmpty()) {
            tilFullName.setError(getString(R.string.error_required));
            ok = false;
        }
        if (!gpaStr.isEmpty()) {
            try {
                double g = Double.parseDouble(gpaStr);
                if (g < 0.0 || g > 4.0) {
                    tilGpa.setError("0.00 - 4.00");
                    ok = false;
                }
            } catch (NumberFormatException e) {
                tilGpa.setError("Invalid GPA");
                ok = false;
            }
        }
        if (!cohortYear.isEmpty()) {
            try {
                int y = Integer.parseInt(cohortYear);
                if (y < 2000 || y > 2099) {
                    tilCohortYear.setError("2000 - 2099");
                    ok = false;
                }
            } catch (NumberFormatException e) {
                tilCohortYear.setError("Invalid year");
                ok = false;
            }
        }
        if (!ok) return;

        JsonObject payload = new JsonObject();
        payload.addProperty("name", fullName);
        if (!studentId.isEmpty()) payload.addProperty("student_id_number", studentId);
        if (!department.isEmpty()) payload.addProperty("department", department);
        if (!major.isEmpty()) payload.addProperty("major", major);
        if (!cohortYear.isEmpty()) payload.addProperty("cohort_year", Integer.parseInt(cohortYear));
        if (!gpaStr.isEmpty()) payload.addProperty("gpa", Double.parseDouble(gpaStr));
        if (!phone.isEmpty()) payload.addProperty("phone", phone);
        payload.addProperty("skills", skillsClean);
        payload.addProperty("bio", bio);

        setSaving(true);
        if (saveCall != null) saveCall.cancel();
        saveCall = repository.updateProfile(payload, new StudentRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (isFinishing() || isDestroyed()) return;
                setSaving(false);
                SessionManager.get(EditStudentProfileActivity.this).setName(fullName);
                getSharedPreferences(PREF_PROFILE, MODE_PRIVATE).edit()
                        .putString(KEY_FULL_NAME, fullName)
                        .putString(KEY_HEADLINE, major)
                        .putString(KEY_UNIVERSITY, department)
                        .putString("cohort_year", cohortYear)
                        .putString("student_id_number", studentId)
                        .putString(KEY_GPA, gpaStr.isEmpty() ? "0.00" : gpaStr)
                        .putString(KEY_PHONE, phone)
                        .putString("bio", bio)
                        .putString(KEY_LANGUAGES, skillsClean)
                        .apply();

                Toast.makeText(EditStudentProfileActivity.this,
                        "Profile updated successfully!", Toast.LENGTH_SHORT).show();
                setResult(RESULT_OK);
                finish();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (isFinishing() || isDestroyed()) return;
                setSaving(false);
                String nameErr = error.fieldErrors.get("name");
                String gpaErr = error.fieldErrors.get("gpa");
                String cohortErr = error.fieldErrors.get("cohort_year");
                if (nameErr != null) tilFullName.setError(nameErr);
                if (gpaErr != null) tilGpa.setError(gpaErr);
                if (cohortErr != null) tilCohortYear.setError(cohortErr);
                if (nameErr == null && gpaErr == null && cohortErr == null) {
                    Toast.makeText(EditStudentProfileActivity.this,
                            error.message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void setSaving(boolean saving) {
        btnSave.setEnabled(!saving);
        btnTopSave.setEnabled(!saving);
        btnSave.setText(saving ? "Saving..." : "✓  Save Profile Changes");
        btnTopSave.setText(saving ? "..." : "Save");
    }

    private static List<String> parseCleanSkills(@Nullable String rawCsv) {
        List<String> out = new ArrayList<>();
        if (rawCsv == null || rawCsv.trim().isEmpty()) return out;
        Set<String> seen = new HashSet<>();
        for (String raw : rawCsv.split(",")) {
            String label = raw.trim()
                    .replaceFirst("(?i)^(or|and)\\s+", "")
                    .replaceAll("[.;]+$", "")
                    .trim();
            if (label.isEmpty()) continue;
            if (seen.add(normalizeSkillKey(label))) {
                out.add(label);
            }
        }
        return out;
    }

    private static String cleanSkillsCsv(@Nullable String rawCsv) {
        return TextUtils.join(", ", parseCleanSkills(rawCsv));
    }

    private static String normalizeSkillKey(String label) {
        return label.toLowerCase(Locale.ROOT).replaceAll("[\\s._-]+", "");
    }

    private static String cleanVal(@Nullable String val) {
        if (val == null) return "";
        String t = val.trim();
        return ("—".equals(t) || "-".equals(t) || "null".equalsIgnoreCase(t)) ? "" : t;
    }

    private static String text(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private static String initials(String text) {
        if (text == null || text.trim().isEmpty()) return "ST";
        String[] words = text.trim().split("\\s+");
        String first = words.length > 0 && !words[0].isEmpty() ? words[0].substring(0, 1) : "S";
        String second = words.length > 1 && !words[1].isEmpty() ? words[1].substring(0, 1) : "";
        return (first + second).toUpperCase(Locale.ROOT);
    }

    @Override
    protected void onDestroy() {
        if (profileCall != null) profileCall.cancel();
        if (saveCall != null) saveCall.cancel();
        super.onDestroy();
    }

    private static class SimpleWatcher implements TextWatcher {
        private final Runnable callback;

        SimpleWatcher(Runnable callback) {
            this.callback = callback;
        }

        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
            callback.run();
        }
        @Override public void afterTextChanged(Editable s) {}
    }
}

package com.example.internshipms;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.example.internshipms.network.ApiError;
import com.example.internshipms.network.Json;
import com.example.internshipms.repository.CompanyRepository;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class ScheduleInterviewBottomSheet extends BottomSheetDialogFragment {

    public interface OnInterviewSavedListener {
        void onInterviewSaved();
    }

    private static final String ARG_APP_ID = "arg_app_id";
    private static final String ARG_INTERVIEW_ID = "arg_interview_id";
    private static final String ARG_CANDIDATE_NAME = "arg_candidate_name";
    private static final String ARG_ROLE_TITLE = "arg_role_title";
    private static final String ARG_DEFAULT_LOCATION = "arg_default_location";
    private static final String ARG_INTERVIEW_JSON = "arg_interview_json";

    private static final DateTimeFormatter DISPLAY_DATE_FMT =
            DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US);
    private static final DateTimeFormatter DISPLAY_TIME_FMT =
            DateTimeFormatter.ofPattern("hh:mm a", Locale.US);

    private OnInterviewSavedListener listener;

    private LocalDate pickedDate = LocalDate.now().plusDays(1);
    private int pickedHour = 10;
    private int pickedMinute = 0;

    private TextView tvPickedDate;
    private TextView tvPickedTime;
    private ChipGroup chipGroupQuickTime;
    private Chip chipTime0900, chipTime1000, chipTime1400, chipTime1530;
    private Chip chipModeInPerson, chipModeOnline;
    private TextView tvLocationLabel;
    private ImageView ivLocationIcon;
    private EditText etLocation;
    private EditText etNotes;
    private MaterialButton btnSubmit;

    private String defaultLocation = "Phnom Penh Office";
    private boolean updatingQuickChips = false;

    public static void show(@NonNull FragmentManager fm,
                            int appId,
                            int existingInterviewId,
                            @NonNull String candidateName,
                            @Nullable String roleTitle,
                            @Nullable String defaultLocation,
                            @Nullable JsonObject existingInterview,
                            @Nullable OnInterviewSavedListener listener) {
        ScheduleInterviewBottomSheet sheet = new ScheduleInterviewBottomSheet();
        Bundle args = new Bundle();
        args.putInt(ARG_APP_ID, appId);
        args.putInt(ARG_INTERVIEW_ID, existingInterviewId);
        args.putString(ARG_CANDIDATE_NAME, candidateName);
        args.putString(ARG_ROLE_TITLE, roleTitle != null ? roleTitle : "");
        args.putString(ARG_DEFAULT_LOCATION,
                defaultLocation != null && !defaultLocation.trim().isEmpty()
                        ? defaultLocation.trim() : "Phnom Penh Office");
        if (existingInterview != null) {
            args.putString(ARG_INTERVIEW_JSON, existingInterview.toString());
        }
        sheet.setArguments(args);
        sheet.listener = listener;
        sheet.show(fm, "schedule_interview_sheet");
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

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_schedule_interview, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments() != null ? getArguments() : new Bundle();
        int appId = args.getInt(ARG_APP_ID, 0);
        int existingInterviewId = args.getInt(ARG_INTERVIEW_ID, 0);
        String candidateName = args.getString(ARG_CANDIDATE_NAME, "Candidate");
        String roleTitle = args.getString(ARG_ROLE_TITLE, "");
        defaultLocation = args.getString(ARG_DEFAULT_LOCATION, "Phnom Penh Office");
        boolean isReschedule = existingInterviewId > 0;

        JsonObject existingInterview = null;
        String rawInterview = args.getString(ARG_INTERVIEW_JSON, null);
        if (rawInterview != null && !rawInterview.isEmpty()) {
            try {
                existingInterview = JsonParser.parseString(rawInterview).getAsJsonObject();
            } catch (Exception ignored) {
            }
        }

        TextView tvTitle = view.findViewById(R.id.tvScheduleTitle);
        TextView tvSubtitle = view.findViewById(R.id.tvScheduleSubtitle);
        tvPickedDate = view.findViewById(R.id.tvPickedDate);
        tvPickedTime = view.findViewById(R.id.tvPickedTime);
        chipGroupQuickTime = view.findViewById(R.id.chipGroupQuickTime);
        chipTime0900 = view.findViewById(R.id.chipTime0900);
        chipTime1000 = view.findViewById(R.id.chipTime1000);
        chipTime1400 = view.findViewById(R.id.chipTime1400);
        chipTime1530 = view.findViewById(R.id.chipTime1530);
        chipModeInPerson = view.findViewById(R.id.chipModeInPerson);
        chipModeOnline = view.findViewById(R.id.chipModeOnline);
        tvLocationLabel = view.findViewById(R.id.tvLocationLabel);
        ivLocationIcon = view.findViewById(R.id.ivLocationIcon);
        etLocation = view.findViewById(R.id.etInterviewLocation);
        etNotes = view.findViewById(R.id.etInterviewNotes);
        btnSubmit = view.findViewById(R.id.btnSubmitSchedule);

        tvTitle.setText(isReschedule ? "Reschedule Interview" : "Schedule Interview");
        tvSubtitle.setText(roleTitle.isEmpty() ? candidateName : candidateName + " • " + roleTitle);
        btnSubmit.setText(isReschedule ? "Update Schedule" : "Send Invitation");
        btnSubmit.setIconResource(isReschedule ? R.drawable.ic_check : R.drawable.ic_send);

        // Pre-populate from existing interview if rescheduling
        boolean isOnlineInitially = false;
        String initialLoc = defaultLocation;
        String initialNotes = "";
        if (existingInterview != null) {
            String schedRaw = Json.str(existingInterview, null, "scheduled_at", "interview_date");
            parseExistingDateTime(schedRaw);
            String modeRaw = Json.str(existingInterview, "in_person", "meeting_type", "type");
            isOnlineInitially = "online".equalsIgnoreCase(modeRaw);
            String loc = Json.str(existingInterview, null, "location_or_link");
            if (loc != null && !loc.trim().isEmpty()) {
                initialLoc = loc.trim();
            }
            String notes = Json.str(existingInterview, null, "notes");
            if (notes != null && !notes.trim().isEmpty()) {
                initialNotes = notes.trim();
            }
        }

        updateDateTimeLabels();
        syncQuickTimeChips();

        if (isOnlineInitially) {
            chipModeOnline.setChecked(true);
            applyModeUi(true, false);
        } else {
            chipModeInPerson.setChecked(true);
            applyModeUi(false, false);
        }
        etLocation.setText(initialLoc);
        if (!initialNotes.isEmpty()) {
            etNotes.setText(initialNotes);
        }

        // Listeners
        view.findViewById(R.id.btnCloseSchedule).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.btnCancelSchedule).setOnClickListener(v -> dismiss());

        view.findViewById(R.id.cardPickDate).setOnClickListener(v -> openMaterialDatePicker());
        view.findViewById(R.id.cardPickTime).setOnClickListener(v -> openMaterialTimePicker());

        chipGroupQuickTime.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (updatingQuickChips || checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipTime0900) {
                pickedHour = 9;
                pickedMinute = 0;
            } else if (id == R.id.chipTime1000) {
                pickedHour = 10;
                pickedMinute = 0;
            } else if (id == R.id.chipTime1400) {
                pickedHour = 14;
                pickedMinute = 0;
            } else if (id == R.id.chipTime1530) {
                pickedHour = 15;
                pickedMinute = 30;
            }
            updateDateTimeLabels();
        });

        ChipGroup cgMode = view.findViewById(R.id.chipGroupMeetingMode);
        cgMode.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            boolean online = checkedIds.get(0) == R.id.chipModeOnline;
            applyModeUi(online, true);
        });

        btnSubmit.setOnClickListener(v -> submitInterview(appId, existingInterviewId, candidateName));
    }

    private void parseExistingDateTime(@Nullable String raw) {
        if (raw == null || raw.trim().isEmpty()) return;
        try {
            String normalized = raw.trim().replace(" ", "T");
            if (normalized.length() >= 16) {
                LocalDateTime dt = LocalDateTime.parse(normalized.substring(0, 16));
                if (!dt.toLocalDate().isBefore(LocalDate.now())) {
                    pickedDate = dt.toLocalDate();
                }
                pickedHour = dt.getHour();
                pickedMinute = dt.getMinute();
            }
        } catch (Exception ignored) {
        }
    }

    private void applyModeUi(boolean isOnline, boolean updateFieldText) {
        if (isOnline) {
            tvLocationLabel.setText("MEETING LINK");
            ivLocationIcon.setImageResource(R.drawable.ic_videocam);
            etLocation.setHint("e.g. https://meet.google.com/abc-defg-hij");
            if (updateFieldText) {
                String current = etLocation.getText() != null ? etLocation.getText().toString().trim() : "";
                if (current.isEmpty() || current.equals(defaultLocation)) {
                    etLocation.setText("https://meet.google.com/");
                    etLocation.setSelection(etLocation.getText().length());
                }
            }
        } else {
            tvLocationLabel.setText("OFFICE LOCATION / ROOM");
            ivLocationIcon.setImageResource(R.drawable.ic_location);
            etLocation.setHint("e.g. Phnom Penh HQ, Room 3B");
            if (updateFieldText) {
                String current = etLocation.getText() != null ? etLocation.getText().toString().trim() : "";
                if (current.isEmpty() || current.startsWith("http://") || current.startsWith("https://")) {
                    etLocation.setText(defaultLocation);
                }
            }
        }
    }

    private void openMaterialDatePicker() {
        long initialMillis = pickedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        CalendarConstraints constraints = new CalendarConstraints.Builder()
                .setValidator(DateValidatorPointForward.now())
                .build();

        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText("Select Interview Date")
                .setSelection(initialMillis)
                .setCalendarConstraints(constraints)
                .build();

        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection != null) {
                pickedDate = Instant.ofEpochMilli(selection).atZone(ZoneOffset.UTC).toLocalDate();
                updateDateTimeLabels();
            }
        });
        picker.show(getChildFragmentManager(), "material_interview_date");
    }

    private void openMaterialTimePicker() {
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setHour(pickedHour)
                .setMinute(pickedMinute)
                .setTitleText("Select Interview Time")
                .build();

        picker.addOnPositiveButtonClickListener(v -> {
            pickedHour = picker.getHour();
            pickedMinute = picker.getMinute();
            updateDateTimeLabels();
            syncQuickTimeChips();
        });
        picker.show(getChildFragmentManager(), "material_interview_time");
    }

    private void updateDateTimeLabels() {
        tvPickedDate.setText(pickedDate.format(DISPLAY_DATE_FMT));
        LocalTime time = LocalTime.of(pickedHour, pickedMinute);
        tvPickedTime.setText(time.format(DISPLAY_TIME_FMT));
    }

    private void syncQuickTimeChips() {
        updatingQuickChips = true;
        chipGroupQuickTime.clearCheck();
        if (pickedHour == 9 && pickedMinute == 0) {
            chipTime0900.setChecked(true);
        } else if (pickedHour == 10 && pickedMinute == 0) {
            chipTime1000.setChecked(true);
        } else if (pickedHour == 14 && pickedMinute == 0) {
            chipTime1400.setChecked(true);
        } else if (pickedHour == 15 && pickedMinute == 30) {
            chipTime1530.setChecked(true);
        }
        updatingQuickChips = false;
    }

    private void submitInterview(int appId, int existingInterviewId, String candidateName) {
        boolean isOnline = chipModeOnline.isChecked();
        String mode = isOnline ? "online" : "in_person";
        String locOrLink = etLocation.getText() != null ? etLocation.getText().toString().trim() : "";
        String notes = etNotes.getText() != null ? etNotes.getText().toString().trim() : "";

        if (locOrLink.isEmpty()) {
            etLocation.setError(isOnline ? "Please enter a meeting link" : "Please enter an office location");
            etLocation.requestFocus();
            return;
        }

        // Prevent scheduling in the past
        LocalDateTime chosenDateTime = LocalDateTime.of(pickedDate, LocalTime.of(pickedHour, pickedMinute));
        if (chosenDateTime.isBefore(LocalDateTime.now(ZoneId.systemDefault()))) {
            Toast.makeText(requireContext(), "Please pick a future date and time.", Toast.LENGTH_SHORT).show();
            return;
        }

        String scheduledAt = String.format(Locale.US, "%04d-%02d-%02d %02d:%02d:00",
                pickedDate.getYear(), pickedDate.getMonthValue(), pickedDate.getDayOfMonth(),
                pickedHour, pickedMinute);

        JsonObject payload = new JsonObject();
        payload.addProperty("scheduled_at", scheduledAt);
        payload.addProperty("meeting_type", mode);
        payload.addProperty("location_or_link", locOrLink);
        if (!notes.isEmpty()) {
            payload.addProperty("notes", notes);
        }

        boolean isReschedule = existingInterviewId > 0;
        btnSubmit.setEnabled(false);
        btnSubmit.setText(isReschedule ? "Updating…" : "Sending…");

        CompanyRepository repo = new CompanyRepository(requireContext());
        CompanyRepository.JsonResult cb = new CompanyRepository.JsonResult() {
            @Override
            public void onSuccess(@NonNull JsonObject body) {
                if (!isAdded()) return;
                Toast.makeText(requireContext(),
                        isReschedule
                                ? "Interview schedule updated for " + candidateName
                                : "Interview scheduled with " + candidateName,
                        Toast.LENGTH_SHORT).show();
                if (listener != null) listener.onInterviewSaved();
                dismissAllowingStateLoss();
            }

            @Override
            public void onError(@NonNull ApiError error) {
                if (!isAdded()) return;
                btnSubmit.setEnabled(true);
                btnSubmit.setText(isReschedule ? "Update Schedule" : "Send Invitation");
                Toast.makeText(requireContext(), error.message, Toast.LENGTH_LONG).show();
            }
        };

        if (isReschedule) {
            repo.updateInterview(existingInterviewId, payload, cb);
        } else {
            repo.scheduleInterview(appId, payload, cb);
        }
    }
}

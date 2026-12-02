package com.example.internshipms;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;

public class FilterCohortsBottomSheet extends BottomSheetDialogFragment {

    public interface OnFilterAppliedListener {
        void onFilterApplied(int minStipend);
    }

    public interface OnAdvancedFilterListener {
        void onAdvancedFilterApplied(String sort, String deadline, String stipendMode, int minStipend);
    }

    public interface OnFullFilterListener {
        void onFullFilterApplied(String sort,
                                 String deadline,
                                 String stipendMode,
                                 int minStipend,
                                 String experienceLevel,
                                 @Nullable Integer salaryMin,
                                 @Nullable Integer salaryMax,
                                 String datePosted,
                                 boolean verifiedOnly);
    }

    private OnFilterAppliedListener listener;
    private OnAdvancedFilterListener advancedListener;
    private OnFullFilterListener fullListener;

    private String initialSort = "newest";
    private String initialDeadline = "open";
    private String initialStipendMode = "";
    private int initialMinStipend = 0;
    private String initialExpLevel = "";
    private Integer initialSalaryMin = null;
    private Integer initialSalaryMax = null;
    private String initialDatePosted = "";
    private boolean initialVerifiedOnly = false;

    public static void show(FragmentManager fm, int currentMinStipend,
                            OnFilterAppliedListener listener) {
        FilterCohortsBottomSheet sheet = new FilterCohortsBottomSheet();
        sheet.initialMinStipend = currentMinStipend;
        sheet.initialStipendMode = currentMinStipend > 0 ? "min" : "";
        sheet.listener = listener;
        sheet.show(fm, "filter_cohorts_sheet");
    }

    public static void showAdvanced(FragmentManager fm,
                                    String sort,
                                    String deadline,
                                    String stipendMode,
                                    int minStipend,
                                    OnAdvancedFilterListener advancedListener) {
        FilterCohortsBottomSheet sheet = new FilterCohortsBottomSheet();
        sheet.initialSort = sort != null ? sort : "newest";
        sheet.initialDeadline = deadline != null ? deadline : "open";
        sheet.initialStipendMode = stipendMode != null ? stipendMode : "";
        sheet.initialMinStipend = minStipend;
        sheet.advancedListener = advancedListener;
        sheet.show(fm, "filter_cohorts_sheet");
    }

    public static void showFull(FragmentManager fm,
                                String sort,
                                String deadline,
                                String stipendMode,
                                int minStipend,
                                String experienceLevel,
                                @Nullable Integer salaryMin,
                                @Nullable Integer salaryMax,
                                String datePosted,
                                boolean verifiedOnly,
                                OnFullFilterListener fullListener) {
        FilterCohortsBottomSheet sheet = new FilterCohortsBottomSheet();
        sheet.initialSort = sort != null ? sort : "newest";
        sheet.initialDeadline = deadline != null ? deadline : "open";
        sheet.initialStipendMode = stipendMode != null ? stipendMode : "";
        sheet.initialMinStipend = minStipend;
        sheet.initialExpLevel = experienceLevel != null ? experienceLevel : "";
        sheet.initialSalaryMin = salaryMin;
        sheet.initialSalaryMax = salaryMax;
        sheet.initialDatePosted = datePosted != null ? datePosted : "";
        sheet.initialVerifiedOnly = verifiedOnly;
        sheet.fullListener = fullListener;
        sheet.show(fm, "filter_cohorts_sheet");
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_filter_cohorts, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        ChipGroup sortGroup = view.findViewById(R.id.chipGroupSort);
        ChipGroup deadlineGroup = view.findViewById(R.id.chipGroupDeadline);
        ChipGroup stipendGroup = view.findViewById(R.id.chipGroupStipend);
        ChipGroup expGroup = view.findViewById(R.id.chipGroupExp);
        ChipGroup dateGroup = view.findViewById(R.id.chipGroupDatePosted);
        TextInputEditText etSalaryMin = view.findViewById(R.id.etSalaryMin);
        TextInputEditText etSalaryMax = view.findViewById(R.id.etSalaryMax);
        MaterialSwitch switchVerified = view.findViewById(R.id.switchVerifiedOnly);

        if ("deadline".equals(initialSort)) {
            sortGroup.check(R.id.chipSortDeadline);
        } else if ("stipend".equals(initialSort)) {
            sortGroup.check(R.id.chipSortStipend);
        } else {
            sortGroup.check(R.id.chipSortNewest);
        }

        if ("soon".equals(initialDeadline)) {
            deadlineGroup.check(R.id.chipDeadlineSoon);
        } else {
            deadlineGroup.check(R.id.chipDeadlineOpen);
        }

        if ("has".equals(initialStipendMode)) {
            stipendGroup.check(R.id.chipStipendPaid);
        } else if ("none".equals(initialStipendMode)) {
            stipendGroup.check(R.id.chipStipendNone);
        } else if (initialMinStipend >= 200) {
            stipendGroup.check(R.id.chipStipend200);
        } else if (initialMinStipend >= 150) {
            stipendGroup.check(R.id.chipStipend150);
        } else {
            stipendGroup.check(R.id.chipStipendAll);
        }

        if (expGroup != null) {
            if ("no_experience".equals(initialExpLevel)) expGroup.check(R.id.chipExpNoExp);
            else if ("entry_level".equals(initialExpLevel)) expGroup.check(R.id.chipExpEntry);
            else if ("junior".equals(initialExpLevel)) expGroup.check(R.id.chipExpJunior);
            else if ("mid_level".equals(initialExpLevel)) expGroup.check(R.id.chipExpMid);
            else expGroup.check(R.id.chipExpAny);
        }

        if (dateGroup != null) {
            if ("24h".equals(initialDatePosted)) dateGroup.check(R.id.chipDate24h);
            else if ("7d".equals(initialDatePosted)) dateGroup.check(R.id.chipDate7d);
            else if ("30d".equals(initialDatePosted)) dateGroup.check(R.id.chipDate30d);
            else dateGroup.check(R.id.chipDateAny);
        }

        if (etSalaryMin != null && initialSalaryMin != null && initialSalaryMin > 0) {
            etSalaryMin.setText(String.valueOf(initialSalaryMin));
        }
        if (etSalaryMax != null && initialSalaryMax != null && initialSalaryMax > 0) {
            etSalaryMax.setText(String.valueOf(initialSalaryMax));
        }
        if (switchVerified != null) {
            switchVerified.setChecked(initialVerifiedOnly);
        }

        view.findViewById(R.id.btnResetFilters).setOnClickListener(v -> {
            sortGroup.check(R.id.chipSortNewest);
            deadlineGroup.check(R.id.chipDeadlineOpen);
            stipendGroup.check(R.id.chipStipendAll);
            if (expGroup != null) expGroup.check(R.id.chipExpAny);
            if (dateGroup != null) dateGroup.check(R.id.chipDateAny);
            if (etSalaryMin != null) etSalaryMin.setText("");
            if (etSalaryMax != null) etSalaryMax.setText("");
            if (switchVerified != null) switchVerified.setChecked(false);

            if (listener != null) listener.onFilterApplied(0);
            if (advancedListener != null) advancedListener.onAdvancedFilterApplied("newest", "open", "", 0);
            if (fullListener != null) {
                fullListener.onFullFilterApplied("newest", "open", "", 0, "", null, null, "", false);
            }
            dismiss();
        });

        view.findViewById(R.id.btnApplyFilters).setOnClickListener(v -> {
            String sort = "newest";
            int checkedSort = sortGroup.getCheckedChipId();
            if (checkedSort == R.id.chipSortDeadline) sort = "deadline";
            else if (checkedSort == R.id.chipSortStipend) sort = "stipend";

            String deadline = deadlineGroup.getCheckedChipId() == R.id.chipDeadlineSoon
                    ? "soon" : "open";

            String stipendMode = "";
            int minStipend = 0;
            int checkedStipend = stipendGroup.getCheckedChipId();
            if (checkedStipend == R.id.chipStipendPaid) {
                stipendMode = "has";
            } else if (checkedStipend == R.id.chipStipendNone) {
                stipendMode = "none";
            } else if (checkedStipend == R.id.chipStipend150) {
                stipendMode = "min";
                minStipend = 150;
            } else if (checkedStipend == R.id.chipStipend200) {
                stipendMode = "min";
                minStipend = 200;
            }

            String expLevel = "";
            if (expGroup != null) {
                int checkedExp = expGroup.getCheckedChipId();
                if (checkedExp == R.id.chipExpNoExp) expLevel = "no_experience";
                else if (checkedExp == R.id.chipExpEntry) expLevel = "entry_level";
                else if (checkedExp == R.id.chipExpJunior) expLevel = "junior";
                else if (checkedExp == R.id.chipExpMid) expLevel = "mid_level";
            }

            String datePosted = "";
            if (dateGroup != null) {
                int checkedDate = dateGroup.getCheckedChipId();
                if (checkedDate == R.id.chipDate24h) datePosted = "24h";
                else if (checkedDate == R.id.chipDate7d) datePosted = "7d";
                else if (checkedDate == R.id.chipDate30d) datePosted = "30d";
            }

            Integer salMin = parseIntOrNull(etSalaryMin);
            Integer salMax = parseIntOrNull(etSalaryMax);
            boolean verifiedOnly = switchVerified != null && switchVerified.isChecked();

            if (listener != null) listener.onFilterApplied(minStipend);
            if (advancedListener != null) advancedListener.onAdvancedFilterApplied(sort, deadline, stipendMode, minStipend);
            if (fullListener != null) {
                fullListener.onFullFilterApplied(sort, deadline, stipendMode, minStipend,
                        expLevel, salMin, salMax, datePosted, verifiedOnly);
            }
            dismiss();
        });
    }

    @Nullable
    private static Integer parseIntOrNull(@Nullable TextInputEditText et) {
        if (et == null || et.getText() == null) return null;
        String raw = et.getText().toString().trim();
        if (raw.isEmpty()) return null;
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

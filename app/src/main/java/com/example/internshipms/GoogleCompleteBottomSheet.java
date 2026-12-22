package com.example.internshipms;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.example.internshipms.model.ApiResponse;
import com.example.internshipms.model.GoogleLoginRequest;
import com.example.internshipms.model.GoogleProfile;
import com.example.internshipms.model.LoginResponseData;
import com.example.internshipms.model.User;
import com.example.internshipms.network.ApiError;
import com.example.internshipms.repository.AuthRepository;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import retrofit2.Call;

/** Collects Student/Company role and organization details for first-time Google sign-ups. */
public class GoogleCompleteBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_ID_TOKEN = "id_token";
    private static final String ARG_EMAIL = "email";
    private static final String ARG_NAME = "name";
    private static final String ARG_ROLE = "role";
    private static final String ARG_COMPANY_NAME = "company_name";
    private static final String ARG_CONTACT_PERSON = "contact_person";

    private Call<ApiResponse<LoginResponseData>> activeCall;

    public static void show(@NonNull FragmentManager fm,
                            @NonNull String idToken,
                            @NonNull String email,
                            @Nullable String googleName,
                            @NonNull String suggestedRole,
                            @Nullable String typedCompanyName,
                            @Nullable String typedContactPerson) {
        GoogleCompleteBottomSheet sheet = new GoogleCompleteBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_ID_TOKEN, idToken);
        args.putString(ARG_EMAIL, email);
        args.putString(ARG_NAME, googleName);
        args.putString(ARG_ROLE, suggestedRole);
        args.putString(ARG_COMPANY_NAME, typedCompanyName);
        args.putString(ARG_CONTACT_PERSON, typedContactPerson);
        sheet.setArguments(args);
        sheet.show(fm, "google_complete_sheet");
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_google_complete, container, false);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null) {
            View sheetContainer = getDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheetContainer != null) {
                sheetContainer.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        Bundle args = requireArguments();
        String idToken = args.getString(ARG_ID_TOKEN, "");
        String email = args.getString(ARG_EMAIL, "");
        String googleName = args.getString(ARG_NAME, "");
        boolean initialCompany = "company".equalsIgnoreCase(args.getString(ARG_ROLE, "student"));
        String typedCompanyName = args.getString(ARG_COMPANY_NAME, "");
        String typedContactPerson = args.getString(ARG_CONTACT_PERSON, "");

        TextView tvEmail = view.findViewById(R.id.tvGoogleEmail);
        TextView tvNameLabel = view.findViewById(R.id.tvSheetNameLabel);
        MaterialButton btnStudent = view.findViewById(R.id.btnSheetStudent);
        MaterialButton btnCompany = view.findViewById(R.id.btnSheetCompany);
        TextInputLayout tilName = view.findViewById(R.id.tilSheetName);
        TextInputEditText etName = view.findViewById(R.id.etSheetName);
        View boxContact = view.findViewById(R.id.boxSheetContactPerson);
        TextInputLayout tilContact = view.findViewById(R.id.tilSheetContactPerson);
        TextInputEditText etContact = view.findViewById(R.id.etSheetContactPerson);
        MaterialButton btnSubmit = view.findViewById(R.id.btnSheetSubmit);

        tvEmail.setText("Signed in as " + email);

        final boolean[] isStudent = {!initialCompany};

        Runnable syncRoleUi = () -> {
            boolean student = isStudent[0];
            btnStudent.setChecked(student);
            btnCompany.setChecked(!student);
            tvNameLabel.setText(student ? "FULL NAME" : "COMPANY / ORGANIZATION NAME");
            etName.setHint(student ? "Enter your full name" : "e.g. Angkor Technology Co., Ltd.");
            tilName.setStartIconDrawable(student ? R.drawable.ic_person : R.drawable.ic_work);
            boxContact.setVisibility(student ? View.GONE : View.VISIBLE);
            btnSubmit.setText(student ? "Create Student Account" : "Create Company Account");
            tilName.setError(null);
            tilContact.setError(null);
        };

        if (initialCompany) {
            etName.setText(typedCompanyName != null && !typedCompanyName.trim().isEmpty()
                    ? typedCompanyName : "");
            etContact.setText(typedContactPerson != null && !typedContactPerson.trim().isEmpty()
                    ? typedContactPerson : googleName);
        } else {
            etName.setText(googleName);
            etContact.setText(googleName);
        }
        syncRoleUi.run();

        btnStudent.setOnClickListener(v -> {
            isStudent[0] = true;
            if (text(etName).isEmpty()) {
                etName.setText(googleName);
            }
            syncRoleUi.run();
        });
        btnCompany.setOnClickListener(v -> {
            isStudent[0] = false;
            if (googleName.equals(text(etName)) && (typedCompanyName == null || typedCompanyName.trim().isEmpty())) {
                etName.setText("");
            }
            if (text(etContact).isEmpty()) {
                etContact.setText(googleName);
            }
            syncRoleUi.run();
        });

        view.findViewById(R.id.btnClose).setOnClickListener(v -> dismiss());

        AuthRepository repository = new AuthRepository(requireContext());

        btnSubmit.setOnClickListener(v -> {
            tilName.setError(null);
            tilContact.setError(null);

            boolean student = isStudent[0];
            String name = text(etName);
            String contact = text(etContact);

            if (name.isEmpty()) {
                tilName.setError(getString(R.string.error_required));
                return;
            }
            if (!student && contact.isEmpty()) {
                tilContact.setError(getString(R.string.error_required));
                return;
            }

            btnSubmit.setEnabled(false);
            btnSubmit.setText("Creating account...");
            setCancelable(false);

            GoogleLoginRequest req = new GoogleLoginRequest(
                    idToken,
                    student ? "student" : "company",
                    name,
                    student ? null : name,
                    student ? null : contact,
                    AuthRepository.DEVICE_NAME
            );

            activeCall = repository.googleLogin(req, new AuthRepository.GoogleResult() {
                @Override
                public void onAuthenticated(User user) {
                    if (!isAdded()) return;
                    dismissAllowingStateLoss();
                    Navigator.openDashboard(requireActivity(), user.role);
                }

                @Override
                public void onNeedsRegistration(GoogleProfile profile) {
                    if (!isAdded()) return;
                    setCancelable(true);
                    btnSubmit.setEnabled(true);
                    syncRoleUi.run();
                    Toast.makeText(requireContext(), "Please select your role to continue.", Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onError(ApiError error) {
                    if (!isAdded()) return;
                    setCancelable(true);
                    btnSubmit.setEnabled(true);
                    syncRoleUi.run();
                    String nameErr = error.fieldErrors.get("name");
                    if (nameErr != null) {
                        tilName.setError(nameErr);
                    } else {
                        Toast.makeText(requireContext(), error.message, Toast.LENGTH_LONG).show();
                    }
                }
            });
        });
    }

    @Override
    public void onDestroyView() {
        if (activeCall != null) activeCall.cancel();
        super.onDestroyView();
    }

    private static String text(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }
}

package com.example.internshipms.auth;

import android.os.CancellationSignal;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;

import com.example.internshipms.R;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

/** Launches Android Credential Manager Google Sign-In and returns a verified Google ID token. */
public final class GoogleAuthHelper {

    public interface TokenCallback {
        void onToken(@NonNull String idToken);

        void onCancelled();

        void onError(@NonNull String message);
    }

    private GoogleAuthHelper() {
    }

    public static void launchSignIn(@NonNull AppCompatActivity activity,
                                    @NonNull TokenCallback callback) {
        String webClientId = activity.getString(R.string.google_web_client_id).trim();
        if (webClientId.isEmpty()) {
            callback.onError("Google Sign-In Client ID is not configured.");
            return;
        }

        GetSignInWithGoogleOption googleOption = new GetSignInWithGoogleOption.Builder(webClientId)
                .build();

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build();

        CredentialManager credentialManager = CredentialManager.create(activity);
        credentialManager.getCredentialAsync(
                activity,
                request,
                new CancellationSignal(),
                ContextCompat.getMainExecutor(activity),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(@NonNull GetCredentialResponse response) {
                        Credential credential = response.getCredential();
                        if (credential instanceof CustomCredential
                                && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
                            try {
                                GoogleIdTokenCredential tokenCred =
                                        GoogleIdTokenCredential.createFrom(credential.getData());
                                callback.onToken(tokenCred.getIdToken());
                            } catch (Exception e) {
                                callback.onError("Unable to read Google sign-in credentials.");
                            }
                        } else {
                            callback.onError("Unexpected credential returned by Google.");
                        }
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        if (e instanceof GetCredentialCancellationException) {
                            callback.onCancelled();
                        } else if (e instanceof NoCredentialException) {
                            callback.onError("No Google account available on this device or Google OAuth Android SHA-1 is not registered yet.");
                        } else {
                            String msg = e.getMessage();
                            callback.onError(msg != null && !msg.trim().isEmpty()
                                    ? msg : "Google Sign-In failed. Please try again.");
                        }
                    }
                }
        );
    }
}

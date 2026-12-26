package io.github.tigerpann.wayfinder;

import android.Manifest;
import android.content.Intent;
import android.os.Build;
import android.view.WindowManager;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

/** The few things a web page can't do by itself inside an app. */
@CapacitorPlugin(name = "Phone", permissions = @Permission(alias = "notes", strings = { Manifest.permission.POST_NOTIFICATIONS }))
public class PhonePlugin extends Plugin {

    /** Google's own account picker. The page gets a short-lived proof of who it is, never a password. */
    @PluginMethod
    public void signIn(PluginCall call) {
        String client = call.getString("clientId");
        if (client == null || client.isEmpty()) {
            call.reject("No client id", "setup");
            return;
        }
        GetCredentialRequest request = new GetCredentialRequest.Builder()
            .addCredentialOption(new GetSignInWithGoogleOption.Builder(client).build())
            .build();
        CredentialManager.create(getContext()).getCredentialAsync(
            getActivity(),
            request,
            null,
            ContextCompat.getMainExecutor(getContext()),
            new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                @Override
                public void onResult(GetCredentialResponse response) {
                    Credential found = response.getCredential();
                    if (found instanceof CustomCredential && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(found.getType())) {
                        call.resolve(new JSObject().put("idToken", GoogleIdTokenCredential.createFrom(found.getData()).getIdToken()));
                    } else {
                        call.reject("Unexpected answer", "failed");
                    }
                }

                @Override
                public void onError(GetCredentialException e) {
                    call.reject(e.getType() + ": " + e.getMessage(), e instanceof GetCredentialCancellationException ? "cancelled" : "failed");
                }
            }
        );
    }

    @PluginMethod
    public void keepAwake(PluginCall call) {
        boolean on = Boolean.TRUE.equals(call.getBoolean("on", false));
        getActivity().runOnUiThread(() -> {
            if (on) getActivity().getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            call.resolve();
        });
    }

    @PluginMethod
    public void share(PluginCall call) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, call.getString("text", ""));
        getActivity().startActivity(Intent.createChooser(send, null));
        call.resolve();
    }

    /** A friend request or invitation that arrived while the app was in the background. */
    @PluginMethod
    public void notify(PluginCall call) {
        Push.show(getContext(), call.getString("text", ""), call.getString("channel", "Friends"), "page");
        call.resolve();
    }

    /**
     * Instant notifications: gives the page this phone's address, so the server can reach it.
     * state is "on", "ask" (the person hasn't been asked) or "no" (blocked in the phone's settings).
     */
    @PluginMethod
    public void push(PluginCall call) {
        if (Boolean.TRUE.equals(call.getBoolean("off", false))) {
            Push.saved(getContext()).edit().putBoolean("on", false).apply();
            if (Push.start(getContext())) FirebaseMessaging.getInstance().deleteToken();
            call.resolve();
            return;
        }
        Push.saved(getContext())
            .edit()
            .putString("app", call.getString("app"))
            .putString("key", call.getString("key"))
            .putString("project", call.getString("project"))
            .putString("sender", call.getString("sender"))
            .putString("channel", call.getString("channel", "Friends"))
            .apply();
        boolean mayAsk = Build.VERSION.SDK_INT >= 33 && getPermissionState("notes") != PermissionState.GRANTED;
        if (mayAsk && Boolean.TRUE.equals(call.getBoolean("ask", false))) requestPermissionForAlias("notes", call, "pushAsked");
        else if (mayAsk && getPermissionState("notes") != PermissionState.DENIED) call.resolve(new JSObject().put("state", "ask"));
        else pushAsked(call);
    }

    @PermissionCallback
    private void pushAsked(PluginCall call) {
        if (!NotificationManagerCompat.from(getContext()).areNotificationsEnabled()) {
            call.resolve(new JSObject().put("state", "no"));
            return;
        }
        try {
            if (!Push.start(getContext())) {
                call.reject("No settings", "setup");
                return;
            }
            FirebaseMessaging.getInstance()
                .getToken()
                .addOnCompleteListener((task) -> {
                    if (!task.isSuccessful()) {
                        call.reject("No address: " + task.getException(), "failed");
                        return;
                    }
                    Push.saved(getContext()).edit().putBoolean("on", true).apply();
                    call.resolve(new JSObject().put("state", "on").put("token", task.getResult()));
                });
        } catch (RuntimeException e) {
            call.reject("" + e.getMessage(), "failed");
        }
    }

    /** Spoken directions. Answers ok:false when the phone has no voice for the language. */
    @PluginMethod
    public void speak(PluginCall call) {
        String text = call.getString("text", ""), lang = call.getString("lang", "en");
        getActivity().runOnUiThread(() -> Voice.say(getContext(), text, lang, (ok) -> call.resolve(new JSObject().put("ok", ok))));
    }

    @PluginMethod
    public void hush(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            Voice.hush();
            call.resolve();
        });
    }

    /** The link that opened the app, once. */
    @PluginMethod
    public void link(PluginCall call) {
        JSObject out = new JSObject();
        if (MainActivity.link != null) out.put("hash", MainActivity.link);
        MainActivity.link = null;
        call.resolve(out);
    }
}

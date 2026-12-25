package io.github.tigerpann.wayfinder;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.view.WindowManager;
import androidx.core.app.NotificationCompat;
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
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

/** The few things a web page can't do by itself inside an app. */
@CapacitorPlugin(name = "Phone")
public class PhonePlugin extends Plugin {

    private static final String CHANNEL = "friends";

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
        Context context = getContext();
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                new NotificationChannel(CHANNEL, call.getString("channel", "Friends"), NotificationManager.IMPORTANCE_HIGH)
            );
        }
        Intent open = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        manager.notify(
            7,
            new NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_arrow)
                .setContentTitle(call.getString("title", "Wayfinder"))
                .setContentText(call.getString("text", ""))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .build()
        );
        call.resolve();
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

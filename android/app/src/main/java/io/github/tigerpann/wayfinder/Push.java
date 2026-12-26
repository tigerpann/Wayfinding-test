package io.github.tigerpann.wayfinder;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/** Friend requests and invitations that arrive while the app is closed. */
public class Push extends FirebaseMessagingService {

    static final String CHANNEL = "friends";

    static SharedPreferences saved(Context context) {
        return context.getSharedPreferences("push", MODE_PRIVATE);
    }

    /** The page brings the settings, all of them public. They are kept for when a message wakes the app without the page. */
    static boolean start(Context context) {
        if (!FirebaseApp.getApps(context).isEmpty()) return true;
        SharedPreferences s = saved(context);
        String app = s.getString("app", null), key = s.getString("key", null), project = s.getString("project", null), sender = s.getString("sender", null);
        if (app == null || key == null || project == null || sender == null) return false;
        FirebaseApp.initializeApp(
            context,
            new FirebaseOptions.Builder().setApplicationId(app).setApiKey(key).setProjectId(project).setGcmSenderId(sender).build()
        );
        return true;
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        String text = message.getData().get("text"), from = message.getData().get("from"), kind = message.getData().get("kind");
        // While the app is on the screen, the page itself shows it.
        if (text == null || MainActivity.visible || !saved(this).getBoolean("on", false)) return;
        show(this, text, saved(this).getString("channel", "Friends"), kind + from);
    }

    static void show(Context context, String text, String channel, String tag) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, channel, NotificationManager.IMPORTANCE_HIGH));
        }
        Intent open = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        manager.notify(
            tag,
            7,
            new NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_arrow)
                .setContentTitle("Wayfinder")
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .build()
        );
    }

    // A new address for this phone is saved by the page the next time the app opens.
}

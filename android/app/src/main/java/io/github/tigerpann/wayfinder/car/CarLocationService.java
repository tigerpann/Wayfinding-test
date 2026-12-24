package io.github.tigerpann.wayfinder.car;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import io.github.tigerpann.wayfinder.MainActivity;
import io.github.tigerpann.wayfinder.R;

/** Shows that Wayfinder uses the location for the car, which also lets it go on with the phone locked. */
public class CarLocationService extends Service {

    private static final String CHANNEL = "car";

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, getString(R.string.car_channel), NotificationManager.IMPORTANCE_LOW)
            );
        }
        try {
            ServiceCompat.startForeground(
                this,
                8,
                new NotificationCompat.Builder(this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_arrow)
                    .setContentTitle(getString(R.string.car_on))
                    .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
                    .setOngoing(true)
                    .setContentIntent(PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                    .build(),
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0
            );
        } catch (RuntimeException e) {
            stopSelf(); // not allowed right now; the car connection still keeps the app going
        }
        return START_NOT_STICKY;
    }
}

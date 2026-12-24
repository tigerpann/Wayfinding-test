package io.github.tigerpann.wayfinder.car;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

/** The phone's location while it is plugged into the car, also when its screen is off. */
class CarLocation implements LocationListener {

    private final Context context;
    private final LocationManager manager;
    private final Consumer<JSONObject> to;
    private boolean on;
    private long lastGood;

    CarLocation(Context context, Consumer<JSONObject> to) {
        this.context = context;
        this.manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        this.to = to;
    }

    @SuppressLint("MissingPermission") // asked for before this is called
    void start() {
        if (on) return;
        on = true;
        for (String from : new String[] { LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER }) {
            try {
                if (!manager.getAllProviders().contains(from)) continue;
                Location last = manager.getLastKnownLocation(from);
                if (last != null && System.currentTimeMillis() - last.getTime() < 120000) onLocationChanged(last);
                manager.requestLocationUpdates(from, 1000, 0, this, Looper.getMainLooper());
            } catch (SecurityException | IllegalArgumentException ignored) {}
        }
        try {
            context.startService(new Intent(context, CarLocationService.class));
        } catch (RuntimeException ignored) {} // the car connection itself also keeps the app going
    }

    void stop() {
        if (!on) return;
        on = false;
        manager.removeUpdates(this);
        context.stopService(new Intent(context, CarLocationService.class));
    }

    @Override
    public void onLocationChanged(Location at) {
        // The rough location from the network only fills in while there is no GPS.
        long now = System.currentTimeMillis();
        if (LocationManager.GPS_PROVIDER.equals(at.getProvider())) lastGood = now;
        else if (now - lastGood < 10000) return;
        JSONObject place = new JSONObject();
        try {
            place.put("lat", at.getLatitude()).put("lng", at.getLongitude()).put("accuracy", at.hasAccuracy() ? at.getAccuracy() : 20);
            if (at.hasBearing()) place.put("heading", at.getBearing());
            if (at.hasSpeed()) place.put("speed", at.getSpeed());
        } catch (JSONException e) {
            return;
        }
        to.accept(place);
    }

    // Older Android versions call these and crash if they are missing.
    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {}

    @Override
    public void onProviderEnabled(String provider) {}

    @Override
    public void onProviderDisabled(String provider) {}
}

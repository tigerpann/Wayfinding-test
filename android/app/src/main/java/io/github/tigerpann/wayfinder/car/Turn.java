package io.github.tigerpann.wayfinder.car;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.DateTimeWithZone;
import androidx.car.app.model.Distance;
import androidx.car.app.navigation.model.Destination;
import androidx.car.app.navigation.model.Maneuver;
import androidx.car.app.navigation.model.Step;
import androidx.car.app.navigation.model.TravelEstimate;
import androidx.car.app.navigation.model.Trip;
import androidx.core.graphics.drawable.IconCompat;
import java.util.TimeZone;
import org.json.JSONObject;

/** The next turn and how far there is to go, in the car's own terms. */
class Turn {

    final boolean busy;
    private final int metres, togo, exit;
    private final long secs, at = System.currentTimeMillis();
    private final String act, road, name, type, modifier, picture;
    private final CarIcon arrow;

    Turn(JSONObject o, Turn before) {
        busy = o.optBoolean("busy");
        metres = Math.max(0, o.optInt("metres"));
        togo = Math.max(0, o.optInt("togo"));
        secs = Math.max(0, o.optLong("secs"));
        exit = o.optInt("exit");
        act = o.optString("act");
        road = o.optString("road");
        name = o.optString("name");
        type = o.optString("type");
        modifier = o.optString("modifier");
        picture = o.optString("icon");
        arrow = before != null && before.picture.equals(picture) ? before.arrow : read(picture);
    }

    private static CarIcon read(String picture) {
        if (picture.isEmpty()) return null;
        try {
            byte[] bytes = Base64.decode(picture, Base64.DEFAULT);
            Bitmap image = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            return image == null ? null : new CarIcon.Builder(IconCompat.createWithBitmap(image)).build();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static Distance distance(int m) {
        if (m >= 10000) return Distance.create(Math.round(m / 1000.0), Distance.UNIT_KILOMETERS);
        if (m >= 1000) return Distance.create(Math.round(m / 100.0) / 10.0, Distance.UNIT_KILOMETERS_P1);
        return Distance.create(m >= 100 ? Math.round(m / 50.0) * 50 : Math.round(m / 10.0) * 10, Distance.UNIT_METERS);
    }

    int kind() {
        boolean left = modifier.contains("left");
        if (type.equals("arrive")) return Maneuver.TYPE_DESTINATION;
        if (type.equals("depart")) return Maneuver.TYPE_DEPART;
        if (type.contains("roundabout") || type.equals("rotary")) {
            // Israel drives on the right, so roundabouts go anticlockwise.
            return exit > 0 ? Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW : Maneuver.TYPE_ROUNDABOUT_ENTER_CCW;
        }
        if (modifier.contains("uturn")) return Maneuver.TYPE_U_TURN_LEFT;
        if (type.equals("fork") && !modifier.isEmpty()) return left ? Maneuver.TYPE_KEEP_LEFT : Maneuver.TYPE_KEEP_RIGHT;
        if (type.equals("off ramp") && !modifier.isEmpty()) return left ? Maneuver.TYPE_OFF_RAMP_SLIGHT_LEFT : Maneuver.TYPE_OFF_RAMP_SLIGHT_RIGHT;
        if (modifier.startsWith("slight")) return left ? Maneuver.TYPE_TURN_SLIGHT_LEFT : Maneuver.TYPE_TURN_SLIGHT_RIGHT;
        if (modifier.startsWith("sharp")) return left ? Maneuver.TYPE_TURN_SHARP_LEFT : Maneuver.TYPE_TURN_SHARP_RIGHT;
        if (modifier.equals("left")) return Maneuver.TYPE_TURN_NORMAL_LEFT;
        if (modifier.equals("right")) return Maneuver.TYPE_TURN_NORMAL_RIGHT;
        return Maneuver.TYPE_STRAIGHT;
    }

    Step step() {
        int kind = kind();
        Maneuver.Builder move = new Maneuver.Builder(kind);
        if (kind == Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW) move.setRoundaboutExitNumber(exit);
        if (arrow != null) move.setIcon(arrow);
        Step.Builder step = new Step.Builder(act).setManeuver(move.build());
        if (!road.isEmpty()) step.setRoad(road);
        return step.build();
    }

    Distance toTurn() {
        return distance(metres);
    }

    private TravelEstimate after(int m, long s) {
        return new TravelEstimate.Builder(distance(m), DateTimeWithZone.create(at + s * 1000, TimeZone.getDefault())).setRemainingTimeSeconds(s).build();
    }

    TravelEstimate arrival() {
        return after(togo, secs);
    }

    Trip trip() {
        long part = togo > 0 ? Math.min(secs, secs * metres / togo) : 0;
        Trip.Builder trip = new Trip.Builder();
        if (busy) return trip.setLoading(true).addDestination(new Destination.Builder().setName(name.isEmpty() ? "?" : name).build(), arrival()).build();
        return trip
            .addDestination(new Destination.Builder().setName(name.isEmpty() ? "?" : name).build(), arrival())
            .addStep(step(), after(metres, part))
            .setLoading(false)
            .build();
    }
}

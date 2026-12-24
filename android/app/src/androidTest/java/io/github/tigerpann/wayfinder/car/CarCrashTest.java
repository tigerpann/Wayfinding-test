package io.github.tigerpann.wayfinder.car;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.media.ImageReader;
import android.util.Log;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.tigerpann.wayfinder.MainActivity;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

/** The page dies in the middle of a drive, with the app also open on the phone: everything comes back, and the trip goes on. */
@RunWith(AndroidJUnit4.class)
public class CarCrashTest {

    private volatile int ready, nav;
    private volatile double lat;

    private static void main(Runnable r) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(r);
    }

    private interface Check {
        boolean yes();
    }

    private static void waitFor(String what, int seconds, Check check) throws Exception {
        for (int i = 0; i < seconds * 4; i++) {
            if (check.yes()) return;
            Thread.sleep(250);
        }
        throw new AssertionError("never happened: " + what);
    }

    @Test
    public void carriesOn() throws Exception {
        String site = InstrumentationRegistry.getArguments().getString("site");
        if (site != null) CarMap.site = site;
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        app.startActivity(new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(15000);
        ImageReader reader = ImageReader.newInstance(1280, 720, PixelFormat.RGBA_8888, 3);
        CarMap[] map = new CarMap[1];
        main(() -> {
            map[0] = new CarMap(app, new CarMap.Listener() {
                @Override
                public void onPage(JSONObject said) {
                    if (said.optString("kind").equals("ready")) ready++;
                    if (said.optString("kind").equals("nav")) {
                        nav++;
                        if (said.optJSONObject("to") != null) lat = said.optJSONObject("to").optDouble("lat");
                    }
                }

                @Override
                public void onNoPage() {}
            });
            map[0].show(reader.getSurface(), 1280, 720, 160);
            try {
                map[0].send("place", new JSONObject("{\"lat\":32.0726,\"lng\":34.7916,\"accuracy\":6}"));
                map[0].send("go", new JSONObject("{\"lat\":32.0929,\"lng\":34.8245,\"name\":\"Bialik\"}"));
            } catch (Exception ignored) {}
        });
        waitFor("the trip", 90, () -> nav > 0);
        Thread.sleep(3000);
        for (int time = 1; time <= 2; time++) {
            int before = ready;
            main(() -> map[0].kill());
            waitFor("the page again", 60, () -> ready > before);
            nav = 0;
            waitFor("the trip again", 60, () -> nav > 0);
            assertTrue("same place", Math.abs(lat - 32.0929) < 0.001);
            Log.i("CarOpenTest", "came back, time " + time);
        }
        Thread.sleep(9000);
        assertTrue("the map is drawn", CarMapTest.save(reader, "after-crash") >= 60);
        main(() -> map[0].close());
        Thread.sleep(1000);
    }
}

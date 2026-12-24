package io.github.tigerpann.wayfinder.car;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.media.Image;
import android.media.ImageReader;
import android.util.Log;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Draws the car's map into memory, the way a car would, and saves pictures of it. */
@RunWith(AndroidJUnit4.class)
public class CarMapTest {

    private final List<JSONObject> heard = new CopyOnWriteArrayList<>();
    private static final java.util.Map<ImageReader, Integer> looked = new java.util.HashMap<>();
    private CarMap map;

    private interface Check {
        boolean ok();
    }

    private static void main(Runnable r) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(r);
    }

    private static void waitFor(String what, int seconds, Check check) throws Exception {
        for (long end = System.currentTimeMillis() + seconds * 1000L; System.currentTimeMillis() < end; ) {
            if (check.ok()) return;
            Thread.sleep(250);
        }
        assertTrue("never happened: " + what, false);
    }

    private JSONObject last(String kind) {
        JSONObject found = null;
        for (JSONObject o : heard) if (o.optString("kind").equals(kind)) found = o;
        return found;
    }

    private void send(String what, String with) {
        main(() -> {
            try {
                map.send(what, new JSONObject(with));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private static boolean drawn(ImageReader reader, String name) {
        try {
            return save(reader, name) > 30;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static int image_(Bitmap b, boolean wide) {
        return wide ? b.getWidth() : b.getHeight();
    }

    static int save(ImageReader reader, String name) throws Exception {
        Image image = null;
        for (int i = 0; i < 10 && image == null; i++) {
            image = reader.acquireLatestImage();
            if (image == null) Thread.sleep(100);
        }
        // No new picture means nothing moved: look at the last one again.
        if (image == null) return looked.getOrDefault(reader, 0);
        Image.Plane plane = image.getPlanes()[0];
        Bitmap bitmap = Bitmap.createBitmap(plane.getRowStride() / plane.getPixelStride(), image.getHeight(), Bitmap.Config.ARGB_8888);
        bitmap.copyPixelsFromBuffer(plane.getBuffer());
        image.close();
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (FileOutputStream out = new FileOutputStream(new File(app.getExternalFilesDir(null), name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        // Each corner of the screen must have some map in it.
        for (int part = 0; part < 4; part++) {
            java.util.Set<Integer> here = new java.util.HashSet<>();
            // 200 by 150 pixels, right in the corner
            int left = part % 2 == 0 ? 0 : image_(bitmap, true) - 200, top = part / 2 == 0 ? 0 : image_(bitmap, false) - 150;
            for (int x = 0; x < 200; x += 3) for (int y = 0; y < 150; y += 3) here.add(bitmap.getPixel(left + x, top + y));
            if (here.size() < 2 && here.contains(0xFF000000) || here.contains(0)) {
                Log.i("CarMapTest", name + ": part " + part + " is empty");
                looked.put(reader, 0);
                return 0;
            }
        }
        java.util.Set<Integer> colours = new java.util.HashSet<>();
        for (int x = 5; x < bitmap.getWidth(); x += 20) for (int y = 5; y < bitmap.getHeight(); y += 20) colours.add(bitmap.getPixel(x, y));
        Log.i("CarMapTest", name + ": " + colours.size() + " colours");
        looked.put(reader, colours.size());
        return colours.size();
    }

    @Test
    public void drivesOnTheCarScreen() throws Exception {
        String site = InstrumentationRegistry.getArguments().getString("site");
        if (site != null) CarMap.site = site;
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ImageReader reader = ImageReader.newInstance(1280, 720, PixelFormat.RGBA_8888, 3);
        main(() -> {
            map = new CarMap(
                app,
                new CarMap.Listener() {
                    @Override
                    public void onPage(JSONObject said) {
                        heard.add(said);
                        String text = said.toString();
                        Log.i("CarMapTest", text.substring(0, Math.min(300, text.length())));
                    }

                    @Override
                    public void onNoPage() {
                        Log.w("CarMapTest", "page did not load");
                    }
                }
            );
            map.show(reader.getSurface(), 1280, 720, 160);
            map.area(new Rect(470, 30, 1230, 690));
        });
        send("place", "{\"lat\":32.0726,\"lng\":34.7916,\"accuracy\":6}");
        waitFor("the page is ready", 90, () -> last("ready") != null);
        send("place", "{\"lat\":32.0726,\"lng\":34.7916,\"accuracy\":6}");
        waitFor("the map is drawn", 90, () -> drawn(reader, "car-1-map"));
        Thread.sleep(8000);
        drawn(reader, "car-1-map");

        send("search", "{\"text\":\"Habima\"}");
        Thread.sleep(6000);
        Log.i("CarMapTest", "search: " + last("hits"));

        send("go", "{\"lat\":32.0929,\"lng\":34.8245,\"name\":\"Bialik\"}");
        waitFor("the first turn", 60, () -> last("nav") != null);
        Thread.sleep(15000);
        save(reader, "car-2-drive");
        Turn turn = new Turn(last("nav"), null);
        main(turn::trip);
        main(turn::step);

        send("dark", "{\"on\":true}");
        Thread.sleep(4000);
        save(reader, "car-3-night");

        // The screen goes away and comes back; the trip goes on.
        ImageReader second = ImageReader.newInstance(800, 480, PixelFormat.RGBA_8888, 3);
        main(() -> map.hide());
        heard.clear();
        send("place", "{\"lat\":32.0727,\"lng\":34.7917,\"accuracy\":6}");
        waitFor("turns with the screen away", 20, () -> last("nav") != null);
        main(() -> {
            map.show(second.getSurface(), 800, 480, 160);
            map.area(new Rect(300, 10, 780, 470));
        });
        waitFor("drawn after coming back", 60, () -> drawn(second, "car-4-back"));
        Thread.sleep(8000);
        assertTrue("the map does not fill the new screen", drawn(second, "car-4-back"));

        send("stop", "{}");
        waitFor("the trip ends", 15, () -> last("idle") != null);
        // Back to the first size.
        ImageReader third = ImageReader.newInstance(1280, 720, PixelFormat.RGBA_8888, 3);
        main(() -> {
            map.hide();
            map.show(third.getSurface(), 1280, 720, 160);
        });
        waitFor("drawn a third time", 60, () -> drawn(third, "car-5-again"));
        send("place", "{\"lat\":32.0727,\"lng\":34.7917,\"accuracy\":5}");
        Thread.sleep(8000);
        assertTrue("the map does not fill the screen again", drawn(third, "car-5-again"));
        main(() -> map.close());
    }
}

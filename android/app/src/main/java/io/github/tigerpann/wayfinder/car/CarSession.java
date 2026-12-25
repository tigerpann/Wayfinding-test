package io.github.tigerpann.wayfinder.car;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.car.app.AppManager;
import androidx.car.app.CarContext;
import androidx.car.app.CarToast;
import androidx.car.app.Screen;
import androidx.car.app.ScreenManager;
import androidx.car.app.Session;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;
import androidx.car.app.navigation.NavigationManager;
import androidx.car.app.navigation.NavigationManagerCallback;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import io.github.tigerpann.wayfinder.R;
import io.github.tigerpann.wayfinder.Voice;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** One drive with the phone plugged in: the map, the location, and what the page last said. */
public class CarSession extends Session implements CarMap.Listener, DefaultLifecycleObserver {

    /** A place to go to: saved, or found by searching. */
    static class Place {

        final String name, detail, icon;
        final double lat, lng;
        final int away;

        Place(JSONObject o) {
            name = o.optString("name");
            detail = o.optString("sub");
            icon = o.optString("icon");
            lat = o.optDouble("lat");
            lng = o.optDouble("lng");
            away = o.optInt("away", -1);
        }

        static List<Place> list(JSONArray from) {
            List<Place> out = new ArrayList<>();
            for (int i = 0; from != null && i < from.length(); i++) out.add(new Place(from.optJSONObject(i)));
            return out;
        }
    }

    CarMap map;
    CarLocation location;
    List<Place> places = new ArrayList<>();
    /** The latest turn, or null when not on a trip. */
    Turn turn;
    /** True from choosing a place until its first turn is known. */
    boolean planning;
    /** Are directions spoken? The page decides, and phone and car agree. */
    boolean voice = true;
    private boolean toldNoVoice;
    private boolean navigating;
    private MapScreen home;
    private SearchScreen searching;

    @NonNull
    @Override
    public Screen onCreateScreen(@NonNull Intent intent) {
        getLifecycle().addObserver(this);
        CarContext car = getCarContext();
        map = new CarMap(car, this);
        location = new CarLocation(car, (place) -> map.send("place", place));
        car.getCarService(AppManager.class).setSurfaceCallback(surface);
        car.getCarService(NavigationManager.class).setNavigationManagerCallback(
            new NavigationManagerCallback() {
                @Override
                public void onStopNavigation() {
                    stop();
                }
            }
        );
        home = new MapScreen(car, this);
        map.send("dark", json("on", car.isDarkMode()));
        if (mayLocate()) location.start();
        takeIntent(intent);
        return home;
    }

    @Override
    public void onNewIntent(@NonNull Intent intent) {
        takeIntent(intent);
    }

    @Override
    public void onCarConfigurationChanged(@NonNull Configuration now) {
        map.send("dark", json("on", getCarContext().isDarkMode()));
    }

    @Override
    public void onDestroy(@NonNull LifecycleOwner owner) {
        location.stop();
        Voice.hush();
        if (navigating) {
            navigating = false;
            getCarContext().getCarService(NavigationManager.class).navigationEnded();
        }
        map.close();
    }

    // "Navigate to ..." from the assistant or another app: geo:lat,lng or geo:0,0?q=words
    private void takeIntent(Intent intent) {
        Uri uri = intent == null || !CarContext.ACTION_NAVIGATE.equals(intent.getAction()) ? null : intent.getData();
        if (uri == null || !"geo".equals(uri.getScheme())) return;
        String all = uri.getSchemeSpecificPart(), point = all.split("\\?")[0], words = null;
        int q = all.indexOf("q=");
        if (q >= 0) words = Uri.decode(all.substring(q + 2).split("&")[0].replace('+', ' '));
        try {
            String[] at = point.split(",");
            double lat = Double.parseDouble(at[0]), lng = Double.parseDouble(at[1]);
            if (lat != 0 || lng != 0) {
                go(words == null || words.isEmpty() ? point : words, lat, lng);
                return;
            }
        } catch (RuntimeException ignored) {}
        if (words != null && !words.isEmpty()) getCarContext().getCarService(ScreenManager.class).push(new SearchScreen(getCarContext(), this, words));
    }

    boolean mayLocate() {
        return ContextCompat.checkSelfPermission(getCarContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    void askLocation() {
        getCarContext().requestPermissions(
            List.of(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            (granted, refused) -> {
                if (mayLocate()) location.start();
                home.invalidate();
            }
        );
    }

    void go(String name, double lat, double lng) {
        JSONObject to = json("name", name);
        try {
            to.put("lat", lat).put("lng", lng);
        } catch (JSONException e) {
            return;
        }
        planning = true;
        map.send("go", to);
        getCarContext().getCarService(ScreenManager.class).popToRoot();
        home.invalidate();
    }

    void stop() {
        planning = false;
        map.send("stop", null);
    }

    void switchVoice() {
        voice = !voice;
        map.send("voice", null);
        home.invalidate();
    }

    void search(SearchScreen screen, String words) {
        searching = screen;
        map.send("search", json("text", words));
    }

    /** Everything the page says arrives here, on the main thread. */
    @Override
    public void onPage(JSONObject said) {
        switch (said.optString("kind")) {
            case "places":
                places = Place.list(said.optJSONArray("list"));
                break;
            case "hits":
                if (searching != null) searching.found(said.optString("text"), Place.list(said.optJSONArray("list")));
                break;
            case "say":
                planning = false;
                CarToast.makeText(getCarContext(), said.optString("text"), CarToast.LENGTH_LONG).show();
                home.invalidate();
                break;
            case "nav":
                planning = false;
                voice = said.optBoolean("voice", true);
                turn = new Turn(said, turn);
                NavigationManager trips = getCarContext().getCarService(NavigationManager.class);
                if (!navigating) {
                    navigating = true;
                    trips.navigationStarted();
                }
                trips.updateTrip(turn.trip());
                home.invalidate();
                break;
            case "speak":
                Voice.say(getCarContext(), said.optString("text"), said.optString("lang", "en"), (ok) -> {
                    if (ok || toldNoVoice) return;
                    toldNoVoice = true;
                    CarToast.makeText(getCarContext(), R.string.car_no_voice, CarToast.LENGTH_LONG).show();
                });
                break;
            case "hush":
                Voice.hush();
                break;
            case "idle":
                turn = null;
                if (navigating) {
                    navigating = false;
                    getCarContext().getCarService(NavigationManager.class).navigationEnded();
                }
                home.invalidate();
                break;
            default:
                break;
        }
    }

    @Override
    public void onNoPage() {
        CarToast.makeText(getCarContext(), R.string.car_offline, CarToast.LENGTH_LONG).show();
    }

    static JSONObject json(String key, Object value) {
        try {
            return new JSONObject().put(key, value);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private final SurfaceCallback surface = new SurfaceCallback() {
        @Override
        public void onSurfaceAvailable(@NonNull SurfaceContainer to) {
            if (to.getSurface() != null) map.show(to.getSurface(), to.getWidth(), to.getHeight(), to.getDpi());
        }

        @Override
        public void onSurfaceDestroyed(@NonNull SurfaceContainer from) {
            map.hide();
        }

        @Override
        public void onStableAreaChanged(@NonNull Rect area) {
            map.area(area);
        }

        @Override
        public void onScroll(float x, float y) {
            map.send("pan", put(json("x", x), "y", y));
        }

        @Override
        public void onScale(float x, float y, float factor) {
            if (factor > 0) map.send("zoom", json("by", Math.log(factor) / Math.log(2)));
        }
    };

    private static JSONObject put(@Nullable JSONObject o, String key, Object value) {
        try {
            return o.put(key, value);
        } catch (JSONException e) {
            return o;
        }
    }
}

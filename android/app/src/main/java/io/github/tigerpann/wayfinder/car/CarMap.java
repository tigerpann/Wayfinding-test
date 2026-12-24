package io.github.tigerpann.wayfinder.car;

import android.annotation.SuppressLint;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/** Wayfinder's own map, drawn on the car screen. It is the website in its car mode, on a display that exists only in memory. */
public class CarMap {

    public interface Listener {
        void onPage(JSONObject said);

        void onNoPage();
    }

    /** Tests point this at a copy of the page on their own machine. */
    public static String site = "https://tigerpann.github.io/Wayfinding-test/?car=1";

    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<String> waiting = new ArrayList<>();
    private WebView web;
    private VirtualDisplay display;
    private Presentation window;
    private boolean ready, closed;
    private Rect area;
    private JSONObject dark, place;
    /** Where the trip goes, to take it up again if the page has to start over. */
    private JSONObject trip;

    public CarMap(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    // Made for the car's display, so that the map is drawn in the car's size and not the phone's.
    @SuppressLint("SetJavaScriptEnabled")
    private void open(Context on) {
        ready = false;
        web = new WebView(on);
        web.setBackgroundColor(Color.rgb(230, 235, 242));
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.addJavascriptInterface(new Host(), "CarHost");
        web.setWebViewClient(
            new WebViewClient() {
                // The page never leaves its own site, so nothing else can reach CarHost.
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    Uri to = request.getUrl(), home = Uri.parse(site);
                    return !(home.getScheme().equals(to.getScheme()) && home.getAuthority().equals(to.getAuthority()));
                }

                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    if (!request.isForMainFrame() || closed) return;
                    listener.onNoPage();
                    main.postDelayed(
                        () -> {
                            if (!closed && web == view) view.loadUrl(site);
                        },
                        8000
                    );
                }

                // Android may drop the page when memory runs out. Start it again instead of crashing.
                @Override
                public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                    if (web != view) return true;
                    if (view.getParent() != null) ((ViewGroup) view.getParent()).removeView(view);
                    view.destroy();
                    if (closed) return true;
                    web = null;
                    if (trip != null) waiting.add(script("go", trip));
                    if (window != null) attach();
                    return true;
                }
            }
        );
        web.loadUrl(site);
    }

    /** The car gave us a screen: the first time, or again after showing something else. The display itself stays the same for the whole drive. */
    public void show(Surface surface, int width, int height, int dpi) {
        if (closed) return;
        if (display == null) {
            DisplayManager displays = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
            display = displays.createVirtualDisplay("Wayfinder", width, height, dpi, surface, 0);
            window = new Presentation(context, display.getDisplay());
            window.setContentView(new FrameLayout(window.getContext()));
            window.show();
            attach();
        } else {
            display.resize(width, height, dpi);
            display.setSurface(surface);
            send("shown", null);
        }
        area = new Rect(0, 0, width, height);
        sendArea();
    }

    private void attach() {
        if (window == null) return;
        if (web == null) open(context.createDisplayContext(display.getDisplay()));
        if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);
        window.addContentView(web, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** The car shows something else. The page stays, so a trip goes on and the group still sees it. */
    public void hide() {
        if (display != null) display.setSurface(null);
    }

    public void close() {
        closed = true;
        main.removeCallbacksAndMessages(null);
        if (web != null) {
            WebView old = web;
            web = null;
            if (old.getParent() != null) ((ViewGroup) old.getParent()).removeView(old);
            // Say goodbye first, so the phone takes over at once.
            old.evaluateJavascript("dispatchEvent(new Event('pagehide'))", (done) -> old.destroy());
        }
        if (window != null) window.dismiss();
        if (display != null) display.release();
        window = null;
        display = null;
    }

    public void area(Rect now) {
        area = new Rect(now);
        sendArea();
    }

    private void sendArea() {
        try {
            send("area", new JSONObject().put("left", area.left).put("top", area.top).put("right", area.right).put("bottom", area.bottom));
        } catch (JSONException ignored) {}
    }

    /** Tell the page to do something. What can't wait its turn is remembered until the page is there. */
    public void send(String what, JSONObject with) {
        if (closed) return;
        if (what.equals("dark")) dark = with;
        if (what.equals("place")) place = with;
        String script = script(what, with);
        if (web != null && (ready || what.equals("place"))) web.evaluateJavascript(script, null);
        else if (what.equals("go") || what.equals("stop") || what.equals("search")) waiting.add(script);
    }

    private static String script(String what, JSONObject with) {
        return "window.carDo&&carDo(" + JSONObject.quote(what) + "," + (with == null ? "{}" : with.toString()) + ")";
    }

    /** For tests: what does the page say about itself? */
    void ask(String script, android.webkit.ValueCallback<String> answer) {
        if (web != null) web.evaluateJavascript(script, answer);
    }

    /** For tests: let the page die, as Android does when memory runs out. */
    void kill() {
        if (web != null) web.loadUrl("chrome://crash");
    }

    private class Host {

        @JavascriptInterface
        public void post(String text) {
            main.post(() -> {
                if (closed) return;
                JSONObject said;
                try {
                    said = new JSONObject(text);
                } catch (JSONException e) {
                    return;
                }
                if (said.optString("kind").equals("ready")) {
                    ready = true;
                    if (dark != null) send("dark", dark);
                    if (area != null) sendArea();
                    if (place != null) send("place", place);
                    for (String script : waiting) web.evaluateJavascript(script, null);
                    waiting.clear();
                }
                if (said.optString("kind").equals("nav")) trip = said.optJSONObject("to");
                if (said.optString("kind").equals("idle")) trip = null;
                listener.onPage(said);
            });
        }
    }
}

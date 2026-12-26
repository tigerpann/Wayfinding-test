package io.github.tigerpann.wayfinder;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.WebViewListener;

public class MainActivity extends BridgeActivity {

    /** A group or friend link that opened the app, kept until the page asks for it. */
    static String link = null;

    /** Is the app on the screen right now? */
    static volatile boolean visible = false;

    @Override
    public void onStart() {
        super.onStart();
        visible = true;
    }

    @Override
    public void onStop() {
        visible = false;
        super.onStop();
    }

    @Override
    public void onCreate(Bundle state) {
        registerPlugin(PhonePlugin.class);
        // Not again when Android only starts this screen over.
        link = state == null ? linkIn(getIntent()) : null;
        super.onCreate(state);
        // Android may drop the page when memory runs out. Open it again; otherwise the whole app closes, and the map in the car with it.
        bridge.addWebViewListener(
            new WebViewListener() {
                @Override
                public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                    new android.os.Handler(getMainLooper()).post(() -> recreate());
                    return true;
                }
            }
        );
        // The back button first closes whatever is open in the page. With nothing open the app steps aside, but keeps running.
        getOnBackPressedDispatcher().addCallback(
            this,
            new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    if (bridge == null || bridge.getWebView() == null) {
                        moveTaskToBack(true);
                        return;
                    }
                    bridge.getWebView().evaluateJavascript("!!(window.phoneBack&&window.phoneBack())", (done) -> {
                        if (!"true".equals(done)) moveTaskToBack(true);
                    });
                }
            }
        );
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String hash = linkIn(intent);
        if (hash == null) return;
        link = hash;
        if (bridge != null && bridge.getWebView() != null) bridge.getWebView().evaluateJavascript("window.phoneLink&&window.phoneLink()", null);
    }

    // Only the two kinds of links Wayfinder makes itself. A profile link also carries the name.
    private static String linkIn(Intent intent) {
        Uri uri = intent == null ? null : intent.getData();
        String part = uri == null || !Intent.ACTION_VIEW.equals(intent.getAction()) ? null : uri.getEncodedFragment();
        return part != null && part.matches("[gf]=[A-Za-z0-9_-]{1,128}(&n=[A-Za-z0-9%_~-]{1,200})?") ? "#" + part : null;
    }
}

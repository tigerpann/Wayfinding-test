package io.github.tigerpann.wayfinder;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    /** A group or friend link that opened the app, kept until the page asks for it. */
    static String link = null;

    @Override
    public void onCreate(Bundle state) {
        registerPlugin(PhonePlugin.class);
        link = linkIn(getIntent());
        super.onCreate(state);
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

    // Only the two kinds of links Wayfinder makes itself.
    private static String linkIn(Intent intent) {
        Uri uri = intent == null ? null : intent.getData();
        String part = uri == null || !Intent.ACTION_VIEW.equals(intent.getAction()) ? null : uri.getFragment();
        return part != null && part.matches("[gf]=[A-Za-z0-9_-]{1,128}") ? "#" + part : null;
    }
}

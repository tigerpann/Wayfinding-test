package io.github.tigerpann.wayfinder;

import android.app.Application;

public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            Push.start(this);
        } catch (RuntimeException e) {
            // Without notifications the rest still works.
        }
    }
}

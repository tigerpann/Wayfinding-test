package io.github.tigerpann.wayfinder.car;

import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.SearchTemplate;
import androidx.car.app.model.Template;
import io.github.tigerpann.wayfinder.R;
import java.util.ArrayList;
import java.util.List;

/** Finding an address by typing or speaking. */
class SearchScreen extends Screen implements SearchTemplate.SearchCallback {

    private final CarSession session;
    private final Handler later = new Handler(Looper.getMainLooper());
    private final String first;
    private List<CarSession.Place> hits = new ArrayList<>();
    private String words = "", shown = "";

    SearchScreen(CarContext car, CarSession session, String first) {
        super(car);
        this.session = session;
        this.first = first;
        if (!first.isEmpty()) onSearchSubmitted(first);
    }

    @Override
    public void onSearchTextChanged(@NonNull String text) {
        look(text, 600); // wait for a pause in typing
    }

    @Override
    public void onSearchSubmitted(@NonNull String text) {
        look(text, 0);
    }

    private void look(String text, int wait) {
        words = text.trim();
        later.removeCallbacksAndMessages(null);
        if (words.length() < 2 || words.equals(shown)) return;
        String now = words;
        later.postDelayed(() -> session.search(this, now), wait);
    }

    void found(String text, List<CarSession.Place> list) {
        if (!text.equals(words)) return; // an answer to something typed earlier
        shown = text;
        hits = list;
        invalidate();
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        CarContext car = getCarContext();
        SearchTemplate.Builder out = new SearchTemplate.Builder(this)
            .setHeaderAction(Action.BACK)
            .setSearchHint(car.getString(R.string.car_search))
            .setShowKeyboardByDefault(first.isEmpty());
        if (!first.isEmpty()) out.setInitialSearchText(first);
        // Before searching, offer the saved places.
        out.setItemList(PlacesScreen.rows(car, session, shown.isEmpty() ? session.places : hits, car.getString(shown.isEmpty() ? R.string.car_search : R.string.car_none)));
        return out.build();
    }
}

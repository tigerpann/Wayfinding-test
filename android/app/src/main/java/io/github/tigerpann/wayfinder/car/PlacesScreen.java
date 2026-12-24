package io.github.tigerpann.wayfinder.car;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.model.Action;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import io.github.tigerpann.wayfinder.R;
import java.util.List;
import java.util.Locale;

/** Home, Work and the other saved places. One tap starts the drive. */
class PlacesScreen extends Screen {

    private final CarSession session;

    PlacesScreen(CarContext car, CarSession session) {
        super(car);
        this.session = session;
    }

    /** As many places as this car allows in a list. */
    static ItemList rows(CarContext car, CarSession session, List<CarSession.Place> places, String none) {
        int most = 6;
        if (car.getCarAppApiLevel() >= 2) most = car.getCarService(ConstraintManager.class).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST);
        ItemList.Builder list = new ItemList.Builder().setNoItemsMessage(none);
        for (CarSession.Place place : places.subList(0, Math.min(most, places.size()))) {
            int picture = place.icon.equals("home") ? R.drawable.ic_home : place.icon.equals("work") ? R.drawable.ic_work : place.icon.equals("star") ? R.drawable.ic_star : R.drawable.ic_pin;
            Row.Builder row = new Row.Builder()
                .setTitle(place.name.isEmpty() ? "?" : place.name)
                .setImage(new CarIcon.Builder(MapScreen.picture(car, picture)).build(), Row.IMAGE_TYPE_ICON)
                .setOnClickListener(() -> session.go(place.name, place.lat, place.lng));
            String far = place.away < 0 ? "" : place.away < 950 ? Math.round(place.away / 50f) * 50 + " " + car.getString(R.string.car_m) : String.format(Locale.getDefault(), "%.1f ", place.away / 1000f) + car.getString(R.string.car_km);
            String more = place.detail.isEmpty() ? far : far.isEmpty() ? place.detail : far + " · " + place.detail;
            if (!more.isEmpty()) row.addText(more);
            list.addItem(row.build());
        }
        return list.build();
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        CarContext car = getCarContext();
        return new ListTemplate.Builder()
            .setTitle(car.getString(R.string.car_places))
            .setHeaderAction(Action.BACK)
            .setSingleList(rows(car, session, session.places, car.getString(R.string.car_no_places)))
            .build();
    }
}

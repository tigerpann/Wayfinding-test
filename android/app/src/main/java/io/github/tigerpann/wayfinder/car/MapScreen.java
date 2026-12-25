package io.github.tigerpann.wayfinder.car;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.CarColor;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.MessageTemplate;
import androidx.car.app.model.ParkedOnlyOnClickListener;
import androidx.car.app.model.Template;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.car.app.navigation.model.RoutingInfo;
import androidx.core.graphics.drawable.IconCompat;
import io.github.tigerpann.wayfinder.R;

/** The map, with the next turn while driving. */
class MapScreen extends Screen {

    private final CarSession session;

    MapScreen(CarContext car, CarSession session) {
        super(car);
        this.session = session;
    }

    private Action icon(@DrawableRes int picture, Runnable tap) {
        return new Action.Builder().setIcon(picture(getCarContext(), picture)).setOnClickListener(tap::run).build();
    }

    static CarIcon picture(CarContext car, @DrawableRes int id) {
        return new CarIcon.Builder(IconCompat.createWithResource(car, id)).build();
    }

    private Runnable zoom(int by) {
        return () -> session.map.send("zoom", CarSession.json("by", by));
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        CarContext car = getCarContext();
        if (!session.mayLocate()) {
            return new MessageTemplate.Builder(car.getString(R.string.car_allow_info))
                .setTitle(car.getString(R.string.app_name))
                .setHeaderAction(Action.APP_ICON)
                .addAction(
                    new Action.Builder()
                        .setTitle(car.getString(R.string.car_allow))
                        .setOnClickListener(ParkedOnlyOnClickListener.create(session::askLocation))
                        .build()
                )
                .build();
        }
        NavigationTemplate.Builder out = new NavigationTemplate.Builder()
            .setBackgroundColor(CarColor.createCustom(0xFF2340C8, 0xFF1B329E))
            .setMapActionStrip(
                new ActionStrip.Builder()
                    .addAction(Action.PAN)
                    .addAction(icon(R.drawable.ic_me, () -> session.map.send("me", null)))
                    .addAction(icon(R.drawable.ic_plus, zoom(1)))
                    .addAction(icon(R.drawable.ic_minus, zoom(-1)))
                    .build()
            );
        ActionStrip.Builder top = new ActionStrip.Builder();
        if (session.turn != null || session.planning) {
            if (session.turn != null) top.addAction(icon(session.voice ? R.drawable.ic_voice : R.drawable.ic_mute, session::switchVoice));
            top.addAction(
                new Action.Builder()
                    .setTitle(car.getString(R.string.car_end))
                    .setOnClickListener(() -> {
                        session.stop();
                        invalidate();
                    })
                    .build()
            );
        } else {
            top.addAction(icon(R.drawable.ic_search, () -> getScreenManager().push(new SearchScreen(car, session, ""))));
            top.addAction(
                new Action.Builder()
                    .setTitle(car.getString(R.string.car_places))
                    .setOnClickListener(() -> getScreenManager().push(new PlacesScreen(car, session)))
                    .build()
            );
        }
        out.setActionStrip(top.build());
        Turn turn = session.turn;
        if (session.planning || turn != null && turn.busy) out.setNavigationInfo(new RoutingInfo.Builder().setLoading(true).build());
        else if (turn != null) {
            out.setNavigationInfo(new RoutingInfo.Builder().setCurrentStep(turn.step(), turn.toTurn()).build());
            out.setDestinationTravelEstimate(turn.arrival());
        }
        return out.build();
    }
}

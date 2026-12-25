package io.github.tigerpann.wayfinder.car;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import androidx.car.app.CarContext;
import androidx.car.app.HandshakeInfo;
import androidx.car.app.Screen;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.SearchTemplate;
import androidx.car.app.navigation.model.Maneuver;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.car.app.testing.SessionController;
import androidx.car.app.testing.TestCarContext;
import androidx.car.app.testing.TestScreenManager;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.tigerpann.wayfinder.Voice;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Opens every car screen and lets Google's library check that a car would accept it. */
@RunWith(AndroidJUnit4.class)
public class CarScreensTest {

    private static JSONObject json(String text) {
        try {
            return new JSONObject(text.replace('\'', '"'));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    public void everyScreen() {
        CarMap.site = "about:blank";
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            TestCarContext car = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext());
            car.updateHandshakeInfo(new HandshakeInfo("test", 6));
            CarSession session = new CarSession();
            SessionController controller = new SessionController(session, car, new Intent());
            controller.moveToState(Lifecycle.State.STARTED);
            TestScreenManager screens = car.getCarService(TestScreenManager.class);
            Screen home = screens.getTop();

            NavigationTemplate map = (NavigationTemplate) home.onGetTemplate();
            assertEquals(2, map.getActionStrip().getActions().size());

            // no saved places, then three
            assertEquals(0, ((ListTemplate) new PlacesScreen(car, session).onGetTemplate()).getSingleList().getItems().size());
            session.onPage(json("{'kind':'places','list':[{'name':'Home','sub':'Herzl 10','lat':32.07,'lng':34.79,'icon':'home','away':450},{'name':'Work','sub':'','lat':32.1,'lng':34.8,'icon':'work','away':5230},{'name':'Gym','sub':'x','lat':32.1,'lng':34.8,'icon':'star','away':-1}]}"));
            assertEquals(3, ((ListTemplate) new PlacesScreen(car, session).onGetTemplate()).getSingleList().getItems().size());

            SearchScreen search = new SearchScreen(car, session, "");
            assertEquals(3, ((SearchTemplate) search.onGetTemplate()).getItemList().getItems().size());
            search.onSearchSubmitted("Habima");
            search.found("Habima", CarSession.Place.list(json("{'l':[{'name':'Habima Square','sub':'Tel Aviv','lat':32.07,'lng':34.78,'away':900}]}").optJSONArray("l")));
            assertEquals(1, ((SearchTemplate) search.onGetTemplate()).getItemList().getItems().size());

            session.go("Home", 32.07, 34.79);
            NavigationTemplate planning = (NavigationTemplate) home.onGetTemplate();
            assertNotNull(planning.getNavigationInfo());
            assertEquals(1, planning.getActionStrip().getActions().size());

            // every kind of turn the page can send
            String[][] turns = { { "depart", "", "0" }, { "turn", "left", "0" }, { "turn", "right", "0" }, { "turn", "slight left", "0" }, { "turn", "slight right", "0" }, { "turn", "sharp left", "0" }, { "turn", "sharp right", "0" }, { "turn", "uturn", "0" }, { "continue", "straight", "0" }, { "new name", "", "0" }, { "fork", "slight left", "0" }, { "fork", "slight right", "0" }, { "on ramp", "right", "0" }, { "off ramp", "slight right", "0" }, { "off ramp", "", "0" }, { "roundabout", "right", "2" }, { "roundabout", "", "0" }, { "rotary", "left", "3" }, { "exit roundabout", "right", "0" }, { "arrive", "", "0" } };
            for (String[] t : turns) for (int metres : new int[] { 0, 7, 340, 1250, 24000 }) {
                session.onPage(json("{'kind':'nav','busy':false,'metres':" + metres + ",'act':'Go','road':'','type':'" + t[0] + "','modifier':'" + t[1] + "','exit':" + t[2] + ",'secs':600,'togo':25000,'name':'Home','icon':''}"));
                assertNotNull(((NavigationTemplate) home.onGetTemplate()).getDestinationTravelEstimate());
            }
            assertEquals(Maneuver.TYPE_DESTINATION, session.turn.kind());
            session.onPage(json("{'kind':'nav','busy':true,'metres':0,'act':'','road':'','type':'','modifier':'','exit':0,'secs':0,'togo':0,'name':'','icon':'not a picture'}"));
            home.onGetTemplate();
            // the voice, and its button
            assertEquals(2, ((NavigationTemplate) home.onGetTemplate()).getActionStrip().getActions().size());
            assertTrue(session.voice);
            session.switchVoice();
            assertTrue(!session.voice);
            home.onGetTemplate();
            session.onPage(json("{'kind':'speak','text':'In 300 meters, turn right','lang':'en'}"));
            session.onPage(json("{'kind':'speak','text':'פנו ימינה','lang':'he'}"));
            for (String lang : new String[] { "en", "he" }) Voice.say(car, "Turn right", lang, (ok) -> Log.i("CarOpenTest", "voice " + lang + " " + ok));
            session.onPage(json("{'kind':'hush'}"));
            for (String lang : new String[] { "en" }) Voice.say(car, "Turn right", lang, (ok) -> Log.i("CarOpenTest", "voice again " + lang + " " + ok));
            session.onPage(json("{'kind':'say','text':'You have arrived. Home'}"));
            session.onPage(json("{'kind':'idle'}"));
            assertEquals(2, ((NavigationTemplate) home.onGetTemplate()).getActionStrip().getActions().size());

            // "navigate to" from the assistant
            session.onNewIntent(new Intent(CarContext.ACTION_NAVIGATE, Uri.parse("geo:32.07,34.79")));
            assertTrue(session.planning);
            session.onNewIntent(new Intent(CarContext.ACTION_NAVIGATE, Uri.parse("geo:0,0?q=Habima+Square")));
            assertTrue(screens.getTop() instanceof SearchScreen);
            screens.getTop().onGetTemplate();
            controller.moveToState(Lifecycle.State.DESTROYED);
        });
    }
}

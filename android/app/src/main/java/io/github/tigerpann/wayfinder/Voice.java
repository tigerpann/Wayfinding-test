package io.github.tigerpann.wayfinder;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.Locale;

/** Says the directions with the phone's own voice, over the music, on the phone and through the car. Used on the main thread. */
public final class Voice {

    public interface Result {
        /** False when the phone has no voice for this language. */
        void done(boolean ok);
    }

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final AudioAttributes GUIDANCE = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build();
    private static TextToSpeech engine;
    private static boolean ready;
    private static Runnable first;
    private static AudioManager audio;
    private static AudioFocusRequest focus;
    private static int count;

    private Voice() {}

    public static void say(Context context, String text, String lang, Result result) {
        Runnable now = () -> result.done(speak(text, lang));
        if (ready) {
            now.run();
            return;
        }
        first = now; // only the latest one matters
        if (engine != null) return;
        Context app = context.getApplicationContext();
        audio = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        engine = new TextToSpeech(app, (status) ->
            main.post(() -> {
                Runnable waiting = first;
                first = null;
                if (status == TextToSpeech.SUCCESS) {
                    ready = true;
                    engine.setAudioAttributes(GUIDANCE);
                    engine.setOnUtteranceProgressListener(listener);
                    if (waiting != null) waiting.run();
                } else {
                    engine = null; // try again next time
                    result.done(false);
                }
            })
        );
    }

    public static void hush() {
        first = null;
        if (ready) engine.stop();
        letGo();
    }

    private static boolean speak(String text, String lang) {
        if (engine.setLanguage(new Locale(lang)) < TextToSpeech.LANG_AVAILABLE) return false;
        if (text.isEmpty()) return true;
        // Music gets quieter while the voice speaks.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (focus == null) focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(GUIDANCE).build();
            audio.requestAudioFocus(focus);
        } else {
            audio.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
        }
        return engine.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), String.valueOf(++count)) == TextToSpeech.SUCCESS;
    }

    private static void letGo() {
        if (audio == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (focus != null) audio.abandonAudioFocusRequest(focus);
        } else {
            audio.abandonAudioFocus(null);
        }
    }

    private static final UtteranceProgressListener listener = new UtteranceProgressListener() {
        @Override
        public void onStart(String id) {}

        @Override
        public void onDone(String id) {
            over(id);
        }

        @Override
        public void onError(String id) {
            over(id);
        }

        private void over(String id) {
            main.post(() -> {
                if (id.equals(String.valueOf(count))) letGo(); // not when a newer sentence took over
            });
        }
    };
}


package pl.mdart;

import android.content.Context;
import android.media.MediaPlayer;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

public final class DartsAudioManager
        implements TextToSpeech.OnInitListener {

    private final Context appContext;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private MediaPlayer setPlayer;

    public DartsAudioManager(Context context) {
        appContext = context.getApplicationContext();
        tts = new TextToSpeech(appContext, this);
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS && tts != null) {
            int result = tts.setLanguage(Locale.UK);
            ttsReady =
                    result != TextToSpeech.LANG_MISSING_DATA
                    && result != TextToSpeech.LANG_NOT_SUPPORTED;
        }
    }

    public void announceScore(int score) {
        if (!ttsReady || tts == null) return;

        String message;
        switch (score) {
            case 100:
                message = "One hundred!";
                break;
            case 140:
                message = "One hundred and forty!";
                break;
            case 180:
                message = "One hundred and eighty!";
                break;
            default:
                return;
        }

        tts.speak(
                message,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "score_" + score
        );
    }

    public void playSetWin() {
        stopSetMusic();

        setPlayer = MediaPlayer.create(
                appContext,
                R.raw.set_win
        );

        if (setPlayer == null) return;

        setPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer player){
                player.release();
                if(setPlayer == player){
                    setPlayer = null;
                }
            }
        });

        setPlayer.start();
    }

    public void stopSetMusic() {
        if (setPlayer != null) {
            setPlayer.release();
            setPlayer = null;
        }
    }

    public void release() {
        stopSetMusic();

        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }

        ttsReady = false;
    }
}

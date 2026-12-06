package com.example.tvguard;

import android.content.Context;
import android.media.AudioManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;

/**
 * Asks the current player to pause by taking audio focus (compliant players
 * pause) and sending a media-pause key. If the player ignores both, the
 * accessibility service escalates to BACK.
 */
public final class PlaybackPauser {
    private static final AudioManager.OnAudioFocusChangeListener LISTENER =
            new AudioManager.OnAudioFocusChangeListener() {
                @Override
                public void onAudioFocusChange(int focusChange) {
                }
            };
    private static boolean holding = false;

    private PlaybackPauser() {
    }

    public static synchronized boolean pause(Context context) {
        try {
            AudioManager audio = (AudioManager) context.getSystemService(
                    Context.AUDIO_SERVICE);
            if (audio == null) return false;
            if (MediaPause.pause(context)) {
                Log.i("TVGuard", "pause via media session");
                return true;
            }
            long now = SystemClock.uptimeMillis();
            audio.dispatchMediaKeyEvent(new KeyEvent(
                    now, now, KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(
                    now, now, KeyEvent.ACTION_UP,
                    KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
            Log.i("TVGuard", "pause key sent");
            if (!holding) {
                audio.requestAudioFocus(
                        LISTENER, AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN);
                holding = true;
            }
            Log.i("TVGuard", "pause playback");
            return false;
        } catch (Exception e) {
            Log.w("TVGuard", "pause failed", e);
            return false;
        }
    }

    public static synchronized void resume(Context context) {
        try {
            AudioManager audio = (AudioManager) context.getSystemService(
                    Context.AUDIO_SERVICE);
            if (audio != null && holding) {
                audio.abandonAudioFocus(LISTENER);
                holding = false;
            }
        } catch (Exception ignored) {
        }
    }
}

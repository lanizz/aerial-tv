package com.example.tvguard;

import android.content.ComponentName;
import android.content.Context;
import android.media.session.MediaController;
import android.media.AudioManager;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.view.KeyEvent;

import java.util.List;

/** Resumes only the entertainment media session recorded at quiz start. */
public final class MediaResume {
    private MediaResume() {
    }

    public static boolean play(Context context, MediaPause.PauseResult result,
                               String foregroundPkg) {
        if (result == null || foregroundPkg == null
                || foregroundPkg.isEmpty()
                || !result.packages.contains(foregroundPkg)) {
            return false;
        }
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) context.getSystemService(
                            Context.MEDIA_SESSION_SERVICE);
            if (manager == null) return false;
            ComponentName listener = new ComponentName(
                    context, GuardNotificationListener.class);
            List<MediaController> controllers =
                    manager.getActiveSessions(listener);
            boolean matched = false;
            for (MediaController controller : controllers) {
                if (!foregroundPkg.equals(controller.getPackageName())) {
                    continue;
                }
                matched = true;
                PlaybackState state = controller.getPlaybackState();
                if (state == null) continue;
                controller.getTransportControls().play();
            }
            if (matched) {
                AudioManager audio = (AudioManager) context.getSystemService(
                        Context.AUDIO_SERVICE);
                if (audio != null) {
                    long now = SystemClock.uptimeMillis();
                    audio.dispatchMediaKeyEvent(new KeyEvent(
                            now, now, KeyEvent.ACTION_DOWN,
                            KeyEvent.KEYCODE_MEDIA_PLAY, 0));
                    audio.dispatchMediaKeyEvent(new KeyEvent(
                            now, now, KeyEvent.ACTION_UP,
                            KeyEvent.KEYCODE_MEDIA_PLAY, 0));
                }
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }
}

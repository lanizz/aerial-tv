package com.example.tvguard;

import android.content.ComponentName;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/** Pauses the active media session through TransportControls when possible. */
public final class MediaPause {
    public static final class PauseResult {
        public final boolean paused;
        public final boolean sawSession;
        public final List<String> packages;

        PauseResult(boolean paused, List<String> packages,
                    boolean sawSession) {
            this.paused = paused;
            this.sawSession = sawSession;
            this.packages = packages;
        }
    }

    private MediaPause() {
    }

    public static PauseResult pauseAndWait(Context context, long timeoutMs) {
        List<String> recorded = new ArrayList<String>();
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) context.getSystemService(
                            Context.MEDIA_SESSION_SERVICE);
            if (manager == null) {
                return new PauseResult(false, recorded, false);
            }
            ComponentName listener = new ComponentName(
                    context, GuardNotificationListener.class);
            List<MediaController> controllers =
                    manager.getActiveSessions(listener);
            if (controllers == null || controllers.isEmpty()) {
                return new PauseResult(false, recorded, false);
            }
            boolean wasPlaying = false;
            for (MediaController controller : controllers) {
                PlaybackState state = controller.getPlaybackState();
                if (state == null) continue;
                int code = state.getState();
                if (code == PlaybackState.STATE_PLAYING
                        || code == PlaybackState.STATE_BUFFERING) {
                    controller.getTransportControls().pause();
                    String pkg = controller.getPackageName();
                    if (pkg != null && !recorded.contains(pkg)) {
                        recorded.add(pkg);
                    }
                    wasPlaying = true;
                }
            }
            if (!wasPlaying) {
                return new PauseResult(true, recorded, true);
            }
            long deadline = SystemClock.elapsedRealtime() + timeoutMs;
            while (SystemClock.elapsedRealtime() < deadline) {
                if (!anyPlaying(controllers)) {
                    return new PauseResult(true, recorded, true);
                }
                SystemClock.sleep(50);
            }
            return new PauseResult(!anyPlaying(controllers), recorded, true);
        } catch (Exception e) {
            return new PauseResult(false, recorded, false);
        }
    }

    /** Re-pauses a previously paused package without touching other audio. */
    public static boolean pausePackage(Context context, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) context.getSystemService(
                            Context.MEDIA_SESSION_SERVICE);
            if (manager == null) return false;
            ComponentName listener = new ComponentName(
                    context, GuardNotificationListener.class);
            List<MediaController> controllers =
                    manager.getActiveSessions(listener);
            boolean paused = false;
            for (MediaController controller : controllers) {
                if (!pkg.equals(controller.getPackageName())) continue;
                PlaybackState state = controller.getPlaybackState();
                if (state == null) continue;
                int code = state.getState();
                if (code == PlaybackState.STATE_PLAYING
                        || code == PlaybackState.STATE_BUFFERING) {
                    controller.getTransportControls().pause();
                    paused = true;
                }
            }
            return paused;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean anyPlaying(List<MediaController> controllers) {
        for (MediaController controller : controllers) {
            PlaybackState state = controller.getPlaybackState();
            if (state == null) continue;
            int code = state.getState();
            if (code == PlaybackState.STATE_PLAYING
                    || code == PlaybackState.STATE_BUFFERING) {
                return true;
            }
        }
        return false;
    }

    public static boolean pause(Context context) {
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) context.getSystemService(
                            Context.MEDIA_SESSION_SERVICE);
            if (manager == null) return false;
            ComponentName listener = new ComponentName(
                    context, GuardNotificationListener.class);
            List<MediaController> controllers =
                    manager.getActiveSessions(listener);
            boolean sawSession = false;
            boolean paused = false;
            for (MediaController controller : controllers) {
                PlaybackState state = controller.getPlaybackState();
                if (state == null) continue;
                sawSession = true;
                int code = state.getState();
                if (code == PlaybackState.STATE_PLAYING
                        || code == PlaybackState.STATE_BUFFERING) {
                    controller.getTransportControls().pause();
                    paused = true;
                }
            }
            return paused || sawSession;
        } catch (Exception e) {
            return false;
        }
    }
}

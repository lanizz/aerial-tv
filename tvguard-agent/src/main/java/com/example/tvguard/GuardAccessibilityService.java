package com.example.tvguard;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

public class GuardAccessibilityService extends AccessibilityService {
    private static final String TAG = "TVGuard";
    private GuardRuntime runtime;
    private UsageTracker tracker;
    private BlockOverlay overlay;
    private boolean blockPending = false;
    private Runnable pendingBlock = null;
    private long suppressBlockUntil = 0L;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (tracker == null || overlay == null) return;
            long elapsed = SystemClock.elapsedRealtime();
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                tracker.onScreenOff(elapsed);
                overlay.hide();
                tracker.setOverlayVisible(false);
            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                tracker.onScreenOn(elapsed);
            }
        }
    };

    /**
     * A TYPE_SYSTEM_ALERT window never sees the system HOME key, and on TV the
     * launcher is often already resumed behind it, so no window event arrives
     * either. API 23 still broadcasts ACTION_CLOSE_SYSTEM_DIALOGS with
     * reason=homekey; use that to dismiss the prompt when HOME is pressed.
     */
    private final BroadcastReceiver homeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (overlay == null || !overlay.isVisible()) return;
            if (!Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(intent.getAction())) {
                return;
            }
            if ("homekey".equals(intent.getStringExtra("reason"))) {
                Log.i(TAG, "home key pressed");
                exitToHome("block overlay dismissed by HOME");
            }
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (tracker != null) {
                tracker.flush(SystemClock.elapsedRealtime());
                runtime.requestReport();
                String pkg = tracker.currentPkg();
                if (!pkg.isEmpty()) enforce(pkg);
            }
            handler.postDelayed(this, 15000);
        }
    };

    private final Runnable enforceTick = new Runnable() {
        @Override
        public void run() {
            if (runtime != null && runtime.consumeEnforceRequest()
                    && tracker != null) {
                enforce(tracker.currentPkg());
            }
            handler.postDelayed(this, 200);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        runtime = GuardRuntime.get(this);
        tracker = new UsageTracker(runtime);
        overlay = new BlockOverlay(this, new Runnable() {
            @Override
            public void run() {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        exitToHome("block overlay dismissed by BACK/HOME");
                    }
                });
            }
        });
        runtime.setOverlay(overlay);

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenReceiver, filter);
        registerReceiver(homeReceiver,
                new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));

        handler.postDelayed(tick, 15000);
        handler.post(enforceTick);
        final GuardAccessibilityService service = this;
        QuizGate.get(this).setBackAction(new Runnable() {
            @Override
            public void run() {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        service.performGlobalAction(GLOBAL_ACTION_BACK);
                    }
                });
            }
        });
        GuardService.startIfEnabled(this);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    AccessibilityNodeInfo root = getRootInActiveWindow();
                    if (root != null && root.getPackageName() != null) {
                        String pkg = root.getPackageName().toString();
                        if (!getPackageName().equals(pkg)) {
                            tracker.onForeground(
                                    pkg, SystemClock.elapsedRealtime());
                            runtime.requestReport();
                            enforce(pkg);
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }, 1500);
        Log.i(TAG, "a11y connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (tracker == null || event == null) return;
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence name = event.getPackageName();
        if (name == null) return;
        String pkg = name.toString();
        if (getPackageName().equals(pkg)) {
            CharSequence window = event.getClassName();
            // The embedded HOME and dream share TVGuard's package. A launcher window ends
            // the previous app's usage, while a quiz or blocking overlay keeps it active.
            if (!"app.orchard.tv.MainActivity".contentEquals(window == null ? "" : window)
                    && !"app.orchard.tv.dream.AerialDream".contentEquals(window == null ? "" : window)) {
                return;
            }
            pkg = "";
        }

        Log.i(TAG, "a11y event " + pkg);
        tracker.onForeground(pkg, SystemClock.elapsedRealtime());
        runtime.requestReport();
        enforce(pkg);
    }

    private void enforce(String pkg) {
        Decision decision = tracker.decisionFor(pkg, System.currentTimeMillis());
        Log.i(TAG, "enforce " + pkg + " -> " + decision);
        boolean entertainment = Classifier.isEntertainment(
                pkg, runtime.policy());
        if (decision == Decision.ALLOW) {
            if (entertainment && QuizGate.get(this).maybeStart(
                    runtime, pkg, decision)) {
                return;
            }
            blockPending = false;
            if (pendingBlock != null) {
                handler.removeCallbacks(pendingBlock);
                pendingBlock = null;
            }
            PlaybackPauser.resume(this);
            overlay.hide();
            tracker.setOverlayVisible(false);
        } else {
            if (SystemClock.elapsedRealtime() < suppressBlockUntil) return;
            if (overlay.isVisible() || blockPending) return;
            boolean paused = PlaybackPauser.pause(this);
            if (!paused) {
                PlaybackPauser.pause(this);
                pauseViaAccessibility();
            }
            scheduleBlockOverlay(pkg, decision);
        }
    }

    private void scheduleBlockOverlay(final String pkg, final Decision decision) {
        blockPending = true;
        if (pendingBlock != null) {
            handler.removeCallbacks(pendingBlock);
        }
        pendingBlock = new Runnable() {
            @Override
            public void run() {
                if (!blockPending) return;
                String current = tracker.currentPkg();
                Decision now = tracker.decisionFor(
                        current, System.currentTimeMillis());
                if (now == Decision.ALLOW) {
                    blockPending = false;
                    pendingBlock = null;
                    return;
                }
                overlay.show(UsageTracker.message(now));
                boolean visible = overlay.isVisible();
                tracker.setOverlayVisible(visible);
                blockPending = false;
                pendingBlock = null;
                Log.i(TAG, "overlay shown after pause for " + current);
                if (!visible) {
                    // Without the overlay permission HOME is the only block.
                    exitToHome("overlay unavailable, sent home");
                }
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            AudioManager audio = (AudioManager) getSystemService(
                                    Context.AUDIO_SERVICE);
                            if (overlay.isVisible() && audio != null
                                    && audio.isMusicActive()) {
                                PlaybackPauser.pause(
                                        GuardAccessibilityService.this);
                                Log.i(TAG, "still playing after overlay, re-paused for "
                                        + pkg);
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }, 1500);
            }
        };
        handler.postDelayed(pendingBlock, 500);
        Log.i(TAG, "pause before overlay: scheduling overlay for " + pkg);
    }

    /**
     * Leaves the prompt for the launcher. Only BACK/HOME on the overlay (or a
     * missing overlay permission) reaches this path; the prompt itself never
     * goes home on its own.
     */
    private void exitToHome(String reason) {
        if (overlay != null) overlay.hide();
        if (tracker != null) {
            // Flush while the overlay still counts as visible, so the time
            // spent on the prompt is not charged to the blocked app.
            tracker.onForeground("", SystemClock.elapsedRealtime());
            tracker.setOverlayVisible(false);
        }
        blockPending = false;
        if (pendingBlock != null) {
            handler.removeCallbacks(pendingBlock);
            pendingBlock = null;
        }
        performGlobalAction(GLOBAL_ACTION_HOME);
        // The app we just left can emit a last foreground event before the
        // launcher's event arrives; do not re-block on it.
        suppressBlockUntil = SystemClock.elapsedRealtime() + 2000L;
        Log.i(TAG, reason);
    }

    private boolean pauseViaAccessibility() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return false;
            for (String text : new String[]{"暂停", "pause", "Pause"}) {
                List<AccessibilityNodeInfo> nodes =
                        root.findAccessibilityNodeInfosByText(text);
                if (nodes == null) continue;
                for (AccessibilityNodeInfo node : nodes) {
                    if (node.isClickable() && node.performAction(
                            AccessibilityNodeInfo.ACTION_CLICK)) {
                        Log.i(TAG, "paused via accessibility");
                        return true;
                    }
                    AccessibilityNodeInfo parent = node.getParent();
                    if (parent != null && parent.isClickable()
                            && parent.performAction(
                            AccessibilityNodeInfo.ACTION_CLICK)) {
                        Log.i(TAG, "paused via accessibility parent");
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        try {
            unregisterReceiver(screenReceiver);
        } catch (Exception ignored) {
        }
        try {
            unregisterReceiver(homeReceiver);
        } catch (Exception ignored) {
        }
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}

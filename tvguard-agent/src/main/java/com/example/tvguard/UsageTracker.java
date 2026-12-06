package com.example.tvguard;

import android.os.SystemClock;

public class UsageTracker {
    private final GuardRuntime runtime;
    private String currentPkg = "";
    private long lastTickElapsed = SystemClock.elapsedRealtime();
    private boolean screenOn = true;
    private boolean overlayVisible = false;

    public UsageTracker(GuardRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void onForeground(String pkg, long elapsed) {
        flush(elapsed);
        currentPkg = pkg == null ? "" : pkg;
        runtime.setCurrentPkg(currentPkg);
        lastTickElapsed = elapsed;
    }

    public synchronized void onScreenOff(long elapsed) {
        flush(elapsed);
        screenOn = false;
    }

    public synchronized void onScreenOn(long elapsed) {
        screenOn = true;
        lastTickElapsed = elapsed;
    }

    public synchronized void setOverlayVisible(boolean visible) {
        overlayVisible = visible;
    }

    public synchronized String currentPkg() {
        return currentPkg;
    }

    public synchronized void flush(long elapsed) {
        if (elapsed <= lastTickElapsed) {
            lastTickElapsed = elapsed;
            return;
        }
        long delta = elapsed - lastTickElapsed;
        lastTickElapsed = elapsed;
        runtime.ledger().advanceIfNeeded(elapsed);
        if (QuizGate.isAnyVisible()) {
            runtime.persist();
            return;
        }
        if (screenOn && !overlayVisible && !currentPkg.isEmpty()) {
            boolean entertainment = Classifier.isEntertainment(
                    currentPkg, runtime.policy());
            boolean normal = Classifier.isNormal(currentPkg, runtime.policy());
            boolean study = Classifier.isStudy(currentPkg, runtime.policy());
            if (entertainment || normal || study) {
                runtime.ledger().addUsage(currentPkg, delta, entertainment);
            }
        }
        runtime.persist();
    }

    public synchronized Decision decisionFor(String pkg, long nowWallMs) {
        runtime.ledger().advanceIfNeeded(SystemClock.elapsedRealtime());
        long normalUsed = 0L;
        for (String normalPkg : runtime.policy().normal) {
            normalUsed += runtime.ledger().perAppMs(normalPkg);
        }
        long studyUsed = 0L;
        for (String studyPkg : runtime.policy().study) {
            studyUsed += runtime.ledger().perAppMs(studyPkg);
        }
        return Classifier.decideGrouped(
                pkg, runtime.policy(), runtime.ledger().usedMs(), normalUsed,
                studyUsed, runtime.ledger().bonusMs(),
                runtime.ledger().perAppMs(pkg),
                runtime.entUnlockUntil(), runtime.settingsUnlockUntil(),
                runtime.lockedUntil(), nowWallMs,
                runtime.ledger().localMinuteOfDay(SystemClock.elapsedRealtime()),
                runtime.restDay(),
                runtime.ledger().localDayOfWeek(SystemClock.elapsedRealtime()));
    }

    public static String message(Decision decision) {
        switch (decision) {
            case BLOCK_BUDGET:
                return "今天的看电视时间用完啦，休息一下吧";
            case BLOCK_SETTINGS:
                return "这个页面暂时不能打开，去玩点别的吧";
            case BLOCK_LOCK:
                return "电视要休息一下啦";
            case BLOCK_APP_LIMIT:
                return "这个应用今天的时间用完啦，换一个玩玩吧";
            case BLOCK_TIME_WINDOW:
                return "现在还不能看哦，先去玩点别的吧";
            default:
                return "";
        }
    }
}

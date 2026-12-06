package com.example.tvguard;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/** Owns the quiz checkpoint, pending session, pause/resume and anti-bypass. */
public final class QuizGate {
    public static final String MSG_BANK_NOT_READY =
            "题目还没有准备好，先休息一下吧";
    public static final String ACTION_QUIZ_CANCEL =
            "com.example.tvguard.QUIZ_CANCEL";
    private static final String TAG = "TVGuard";

    private static volatile QuizGate instance;

    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final GuardRuntime runtime;
    private final SecureStore store;
    private QuizBankStore bank;
    private QuizConfig config = QuizConfig.disabled();
    private QuizSession session;
    private boolean quizVisible;
    private boolean missingBank;
    private MediaPause.PauseResult pauseResult;
    private String lastEntertainmentPkg = "";
    private Runnable backAction;

    public static synchronized QuizGate get(Context context) {
        if (instance == null) {
            instance = new QuizGate(context.getApplicationContext());
        }
        return instance;
    }

    private QuizGate(Context context) {
        this.context = context;
        this.runtime = GuardRuntime.get(context);
        this.store = runtime.store();
        this.bank = new QuizBankStore(context);
    }

    public synchronized void setBackAction(Runnable action) {
        this.backAction = action;
    }

    public synchronized void onPolicy(Policy policy) {
        config = policy.quiz == null ? QuizConfig.disabled() : policy.quiz;
        if (!config.enabled) {
            cancel(context);
            return;
        }
        boolean retryVisible = missingBank && quizVisible;
        missingBank = false;
        runtime.requestEnforce();
        ensureCheckpoint();
        if (session == null) {
            session = QuizSession.load(context);
        }
        if (retryVisible && session == null) {
            scheduleRetryFromError();
        }
    }

    public synchronized void onBankUpdated() {
        bank = new QuizBankStore(context);
        boolean retryVisible = missingBank && quizVisible;
        missingBank = false;
        runtime.requestEnforce();
        if (retryVisible && session == null) {
            scheduleRetryFromError();
        }
    }

    private void scheduleRetryFromError() {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                retryFromError();
            }
        });
    }

    private synchronized void retryFromError() {
        if (!quizVisible || session != null || !config.enabled) return;
        List<QuizQuestion> pool = filteredBank();
        if (pool.size() < config.targetCorrect) {
            missingBank = true;
            showQuiz(MSG_BANK_NOT_READY);
            return;
        }
        String current = runtime.currentPkg();
        if (current != null && !current.isEmpty()) {
            lastEntertainmentPkg = current;
        }
        pauseForQuiz();
        try {
            session = QuizSession.create(context, pool, config);
        } catch (Exception e) {
            Log.w(TAG, "quiz retry create failed", e);
            session = null;
        }
        if (session == null) {
            missingBank = true;
            showQuiz(MSG_BANK_NOT_READY);
            return;
        }
        showQuiz(null);
    }

    public synchronized boolean maybeStart(GuardRuntime runtime, String pkg,
                                           Decision decision) {
        if (decision != Decision.ALLOW
                || !Classifier.isEntertainment(pkg, runtime.policy())) {
            return false;
        }
        if (session == null) {
            session = QuizSession.load(context);
        }
        if (session != null && session.pending()) {
            lastEntertainmentPkg = pkg;
            if (!quizVisible) {
                pauseForQuiz();
                showQuiz(null);
            }
            return true;
        }
        if (missingBank) {
            lastEntertainmentPkg = pkg;
            if (!quizVisible) {
                pauseForQuiz();
                showQuiz(MSG_BANK_NOT_READY);
            }
            return true;
        }
        if (!config.enabled
                || runtime.entUnlockUntil() > System.currentTimeMillis()) {
            return false;
        }
        ensureCheckpoint();
        if (runtime.ledger().usedMs() <
                store.getLong("quiz_next_used_ms", 0)) {
            return false;
        }
        List<QuizQuestion> pool = filteredBank();
        if (pool.size() < config.targetCorrect) {
            missingBank = true;
            lastEntertainmentPkg = pkg;
            pauseForQuiz();
            showQuiz(MSG_BANK_NOT_READY);
            return true;
        }
        lastEntertainmentPkg = pkg;
        pauseForQuiz();
        try {
            session = QuizSession.create(context, pool, config);
        } catch (Exception e) {
            Log.w(TAG, "quiz session create failed", e);
            session = null;
        }
        if (session == null) {
            missingBank = true;
            showQuiz(MSG_BANK_NOT_READY);
            return true;
        }
        showQuiz(null);
        return true;
    }

    public synchronized void startNow() {
        if (session == null) {
            session = QuizSession.load(context);
        }
        if (session != null && session.pending()) {
            if (!quizVisible) showQuiz(null);
            return;
        }
        List<QuizQuestion> pool = filteredBank();
        if (pool.size() < config.targetCorrect) {
            missingBank = true;
            pauseForQuiz();
            showQuiz(MSG_BANK_NOT_READY);
            return;
        }
        String current = runtime.currentPkg();
        if (current != null && !current.isEmpty()) {
            lastEntertainmentPkg = current;
        }
        pauseForQuiz();
        try {
            session = QuizSession.create(context, pool, config);
        } catch (Exception e) {
            session = null;
        }
        if (session == null) {
            missingBank = true;
            showQuiz(MSG_BANK_NOT_READY);
            return;
        }
        showQuiz(null);
    }

    private List<QuizQuestion> filteredBank() {
        List<QuizQuestion> result = new ArrayList<QuizQuestion>();
        for (QuizQuestion question : bank.questions()) {
            if (config.grades.contains(question.grade)
                    && config.subjects.contains(question.subject)) {
                result.add(question);
            }
        }
        return result;
    }

    private void pauseForQuiz() {
        pauseResult = MediaPause.pauseAndWait(context, 800);
        if (pauseResult.paused) return;
        if (!pauseResult.sawSession) {
            // No media session: ask the current player to pause but never
            // press BACK on a game or other non-media entertainment app.
            PlaybackPauser.pause(context);
            return;
        }
        PlaybackPauser.pause(context);
        SystemClock.sleep(300);
        MediaPause.PauseResult retry = MediaPause.pauseAndWait(context, 300);
        if (retry.paused) {
            pauseResult = new MediaPause.PauseResult(
                    true, pauseResult.packages, true);
            return;
        }
        if (backAction != null) {
            backAction.run();
        }
        GuardService.recordEvent("quiz_pause_failed", lastEntertainmentPkg);
    }

    /** Re-pauses the recorded entertainment session while the quiz shows. */
    public synchronized void ensurePaused() {
        if (pauseResult != null) {
            for (String pkg : pauseResult.packages) {
                MediaPause.pausePackage(context, pkg);
            }
        }
        MediaPause.pausePackage(context, lastEntertainmentPkg);
    }

    private void showQuiz(String error) {
        Intent intent = new Intent(context, QuizActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (error != null) {
            intent.putExtra(QuizActivity.EXTRA_ERROR, error);
        }
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            Log.w(TAG, "quiz activity start failed", e);
        }
    }

    public synchronized boolean isBlocking() {
        return missingBank || (session != null && session.pending());
    }

    public static boolean isAnyVisible() {
        QuizGate gate = instance;
        return gate != null && gate.isQuizVisible();
    }

    public synchronized boolean isQuizVisible() {
        return quizVisible;
    }

    public synchronized void setQuizVisible(boolean visible) {
        quizVisible = visible;
    }

    public synchronized void onQuizComplete() {
        long used = runtime.ledger().usedMs();
        int interval = config.intervalMinutes > 0
                ? config.intervalMinutes : 10;
        store.putLong("quiz_next_used_ms", used + interval * 60000L);
        store.put("quiz_day", runtime.ledger().day());
        store.putLong("quiz_interval_minutes", interval);
        if (session != null) session.cancel();
        session = null;
        missingBank = false;
        boolean wasVisible = quizVisible;
        quizVisible = false;
        if (wasVisible) {
            resumeLater();
        } else {
            pauseResult = null;
        }
        Log.i(TAG, "quiz complete");
    }

    public synchronized void cancel(Context context) {
        long used = runtime.ledger().usedMs();
        int interval = config.intervalMinutes > 0
                ? config.intervalMinutes : 10;
        store.putLong("quiz_next_used_ms", used + interval * 60000L);
        store.put("quiz_day", runtime.ledger().day());
        store.putLong("quiz_interval_minutes", interval);
        if (session != null) session.cancel();
        session = null;
        missingBank = false;
        boolean wasVisible = quizVisible;
        quizVisible = false;
        if (wasVisible) {
            resumeLater();
        } else {
            pauseResult = null;
        }
        Intent intent = new Intent(ACTION_QUIZ_CANCEL);
        intent.setPackage(context.getPackageName());
        context.sendBroadcast(intent);
    }

    private void resumeLater() {
        final MediaPause.PauseResult result = pauseResult;
        final String pkg = lastEntertainmentPkg;
        pauseResult = null;
        if (result == null || pkg.isEmpty()) return;
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!pkg.equals(runtime.currentPkg())) {
                    return;
                }
                boolean resumed = MediaResume.play(context, result, pkg);
                if (!resumed) {
                    GuardService.recordEvent("quiz_resume_failed", pkg);
                }
            }
        }, 700);
    }

    private void ensureCheckpoint() {
        String day = runtime.ledger().day();
        String storedDay = store.get("quiz_day", "");
        long next = store.getLong("quiz_next_used_ms", 0);
        int interval = config.intervalMinutes > 0
                ? config.intervalMinutes : 10;
        int storedInterval = (int) store.getLong("quiz_interval_minutes", 0);
        boolean sameDay = day.equals(storedDay);
        long resolved = QuizConfig.nextCheckpointMs(
                runtime.ledger().usedMs(), next, sameDay, interval,
                storedInterval);
        if (resolved != next || !sameDay) {
            store.putLong("quiz_next_used_ms", resolved);
            store.put("quiz_day", day);
        }
        if (storedInterval != interval) {
            store.putLong("quiz_interval_minutes", interval);
        }
    }
}

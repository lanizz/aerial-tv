package com.example.tvguard;

import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.IBinder;
import android.os.Build;
import android.os.SystemClock;
import android.os.UserManager;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class GuardService extends Service {
    private static final String TAG = "TVGuard";
    private static final String CHANNEL_ID = "tvguard";
    private static final long PING_INTERVAL_MS = 10000L;
    private static final long FULL_REPORT_INTERVAL_MS = 300000L;
    private static final List<JSONObject> PENDING_EVENTS =
            new ArrayList<JSONObject>();

    /** Queues a non-fatal event for the next report (bounded). */
    public static void recordEvent(String type, String pkg) {
        try {
            JSONObject event = new JSONObject();
            event.put("type", type);
            JSONObject payload = new JSONObject();
            payload.put("pkg", pkg == null ? "" : pkg);
            event.put("payload", payload);
            synchronized (PENDING_EVENTS) {
                if (PENDING_EVENTS.size() < 20) {
                    PENDING_EVENTS.add(event);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "event queue failed", e);
        }
    }

    private volatile boolean running = true;
    private volatile boolean accessibilityTampered = false;
    private volatile boolean connected = false;
    private volatile boolean fullReportNeeded = true;
    private volatile long lastPingAt = 0;
    private volatile long lastReportAt = 0;
    private volatile long lastFullAt = 0;
    private volatile boolean bankSyncNeeded = false;
    private volatile QuizConfig wantedQuiz = null;
    private volatile int wantedBankVersion = 0;
    private volatile String wantedBankKey = "";
    private volatile long bankRetryAt = 0;
    private volatile int bankBackoff = 1000;

    private final LinkedBlockingQueue<String> outbox =
            new LinkedBlockingQueue<String>();
    private GuardRuntime runtime;
    private QuizBankStore quizBank;
    private WsClient ws;
    private Thread worker;

    public static void startIfEnabled(Context context) {
        if (Build.VERSION.SDK_INT >= 24) {
            UserManager users = (UserManager) context.getSystemService(Context.USER_SERVICE);
            if (users != null && !users.isUserUnlocked()) return;
        }
        if (!"com.example.tvguard".equals(context.getPackageName())
                && (!accessibilityEnabled(context)
                    || new SecureStore(context).get("device_token", "").isEmpty())) {
            return;
        }
        Intent service = new Intent(context, GuardService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(service);
            } else {
                context.startService(service);
            }
        } catch (IllegalStateException | SecurityException e) {
            Log.w(TAG, "Could not start TVGuard", e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        runtime = GuardRuntime.get(this);
        quizBank = new QuizBankStore(this);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager notifications =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            notifications.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, "TVGuard", NotificationManager.IMPORTANCE_LOW));
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }
        builder.setContentTitle("TVGuard")
                .setContentText("电视使用时间管理运行中")
                .setSmallIcon(android.R.drawable.stat_notify_sync);
        startForeground(1001, builder.build());
        blockUninstall();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (worker == null || !worker.isAlive()) {
            worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    loop();
                }
            }, "tvguard-worker");
            worker.start();
        }
        return START_STICKY;
    }

    private void loop() {
        int backoff = 1000;
        while (running) {
            try {
                if (!connected) {
                    if (!connect()) {
                        sleep(backoff);
                        backoff = Math.min(backoff * 2, 30000);
                        continue;
                    }
                    backoff = 1000;
                }

                String message = outbox.poll(1, TimeUnit.SECONDS);
                if (message != null && ws != null) {
                    ws.send(message);
                }

                long now = SystemClock.elapsedRealtime();
                if (connected) {
                    if (runtime.consumeReportRequest()) {
                        boolean full = fullReportNeeded
                                || now - lastFullAt >= FULL_REPORT_INTERVAL_MS;
                        sendReport(full);
                        fullReportNeeded = false;
                    } else if (now - lastFullAt >= FULL_REPORT_INTERVAL_MS) {
                        sendReport(true);
                        fullReportNeeded = false;
                    }
                    if (now - lastPingAt >= PING_INTERVAL_MS) {
                        sendPing(now);
                    }
                }

                if (bankSyncNeeded && now >= bankRetryAt) {
                    syncQuizBank();
                }

                if (!accessibilityEnabled()) {
                    accessibilityTampered = true;
                    selfHealAccessibility();
                }
            } catch (Exception e) {
                Log.w(TAG, "loop error", e);
                disconnect();
                sleep(backoff);
                backoff = Math.min(backoff * 2, 30000);
            }
        }
    }

    private boolean connect() {
        String token = runtime.store().get("device_token", "");
        if (token.isEmpty()) {
            sleep(5000);
            return false;
        }
        String base = runtime.store().get(
                "server_url", "https://tvguard.example.com/tvguard");
        base = base.replaceAll("/+$", "");
        if (base.startsWith("https://")) {
            base = "wss://" + base.substring("https://".length());
        } else if (base.startsWith("http://")) {
            base = "ws://" + base.substring("http://".length());
        }
        String url = base + "/api/device/ws";

        WsClient client = new WsClient(this, url, token, new WsClient.Listener() {
            @Override
            public void onOpen() {
                connected = true;
                lastPingAt = 0;
                fullReportNeeded = true;
                runtime.requestReport();
                runtime.requestEnforce();
                Log.i(TAG, "ws connected");
            }

            @Override
            public void onMessage(String text) {
                handleMessage(text);
            }

            @Override
            public void onClose() {
                connected = false;
                Log.w(TAG, "ws closed");
            }

            @Override
            public void onError(Exception error) {
                connected = false;
                Log.w(TAG, "ws error", error);
            }
        });
        ws = client;
        try {
            if (!client.connectVerified()) {
                ws = null;
                connected = false;
                return false;
            }
            return true;
        } catch (Exception e) {
            Log.w(TAG, "ws connect failed", e);
            ws = null;
            connected = false;
            return false;
        }
    }

    private void requestBankSync(Policy policy, int version) {
        QuizConfig quiz = policy.quiz;
        if (quiz == null || !quiz.enabled) {
            bankSyncNeeded = false;
            return;
        }
        String key = quiz.gradeKey();
        if (version == quizBank.version() && key.equals(quizBank.gradeKey())) {
            bankSyncNeeded = false;
            return;
        }
        wantedQuiz = quiz;
        wantedBankVersion = version;
        wantedBankKey = key;
        bankSyncNeeded = true;
    }

    private void syncQuizBank() {
        QuizConfig quiz = wantedQuiz;
        if (quiz == null || !quiz.enabled) {
            bankSyncNeeded = false;
            return;
        }
        String token = runtime.store().get("device_token", "");
        if (token.isEmpty()) return;
        String serverUrl = runtime.store().get(
                "server_url", "https://tvguard.example.com/tvguard");
        int version = wantedBankVersion;
        String key = wantedBankKey;
        try {
            String json = new QuestionBankClient(this, serverUrl, token)
                    .fetch(quiz.grades, quiz.subjects, version);
            quizBank.save(version, key, json);
            bankSyncNeeded = version != wantedBankVersion
                    || !key.equals(wantedBankKey);
            bankBackoff = 1000;
            QuizGate.get(this).onBankUpdated();
            Log.i(TAG, "quiz bank synced v" + quizBank.version()
                    + " key=" + key);
        } catch (Exception e) {
            Log.w(TAG, "quiz bank sync failed", e);
            bankRetryAt = SystemClock.elapsedRealtime() + bankBackoff;
            bankBackoff = Math.min(bankBackoff * 2, 60000);
        }
    }

    private void disconnect() {
        connected = false;
        WsClient client = ws;
        ws = null;
        if (client != null) {
            client.close();
        }
    }

    private void handleMessage(String text) {
        try {
            JSONObject message = new JSONObject(text);
            String type = message.optString("type");
            if ("hello".equals(type)) {
                JSONObject policyJson = message.optJSONObject("policy");
                if (policyJson != null) {
                    Policy policy = PolicyCodec.decode(policyJson.toString());
                    runtime.setPolicy(policy);
                    requestBankSync(policy, policyJson.optInt(
                            "question_bank_version",
                            policy.questionBankVersion));
                    QuizGate.get(this).onPolicy(policy);
                }
                syncServer(message);
                JSONArray pending = message.optJSONArray("pending");
                if (pending != null) {
                    for (int i = 0; i < pending.length(); i++) {
                        handleCommand(pending.getJSONObject(i));
                    }
                }
                runtime.requestReport();
                runtime.requestEnforce();
            } else if ("policy".equals(type)) {
                JSONObject policyJson = message.optJSONObject("policy");
                if (policyJson != null) {
                    Policy policy = PolicyCodec.decode(policyJson.toString());
                    runtime.setPolicy(policy);
                    requestBankSync(policy, policyJson.optInt(
                            "question_bank_version",
                            policy.questionBankVersion));
                    QuizGate.get(this).onPolicy(policy);
                }
                runtime.requestReport();
                runtime.requestEnforce();
            } else if ("command".equals(type)) {
                handleCommand(message);
            } else if ("report_ack".equals(type)) {
                syncServer(message);
                if (message.optInt("policy_version", -1)
                        != runtime.policy().version) {
                    outbox.offer("{\"type\":\"get_policy\"}");
                }
                int bankVersion = message.optInt(
                        "question_bank_version", -1);
                if (bankVersion >= 0) {
                    requestBankSync(runtime.policy(), bankVersion);
                }
            } else if ("pong".equals(type)) {
                if (message.optInt("policy_version", -1)
                        != runtime.policy().version) {
                    outbox.offer("{\"type\":\"get_policy\"}");
                }
                int bankVersion = message.optInt(
                        "question_bank_version", -1);
                if (bankVersion >= 0) {
                    requestBankSync(runtime.policy(), bankVersion);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "bad ws message", e);
        }
    }

    private void syncServer(JSONObject message) {
        String day = message.optString("server_day", "");
        long time = message.optLong("server_time", 0);
        if (!day.isEmpty() && time > 0) {
            runtime.syncFromServer(
                    day, time, SystemClock.elapsedRealtime());
        }
    }

    private void handleCommand(JSONObject command) {
        long id = command.optLong("id", 0);
        String cmd = command.optString("cmd", "");
        JSONObject payload = command.optJSONObject("payload");
        if (payload == null) payload = new JSONObject();

        if (id > 0 && runtime.store().get("applied_" + id, "").isEmpty()) {
            boolean needsPolicy = CommandExecutor.apply(
                    this, runtime, cmd, payload);
            runtime.store().put("applied_" + id, "1");
            if ("lock_now".equals(cmd)) {
                PlaybackPauser.pause(this);
            } else if ("clear_lock".equals(cmd)) {
                QuizGate.get(this).cancel(this);
            } else if ("quiz_now".equals(cmd)) {
                QuizGate.get(this).startNow();
            }
            if (needsPolicy) {
                outbox.offer("{\"type\":\"get_policy\"}");
            }
            Log.i(TAG, "applied cmd=" + cmd + " id=" + id);
        }
        if (id > 0) {
            try {
                JSONObject ack = new JSONObject();
                ack.put("type", "ack");
                JSONArray ids = new JSONArray();
                ids.put(id);
                ack.put("ids", ids);
                outbox.offer(ack.toString());
            } catch (Exception e) {
                Log.w(TAG, "ack build failed", e);
            }
        }
        runtime.requestReport();
        runtime.requestEnforce();
    }

    private void sendReport(boolean full) {
        try {
            runtime.persist();
            JSONObject body = new JSONObject();
            body.put("type", "report");
            body.put("full", full);
            body.put("day", runtime.ledger().day());
            body.put("used_ms", runtime.ledger().usedMs());
            body.put("current_pkg", runtime.currentPkg());
            body.put("accessibility_enabled", accessibilityEnabled());
            body.put("overlay_ok", overlayAllowed());
            AudioManager audio =
                    (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            body.put("music_active", audio != null && audio.isMusicActive());
            body.put("bonus_ms", runtime.ledger().bonusMs());
            body.put("unlock_entertainment_until",
                    runtime.entUnlockUntil());
            body.put("unlock_settings_until",
                    runtime.settingsUnlockUntil());
            body.put("locked_until", runtime.lockedUntil());
            body.put("policy_version", runtime.policy().version);
            JSONObject perPkg = new JSONObject();
            for (Map.Entry<String, Long> entry
                    : runtime.ledger().perApp().entrySet()) {
                perPkg.put(entry.getKey(), entry.getValue());
            }
            body.put("per_pkg", perPkg);
            if (full) {
                body.put("installed_apps", installedApps());
            }
            JSONArray events = new JSONArray();
            if (accessibilityTampered) {
                JSONObject event = new JSONObject();
                event.put("type", "tamper");
                JSONObject payload = new JSONObject();
                payload.put("what", "accessibility");
                event.put("payload", payload);
                events.put(event);
                accessibilityTampered = false;
            }
            synchronized (PENDING_EVENTS) {
                for (JSONObject event : PENDING_EVENTS) {
                    events.put(event);
                }
                PENDING_EVENTS.clear();
            }
            if (events.length() > 0) {
                body.put("events", events);
            }
            outbox.offer(body.toString());
            lastReportAt = SystemClock.elapsedRealtime();
            if (full) lastFullAt = lastReportAt;
            Log.i(TAG, "report full=" + full + " policy="
                    + runtime.policy().version + " day="
                    + runtime.ledger().day());
        } catch (Exception e) {
            Log.w(TAG, "report build failed", e);
        }
    }

    private void sendPing(long now) {
        outbox.offer("{\"type\":\"ping\",\"ts\":"
                + System.currentTimeMillis() + "}");
        lastPingAt = now;
    }

    private void selfHealAccessibility() {
        try {
            String enabled = Settings.Secure.getString(
                    getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String component = new ComponentName(this, GuardAccessibilityService.class)
                    .flattenToString();
            if (accessibilityEnabled(this)) return;
            // Embedded mode follows the user's authorization. Standalone keeps its recovery path.
            if (!"com.example.tvguard".equals(getPackageName())) {
                stopSelf();
                return;
            }
            String next = (enabled == null || enabled.isEmpty()
                    || "null".equals(enabled))
                    ? component : enabled + ":" + component;
            Settings.Secure.putString(
                    getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next);
            Settings.Secure.putInt(
                    getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            Log.w(TAG, "self-healed accessibility service");
        } catch (Exception e) {
            Log.w(TAG, "self-heal failed", e);
        }
    }

    private void blockUninstall() {
        try {
            android.app.admin.DevicePolicyManager manager =
                    (android.app.admin.DevicePolicyManager) getSystemService(
                            Context.DEVICE_POLICY_SERVICE);
            android.content.ComponentName admin =
                    new android.content.ComponentName(
                            this, GuardAdminReceiver.class);
            if (manager.isAdminActive(admin)) {
                manager.setUninstallBlocked(admin, getPackageName(), true);
            }
        } catch (Exception ignored) {
        }
    }

    private boolean accessibilityEnabled() {
        return accessibilityEnabled(this);
    }

    private static boolean accessibilityEnabled(Context context) {
        String enabled = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        ComponentName expected = new ComponentName(context, GuardAccessibilityService.class);
        for (String entry : enabled.split(":")) {
            if (expected.equals(ComponentName.unflattenFromString(entry))) return true;
        }
        return false;
    }

    private boolean overlayAllowed() {
        AppOpsManager ops =
                (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        int mode = ops.checkOpNoThrow(
                "android:system_alert_window",
                android.os.Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private JSONArray installedApps() {
        JSONArray array = new JSONArray();
        PackageManager manager = getPackageManager();
        for (ApplicationInfo info : manager.getInstalledApplications(0)) {
            if ((info.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            String pkg = info.packageName;
            if (getPackageName().equals(pkg)
                    || "com.mitv.codec.update".equals(pkg)) {
                continue;
            }
            try {
                JSONObject app = new JSONObject();
                app.put("pkg", info.packageName);
                app.put("label",
                        manager.getApplicationLabel(info).toString());
                array.put(app);
            } catch (Exception ignored) {
            }
        }
        return array;
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        disconnect();
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

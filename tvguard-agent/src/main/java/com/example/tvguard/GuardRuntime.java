package com.example.tvguard;

import android.content.Context;
import android.os.SystemClock;

import java.util.HashSet;
import java.util.concurrent.atomic.AtomicBoolean;

/** Process-wide state shared by the accessibility service and the network service. */
public final class GuardRuntime {
    private static GuardRuntime instance;

    private final SecureStore store;
    private final DayLedger ledger;
    private volatile Policy policy;
    private volatile String currentPkg = "";
    private BlockOverlay overlay;
    private final AtomicBoolean reportRequested = new AtomicBoolean(false);
    private final AtomicBoolean enforceRequested = new AtomicBoolean(false);

    public static synchronized GuardRuntime get(Context context) {
        if (instance == null) {
            instance = new GuardRuntime(context.getApplicationContext());
        }
        return instance;
    }

    private GuardRuntime(Context context) {
        this.store = new SecureStore(context);
        Policy loaded = null;
        String json = store.get("policy_json", "");
        if (!json.isEmpty()) {
            try {
                loaded = PolicyCodec.decode(json);
            } catch (Exception ignored) {
            }
        }
        this.policy = loaded != null ? loaded : new Policy(
                60, "count_unlisted", new HashSet<String>(),
                new HashSet<String>(), new HashSet<String>(), 0);
        String day = store.get("server_day", DayLedger.dayOf(System.currentTimeMillis()));
        long serverTime = store.getLong("server_time", System.currentTimeMillis() / 1000L);
        long elapsed = store.getLong("elapsed_at_sync", SystemClock.elapsedRealtime());
        this.ledger = new DayLedger(
                day, serverTime, elapsed,
                store.getLong("used_ms", 0), store.getLong("bonus_ms", 0));
    }

    public SecureStore store() {
        return store;
    }

    public synchronized Policy policy() {
        return policy;
    }

    public synchronized void setPolicy(Policy next) {
        policy = next;
        try {
            store.put("policy_json", PolicyCodec.encode(next));
        } catch (Exception ignored) {
        }
    }

    public DayLedger ledger() {
        return ledger;
    }

    public void setCurrentPkg(String pkg) {
        currentPkg = pkg == null ? "" : pkg;
    }

    public String currentPkg() {
        return currentPkg;
    }

    public synchronized void setOverlay(BlockOverlay value) {
        overlay = value;
    }

    public synchronized BlockOverlay overlay() {
        return overlay;
    }

    public void requestReport() {
        reportRequested.set(true);
    }

    public boolean consumeReportRequest() {
        return reportRequested.getAndSet(false);
    }

    public void requestEnforce() {
        enforceRequested.set(true);
    }

    public boolean consumeEnforceRequest() {
        return enforceRequested.getAndSet(false);
    }

    public long entUnlockUntil() {
        return store.getLong("unlock_entertainment_until", 0);
    }

    public long settingsUnlockUntil() {
        return store.getLong("unlock_settings_until", 0);
    }

    public long lockedUntil() {
        return store.getLong("locked_until", 0);
    }

    public boolean restDay() {
        return HolidayCalendar.isRestDay(ledger.day(), policy.calendar);
    }

    public synchronized void syncFromServer(String day, long serverTime, long elapsed) {
        ledger.sync(day, serverTime, elapsed);
        persist();
    }

    public synchronized void persist() {
        long elapsed = SystemClock.elapsedRealtime();
        store.put("used_ms", String.valueOf(ledger.usedMs()));
        store.put("bonus_ms", String.valueOf(ledger.bonusMs()));
        store.put("server_day", ledger.day());
        store.put("server_time", String.valueOf(ledger.estimatedServerMs(elapsed) / 1000L));
        store.put("elapsed_at_sync", String.valueOf(elapsed));
    }
}

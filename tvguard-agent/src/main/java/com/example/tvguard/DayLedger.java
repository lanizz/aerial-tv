package com.example.tvguard;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.TimeZone;

/** Server-day anchored usage ledger; survives wall-clock tampering. */
public class DayLedger {
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Shanghai");

    private String day;
    private long serverTimeSec;
    private long elapsedAtSyncMs;
    private long usedMs;
    private long bonusMs;
    private final Map<String, Long> perAppUsed = new HashMap<String, Long>();
    private String lastAnomaly = "";

    public DayLedger(String serverDay, long serverTimeSec, long elapsedAtSyncMs,
                     long usedMs, long bonusMs) {
        this.day = serverDay;
        this.serverTimeSec = serverTimeSec;
        this.elapsedAtSyncMs = elapsedAtSyncMs;
        this.usedMs = usedMs;
        this.bonusMs = bonusMs;
    }

    public synchronized void sync(String serverDay, long serverTimeSec,
                                  long elapsedRealtime) {
        this.serverTimeSec = serverTimeSec;
        this.elapsedAtSyncMs = elapsedRealtime;
        if (serverDay.compareTo(day) > 0) {
            day = serverDay;
            usedMs = 0;
            bonusMs = 0;
            perAppUsed.clear();
            lastAnomaly = "";
        } else if (serverDay.compareTo(day) < 0) {
            lastAnomaly = "backward-day";
        }
    }

    public synchronized boolean advanceIfNeeded(long elapsedRealtime) {
        String estimated = dayOf(estimatedServerMs(elapsedRealtime));
        if (estimated.compareTo(day) > 0) {
            day = estimated;
            usedMs = 0;
            bonusMs = 0;
            perAppUsed.clear();
            return true;
        }
        return false;
    }

    public long estimatedServerMs(long elapsedRealtime) {
        return serverTimeSec * 1000L + (elapsedRealtime - elapsedAtSyncMs);
    }

    public synchronized int localMinuteOfDay(long elapsedRealtime) {
        return minuteOfDay(estimatedServerMs(elapsedRealtime));
    }

    /** ISO day of week: 1 = Monday .. 7 = Sunday. */
    public synchronized int localDayOfWeek(long elapsedRealtime) {
        return dayOfWeekOf(estimatedServerMs(elapsedRealtime));
    }

    public synchronized void addUsage(long ms) {
        if (ms > 0) usedMs += ms;
    }

    public synchronized void addUsage(String pkg, long ms) {
        addUsage(pkg, ms, true);
    }

    public synchronized void addUsage(String pkg, long ms, boolean countTotal) {
        if (ms <= 0) return;
        if (countTotal) usedMs += ms;
        if (pkg != null && !pkg.isEmpty()) {
            Long current = perAppUsed.get(pkg);
            perAppUsed.put(pkg, (current == null ? 0L : current) + ms);
        }
    }

    public synchronized long perAppMs(String pkg) {
        Long value = perAppUsed.get(pkg);
        return value == null ? 0L : value;
    }

    public synchronized Map<String, Long> perApp() {
        return new HashMap<String, Long>(perAppUsed);
    }

    public synchronized void addBonus(long ms) {
        if (ms > 0) bonusMs += ms;
    }

    public synchronized long usedMs() {
        return usedMs;
    }

    public synchronized long bonusMs() {
        return bonusMs;
    }

    public synchronized String day() {
        return day;
    }

    public synchronized String lastAnomaly() {
        return lastAnomaly;
    }

    static String dayOf(long epochMs) {
        Calendar calendar = Calendar.getInstance(TZ);
        calendar.setTimeInMillis(epochMs);
        return String.format(
                "%04d-%02d-%02d",
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH));
    }

    public static int minuteOfDay(long epochMs) {
        Calendar calendar = Calendar.getInstance(TZ);
        calendar.setTimeInMillis(epochMs);
        return calendar.get(Calendar.HOUR_OF_DAY) * 60
                + calendar.get(Calendar.MINUTE);
    }

    public static int dayOfWeekOf(long epochMs) {
        Calendar calendar = Calendar.getInstance(TZ);
        calendar.setTimeInMillis(epochMs);
        return (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
    }
}

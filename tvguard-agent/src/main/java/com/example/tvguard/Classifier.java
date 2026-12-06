package com.example.tvguard;

import java.util.List;

public final class Classifier {
    private Classifier() {
    }

    /**
     * Only apps the parent put in the entertainment group are limited.
     * Unlisted apps are unrestricted; the legacy policy {@code mode} field is
     * ignored so new or unknown apps never start a lock prompt on their own.
     */
    public static boolean isEntertainment(String pkg, Policy policy) {
        if (policy.locked.contains(pkg)) return false;
        if (policy.study.contains(pkg)) return false;
        if (policy.entertainment.contains(pkg)) return true;
        return false;
    }

    public static boolean isNormal(String pkg, Policy policy) {
        return !isEntertainment(pkg, policy) && policy.normal.contains(pkg);
    }

    public static boolean isStudy(String pkg, Policy policy) {
        return policy.study.contains(pkg);
    }

    public static Decision decide(String pkg, Policy policy, long usedMs,
                                  long bonusMs, long entUnlockUntilMs,
                                  long settingsUnlockUntilMs, long lockedUntilMs,
                                  long nowMs) {
        return decideGrouped(pkg, policy, usedMs, 0L, bonusMs, 0L,
                entUnlockUntilMs, settingsUnlockUntilMs, lockedUntilMs,
                nowMs, -1, false);
    }

    public static Decision decide(String pkg, Policy policy, long usedMs,
                                  long bonusMs, long perAppUsedMs,
                                  long entUnlockUntilMs, long settingsUnlockUntilMs,
                                  long lockedUntilMs, long nowMs,
                                  int minuteOfDay) {
        return decideGrouped(pkg, policy, usedMs, 0L, bonusMs, perAppUsedMs,
                entUnlockUntilMs, settingsUnlockUntilMs, lockedUntilMs,
                nowMs, minuteOfDay, false);
    }

    public static Decision decide(String pkg, Policy policy, long usedMs,
                                  long bonusMs, long perAppUsedMs,
                                  long entUnlockUntilMs, long settingsUnlockUntilMs,
                                  long lockedUntilMs, long nowMs,
                                  int minuteOfDay, boolean restDay) {
        return decideGrouped(pkg, policy, usedMs, 0L, bonusMs, perAppUsedMs,
                entUnlockUntilMs, settingsUnlockUntilMs, lockedUntilMs,
                nowMs, minuteOfDay, restDay);
    }

    public static Decision decideGrouped(String pkg, Policy policy,
                                         long entUsedMs, long normalUsedMs,
                                         long bonusMs, long perAppUsedMs,
                                         long entUnlockUntilMs,
                                         long settingsUnlockUntilMs,
                                         long lockedUntilMs, long nowMs,
                                         int minuteOfDay, boolean restDay) {
        return decideGrouped(pkg, policy, entUsedMs, normalUsedMs, 0L,
                bonusMs, perAppUsedMs, entUnlockUntilMs,
                settingsUnlockUntilMs, lockedUntilMs, nowMs,
                minuteOfDay, restDay);
    }

    public static Decision decideGrouped(String pkg, Policy policy,
                                         long entUsedMs, long normalUsedMs,
                                         long studyUsedMs, long bonusMs,
                                         long perAppUsedMs,
                                         long entUnlockUntilMs,
                                         long settingsUnlockUntilMs,
                                         long lockedUntilMs, long nowMs,
                                         int minuteOfDay, boolean restDay) {
        return decideGrouped(pkg, policy, entUsedMs, normalUsedMs, studyUsedMs,
                bonusMs, perAppUsedMs, entUnlockUntilMs, settingsUnlockUntilMs,
                lockedUntilMs, nowMs, minuteOfDay, restDay, 0);
    }

    /**
     * dayOfWeek is ISO 1 = Monday .. 7 = Sunday; 0 means unknown, so only the
     * workday / holiday split applies.
     */
    public static Decision decideGrouped(String pkg, Policy policy,
                                         long entUsedMs, long normalUsedMs,
                                         long studyUsedMs, long bonusMs,
                                         long perAppUsedMs,
                                         long entUnlockUntilMs,
                                         long settingsUnlockUntilMs,
                                         long lockedUntilMs, long nowMs,
                                         int minuteOfDay, boolean restDay,
                                         int dayOfWeek) {
        boolean entertainment = isEntertainment(pkg, policy);
        boolean normal = isNormal(pkg, policy);
        boolean study = isStudy(pkg, policy);

        if (entertainment && lockedUntilMs > nowMs) {
            return Decision.BLOCK_LOCK;
        }
        if (entertainment && entUnlockUntilMs > nowMs) {
            return Decision.ALLOW;
        }
        if (policy.locked.contains(pkg) && settingsUnlockUntilMs <= nowMs) {
            return Decision.BLOCK_SETTINGS;
        }

        if (study) {
            AppLimit group = policy.groups.get("study");
            if (group != null) {
                Decision decision = checkLimit(
                        group, studyUsedMs, minuteOfDay, restDay, dayOfWeek);
                if (decision != null) return decision;
            }
            return Decision.ALLOW;
        }
        if (!entertainment && !normal) {
            return Decision.ALLOW;
        }
        if (normal) {
            return Decision.ALLOW;
        }

        AppLimit appLimit = policy.appLimits.get(pkg);
        if (appLimit != null) {
            Decision decision = checkLimit(
                    appLimit, perAppUsedMs, minuteOfDay, restDay, dayOfWeek);
            if (decision != null) return decision;
        } else {
            AppLimit group = policy.groups.get("entertainment");
            if (group != null) {
                List<String> windows = group.windowsFor(dayOfWeek, restDay);
                if (minuteOfDay >= 0 && !windows.isEmpty()
                        && !inAnyWindow(minuteOfDay, windows)) {
                    return Decision.BLOCK_TIME_WINDOW;
                }
            }
        }

        long budget = policy.budgetMinutes;
        if (restDay) {
            if (policy.holidayBudgetMinutes >= 0) {
                budget = policy.holidayBudgetMinutes;
            }
        } else {
            AppLimit group = policy.groups.get("entertainment");
            if (group != null) {
                Long override = group.weekdayMinutes.get(dayOfWeek);
                if (override != null) budget = override;
            }
        }
        if (entUsedMs >= budget * 60000L + bonusMs) {
            return Decision.BLOCK_BUDGET;
        }
        return Decision.ALLOW;
    }

    private static Decision checkLimit(AppLimit limit, long usedMs,
                                       int minuteOfDay, boolean restDay,
                                       int dayOfWeek) {
        long minutes = limit.minutesFor(dayOfWeek, restDay);
        List<String> windows = limit.windowsFor(dayOfWeek, restDay);
        if (minutes == 0) {
            return Decision.BLOCK_APP_LIMIT;
        }
        if (minuteOfDay >= 0 && !windows.isEmpty()
                && !inAnyWindow(minuteOfDay, windows)) {
            return Decision.BLOCK_TIME_WINDOW;
        }
        if (minutes > 0 && usedMs >= minutes * 60000L) {
            return Decision.BLOCK_APP_LIMIT;
        }
        return null;
    }

    static boolean inAnyWindow(int minuteOfDay, List<String> windows) {
        for (String window : windows) {
            if (window == null) continue;
            String[] parts = window.split("-");
            if (parts.length != 2) continue;
            int start = parseHHMM(parts[0]);
            int end = parseHHMM(parts[1]);
            if (start < 0 || end < 0) continue;
            if (start <= end) {
                if (minuteOfDay >= start && minuteOfDay < end) return true;
            } else {
                if (minuteOfDay >= start || minuteOfDay < end) return true;
            }
        }
        return false;
    }

    static int parseHHMM(String value) {
        String[] parts = value.trim().split(":");
        if (parts.length != 2) return -1;
        try {
            int hour = Integer.parseInt(parts[0].trim());
            int minute = Integer.parseInt(parts[1].trim());
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return -1;
            return hour * 60 + minute;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}

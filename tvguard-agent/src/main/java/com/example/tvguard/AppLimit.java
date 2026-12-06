package com.example.tvguard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Per-app / per-group limits. minutes: -1 = no limit, 0 = blocked,
 * >0 = daily minutes. windows are "HH:MM-HH:MM"; holiday* override on rest
 * days (-1 / empty = inherit). weekday* override on the matching workday
 * (absent key = inherit).
 */
public class AppLimit {
    public final long minutes;
    public final List<String> windows;
    public final long holidayMinutes;
    public final List<String> holidayWindows;
    public final Map<Integer, Long> weekdayMinutes;
    public final Map<Integer, List<String>> weekdayWindows;

    public AppLimit(long minutes, List<String> windows) {
        this(minutes, windows, -1, new ArrayList<String>());
    }

    public AppLimit(long minutes, List<String> windows,
                    long holidayMinutes, List<String> holidayWindows) {
        this(minutes, windows, holidayMinutes, holidayWindows,
                new HashMap<Integer, Long>(),
                new HashMap<Integer, List<String>>());
    }

    public AppLimit(long minutes, List<String> windows,
                    long holidayMinutes, List<String> holidayWindows,
                    Map<Integer, Long> weekdayMinutes,
                    Map<Integer, List<String>> weekdayWindows) {
        this.minutes = minutes;
        this.windows = windows == null ? new ArrayList<String>() : windows;
        this.holidayMinutes = holidayMinutes;
        this.holidayWindows = holidayWindows == null
                ? new ArrayList<String>() : holidayWindows;
        this.weekdayMinutes = weekdayMinutes == null
                ? new HashMap<Integer, Long>() : weekdayMinutes;
        this.weekdayWindows = weekdayWindows == null
                ? new HashMap<Integer, List<String>>() : weekdayWindows;
    }

    public long minutesFor(int dayOfWeek, boolean restDay) {
        if (restDay) {
            return holidayMinutes >= 0 ? holidayMinutes : minutes;
        }
        Long override = weekdayMinutes.get(dayOfWeek);
        return override != null ? override : minutes;
    }

    public List<String> windowsFor(int dayOfWeek, boolean restDay) {
        if (restDay) {
            return holidayWindows.isEmpty() ? windows : holidayWindows;
        }
        List<String> override = weekdayWindows.get(dayOfWeek);
        return override != null ? override : windows;
    }
}

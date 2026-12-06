package com.example.tvguard;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Map;
import java.util.TimeZone;

public final class HolidayCalendar {
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Shanghai");

    private HolidayCalendar() {
    }

    public static boolean isRestDay(String day, Map<String, String> calendar) {
        String kind = calendar.get(day);
        if ("holiday".equals(kind)) return true;
        if ("workday".equals(kind)) return false;
        return isWeekend(day);
    }

    private static boolean isWeekend(String day) {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
            format.setTimeZone(TZ);
            Date date = format.parse(day);
            Calendar calendar = Calendar.getInstance(TZ);
            calendar.setTime(date);
            int dow = calendar.get(Calendar.DAY_OF_WEEK);
            return dow == Calendar.SATURDAY || dow == Calendar.SUNDAY;
        } catch (Exception e) {
            return false;
        }
    }
}

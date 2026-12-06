package com.example.tvguard;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class PolicyCodec {
    private PolicyCodec() {
    }

    public static Policy decode(String json) throws Exception {
        JSONObject object = new JSONObject(json);

        Map<String, AppLimit> limits = new HashMap<String, AppLimit>();
        JSONArray limitArray = object.optJSONArray("app_limits");
        if (limitArray != null) {
            for (int i = 0; i < limitArray.length(); i++) {
                JSONObject item = limitArray.getJSONObject(i);
                limits.put(item.getString("pkg"), readLimit(item));
            }
        }

        Map<String, AppLimit> groups = new HashMap<String, AppLimit>();
        JSONObject groupsObject = object.optJSONObject("groups");
        if (groupsObject != null) {
            Iterator<String> keys = groupsObject.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                groups.put(key, readLimit(groupsObject.getJSONObject(key)));
            }
        }

        Map<String, String> calendar = new HashMap<String, String>();
        JSONObject calendarObject = object.optJSONObject("calendar");
        if (calendarObject != null) {
            Iterator<String> keys = calendarObject.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                calendar.put(key, calendarObject.optString(key));
            }
        }

        return new Policy(
                object.optLong("budget_minutes", 60),
                object.optLong("holiday_budget_minutes", -1),
                object.optString("mode", "count_unlisted"),
                readSet(object.optJSONArray("allow")),
                readSet(object.optJSONArray("entertainment")),
                readSet(object.optJSONArray("normal")),
                readSet(object.optJSONArray("study")),
                readSet(object.optJSONArray("locked")),
                object.optInt("version", 0),
                limits,
                groups,
                calendar,
                QuizConfig.decode(object.optJSONObject("quiz")),
                object.optInt("question_bank_version", 1));
    }

    public static String encode(Policy policy) throws Exception {
        JSONObject object = new JSONObject();
        object.put("budget_minutes", policy.budgetMinutes);
        object.put("holiday_budget_minutes", policy.holidayBudgetMinutes);
        object.put("mode", policy.mode);
        object.put("allow", writeSet(policy.allow));
        object.put("entertainment", writeSet(policy.entertainment));
        object.put("normal", writeSet(policy.normal));
        object.put("study", writeSet(policy.study));
        object.put("locked", writeSet(policy.locked));
        object.put("version", policy.version);

        JSONObject groups = new JSONObject();
        for (Map.Entry<String, AppLimit> entry : policy.groups.entrySet()) {
            groups.put(entry.getKey(), writeLimit(entry.getValue()));
        }
        object.put("groups", groups);

        JSONArray limits = new JSONArray();
        for (Map.Entry<String, AppLimit> entry : policy.appLimits.entrySet()) {
            JSONObject item = writeLimit(entry.getValue());
            item.put("pkg", entry.getKey());
            limits.put(item);
        }
        object.put("app_limits", limits);

        JSONObject calendar = new JSONObject();
        for (Map.Entry<String, String> entry : policy.calendar.entrySet()) {
            calendar.put(entry.getKey(), entry.getValue());
        }
        object.put("calendar", calendar);
        object.put("quiz", policy.quiz.toJson());
        object.put("question_bank_version", policy.questionBankVersion);
        return object.toString();
    }

    private static AppLimit readLimit(JSONObject item) {
        return new AppLimit(
                item.optLong("minutes", -1),
                readList(item.optJSONArray("windows")),
                item.optLong("holiday_minutes", -1),
                readList(item.optJSONArray("holiday_windows")),
                readLongMap(item.optJSONObject("weekday_minutes")),
                readWindowsMap(item.optJSONObject("weekday_windows")));
    }

    private static JSONObject writeLimit(AppLimit limit) throws JSONException {
        JSONObject item = new JSONObject();
        item.put("minutes", limit.minutes);
        item.put("windows", writeList(limit.windows));
        item.put("holiday_minutes", limit.holidayMinutes);
        item.put("holiday_windows", writeList(limit.holidayWindows));
        item.put("weekday_minutes", writeLongMap(limit.weekdayMinutes));
        item.put("weekday_windows", writeWindowsMap(limit.weekdayWindows));
        return item;
    }

    private static Map<Integer, Long> readLongMap(JSONObject object) {
        Map<Integer, Long> result = new HashMap<Integer, Long>();
        if (object != null) {
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                try {
                    result.put(Integer.parseInt(key), object.optLong(key));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return result;
    }

    private static Map<Integer, List<String>> readWindowsMap(JSONObject object) {
        Map<Integer, List<String>> result =
                new HashMap<Integer, List<String>>();
        if (object != null) {
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                try {
                    result.put(Integer.parseInt(key),
                            readList(object.optJSONArray(key)));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return result;
    }

    private static JSONObject writeLongMap(Map<Integer, Long> values)
            throws JSONException {
        JSONObject object = new JSONObject();
        for (Map.Entry<Integer, Long> entry : values.entrySet()) {
            object.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return object;
    }

    private static JSONObject writeWindowsMap(
            Map<Integer, List<String>> values) throws JSONException {
        JSONObject object = new JSONObject();
        for (Map.Entry<Integer, List<String>> entry : values.entrySet()) {
            object.put(String.valueOf(entry.getKey()),
                    writeList(entry.getValue()));
        }
        return object;
    }

    private static Set<String> readSet(JSONArray array) {
        Set<String> result = new HashSet<String>();
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                result.add(array.optString(i));
            }
        }
        return result;
    }

    private static List<String> readList(JSONArray array) {
        List<String> result = new ArrayList<String>();
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                result.add(array.optString(i));
            }
        }
        return result;
    }

    private static JSONArray writeSet(Set<String> values) {
        JSONArray array = new JSONArray();
        for (String value : values) array.put(value);
        return array;
    }

    private static JSONArray writeList(List<String> values) {
        JSONArray array = new JSONArray();
        for (String value : values) array.put(value);
        return array;
    }
}

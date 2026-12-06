package com.example.tvguard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class QuizConfig {
    public final boolean enabled;
    public final List<Integer> grades;
    public final int grade;
    public final Set<String> subjects;
    public final int intervalMinutes;
    public final int targetCorrect;
    public final int wrongAdds;

    public QuizConfig(boolean enabled, List<Integer> grades, Set<String> subjects,
                      int intervalMinutes, int targetCorrect, int wrongAdds) {
        this.enabled = enabled;
        this.grades = normalizeGrades(grades);
        this.grade = this.grades.get(0);
        this.subjects = subjects == null
                ? Collections.<String>emptySet() : subjects;
        this.intervalMinutes = intervalMinutes;
        this.targetCorrect = targetCorrect;
        this.wrongAdds = wrongAdds;
    }

    private static List<Integer> normalizeGrades(List<Integer> values) {
        TreeSet<Integer> sorted = new TreeSet<Integer>();
        if (values != null) {
            for (Integer value : values) {
                if (value != null && value >= 1 && value <= 6) {
                    sorted.add(value);
                }
            }
        }
        if (sorted.isEmpty()) sorted.add(1);
        return new ArrayList<Integer>(sorted);
    }

    public static QuizConfig disabled() {
        Set<String> subjects = new HashSet<String>();
        subjects.add("chinese");
        return new QuizConfig(false, Collections.singletonList(1), subjects,
                10, 10, 1);
    }

    public static QuizConfig decode(JSONObject object) {
        if (object == null) return disabled();
        Set<String> subjects = new HashSet<String>();
        JSONArray array = object.optJSONArray("subjects");
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                subjects.add(array.optString(i));
            }
        }
        if (subjects.isEmpty()) subjects.add("chinese");
        List<Integer> grades = new ArrayList<Integer>();
        JSONArray gradeArray = object.optJSONArray("grades");
        if (gradeArray != null) {
            for (int i = 0; i < gradeArray.length(); i++) {
                grades.add(gradeArray.optInt(i, 1));
            }
        }
        if (grades.isEmpty()) {
            grades.add(object.optInt("grade", 1));
        }
        return new QuizConfig(
                object.optBoolean("enabled", false),
                grades,
                subjects,
                object.optInt("interval_minutes", 10),
                object.optInt("target_correct", 10),
                object.optInt("wrong_adds", 1));
    }

    public static long nextCheckpointMs(long usedMs, long currentNextMs,
                                        boolean sameDay, int intervalMinutes,
                                        int storedIntervalMinutes) {
        int interval = intervalMinutes > 0 ? intervalMinutes : 10;
        if (!sameDay || currentNextMs <= 0
                || storedIntervalMinutes != interval) {
            return usedMs + interval * 60000L;
        }
        return currentNextMs;
    }

    public String gradeKey() {
        StringBuilder key = new StringBuilder();
        for (Integer value : grades) {
            if (key.length() > 0) key.append(",");
            key.append(value);
        }
        key.append(":");
        boolean first = true;
        for (String subject : new TreeSet<String>(subjects)) {
            if (!first) key.append(",");
            key.append(subject);
            first = false;
        }
        return key.toString();
    }

    public JSONObject toJson() throws Exception {
        JSONObject object = new JSONObject();
        object.put("enabled", enabled);
        JSONArray gradesJson = new JSONArray();
        for (Integer value : grades) gradesJson.put(value);
        object.put("grades", gradesJson);
        object.put("grade", grade);
        JSONArray array = new JSONArray();
        for (String subject : subjects) array.put(subject);
        object.put("subjects", array);
        object.put("interval_minutes", intervalMinutes);
        object.put("target_correct", targetCorrect);
        object.put("wrong_adds", wrongAdds);
        return object;
    }
}

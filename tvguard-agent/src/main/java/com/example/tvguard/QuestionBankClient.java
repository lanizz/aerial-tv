package com.example.tvguard;

import android.content.Context;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Fetches the per-grade/subject question bank over the existing HTTPS client. */
public final class QuestionBankClient {
    private final Context context;
    private final String serverUrl;
    private final String token;

    public QuestionBankClient(Context context, String serverUrl, String token) {
        this.context = context.getApplicationContext();
        this.serverUrl = serverUrl.replaceAll("/+$", "");
        this.token = token;
    }

    public String fetch(List<Integer> grades, Set<String> subjects, int version)
            throws Exception {
        StringBuilder gradeList = new StringBuilder();
        for (Integer grade : grades) {
            if (gradeList.length() > 0) gradeList.append(",");
            gradeList.append(grade);
        }
        StringBuilder list = new StringBuilder();
        for (String subject : new TreeSet<String>(subjects)) {
            if (list.length() > 0) list.append(",");
            list.append(subject);
        }
        String url = serverUrl + "/api/device/questions?grades=" + gradeList
                + "&subjects=" + list + "&version=" + version;
        return new Http(context).get(url, token);
    }
}

package com.example.tvguard;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local question-bank cache (filesDir/quiz-bank.json). */
public final class QuizBankStore {
    private static final String FILE_NAME = "quiz-bank.json";

    private final File file;
    private final List<QuizQuestion> questions = new ArrayList<QuizQuestion>();
    private int version;
    private String gradeKey = "";
    private boolean loaded;

    public QuizBankStore(Context context) {
        this.file = new File(context.getFilesDir(), FILE_NAME);
    }

    public synchronized List<QuizQuestion> load() {
        if (loaded) return new ArrayList<QuizQuestion>(questions);
        loaded = true;
        if (!file.exists()) return Collections.emptyList();
        try {
            String text = read(file);
            JSONObject root = new JSONObject(text);
            version = root.optInt("version", 0);
            gradeKey = root.optString("grade_key", "");
            parseQuestions(root.optJSONArray("questions"));
        } catch (Exception ignored) {
            questions.clear();
        }
        return new ArrayList<QuizQuestion>(questions);
    }

    public synchronized void save(int version, String gradeKey, String json)
            throws Exception {
        JSONObject root = new JSONObject(json);
        root.put("grade_key", gradeKey);
        root.put("version", root.optInt("version", version));
        File tmp = new File(file.getParentFile(), FILE_NAME + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        } finally {
            out.close();
        }
        if (file.exists() && !file.delete()) {
            throw new Exception("cannot replace bank");
        }
        if (!tmp.renameTo(file)) {
            throw new Exception("cannot rename bank");
        }
        this.version = root.optInt("version", version);
        this.gradeKey = gradeKey;
        questions.clear();
        parseQuestions(root.optJSONArray("questions"));
        loaded = true;
    }

    public synchronized int version() {
        if (!loaded) load();
        return version;
    }

    public synchronized String gradeKey() {
        if (!loaded) load();
        return gradeKey;
    }

    public synchronized List<QuizQuestion> questions() {
        if (!loaded) load();
        return new ArrayList<QuizQuestion>(questions);
    }

    private void parseQuestions(JSONArray array) {
        if (array == null) return;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            List<String> options = new ArrayList<String>();
            JSONArray optionArray = item.optJSONArray("options");
            if (optionArray != null) {
                for (int j = 0; j < optionArray.length(); j++) {
                    options.add(optionArray.optString(j));
                }
            }
            if (options.size() != 4) continue;
            questions.add(new QuizQuestion(
                    item.optInt("id", 0),
                    item.optInt("grade", 1),
                    item.optString("subject", ""),
                    item.optString("prompt", ""),
                    options,
                    item.optInt("answer", 0),
                    item.optString("explanation", "")));
        }
    }

    private static String read(File file) throws Exception {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) > 0) {
                out.write(buffer, 0, count);
            }
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }
}

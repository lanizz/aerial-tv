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
import java.util.List;

/** One unfinished quiz; the full question snapshots survive bank changes. */
public final class QuizSession {
    private static final String FILE_NAME = "quiz-session.json";

    private final File file;
    private final QuizEngine engine;

    private QuizSession(File file, QuizEngine engine) {
        this.file = file;
        this.engine = engine;
    }

    public static QuizSession create(Context context,
                                     List<QuizQuestion> pool,
                                     QuizConfig config) throws Exception {
        QuizEngine engine = new QuizEngine(
                pool, config.targetCorrect, config.wrongAdds,
                System.currentTimeMillis());
        if (engine.start() == QuizEngine.Status.INSUFFICIENT_BANK) {
            return null;
        }
        QuizSession session = new QuizSession(
                new File(context.getFilesDir(), FILE_NAME), engine);
        session.persist();
        return session;
    }

    public static QuizSession load(Context context) {
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (!file.exists()) return null;
        try {
            JSONObject root = new JSONObject(read(file));
            List<QuizQuestion> queue = decodeQuestions(
                    root.optJSONArray("queue"));
            List<QuizQuestion> unused = decodeQuestions(
                    root.optJSONArray("unused"));
            if (queue.isEmpty()) {
                throw new IllegalArgumentException("empty queue");
            }
            QuizEngine engine = new QuizEngine(
                    queue, unused,
                    root.optInt("index", 0),
                    root.optInt("correct", 0),
                    root.optInt("wrong", 0),
                    root.optInt("target", 10),
                    root.optInt("wrong_adds", 1));
            if (engine.isComplete()) {
                file.delete();
                return null;
            }
            if (engine.current() == null) {
                throw new IllegalArgumentException("invalid position");
            }
            return new QuizSession(file, engine);
        } catch (Exception e) {
            file.delete();
            return null;
        }
    }

    public QuizQuestion current() {
        return engine.current();
    }

    public QuizEngine.AnswerResult answer(int option) {
        QuizEngine.AnswerResult result = engine.answer(option);
        try {
            persist();
        } catch (Exception ignored) {
        }
        return result;
    }

    public boolean pending() {
        return !engine.isComplete();
    }

    public boolean complete() {
        return engine.isComplete();
    }

    public int correctCount() {
        return engine.correctCount();
    }

    public int wrongCount() {
        return engine.wrongCount();
    }

    public int targetCorrect() {
        return engine.targetCorrect();
    }

    public void cancel() {
        file.delete();
    }

    public void persist() throws Exception {
        JSONObject root = new JSONObject();
        root.put("queue", encodeQuestions(engine.queueSnapshot()));
        root.put("unused", encodeQuestions(engine.unusedSnapshot()));
        root.put("index", engine.currentIndex());
        root.put("correct", engine.correctCount());
        root.put("wrong", engine.wrongCount());
        root.put("target", engine.targetCorrect());
        root.put("wrong_adds", engine.wrongAdds());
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
            throw new Exception("cannot replace session");
        }
        if (!tmp.renameTo(file)) {
            throw new Exception("cannot rename session");
        }
    }

    private static JSONArray encodeQuestions(List<QuizQuestion> questions)
            throws Exception {
        JSONArray array = new JSONArray();
        for (QuizQuestion question : questions) {
            JSONObject item = new JSONObject();
            item.put("id", question.id);
            item.put("grade", question.grade);
            item.put("subject", question.subject);
            item.put("prompt", question.prompt);
            JSONArray options = new JSONArray();
            for (String option : question.options) options.put(option);
            item.put("options", options);
            item.put("answer", question.answer());
            item.put("explanation", question.explanation);
            array.put(item);
        }
        return array;
    }

    private static List<QuizQuestion> decodeQuestions(JSONArray array) {
        List<QuizQuestion> questions = new ArrayList<QuizQuestion>();
        if (array == null) return questions;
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
            int answer = item.optInt("answer", -1);
            String prompt = item.optString("prompt", "");
            if (options.size() != 4 || answer < 0 || answer > 3
                    || prompt.trim().isEmpty()) {
                throw new IllegalArgumentException("invalid question");
            }
            questions.add(new QuizQuestion(
                    item.optInt("id", 0),
                    item.optInt("grade", 1),
                    item.optString("subject", ""),
                    prompt,
                    options,
                    answer,
                    item.optString("explanation", "")));
        }
        return questions;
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

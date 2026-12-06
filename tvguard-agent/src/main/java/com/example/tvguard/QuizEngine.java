package com.example.tvguard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class QuizEngine {
    public enum Status { INSUFFICIENT_BANK, ACTIVE, COMPLETE }

    public static final class AnswerResult {
        public final boolean correct;
        public final int correctAnswer;
        public final String explanation;
        public final boolean done;

        AnswerResult(boolean correct, int correctAnswer, String explanation,
                     boolean done) {
            this.correct = correct;
            this.correctAnswer = correctAnswer;
            this.explanation = explanation;
            this.done = done;
        }
    }

    private final List<QuizQuestion> pool;
    private final int targetCorrect;
    private final int wrongAdds;
    private final Random random;
    private final List<QuizQuestion> queue = new ArrayList<QuizQuestion>();
    private final List<QuizQuestion> unused = new ArrayList<QuizQuestion>();
    private int index;
    private int correct;
    private int wrong;
    private boolean active;

    public QuizEngine(List<QuizQuestion> pool, int targetCorrect,
                      int wrongAdds, long seed) {
        this.pool = new ArrayList<QuizQuestion>(pool);
        this.targetCorrect = Math.max(1, targetCorrect);
        this.wrongAdds = Math.max(1, wrongAdds);
        this.random = new Random(seed);
    }

    public QuizEngine(List<QuizQuestion> queue, List<QuizQuestion> unused,
                      int index, int correct, int wrong, int targetCorrect,
                      int wrongAdds) {
        this.pool = new ArrayList<QuizQuestion>(queue);
        this.pool.addAll(unused);
        this.queue.addAll(queue);
        this.unused.addAll(unused);
        this.index = index;
        this.correct = correct;
        this.wrong = wrong;
        this.targetCorrect = Math.max(1, targetCorrect);
        this.wrongAdds = Math.max(1, wrongAdds);
        this.random = new Random(0);
        this.active = correct < this.targetCorrect && index < this.queue.size();
    }

    public List<QuizQuestion> queueSnapshot() {
        return new ArrayList<QuizQuestion>(queue);
    }

    public List<QuizQuestion> unusedSnapshot() {
        return new ArrayList<QuizQuestion>(unused);
    }

    public int currentIndex() {
        return index;
    }

    public int targetCorrect() {
        return targetCorrect;
    }

    public int wrongAdds() {
        return wrongAdds;
    }

    public Status start() {
        if (pool.size() < targetCorrect) {
            active = false;
            return Status.INSUFFICIENT_BANK;
        }
        Collections.shuffle(pool, random);
        queue.clear();
        unused.clear();
        for (int i = 0; i < pool.size(); i++) {
            if (i < targetCorrect) queue.add(pool.get(i));
            else unused.add(pool.get(i));
        }
        index = 0;
        correct = 0;
        wrong = 0;
        active = true;
        return Status.ACTIVE;
    }

    public QuizQuestion current() {
        if (!active || index >= queue.size()) return null;
        return queue.get(index);
    }

    public AnswerResult answer(int option) {
        QuizQuestion question = current();
        if (question == null) {
            return new AnswerResult(false, -1, "", isComplete());
        }
        boolean isCorrect = option == question.answer();
        if (isCorrect) {
            correct++;
        } else {
            wrong++;
            for (int i = 0; i < wrongAdds; i++) {
                QuizQuestion extra = takeExtra(question);
                if (extra != null) queue.add(extra);
            }
        }
        index++;
        if (correct >= targetCorrect) active = false;
        return new AnswerResult(
                isCorrect, question.answer(), question.explanation,
                isComplete());
    }

    private QuizQuestion takeExtra(QuizQuestion currentQuestion) {
        if (!unused.isEmpty()) {
            return unused.remove(0);
        }
        List<QuizQuestion> candidates =
                new ArrayList<QuizQuestion>(pool);
        Collections.shuffle(candidates, random);
        for (QuizQuestion candidate : candidates) {
            if (candidate != currentQuestion) return candidate;
        }
        // A one-question bank must not end the level: reuse the current
        // question so the child still has to answer it correctly.
        return currentQuestion;
    }

    public boolean isComplete() {
        return correct >= targetCorrect;
    }

    public int correctCount() {
        return correct;
    }

    public int wrongCount() {
        return wrong;
    }
}

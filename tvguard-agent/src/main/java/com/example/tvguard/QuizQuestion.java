package com.example.tvguard;

import java.util.List;

public final class QuizQuestion {
    public final int id;
    public final int grade;
    public final String subject;
    public final String prompt;
    public final List<String> options;
    private final int answerIndex;
    public final String explanation;

    public QuizQuestion(int id, int grade, String subject, String prompt,
                        List<String> options, int answer, String explanation) {
        this.id = id;
        this.grade = grade;
        this.subject = subject;
        this.prompt = prompt;
        this.options = options;
        this.answerIndex = answer;
        this.explanation = explanation;
    }

    public int answer() {
        return answerIndex;
    }
}

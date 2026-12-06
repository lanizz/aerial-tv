package com.example.tvguard;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen, remote-first quiz styled for the living room. */
public class QuizActivity extends Activity {
    public static final String EXTRA_ERROR = "quiz_error";

    private static final String TAG = "TVGuard";
    private static final int COLOR_BACKGROUND = 0xFF050505;
    private static final int COLOR_BACKGROUND_END = 0xFF1C1C1E;
    private static final int COLOR_PRIMARY = 0xFFF5F5F7;
    private static final int COLOR_SECONDARY = 0xFF8E8E93;
    private static final int COLOR_CARD = 0xFF2C2C2E;
    private static final int COLOR_CARD_BORDER = 0xFF3A3A3C;
    private static final int COLOR_FOCUS = 0xFFF2F2F7;
    private static final int COLOR_CORRECT = 0xFF30D158;
    private static final int COLOR_WRONG = 0xFFFFD60A;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable guardPlayback = new Runnable() {
        @Override
        public void run() {
            QuizGate.get(QuizActivity.this).ensurePaused();
            handler.postDelayed(this, 1500);
        }
    };
    private final Button[] optionButtons = new Button[4];
    private QuizSession session;
    private String error;
    private TextView progressView;
    private TextView hintView;
    private TextView questionView;
    private TextView feedbackView;

    private final BroadcastReceiver cancelReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        error = getIntent().getStringExtra(EXTRA_ERROR);
        session = error == null ? QuizSession.load(this) : null;
        buildUi();
        if (error == null && session == null) {
            error = "这一关出了点小问题，先休息一下再试";
        }
        IntentFilter cancelFilter = new IntentFilter(QuizGate.ACTION_QUIZ_CANCEL);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(cancelReceiver, cancelFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(cancelReceiver, cancelFilter);
        }
        if (error != null) {
            showError();
        } else {
            renderQuestion();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        error = intent.getStringExtra(EXTRA_ERROR);
        session = error == null ? QuizSession.load(this) : null;
        if (error == null && session == null) {
            error = "这一关出了点小问题，先休息一下再试";
        }
        for (Button button : optionButtons) {
            button.setVisibility(View.VISIBLE);
        }
        if (error != null) {
            showError();
        } else {
            renderQuestion();
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable card(int color, int strokeColor, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (strokeColor != Color.TRANSPARENT) {
            drawable.setStroke(dp(1), strokeColor);
        }
        return drawable;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(90), dp(24), dp(90), dp(24));
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{COLOR_BACKGROUND, COLOR_BACKGROUND_END});
        root.setBackground(background);

        hintView = new TextView(this);
        hintView.setTextColor(COLOR_SECONDARY);
        hintView.setTextSize(22);
        hintView.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        hintView.setGravity(Gravity.CENTER);
        hintView.setPadding(0, dp(4), 0, 0);
        root.addView(hintView);

        questionView = new TextView(this);
        questionView.setTextColor(COLOR_PRIMARY);
        questionView.setTextSize(30);
        questionView.setTypeface(Typeface.DEFAULT_BOLD);
        questionView.setGravity(Gravity.CENTER);
        questionView.setLineSpacing(dp(4), 1.1f);
        questionView.setPadding(0, dp(18), 0, dp(14));
        root.addView(questionView);

        for (int i = 0; i < optionButtons.length; i++) {
            final int choice = i;
            Button button = new Button(this);
            button.setTextSize(22);
            button.setTypeface(Typeface.create("sans-serif-medium",
                    Typeface.NORMAL));
            button.setAllCaps(false);
            button.setTextColor(COLOR_PRIMARY);
            button.setGravity(Gravity.CENTER);
            button.setIncludeFontPadding(false);
            button.setFocusable(true);
            button.setFocusableInTouchMode(true);
            button.setMinHeight(dp(58));
            button.setPadding(dp(24), dp(12), dp(24), dp(12));
            button.setBackgroundTintList(null);

            final GradientDrawable cardBackground =
                    card(COLOR_CARD, COLOR_CARD_BORDER, 18);
            button.setBackground(cardBackground);

            button.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    answer(choice);
                }
            });
            button.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View view, boolean focused) {
                    cardBackground.setColor(
                            focused ? COLOR_FOCUS : COLOR_CARD);
                    cardBackground.setStroke(dp(1), focused
                            ? COLOR_FOCUS : COLOR_CARD_BORDER);
                    ((Button) view).setTextColor(
                            focused ? Color.BLACK : COLOR_PRIMARY);
                }
            });

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(8);
            root.addView(button, params);
            optionButtons[i] = button;
        }

        feedbackView = new TextView(this);
        feedbackView.setTextColor(COLOR_WRONG);
        feedbackView.setTextSize(20);
        feedbackView.setGravity(Gravity.CENTER);
        feedbackView.setLineSpacing(dp(3), 1.1f);
        feedbackView.setPadding(0, dp(12), 0, 0);
        root.addView(feedbackView);

        progressView = new TextView(this);
        progressView.setTextColor(COLOR_SECONDARY);
        progressView.setTextSize(17);
        progressView.setGravity(Gravity.CENTER);
        progressView.setLetterSpacing(0.04f);
        progressView.setPadding(0, dp(10), 0, 0);
        root.addView(progressView);

        setContentView(root);
    }

    private void updateProgress() {
        if (session == null) return;
        int correct = session.correctCount();
        int target = session.targetCorrect();
        int remain = Math.max(0, target - correct);
        hintView.setText("休息时间到了，动动脑吧");
        progressView.setText(remain > 0
                ? "一共 " + target + " 道，再答对 " + remain + " 道就成功了"
                : "一共 " + target + " 道，全部答对啦");
    }

    private void renderQuestion() {
        if (session == null || session.complete()) {
            return;
        }
        QuizQuestion question = session.current();
        if (question == null) {
            showSessionLost();
            return;
        }
        updateProgress();
        questionView.setText(question.prompt);
        for (int i = 0; i < optionButtons.length; i++) {
            optionButtons[i].setEnabled(true);
            optionButtons[i].setText(
                    String.valueOf((char) ('A' + i)) + "   "
                            + question.options.get(i));
        }
        feedbackView.setText("");
        optionButtons[0].requestFocus();
    }

    private void answer(int choice) {
        if (session == null) return;
        QuizQuestion before = session.current();
        QuizEngine.AnswerResult result = session.answer(choice);
        for (Button button : optionButtons) button.setEnabled(false);
        if (result.done) {
            updateProgress();
            hintView.setText("太棒了，全部答对！");
            questionView.setText("继续观看吧");
            feedbackView.setText("");
            for (Button button : optionButtons) {
                button.setVisibility(View.GONE);
            }
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    QuizGate.get(QuizActivity.this).onQuizComplete();
                    finish();
                }
            }, 1200);
            return;
        }
        updateProgress();
        if (result.correct) {
            feedbackView.setTextColor(COLOR_CORRECT);
            feedbackView.setText("答对啦");
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    renderQuestion();
                }
            }, 300);
        } else {
            String correctText = before == null
                    ? String.valueOf(result.correctAnswer)
                    : before.options.get(result.correctAnswer);
            feedbackView.setTextColor(COLOR_WRONG);
            feedbackView.setText("正确答案是 " + correctText
                    + "。 " + result.explanation);
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    renderQuestion();
                }
            }, 1400);
        }
    }

    private void showSessionLost() {
        error = "这一关出了点小问题，先休息一下再试";
        showError();
    }

    private void showError() {
        hintView.setText(error == null || error.isEmpty()
                ? "先休息一下吧，等会儿再来" : error);
        progressView.setText("");
        questionView.setText("");
        feedbackView.setText("");
        for (Button button : optionButtons) {
            button.setEnabled(false);
            button.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        QuizGate.get(this).setQuizVisible(true);
        handler.removeCallbacks(guardPlayback);
        handler.postDelayed(guardPlayback, 1500);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(guardPlayback);
        QuizGate.get(this).setQuizVisible(false);
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        // The quiz cannot be dismissed with the remote.
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return true;
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try {
            unregisterReceiver(cancelReceiver);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }
}

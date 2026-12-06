package com.example.tvguard;

import android.content.Context;
import android.graphics.PixelFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Full-screen system-alert prompt. It stays up until the child presses BACK
 * or HOME, which hands control back to the launcher via {@link #onExit}.
 */
public class BlockOverlay {
    private final Context context;
    private final WindowManager windowManager;
    private final Runnable onExit;
    private View view;

    public BlockOverlay(Context context, Runnable onExit) {
        this.context = context.getApplicationContext();
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.onExit = onExit;
    }

    public void show(String message) {
        hide();
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(0xF0000000);
        layout.setGravity(Gravity.CENTER);
        layout.setFocusable(true);
        layout.setFocusableInTouchMode(true);
        layout.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_UP
                        && (keyCode == KeyEvent.KEYCODE_BACK
                        || keyCode == KeyEvent.KEYCODE_HOME)) {
                    exit();
                }
                // Swallow everything else so the child stays on the prompt.
                return true;
            }
        });

        TextView text = new TextView(context);
        text.setText(message);
        text.setTextSize(28);
        text.setTextColor(0xFFFFFFFF);
        text.setGravity(Gravity.CENTER);
        layout.addView(text);

        TextView hint = new TextView(context);
        hint.setText("按「返回」或「主页」键回主界面");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        hint.setTextColor(0x99FFFFFF);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = (int) (24
                * context.getResources().getDisplayMetrics().density);
        layout.addView(hint, hintParams);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                android.os.Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        try {
            windowManager.addView(layout, params);
            view = layout;
            layout.post(new Runnable() {
                @Override
                public void run() {
                    if (view != null) view.requestFocus();
                }
            });
        } catch (Exception ignored) {
            view = null;
        }
    }

    private void exit() {
        hide();
        if (onExit != null) onExit.run();
    }

    public void hide() {
        if (view != null) {
            try {
                windowManager.removeView(view);
            } catch (Exception ignored) {
            }
            view = null;
        }
    }

    public boolean isVisible() {
        return view != null;
    }
}

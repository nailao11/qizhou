package com.anqu.ssh;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class QizhouDialog extends Dialog {
    private final MainActivity activity;
    private final LinearLayout shell;
    private final LinearLayout body;
    private final LinearLayout footer;
    private final LinearLayout header;
    private boolean options;
    private int sections;

    QizhouDialog(MainActivity activity, String title) {
        super(activity);
        this.activity = activity;
        shell = activity.column();
        shell.setBackground(activity.surface(MainActivity.PANEL, Color.TRANSPARENT, 20));
        shell.setClipToOutline(true);
        shell.setPadding(dp(12), dp(14), dp(12), dp(12));
        header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(10), dp(4), dp(8), dp(4));
        TextView heading = activity.text(title, 18, MainActivity.TEXT, false);
        heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        heading.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        heading.setMaxLines(2);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        activity.add(shell, header, 0);

        ScrollView scroll = new ScrollView(activity) {
            @Override protected void onMeasure(int width, int height) {
                int max = Math.min(dp(500), getResources().getDisplayMetrics().heightPixels * 3 / 5);
                if (MeasureSpec.getMode(height) == MeasureSpec.EXACTLY) {
                    super.onMeasure(width, height);
                    return;
                }
                if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED)
                    max = Math.min(max, MeasureSpec.getSize(height));
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
            }
        };
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(dp(8));
        body = activity.column();
        scroll.addView(body);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(-1, -2, 1);
        space.topMargin = dp(8);
        shell.addView(scroll, space);
        footer = new LinearLayout(activity);
        footer.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        footer.setPadding(dp(4), dp(4), dp(4), dp(2));
        activity.add(shell, footer, 10);
    }

    private int dp(int value) { return activity.dp(value); }

    QizhouDialog section(String title) {
        TextView label = activity.text(title, 12, MainActivity.MUTED, false);
        label.setPadding(dp(10), dp(4), 0, dp(4));
        if (android.os.Build.VERSION.SDK_INT >= 28) label.setAccessibilityHeading(true);
        activity.add(body, label, sections++ == 0 ? 0 : 12);
        return this;
    }

    QizhouDialog message(String message) {
        TextView text = activity.text(message, 14, MainActivity.MUTED, false);
        text.setLineSpacing(dp(4), 1f);
        text.setPadding(dp(10), 0, dp(10), dp(6));
        if (android.os.Build.VERSION.SDK_INT >= 29)
            text.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
        text.setTextIsSelectable(true);
        activity.add(body, text, 1);
        return this;
    }

    QizhouDialog content(View view) {
        LinearLayout inset = activity.column();
        inset.setPadding(dp(8), 0, dp(8), 0);
        activity.add(inset, view, 0);
        activity.add(body, inset, 2);
        return this;
    }

    QizhouDialog option(String title, UiIcon.Kind icon, Runnable action) {
        options = true;
        boolean danger = icon == UiIcon.Kind.TRASH;
        boolean selected = icon == UiIcon.Kind.CHECK;
        int tint = danger ? MainActivity.DANGER : MainActivity.ACCENT;
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(10), dp(6), dp(10), dp(6));
        row.setMinimumHeight(dp(50));
        row.setFocusable(true);
        row.setContentDescription(title);
        row.setSelected(selected);
        if (selected) row.setBackground(activity.surface((tint & 0xffffff) | 0x17000000, Color.TRANSPARENT, MainActivity.CONTROL));
        row.setForeground(activity.feedback(MainActivity.CONTROL));
        boolean choice = selected && !title.startsWith("#");
        if (icon != null && !choice) {
            android.widget.ImageView symbol = new android.widget.ImageView(activity);
            symbol.setImageDrawable(new UiIcon(icon, tint));
            LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(dp(19), dp(19));
            slot.setMarginEnd(dp(13));
            row.addView(symbol, slot);
        }
        TextView label = activity.text(title, 15, danger || selected ? tint : MainActivity.TEXT, false);
        label.setMaxLines(3);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        if (choice) {
            android.widget.ImageView check = new android.widget.ImageView(activity);
            check.setImageDrawable(new UiIcon(UiIcon.Kind.CHECK, tint));
            row.addView(check, new LinearLayout.LayoutParams(dp(18), dp(18)));
        }
        row.setOnClickListener(view -> {
            dismiss();
            action.run();
        });
        activity.add(body, row, 1);
        return this;
    }

    QizhouDialog action(String label, boolean primary, Runnable action) {
        return actionButton(label, primary, false, () -> {
            dismiss();
            if (action != null) action.run();
        });
    }

    QizhouDialog destructive(String label, Runnable action) {
        return actionButton(label, false, true, () -> {
            dismiss();
            action.run();
        });
    }

    QizhouDialog keepOpen(String label, Runnable action) {
        return actionButton(label, true, false, action);
    }

    private QizhouDialog actionButton(String label, boolean primary, boolean danger, Runnable action) {
        Button button = activity.button(label, primary);
        button.setTextSize(14);
        if (danger) {
            android.widget.ImageView alert = new android.widget.ImageView(activity);
            alert.setImageDrawable(new UiIcon(UiIcon.Kind.ALERT, MainActivity.DANGER));
            alert.setPadding(dp(7), dp(7), dp(7), dp(7));
            alert.setBackground(activity.surface(0x19e15a58, Color.TRANSPARENT, 18));
            LinearLayout.LayoutParams leading = new LinearLayout.LayoutParams(dp(36), dp(36));
            leading.setMarginEnd(dp(11));
            header.addView(alert, 0, leading);
            button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33ffffff),
                activity.surface(MainActivity.PANEL == Color.WHITE ? 0xffb62838 : 0xffbd3441, Color.TRANSPARENT, MainActivity.CONTROL), null));
            button.setTextColor(Color.WHITE);
        } else if (!primary) {
            button.setBackground(activity.feedback(MainActivity.CONTROL));
            button.setTextColor(MainActivity.MUTED);
        }
        button.setOnClickListener(view -> action.run());
        button.setSingleLine(false);
        button.setMaxLines(2);
        button.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        button.setMinWidth(dp(64));
        button.setMinimumWidth(dp(64));
        button.setPadding(dp(16), dp(6), dp(16), dp(6));
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(0, -2, 1);
        if (footer.getChildCount() != 0) place.setMarginStart(dp(8));
        footer.addView(button, place);
        return this;
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (footer.getChildCount() == 1 && options) {
            Button only = (Button) footer.getChildAt(0);
            only.setTextColor(MainActivity.TEXT);
            only.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf((MainActivity.ACCENT & 0xffffff) | 0x1c000000),
                activity.surface(MainActivity.BG, Color.TRANSPARENT, MainActivity.CONTROL), null));
        }
        if (footer.getChildCount() > 1) {
            int required = 0;
            for (int i = 0; i < footer.getChildCount(); i++) {
                View action = footer.getChildAt(i);
                action.measure(0, 0);
                required += action.getMeasuredWidth() + dp(8);
            }
            boolean stack = required > dialogWidth() - dp(32);
            if (stack) footer.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < footer.getChildCount(); i++) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(stack ? -1 : -2, -2);
                if (i > 0 && stack) params.topMargin = dp(4);
                if (i > 0 && !stack) params.setMarginStart(dp(8));
                footer.getChildAt(i).setLayoutParams(params);
            }
        }
        setContentView(shell);
        setCanceledOnTouchOutside(true);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused || getWindow() == null || android.os.Build.VERSION.SDK_INT < 30) return;
        android.view.WindowInsetsController bars = getWindow().getDecorView().getWindowInsetsController();
        if (bars != null) {
            int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                | android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
            bars.setSystemBarsAppearance(MainActivity.PANEL == Color.WHITE ? mask : 0, mask);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        Window window = getWindow();
        if (window == null) return;
        if (new AppPreferences(activity).enabled("secure"))
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(MainActivity.PANEL == Color.WHITE ? .34f : .54f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        window.setLayout(dialogWidth(), -2);
    }

    private int dialogWidth() {
        int width = activity.getWindow().getDecorView().getWidth();
        if (width <= 0) width = activity.getResources().getDisplayMetrics().widthPixels;
        return Math.min(dp(384), width - dp(width < dp(360) ? 32 : 48));
    }
}

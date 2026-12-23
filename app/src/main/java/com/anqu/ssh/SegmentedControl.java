package com.anqu.ssh;

import android.animation.ValueAnimator;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

final class SegmentedControl extends FrameLayout {
    interface OnSelect {
        void onSelect(int index);
    }

    private final View thumb;
    private final LinearLayout row;
    private final TextView[] tabs;
    private final int[] tabColors;
    private final int count;
    private int selected;
    private float position;
    private int thumbWidth;
    private ValueAnimator animator;
    private OnSelect listener;

    SegmentedControl(MainActivity activity, String[] labels, int initialIndex, OnSelect listener) {
        super(activity);
        this.count = labels.length;
        this.selected = Math.max(0, Math.min(count - 1, initialIndex));
        this.position = selected;
        this.listener = listener;

        int pad = activity.dp(3);
        setPadding(pad, pad, pad, pad);
        setClipToOutline(true);

        boolean light = MainActivity.PANEL == Color.WHITE;
        int trackFill = light
            ? MainActivity.ELEVATED
            : ColorUtils.blendARGB(MainActivity.BG, MainActivity.PANEL, 0.55f);
        int thumbFill = light ? MainActivity.PANEL : MainActivity.ELEVATED;
        int thumbStroke = light
            ? MainActivity.BORDER
            : ColorUtils.blendARGB(MainActivity.BORDER, MainActivity.ACCENT, 0.25f);

        setBackground(activity.surface(trackFill, MainActivity.BORDER, 12));

        thumb = new View(activity);
        thumb.setBackground(activity.surface(thumbFill, thumbStroke, 9));
        addView(thumb, new LayoutParams(0, -1));

        row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        addView(row, new LayoutParams(-1, -2));

        tabs = new TextView[count];
        tabColors = new int[count];
        for (int i = 0; i < count; i++) {
            int pos = i;
            boolean active = i == selected;
            int color = active ? MainActivity.ACCENT : MainActivity.MUTED;
            TextView tab = activity.text(labels[i], 13, color, active);
            tab.setGravity(Gravity.CENTER);
            tab.setSingleLine(true);
            tab.setEllipsize(TextUtils.TruncateAt.END);
            tab.setMinHeight(activity.dp(36));
            tab.setPadding(activity.dp(4), activity.dp(6), activity.dp(4), activity.dp(6));
            tab.setForeground(activity.feedback(9));
            tab.setFocusable(true);
            tab.setSelected(active);
            tab.setOnClickListener(v -> {
                if (pos == selected) return;
                setIndex(pos, true);
                if (this.listener != null) this.listener.onSelect(pos);
            });
            tabs[i] = tab;
            tabColors[i] = color;
            row.addView(tab, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    void setOnSelect(OnSelect next) {
        this.listener = next;
    }

    int selected() {
        return selected;
    }

    void setIndex(int next, boolean animate) {
        int clamped = Math.max(0, Math.min(count - 1, next));
        if (clamped == selected && (!animate || Math.abs(position - clamped) < 0.001f)) return;
        selected = clamped;
        if (animator != null) animator.cancel();
        if (!animate || !isAttachedToWindow()) {
            position = clamped;
            applyVisuals();
            return;
        }
        animator = ValueAnimator.ofFloat(position, clamped);
        animator.setDuration(230);
        animator.setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f));
        animator.addUpdateListener(a -> {
            position = (float) a.getAnimatedValue();
            applyVisuals();
        });
        animator.start();
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int innerW = Math.max(0, getMeasuredWidth() - getPaddingLeft() - getPaddingRight());
        int innerH = Math.max(0, getMeasuredHeight() - getPaddingTop() - getPaddingBottom());
        int nextWidth = count > 0 ? Math.round((float) innerW / count) : 0;
        if (nextWidth > 0 && innerH > 0) {
            thumbWidth = nextWidth;
            thumb.measure(
                MeasureSpec.makeMeasureSpec(thumbWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(innerH, MeasureSpec.EXACTLY)
            );
        }
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        int innerW = Math.max(0, (right - left) - getPaddingLeft() - getPaddingRight());
        int innerH = Math.max(0, (bottom - top) - getPaddingTop() - getPaddingBottom());
        thumbWidth = count > 0 ? Math.round((float) innerW / count) : 0;
        int l = getPaddingLeft();
        int t = getPaddingTop();
        thumb.layout(l, t, l + thumbWidth, t + innerH);
        applyVisuals();
    }

    private void applyVisuals() {
        int innerW = Math.max(0, getWidth() - getPaddingLeft() - getPaddingRight());
        if (innerW > 0 && thumbWidth > 0) {
            float travel = Math.max(0f, innerW - thumbWidth);
            float frac = count > 1 ? position / (count - 1) : 0f;
            thumb.setTranslationX(frac * travel);
        }
        for (int i = 0; i < count; i++) {
            float closeness = Math.max(0f, 1f - Math.abs(position - i));
            int color = ColorUtils.blendARGB(MainActivity.MUTED, MainActivity.ACCENT, closeness);
            if (tabColors[i] != color) {
                tabColors[i] = color;
                tabs[i].setTextColor(color);
            }
            boolean active = i == selected;
            if (tabs[i].isSelected() != active) {
                tabs[i].setSelected(active);
                tabs[i].setTypeface(Typeface.create(active ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
            }
        }
    }
}

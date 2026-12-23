package com.anqu.ssh;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

final class SegmentedControl extends LinearLayout {
    interface OnSelect {
        void onSelect(int index);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final TextView[] tabs;
    private final int[] tabColors;
    private final int count;
    private final float density;
    private final float stroke;
    private int selected;
    private float position;
    private ValueAnimator animator;
    private OnSelect listener;

    SegmentedControl(MainActivity activity, String[] labels, int initialIndex, OnSelect listener) {
        super(activity);
        this.count = labels.length;
        this.selected = Math.max(0, Math.min(count - 1, initialIndex));
        this.position = selected;
        this.listener = listener;
        this.density = getResources().getDisplayMetrics().density;
        this.stroke = activity.strokePx();

        setOrientation(HORIZONTAL);
        setWillNotDraw(false);
        int pad = activity.dp(3);
        setPadding(pad, pad, pad, pad);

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
            tab.setSelected(active);
            tab.setOnClickListener(v -> {
                if (pos == selected) return;
                setIndex(pos, true);
                if (this.listener != null) this.listener.onSelect(pos);
            });
            tabs[i] = tab;
            tabColors[i] = color;
            addView(tab, new LayoutParams(0, -2, 1));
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
            applyColors();
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(position, clamped);
        animator.setDuration(230);
        animator.setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f));
        animator.addUpdateListener(a -> {
            position = (float) a.getAnimatedValue();
            applyColors();
            invalidate();
        });
        animator.start();
    }

    private void applyColors() {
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

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        boolean light = MainActivity.PANEL == Color.WHITE;
        int trackFill = light
            ? MainActivity.ELEVATED
            : ColorUtils.blendARGB(MainActivity.BG, MainActivity.PANEL, 0.55f);
        int thumbFill = light ? MainActivity.PANEL : MainActivity.ELEVATED;
        int thumbStroke = light
            ? MainActivity.BORDER
            : ColorUtils.blendARGB(MainActivity.BORDER, MainActivity.ACCENT, 0.25f);

        float half = stroke / 2f;
        float trackR = 12f * density;
        box.set(half, half, w - half, h - half);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(trackFill);
        canvas.drawRoundRect(box, trackR, trackR, paint);

        if (MainActivity.BORDER != 0 && MainActivity.BORDER != trackFill) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setColor(MainActivity.BORDER);
            canvas.drawRoundRect(box, trackR, trackR, paint);
        }

        int innerW = Math.max(0, w - getPaddingLeft() - getPaddingRight());
        if (innerW <= 0 || count <= 0) return;
        float thumbW = (float) innerW / count;
        float travel = Math.max(0f, innerW - thumbW);
        float frac = count > 1 ? position / (count - 1) : 0f;
        float left = getPaddingLeft() + frac * travel + half;
        float top = getPaddingTop() + half;
        float right = getPaddingLeft() + frac * travel + thumbW - half;
        float bottom = h - getPaddingBottom() - half;
        float thumbR = 9f * density;

        box.set(left, top, right, bottom);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(thumbFill);
        canvas.drawRoundRect(box, thumbR, thumbR, paint);

        if (thumbStroke != 0 && thumbStroke != thumbFill) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setColor(thumbStroke);
            canvas.drawRoundRect(box, thumbR, thumbR, paint);
        }
    }
}

package com.anqu.ssh;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.Checkable;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

final class ToggleControl extends LinearLayout implements Checkable {
    interface OnChanged {
        void onChanged(boolean checked);
    }

    private final TextView titleView;
    private final TextView subtitleView;
    private final Track track;
    private boolean checked;
    private OnChanged listener;

    ToggleControl(MainActivity activity, String title, String subtitle, boolean initial, OnChanged listener) {
        super(activity);
        this.checked = initial;
        this.listener = listener;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(activity.dp(subtitle == null || subtitle.isEmpty() ? 50 : 58));
        int padH = activity.dp(16);
        int padV = activity.dp(subtitle == null || subtitle.isEmpty() ? 10 : 12);
        setPaddingRelative(padH, padV, padH, padV);
        setBackground(activity.feedback(0));
        setFocusable(true);
        setClickable(true);

        LinearLayout labels = activity.column();
        titleView = activity.text(title, 15, MainActivity.TEXT, false);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(titleView, new LayoutParams(-1, -2));

        subtitleView = activity.text(subtitle == null ? "" : subtitle, 12, MainActivity.MUTED, false);
        subtitleView.setLineSpacing(activity.dp(2), 1f);
        if (subtitle == null || subtitle.isEmpty()) {
            subtitleView.setVisibility(GONE);
        } else {
            LayoutParams subParams = new LayoutParams(-1, -2);
            subParams.topMargin = activity.dp(2);
            labels.addView(subtitleView, subParams);
        }

        LayoutParams textParams = new LayoutParams(0, -2, 1);
        textParams.setMarginEnd(activity.dp(14));
        addView(labels, textParams);

        track = new Track(activity, initial);
        addView(track, new LayoutParams(activity.dp(48), activity.dp(28)));

        setContentDescription(subtitle == null || subtitle.isEmpty() ? title : title + "，" + subtitle);
        setOnClickListener(v -> toggle());
    }

    void compact() {
        setPaddingRelative(dp(4), dp(8), dp(4), dp(8));
        setBackground(null);
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    void setOnChanged(OnChanged next) {
        this.listener = next;
    }

    @Override public boolean isChecked() {
        return checked;
    }

    @Override public void setChecked(boolean value) {
        if (checked == value) return;
        checked = value;
        track.animateTo(value);
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
    }

    @Override public void toggle() {
        setChecked(!checked);
        if (listener != null) listener.onChanged(checked);
    }

    @Override public CharSequence getAccessibilityClassName() {
        return android.widget.Switch.class.getName();
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(checked);
    }

    private static final class Track extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final float density;
        private float progress;
        private ValueAnimator animator;

        Track(Context context, boolean initial) {
            super(context);
            density = getResources().getDisplayMetrics().density;
            progress = initial ? 1f : 0f;
        }

        void animateTo(boolean target) {
            float end = target ? 1f : 0f;
            if (animator != null) animator.cancel();
            if (!isAttachedToWindow()) {
                progress = end;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(progress, end);
            animator.setDuration(170);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float stroke = Math.max(1.5f * density, 2f);
            float inset = stroke / 2f;
            box.set(inset, inset, w - inset, h - inset);
            float r = (h - stroke) / 2f;

            boolean light = MainActivity.PANEL == Color.WHITE;
            int offFill = light ? 0xffe4e9f2 : ColorUtils.blendARGB(MainActivity.BG, MainActivity.PANEL, 0.65f);
            int onFill = MainActivity.ACCENT;
            int trackColor = ColorUtils.blendARGB(offFill, onFill, progress);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(trackColor);
            canvas.drawRoundRect(box, r, r, paint);

            if (progress < 0.99f) {
                int borderColor = ColorUtils.setAlphaComponent(
                    light ? 0xff9aa7ba : MainActivity.MUTED,
                    Math.round((1f - progress) * (light ? 160 : 120))
                );
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke);
                paint.setColor(borderColor);
                canvas.drawRoundRect(box, r, r, paint);
            }

            float minThumb = 8f * density;
            float maxThumb = 10f * density;
            float thumbR = minThumb + (maxThumb - minThumb) * progress;
            float leftX = 14f * density;
            float rightX = w - 14f * density;
            float cx = leftX + (rightX - leftX) * progress;
            float cy = h / 2f;

            int offThumb = light ? 0xff627084 : MainActivity.MUTED;
            int onThumb = light ? Color.WHITE : 0xff091624;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(ColorUtils.blendARGB(offThumb, onThumb, progress));
            canvas.drawCircle(cx, cy, thumbR, paint);
        }
    }
}

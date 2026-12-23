package com.anqu.ssh;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

final class UiIcon extends Drawable {
    enum Kind {
        DOWN, CONSOLE, NODES, RACK, SHIELD, PALETTE, EXTERNAL, ALERT, RESTORE,
        KEYBOARD, PASTE, SERVER, STAR, STAR_FILLED, COPY, BELL, INFO, SCREEN, CODE,
        ARCHIVE, LOG, IMAGE, BACK, FORWARD, SETTINGS, MORE, FOLDER, FILE, NETWORK,
        LINK, SELECT, CHECK, PLUS, UPLOAD, DOWNLOAD, BOTTOM, SEARCH, UP, REFRESH,
        TRASH, EDIT, TERMINAL, CLOSE, EYE, EYE_OFF, SORT, CHEVRON_RIGHT, KEY
    }

    private final Kind kind;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    UiIcon(Kind kind, int color) {
        this.kind = kind;
        paint.setColor(color);
        paint.setStrokeWidth(1.85f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
    }

    @Override public void draw(Canvas canvas) {
        int save = canvas.save();
        canvas.translate(getBounds().left, getBounds().top);
        canvas.scale(getBounds().width() / 24f, getBounds().height() / 24f);
        switch (kind) {
            case NODES -> {
                canvas.drawRoundRect(8.5f, 2.5f, 15.5f, 8.5f, 2, 2, paint);
                canvas.drawRoundRect(2, 15.5f, 9, 21.5f, 2, 2, paint);
                canvas.drawRoundRect(15, 15.5f, 22, 21.5f, 2, 2, paint);
                line(canvas, 12, 8.5f, 12, 12);
                line(canvas, 5.5f, 15.5f, 5.5f, 12, 18.5f, 12, 18.5f, 15.5f);
            }
            case RACK -> {
                canvas.drawRoundRect(3, 3.5f, 21, 10.5f, 2.5f, 2.5f, paint);
                canvas.drawRoundRect(3, 13.5f, 21, 20.5f, 2.5f, 2.5f, paint);
                line(canvas, 6.5f, 7, 10, 7);
                line(canvas, 6.5f, 17, 10, 17);
                dotAt(canvas, 17.5f, 7, 1.1f);
                dotAt(canvas, 17.5f, 17, 1.1f);
            }
            case SHIELD -> {
                path.reset();
                path.moveTo(12, 2.5f);
                path.lineTo(19.5f, 5.5f);
                path.lineTo(19.5f, 10.5f);
                path.quadTo(19.5f, 17.5f, 12, 21.5f);
                path.quadTo(4.5f, 17.5f, 4.5f, 10.5f);
                path.lineTo(4.5f, 5.5f);
                path.close();
                canvas.drawPath(path, paint);
                line(canvas, 8.5f, 11.5f, 11, 14, 15.5f, 9.5f);
            }
            case PALETTE -> {
                path.reset();
                path.moveTo(12, 21);
                path.cubicTo(0, 21, 0, 3, 12, 3);
                path.cubicTo(22, 3, 24, 15, 17, 15);
                path.lineTo(15, 15);
                path.cubicTo(11, 15, 17, 21, 12, 21);
                canvas.drawPath(path, paint);
                dotAt(canvas, 7.2f, 11, 1.1f);
                dotAt(canvas, 11, 7.5f, 1.1f);
                dotAt(canvas, 15.8f, 9.2f, 1.1f);
            }
            case EXTERNAL -> {
                line(canvas, 6, 18, 18, 6);
                line(canvas, 8, 6, 18, 6, 18, 16);
            }
            case ALERT -> {
                canvas.drawCircle(12, 12, 9, paint);
                line(canvas, 12, 7.5f, 12, 12.5f);
                dotAt(canvas, 12, 16, 1.1f);
            }
            case RESTORE -> {
                canvas.drawRoundRect(3, 4, 21, 20, 3, 3, paint);
                line(canvas, 3, 9, 21, 9);
                line(canvas, 9, 16, 12, 13, 15, 16);
            }
            case KEYBOARD -> {
                canvas.drawRoundRect(2, 5, 22, 19, 3, 3, paint);
                for (int y : new int[]{9, 12})
                    for (int x = 6; x <= 18; x += 4) dotAt(canvas, x, y, 0.9f);
                line(canvas, 8, 15.5f, 16, 15.5f);
            }
            case PASTE -> {
                canvas.drawRoundRect(8, 2.5f, 16, 6.5f, 1.8f, 1.8f, paint);
                line(canvas, 8, 4.5f, 5, 4.5f, 5, 21, 19, 21, 19, 4.5f, 16, 4.5f);
                line(canvas, 9, 12, 15, 12);
                line(canvas, 9, 16, 13, 16);
            }
            case SERVER -> {
                for (int y = 4; y <= 14; y += 10) {
                    canvas.drawRoundRect(2.5f, y, 21.5f, y + 6, 2, 2, paint);
                    line(canvas, 6, y + 3, 9.5f, y + 3);
                    dotAt(canvas, 17.5f, y + 3, 1.0f);
                }
            }
            case STAR -> line(canvas, 12, 2.5f, 14.9f, 8.5f, 21.5f, 9.4f, 16.7f, 14.1f, 17.9f, 20.6f, 12, 17.5f, 6.1f, 20.6f, 7.3f, 14.1f, 2.5f, 9.4f, 9.1f, 8.5f, 12, 2.5f);
            case STAR_FILLED -> {
                paint.setStyle(Paint.Style.FILL);
                path.reset();
                float[] pts = {12, 2.5f, 14.9f, 8.5f, 21.5f, 9.4f, 16.7f, 14.1f, 17.9f, 20.6f, 12, 17.5f, 6.1f, 20.6f, 7.3f, 14.1f, 2.5f, 9.4f, 9.1f, 8.5f};
                path.moveTo(pts[0], pts[1]);
                for (int i = 2; i < pts.length; i += 2) path.lineTo(pts[i], pts[i + 1]);
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
            }
            case COPY -> {
                canvas.drawRoundRect(3.5f, 8, 16, 20.5f, 2.5f, 2.5f, paint);
                line(canvas, 8, 5, 8, 3.5f, 20.5f, 3.5f, 20.5f, 16, 19, 16);
            }
            case INFO -> {
                canvas.drawCircle(12, 12, 9, paint);
                line(canvas, 12, 11, 12, 16);
                dotAt(canvas, 12, 7.8f, 1.1f);
            }
            case CONSOLE, TERMINAL -> {
                canvas.drawRoundRect(2.5f, 3.5f, 21.5f, 20.5f, 3.5f, 3.5f, paint);
                line(canvas, 6.5f, 8.5f, 10, 12, 6.5f, 15.5f);
                line(canvas, 12.5f, 15.5f, 17, 15.5f);
            }
            case SCREEN -> {
                canvas.drawRoundRect(2.5f, 4, 21.5f, 17, 2.5f, 2.5f, paint);
                line(canvas, 8, 20.5f, 16, 20.5f);
                line(canvas, 12, 17, 12, 20.5f);
            }
            case BELL -> {
                path.reset();
                path.moveTo(5, 17);
                path.cubicTo(7.5f, 13, 4.5f, 5, 12, 5);
                path.cubicTo(19.5f, 5, 16.5f, 13, 19, 17);
                path.close();
                canvas.drawPath(path, paint);
                line(canvas, 10.2f, 20.5f, 13.8f, 20.5f);
                line(canvas, 12, 3, 12, 5);
            }
            case BACK -> {
                line(canvas, 11, 6, 5, 12, 11, 18);
                line(canvas, 5, 12, 19.5f, 12);
            }
            case FORWARD, CHEVRON_RIGHT -> line(canvas, 9.5f, 6.5f, 15, 12, 9.5f, 17.5f);
            case SETTINGS -> {
                canvas.drawCircle(12, 12, 3.4f, paint);
                path.reset();
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4.0;
                    double a1 = a - 0.19;
                    double a2 = a + 0.19;
                    double b1 = a + Math.PI / 8.0 - 0.16;
                    double b2 = a + Math.PI / 8.0 + 0.16;
                    float x1 = (float) (12 + 9.4 * Math.cos(a1));
                    float y1 = (float) (12 + 9.4 * Math.sin(a1));
                    float x2 = (float) (12 + 9.4 * Math.cos(a2));
                    float y2 = (float) (12 + 9.4 * Math.sin(a2));
                    float x3 = (float) (12 + 6.9 * Math.cos(b1));
                    float y3 = (float) (12 + 6.9 * Math.sin(b1));
                    float x4 = (float) (12 + 6.9 * Math.cos(b2));
                    float y4 = (float) (12 + 6.9 * Math.sin(b2));
                    if (i == 0) path.moveTo(x1, y1);
                    else path.lineTo(x1, y1);
                    path.lineTo(x2, y2);
                    path.lineTo(x3, y3);
                    path.lineTo(x4, y4);
                }
                path.close();
                canvas.drawPath(path, paint);
            }
            case MORE -> {
                dotAt(canvas, 6, 12, 1.4f);
                dotAt(canvas, 12, 12, 1.4f);
                dotAt(canvas, 18, 12, 1.4f);
            }
            case FOLDER -> line(canvas, 3, 7, 3, 19, 21, 19, 21, 8, 12, 8, 10, 5, 3, 5, 3, 7);
            case FILE, CODE, LOG, IMAGE, ARCHIVE -> {
                line(canvas, 6, 3, 14, 3, 19, 8, 19, 21, 6, 21, 6, 3);
                line(canvas, 14, 3, 14, 8, 19, 8);
                if (kind == Kind.CODE) {
                    line(canvas, 11, 12, 9, 14, 11, 16);
                    line(canvas, 14, 12, 16, 14, 14, 16);
                } else if (kind == Kind.IMAGE) {
                    line(canvas, 8, 17, 11, 13, 14, 16, 16, 14);
                    dotAt(canvas, 15, 11, 1.0f);
                } else if (kind == Kind.ARCHIVE) {
                    for (int y = 7; y <= 16; y += 3) dotAt(canvas, 10, y, 0.9f);
                } else {
                    line(canvas, 9, 13, 16, 13);
                    line(canvas, 9, 16, kind == Kind.LOG ? 16 : 13, 16);
                }
            }
            case NETWORK -> {
                canvas.drawCircle(12, 12, 9, paint);
                canvas.drawOval(8, 3, 16, 21, paint);
                canvas.drawLine(3, 12, 21, 12, paint);
            }
            case LINK -> {
                canvas.rotate(-45, 12, 12);
                canvas.drawArc(2, 8.5f, 9, 15.5f, 90, 180, false, paint);
                canvas.drawArc(15, 8.5f, 22, 15.5f, -90, 180, false, paint);
                line(canvas, 5.5f, 8.5f, 10, 8.5f);
                line(canvas, 5.5f, 15.5f, 10, 15.5f);
                line(canvas, 14, 8.5f, 18.5f, 8.5f);
                line(canvas, 14, 15.5f, 18.5f, 15.5f);
                line(canvas, 8.5f, 12, 15.5f, 12);
            }
            case SELECT -> {
                canvas.drawRoundRect(4, 4, 20, 20, 4, 4, paint);
                line(canvas, 8, 12, 11, 15, 16, 9);
            }
            case CHECK -> line(canvas, 6, 12.5f, 10, 16.5f, 18.5f, 8);
            case PLUS -> {
                line(canvas, 12, 5, 12, 19);
                line(canvas, 5, 12, 19, 12);
            }
            case UPLOAD -> {
                line(canvas, 7, 9, 12, 4, 17, 9);
                line(canvas, 12, 4, 12, 16);
                line(canvas, 5, 16, 5, 20, 19, 20, 19, 16);
            }
            case DOWNLOAD -> {
                line(canvas, 7, 11, 12, 16, 17, 11);
                line(canvas, 12, 4, 12, 16);
                line(canvas, 5, 16, 5, 20, 19, 20, 19, 16);
            }
            case DOWN -> line(canvas, 5.5f, 9, 12, 15.5f, 18.5f, 9);
            case BOTTOM -> {
                line(canvas, 6, 9, 12, 15, 18, 9);
                line(canvas, 5, 20, 19, 20);
            }
            case SEARCH -> {
                canvas.drawCircle(10.5f, 10.5f, 6, paint);
                line(canvas, 15, 15, 20, 20);
            }
            case UP -> {
                line(canvas, 6, 11, 12, 5, 18, 11);
                line(canvas, 12, 5, 12, 20);
            }
            case REFRESH -> {
                canvas.drawArc(5, 5, 19, 19, -25, 298, false, paint);
                line(canvas, 15, 5, 19, 5, 19, 9);
            }
            case TRASH -> {
                line(canvas, 4, 6, 20, 6);
                line(canvas, 9, 6, 9, 3, 15, 3, 15, 6);
                line(canvas, 6, 6, 7, 21, 17, 21, 18, 6);
                line(canvas, 10, 10, 10, 17);
                line(canvas, 14, 10, 14, 17);
            }
            case EDIT -> line(canvas, 5, 15, 16, 4, 20, 8, 9, 19, 4, 20, 5, 15);
            case CLOSE -> {
                line(canvas, 6.5f, 6.5f, 17.5f, 17.5f);
                line(canvas, 17.5f, 6.5f, 6.5f, 17.5f);
            }
            case EYE -> {
                path.reset();
                path.moveTo(2.4f, 12f);
                path.cubicTo(4.6f, 7.6f, 8.2f, 5.4f, 12f, 5.4f);
                path.cubicTo(15.8f, 5.4f, 19.4f, 7.6f, 21.6f, 12f);
                path.cubicTo(19.4f, 16.4f, 15.8f, 18.6f, 12f, 18.6f);
                path.cubicTo(8.2f, 18.6f, 4.6f, 16.4f, 2.4f, 12f);
                path.close();
                canvas.drawPath(path, paint);
                canvas.drawCircle(12f, 12f, 3.0f, paint);
            }
            case EYE_OFF -> {
                path.reset();
                path.moveTo(9.9f, 5.65f);
                path.cubicTo(10.6f, 5.48f, 11.3f, 5.4f, 12f, 5.4f);
                path.cubicTo(15.8f, 5.4f, 19.4f, 7.6f, 21.6f, 12f);
                path.quadTo(20.6f, 13.9f, 19.3f, 15.3f);
                canvas.drawPath(path, paint);
                path.reset();
                path.moveTo(4.6f, 8.8f);
                path.quadTo(3.3f, 10.2f, 2.4f, 12f);
                path.cubicTo(4.6f, 16.4f, 8.2f, 18.6f, 12f, 18.6f);
                path.quadTo(13.2f, 18.6f, 14.3f, 18.35f);
                canvas.drawPath(path, paint);
                canvas.drawArc(9f, 9f, 15f, 15f, -68f, 46f, false, paint);
                canvas.drawArc(9f, 9f, 15f, 15f, 112f, 46f, false, paint);
                line(canvas, 3.8f, 3.8f, 20.2f, 20.2f);
            }
            case SORT -> {
                line(canvas, 4, 7, 15, 7);
                line(canvas, 4, 12, 12, 12);
                line(canvas, 4, 17, 9, 17);
                line(canvas, 17, 6, 17, 18);
                line(canvas, 14.5f, 15.5f, 17, 18, 19.5f, 15.5f);
            }
            case KEY -> {
                canvas.drawCircle(7.5f, 12f, 3.8f, paint);
                line(canvas, 11.3f, 12f, 21f, 12f);
                line(canvas, 17f, 12f, 17f, 15.5f);
                line(canvas, 20.5f, 12f, 20.5f, 15.5f);
            }
        }
        canvas.restoreToCount(save);
    }

    private void dotAt(Canvas canvas, float x, float y, float r) {
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.STROKE);
    }

    private void line(Canvas canvas, float... points) {
        path.reset();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        canvas.drawPath(path, paint);
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return 24; }
    @Override public int getIntrinsicHeight() { return 24; }
}

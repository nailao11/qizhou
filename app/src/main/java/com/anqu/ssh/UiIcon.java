package com.anqu.ssh;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

final class UiIcon extends Drawable {
    enum Kind { DOWN, CONSOLE, NODES, RACK, SHIELD, PALETTE, EXTERNAL, ALERT, RESTORE, KEYBOARD, PASTE, SERVER, STAR, COPY, BELL, INFO, SCREEN, CODE, ARCHIVE, LOG, IMAGE, BACK, FORWARD, SETTINGS, MORE, FOLDER, FILE, NETWORK, LINK, SELECT, CHECK, PLUS, UPLOAD, DOWNLOAD, BOTTOM, SEARCH, UP, REFRESH, TRASH, EDIT, TERMINAL, CLOSE }

    private final Kind kind;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    UiIcon(Kind kind, int color) {
        this.kind = kind;
        paint.setColor(color);
        paint.setStrokeWidth(1.7f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
    }

    @Override public void draw(Canvas canvas) {
        int save = canvas.save();
        canvas.translate(getBounds().left, getBounds().top);
        canvas.scale(getBounds().width() / 24f, getBounds().height() / 24f);
        switch (kind) {
            case NODES, RACK -> {
                paint.setStyle(Paint.Style.FILL);
                if (kind == Kind.NODES) {
                    canvas.drawRoundRect(8,2,16,9,2,2,paint);
                    canvas.drawRoundRect(1,15,9,22,2,2,paint);
                    canvas.drawRoundRect(15,15,23,22,2,2,paint);
                } else {
                    for (int y : new int[]{3,13}) {
                        path.reset();
                        path.setFillType(Path.FillType.EVEN_ODD);
                        path.addRoundRect(2,y,22,y+8,3,3,Path.Direction.CW);
                        path.addCircle(18,y+4,1,Path.Direction.CW);
                        canvas.drawPath(path,paint);
                    }
                }
                paint.setStyle(Paint.Style.STROKE);
                if (kind == Kind.NODES) {
                    line(canvas,12,8,12,12);
                    line(canvas,5,16,5,12,19,12,19,16);
                }
            }
            case SHIELD -> {
                path.reset();
                path.moveTo(12, 2);
                path.lineTo(20, 5);
                path.lineTo(20, 10);
                path.quadTo(20, 18, 12, 22);
                path.quadTo(4, 18, 4, 10);
                path.lineTo(4, 5);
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
                canvas.drawPoint(7, 11, paint);
                canvas.drawPoint(11, 7.5f, paint);
                canvas.drawPoint(16, 9, paint);
            }
            case EXTERNAL -> {
                line(canvas, 6, 18, 18, 6);
                line(canvas, 7, 6, 18, 6, 18, 17);
            }
            case ALERT -> {
                canvas.drawCircle(12, 12, 9, paint);
                line(canvas, 12, 7.5f, 12, 12.5f);
                canvas.drawPoint(12, 16, paint);
            }
            case RESTORE -> {
                canvas.drawRoundRect(3, 4, 21, 20, 3, 3, paint);
                line(canvas, 3, 9, 21, 9);
                line(canvas, 9, 16, 12, 13, 15, 16);
            }
            case KEYBOARD -> {
                canvas.drawRoundRect(2,5,22,19,3,3,paint);
                for (int y : new int[]{9,12})
                    for (int x=6; x<=18; x+=4) canvas.drawPoint(x,y,paint);
                line(canvas,8,15,16,15);
            }
            case PASTE -> {
                canvas.drawRoundRect(8,2,16,7,2,2,paint);
                line(canvas,7,5,5,5,5,21,19,21,19,5,17,5);
                line(canvas,9,12,15,12);
                line(canvas,9,16,13,16);
            }
            case SERVER -> {
                for (int y = 4; y <= 14; y += 10) {
                    canvas.drawRoundRect(2, y, 22, y + 6, 2, 2, paint);
                    line(canvas, 6, y+3, 9, y+3);
                    canvas.drawPoint(18, y+3, paint);
                }
            }
            case STAR -> line(canvas,12,2,15,8.5f,22,9.5f,17,14.5f,18,21,12,18,6,21,7,14.5f,2,9.5f,9,8.5f,12,2);
            case COPY -> {
                canvas.drawRoundRect(3,8,16,21,3,3,paint);
                line(canvas,8,5,8,3,21,3,21,16,19,16);
            }
            case INFO -> {
                canvas.drawCircle(12,12,9,paint);
                line(canvas,12,11,12,16);
                canvas.drawPoint(12,7.5f,paint);
            }
            case CONSOLE -> {
                canvas.drawRoundRect(2,3,22,21,4,4,paint);
                line(canvas,6,8,10,12,6,16);
                line(canvas,13,16,17,16);
            }
            case SCREEN -> {
                canvas.drawRoundRect(2,4,22,17,2,2,paint);
                line(canvas,8,21,16,21);
                line(canvas,12,17,12,21);
            }
            case BELL -> {
                path.reset();
                path.moveTo(4,17);
                path.cubicTo(8,12,3,4,12,4);
                path.cubicTo(21,4,16,12,20,17);
                path.close();
                canvas.drawPath(path,paint);
                line(canvas,11,21,13,21);
                line(canvas,12,2,12,4);
            }
            case BACK -> { line(canvas, 11, 6, 5, 12, 11, 18); line(canvas, 5, 12, 20, 12); }
            case FORWARD -> line(canvas, 9, 6, 15, 12, 9, 18);
            case SETTINGS -> {
                paint.setStyle(Paint.Style.FILL);
                for (int tooth = 0; tooth < 8; tooth++) {
                    canvas.drawRoundRect(10, 1, 14, 6, 1, 1, paint);
                    canvas.rotate(45, 12, 12);
                }
                path.reset();
                path.setFillType(Path.FillType.EVEN_ODD);
                path.addCircle(12, 12, 8.6f, Path.Direction.CW);
                path.addCircle(12, 12, 3.4f, Path.Direction.CW);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
            }
            case MORE -> { dot(canvas, 6); dot(canvas, 12); dot(canvas, 18); }
            case FOLDER -> line(canvas, 3, 7, 3, 19, 21, 19, 21, 8, 12, 8, 10, 5, 3, 5, 3, 7);
            case FILE, CODE, LOG, IMAGE, ARCHIVE -> {
                line(canvas, 6, 3, 14, 3, 19, 8, 19, 21, 6, 21, 6, 3);
                line(canvas, 14, 3, 14, 8, 19, 8);
                if (kind == Kind.CODE) {
                    line(canvas,11,12,9,14,11,16);
                    line(canvas,14,12,16,14,14,16);
                } else if (kind == Kind.IMAGE) {
                    line(canvas,8,17,11,13,14,16,16,14);
                    canvas.drawPoint(15,11,paint);
                } else if (kind == Kind.ARCHIVE) {
                    for (int y=7; y<=16; y+=3) canvas.drawPoint(10,y,paint);
                } else {
                    line(canvas,9,13,16,13);
                    line(canvas,9,16,kind == Kind.LOG ? 16 : 13,16);
                }
            }
            case NETWORK -> {
                canvas.drawCircle(12, 12, 9, paint);
                canvas.drawOval(8, 3, 16, 21, paint);
                canvas.drawLine(3, 12, 21, 12, paint);
            }
            case LINK -> {
                canvas.rotate(-45,12,12);
                canvas.drawArc(1,8,9,16,90,180,false,paint);
                canvas.drawArc(15,8,23,16,-90,180,false,paint);
                for(int y=8;y<=16;y+=8) {
                    line(canvas,5,y,10,y);
                    line(canvas,14,y,19,y);
                }
                line(canvas,8,12,16,12);
            }
            case SELECT -> {
                canvas.drawRoundRect(4, 4, 20, 20, 4, 4, paint);
                line(canvas, 8, 12, 11, 15, 16, 9);
            }
            case CHECK -> line(canvas, 6, 12, 10, 16, 18, 8);
            case PLUS -> { line(canvas, 12, 5, 12, 19); line(canvas, 5, 12, 19, 12); }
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
            case DOWN -> line(canvas, 5, 9, 12, 16, 19, 9);
            case BOTTOM -> {
                line(canvas, 6, 9, 12, 15, 18, 9);
                line(canvas, 5, 20, 19, 20);
            }
            case SEARCH -> {
                canvas.drawCircle(10, 10, 6, paint);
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
                line(canvas, 10, 10, 10, 17); line(canvas, 14, 10, 14, 17);
            }
            case EDIT -> line(canvas, 5, 15, 16, 4, 20, 8, 9, 19, 4, 20, 5, 15);
            case TERMINAL -> {
                canvas.drawRoundRect(2,4,22,20,3,3,paint);
                line(canvas,6,9,9,12,6,15); line(canvas,12,15,17,15);
            }
            case CLOSE -> { line(canvas, 6, 6, 18, 18); line(canvas, 18, 6, 6, 18); }
        }
        canvas.restoreToCount(save);
    }

    private void dot(Canvas canvas, int x) {
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(x, 12, 1.4f, paint);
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

package com.anqu.ssh;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.Selection;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;

import com.termux.terminal.KeyHandler;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TextStyle;
import com.termux.view.TerminalRenderer;

import java.nio.charset.StandardCharsets;

final class TerminalView extends View {
    private final SshService.Session service;
    private final TerminalState state;
    private TerminalRenderer renderer;
    private float cellWidth;
    private int cellHeight;
    private final int padding;
    private final GestureDetector gestures;
    private boolean ctrl;
    private boolean alt;
    private Runnable modifiersChanged;
    private Runnable scrollChanged;
    private float scrollRemainder;
    private final android.view.ScaleGestureDetector zoom;
    private float font;
    private boolean pinching;

    void fontSize(int sp) {
        font = sp;
        int px = Math.round(android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics()));
        renderer = new TerminalRenderer(px, Typeface.MONOSPACE);
        Paint measure = new Paint();
        measure.setTypeface(Typeface.MONOSPACE);
        measure.setTextSize(px);
        cellWidth = measure.measureText("X");
        cellHeight = renderer.getFontLineSpacing();
        onSizeChanged(getWidth(), getHeight(), 0, 0);
        invalidate();
    }

    TerminalView(Context context, SshService.Session service, int fontSize) {
        super(context);
        this.service = service;
        state = service.terminal();
        float density = getResources().getDisplayMetrics().density;
        padding = Math.round(8 * density);
        fontSize(fontSize);
        zoom = new android.view.ScaleGestureDetector(context,
            new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(android.view.ScaleGestureDetector detector) {
                    float next = Math.max(10, Math.min(28, font * detector.getScaleFactor()));
                    if (Math.round(next) != Math.round(font)) fontSize(Math.round(next));
                    font = next;
                    return true;
                }
                @Override public void onScaleEnd(android.view.ScaleGestureDetector detector) {
                    new AppPreferences(context).terminalSize(Math.round(font));
                }
            });
        zoom.setQuickScaleEnabled(false);
        setFocusableInTouchMode(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription("SSH 终端，点按打开键盘，滑动查看输出");
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) {
                scrollRemainder = 0;
                return true;
            }

            @Override public void onLongPress(MotionEvent event) {
                if (!pinching && isAttachedToWindow()) ((MainActivity) context).searchOutput();
            }

            @Override public boolean onSingleTapUp(MotionEvent event) {
                return performClick();
            }

            @Override public boolean onScroll(MotionEvent start, MotionEvent end, float x, float y) {
                scrollRemainder += y / cellHeight;
                int rows = (int) scrollRemainder;
                if (rows != 0) {
                    state.scroll(rows);
                    scrollRemainder -= rows;
                    invalidate();
                    if (scrollChanged != null) scrollChanged.run();
                }
                return true;
            }
        });
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w <= padding * 2 || h <= padding * 2) return;
        int width = w - padding * 2;
        int height = h - padding * 2;
        service.resize(new SshTransport.Size(Math.max(4, (int) (width / cellWidth)),
            Math.max(4, height / cellHeight), width, height));
    }

    @Override protected void onDraw(Canvas canvas) {
        TerminalEmulator emulator = state.emulator();
        canvas.drawColor(emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND]);
        int saved = canvas.save();
        canvas.translate(padding, padding);
        renderer.render(emulator, canvas, state.topRow(), 1, 0, -1, -1);
        canvas.restoreToCount(saved);
    }

    private Runnable restore;
    private float startX, startY;
    private int edge;

    void restoreOnSwipe(Runnable action) {
        restore = action;
        edge = 0;
    }

    private boolean restoreSwipe(MotionEvent event) {
        if (restore == null) return false;
        float density = getResources().getDisplayMetrics().density;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                startX = event.getX();
                startY = event.getY();
                edge = startX < 24 * density ? 1 : startX > getWidth() - 24 * density ? -1 : 0;
            }
            case MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> edge = 0;
            case MotionEvent.ACTION_MOVE -> {
                if (Math.abs(event.getY() - startY) > 48 * density) edge = 0;
            }
            case MotionEvent.ACTION_UP -> {
                float distance = edge * (event.getX() - startX);
                edge = 0;
                if (distance >= 72 * density && Math.abs(event.getY() - startY) < distance / 2
                    && event.getEventTime() - event.getDownTime() < 650) {
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    gestures.onTouchEvent(cancel);
                    zoom.onTouchEvent(cancel);
                    cancel.recycle();
                    restore.run();
                    return true;
                }
            }
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (restoreSwipe(event)) return true;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) pinching = false;
        if (event.getPointerCount() > 1 && !pinching) {
            pinching = true;
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            gestures.onTouchEvent(cancel);
            cancel.recycle();
        }
        zoom.onTouchEvent(event);
        return pinching || gestures.onTouchEvent(event);
    }

    @Override public boolean performClick() {
        super.performClick();
        showKeyboard();
        return true;
    }

    void showKeyboard() {
        requestFocus();
        getContext().getSystemService(InputMethodManager.class).showSoftInput(this,
            InputMethodManager.SHOW_IMPLICIT);
    }

    void onModifiersChanged(Runnable listener) { modifiersChanged = listener; }

    void onScrollChanged(Runnable listener) { scrollChanged = listener; }

    void toggleCtrl() {
        ctrl = !ctrl;
        if (modifiersChanged != null) modifiersChanged.run();
    }

    void toggleAlt() {
        alt = !alt;
        if (modifiersChanged != null) modifiersChanged.run();
    }

    boolean ctrl() { return ctrl; }

    boolean alt() { return alt; }

    private void clearModifiers() {
        if (!ctrl && !alt) return;
        ctrl = false;
        alt = false;
        if (modifiersChanged != null) modifiersChanged.run();
    }

    void controlShortcut(char character) {
        clearModifiers();
        send(String.valueOf((char) control(character)));
    }

    void paste(String text) {
        if (!isAttachedToWindow() || !service.selectedNow() || service.status().phase() != SshService.Phase.ONLINE) return;
        state.bottom();
        state.emulator().paste(text);
        invalidate();
        if (scrollChanged != null) scrollChanged.run();
    }

    void specialKey(int code) { sendKey(code, null); }

    @Override public boolean onKeyDown(int code, KeyEvent event) {
        if (code == KeyEvent.KEYCODE_BACK) return false;
        return sendKey(code, event) || super.onKeyDown(code, event);
    }

    private boolean sendKey(int code, KeyEvent event) {
        if (code == KeyEvent.KEYCODE_BACK) return false;
        TerminalEmulator emulator = state.emulator();
        int modifiers = 0;
        if (ctrl || (event != null && event.isCtrlPressed())) modifiers |= KeyHandler.KEYMOD_CTRL;
        if (alt || (event != null && event.isAltPressed())) modifiers |= KeyHandler.KEYMOD_ALT;
        if (event != null) {
            if (event.isShiftPressed()) modifiers |= KeyHandler.KEYMOD_SHIFT;
            if (event.isNumLockOn()) modifiers |= KeyHandler.KEYMOD_NUM_LOCK;
        }
        String sequence = KeyHandler.getCode(code, modifiers,
            emulator.isCursorKeysApplicationMode(), emulator.isKeypadApplicationMode());
        if (sequence != null) {
            clearModifiers();
            send(sequence);
            return true;
        }
        if (event == null) return false;
        int character = event.getUnicodeChar(event.getMetaState() & ~(KeyEvent.META_CTRL_MASK | KeyEvent.META_ALT_MASK));
        if (!Character.isValidCodePoint(character) || character == 0) return false;
        if ((modifiers & KeyHandler.KEYMOD_CTRL) != 0) character = control(character);
        clearModifiers();
        String prefix = (modifiers & KeyHandler.KEYMOD_ALT) != 0 ? "\033" : "";
        send(prefix + new String(Character.toChars(character)));
        return true;
    }

    static int control(int character) {
        if ((character >= 'a' && character <= 'z') || (character >= '@' && character <= '_')) {
            return character & 31;
        }
        if (character == ' ' || character == '2') return 0;
        if (character >= '3' && character <= '7') return character - '3' + 27;
        if (character == '?' || character == '8') return 127;
        return character;
    }

    void sendText(String text) {
        if (text.isEmpty()) return;
        if (ctrl) {
            int first = text.codePointAt(0);
            text = new String(Character.toChars(control(first))) + text.substring(Character.charCount(first));
        }
        if (alt) text = "\033" + text;
        clearModifiers();
        send(text.replace("\r\n", "\r").replace('\n', '\r'));
    }

    private void send(String text) {
        if (!isAttachedToWindow() || !service.selectedNow() || service.status().phase() != SshService.Phase.ONLINE) return;
        state.bottom();
        service.send(text.getBytes(StandardCharsets.UTF_8));
        invalidate();
        if (scrollChanged != null) scrollChanged.run();
    }

    @Override public boolean onCheckIsTextEditor() { return true; }

    @Override public InputConnection onCreateInputConnection(EditorInfo options) {
        options.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
        options.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_ACTION_NONE;
        options.initialSelStart = options.initialSelEnd = 0;
        return new BaseInputConnection(this, true) {
            private void flush() {
                Editable editable = getEditable();
                String text = editable.toString();
                editable.clear();
                Selection.setSelection(editable, 0);
                sendText(text);
            }

            @Override public boolean commitText(CharSequence text, int cursor) {
                boolean result = super.commitText(text, cursor);
                flush();
                return result;
            }

            @Override public boolean finishComposingText() {
                boolean result = super.finishComposingText();
                flush();
                return result;
            }

            @Override public boolean deleteSurroundingText(int before, int after) {
                if (getEditable().length() != 0) return super.deleteSurroundingText(before, after);
                if (before == 1 && after == 0) {
                    specialKey(KeyEvent.KEYCODE_DEL);
                    return true;
                }
                StringBuilder keys = new StringBuilder();
                for (int i = 0; i < Math.min(before, 128); i++) keys.append('\u007f');
                for (int i = 0; i < Math.min(after, 128); i++) keys.append("\033[3~");
                clearModifiers();
                if (keys.length() > 0) send(keys.toString());
                return true;
            }

            @Override public boolean deleteSurroundingTextInCodePoints(int before, int after) {
                if (getEditable().length() != 0) return super.deleteSurroundingTextInCodePoints(before, after);
                return deleteSurroundingText(before, after);
            }
        };
    }
}

package com.anqu.ssh;

import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalOutput;
import com.termux.terminal.TextStyle;

import java.util.function.Consumer;

final class TerminalState {
    static final int BACKGROUND = 0xff0b1414;
    private final Consumer<byte[]> send;
    private TerminalEmulator emulator;
    private SshTransport.Size size = new SshTransport.Size(80, 24, 640, 432);
    private int topRow;

    TerminalState(Consumer<byte[]> send) {
        this.send = send;
        reset();
    }

    static final String[] NAMES = {"深海", "夜幕", "纯黑", "北境", "暖墨", "晴昼"};
    static final int[] PAPER = {BACKGROUND, 0xff161822, 0xff000000, 0xff242933, 0xff1b1826, 0xfff8f9fc};
    static final int[] INK = {0xffdbebe2, 0xffc8d3f5, 0xffeeeeee, 0xffeceff4, 0xffcdd6f4, 0xff242933};
    static final int[] CURSORS = {0xff8be2c0, 0xffbb9af7, 0xff82dafa, 0xff88c0d0, 0xfff5c2e7, 0xff2458cf};
    static final int[][] ANSI = {
        {0xff142222, 0xffe06c75, 0xff7fd4a8, 0xffe5c07b, 0xff6cb6ff, 0xffc694ff, 0xff6edbdf, 0xffd0e0da,
         0xff546e6c, 0xfff0858d, 0xff9ae6be, 0xfff2d295, 0xff8cc8ff, 0xffd8b4ff, 0xff92ebee, 0xfff2faf6},
        {0xff1f2335, 0xfff7768e, 0xff9ece6a, 0xffe0af68, 0xff7aa2f7, 0xffbb9af7, 0xff7dcfff, 0xffc0caf5,
         0xff565f89, 0xffff899d, 0xffb9f27c, 0xffffc777, 0xff9ab8ff, 0xffd2b8ff, 0xffa4e3ff, 0xffe6ecff},
        {0xff161616, 0xffff6b73, 0xff73e09b, 0xffffcf6e, 0xff70b5ff, 0xffc79aff, 0xff6ae3ea, 0xffdedede,
         0xff666666, 0xffff8f95, 0xff96f0b8, 0xffffde94, 0xff94c9ff, 0xffdcbaff, 0xff95eff4, 0xffffffff},
        {0xff3b4252, 0xffbf616a, 0xffa3be8c, 0xffebcb8b, 0xff81a1c1, 0xffb48ead, 0xff88c0d0, 0xffe5e9f0,
         0xff5e6779, 0xffd0767f, 0xffb5d19e, 0xfff5d89e, 0xff95b6d6, 0xffc7a2c0, 0xff9ad1e0, 0xffeceff4},
        {0xff2a2638, 0xfff38ba8, 0xffa6e3a1, 0xfff9e2af, 0xff89b4fa, 0xffcba6f7, 0xff94e2d5, 0xffbac2de,
         0xff6c7086, 0xfff7a4bb, 0xffbdf0b9, 0xfffcebc4, 0xffa6c8ff, 0xffdcbeff, 0xffaff0e5, 0xffe6ebf8},
        {0xff2e3440, 0xffc4334b, 0xff1c7c54, 0xff9b5d00, 0xff1e5cc8, 0xff7c3aed, 0xff0d7a82, 0xff4b5565,
         0xff687487, 0xffdc4860, 0xff279466, 0xffb86f04, 0xff3371de, 0xff9152f8, 0xff16929b, 0xff161b22}
    };
    private int scheme;

    void colors(int index) {
        scheme = Math.max(0, Math.min(NAMES.length - 1, index));
        emulator.mColors.reset();
        int[] palette = ANSI[scheme];
        System.arraycopy(palette, 0, emulator.mColors.mCurrentColors, 0, palette.length);
        emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND] = PAPER[scheme];
        emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_FOREGROUND] = INK[scheme];
        emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR] = CURSORS[scheme];
    }

    String[] snapshot() {
        int start = -emulator.getScreen().getActiveTranscriptRows();
        String[] lines = new String[emulator.mRows - start];
        for (int y = start; y < emulator.mRows; y++)
            lines[y - start] = emulator.getScreen().getSelectedText(0, y, emulator.mColumns, y);
        return lines;
    }

    boolean locate(int row, String original) {
        int y = row - emulator.getScreen().getActiveTranscriptRows();
        if (y >= emulator.mRows || !original.equals(emulator.getScreen().getSelectedText(0, y, emulator.mColumns, y))) return false;
        scroll(y - topRow - emulator.mRows / 3);
        return true;
    }

    void reset() {
        emulator = new TerminalEmulator(new TerminalOutput() {
            @Override public void write(byte[] data, int offset, int count) {
                send.accept(java.util.Arrays.copyOfRange(data, offset, offset + count));
            }

            @Override public void titleChanged(String oldTitle, String newTitle) {}
            @Override public void onCopyTextToClipboard(String text) {}
            @Override public void onPasteTextFromClipboard() {}
            @Override public void onBell() {}
            @Override public void onColorsChanged() {}
        }, size.columns(), size.rows(), cellWidth(), cellHeight(), 2_000, null);
        colors(scheme);
        topRow = 0;
    }

    void resize(SshTransport.Size value) {
        if (size.equals(value)) return;
        size = value;
        emulator.resize(value.columns(), value.rows(), cellWidth(), cellHeight());
        topRow = 0;
    }

    void append(byte[] bytes) {
        emulator.append(bytes, bytes.length);
        if (topRow < 0) scroll(-emulator.getScrollCounter());
        emulator.clearScrollCounter();
    }

    void scroll(int rows) {
        topRow = Math.max(-emulator.getScreen().getActiveTranscriptRows(), Math.min(0, topRow + rows));
    }

    void bottom() { topRow = 0; }

    String visibleText() {
        return emulator.getScreen()
            .getSelectedText(0, topRow, emulator.mColumns, topRow + emulator.mRows - 1)
            .trim();
    }

    TerminalEmulator emulator() { return emulator; }

    int topRow() { return topRow; }

    private int cellWidth() { return Math.max(1, size.width() / size.columns()); }

    private int cellHeight() { return Math.max(1, size.height() / size.rows()); }
}

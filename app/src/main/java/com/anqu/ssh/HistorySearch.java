package com.anqu.ssh;

import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

final class HistorySearch {
    record Match(int row, int offset) {}

    static List<Match> matches(String[] rows, String needle, boolean exact) {
        List<Match> hits = new ArrayList<>();
        if (needle.isEmpty()) return hits;
        for (int i = 0; i < rows.length; i++) {
            String row = rows[i];
            for (int j = 0; j <= row.length() - needle.length(); j++) {
                if (row.regionMatches(!exact, j, needle, 0, needle.length())) {
                    hits.add(new Match(i, j));
                    j += needle.length() - 1;
                }
            }
        }
        return hits;
    }

    private List<Match> hits = java.util.Collections.emptyList();
    private int index;
    private String needle = "";
    private final String[] lines;
    private final TextView counter, result;
    private final Button prev, next, jump;

    HistorySearch(MainActivity a, TerminalView owner, TerminalState state) {
        lines = state.snapshot();
        LinearLayout box = a.column();
        EditText input = a.field(box, "搜索", "输入关键词", android.text.InputType.TYPE_CLASS_TEXT, "");
        ToggleControl exact = new ToggleControl(a, "区分大小写", null, false, null);
        exact.compact();
        a.add(box, exact, 6);
        LinearLayout bar = new LinearLayout(a);
        Button find = a.addTool(bar, "查找", () -> {});
        prev = a.addTool(bar, "上一处", () -> move(-1));
        next = a.addTool(bar, "下一处", () -> move(1));
        a.add(box, bar, 6);
        counter = a.text("", 13, MainActivity.MUTED, false);
        counter.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        a.add(box, counter, 8);
        result = a.text("", 13, MainActivity.TEXT, false);
        result.setTypeface(Typeface.MONOSPACE);
        result.setTextIsSelectable(true);
        result.setPadding(a.dp(12), a.dp(10), a.dp(12), a.dp(10));
        result.setBackground(a.surface(MainActivity.ELEVATED, MainActivity.BORDER, 12));
        QizhouDialog dialog = new QizhouDialog(a, "历史输出").content(box);
        jump = a.button("定位到终端", false);
        jump.setOnClickListener(v -> {
            if (hits.isEmpty() || !owner.isAttachedToWindow()) return;
            int row = hits.get(index).row();
            if (!state.locate(row, lines[row])) {
                counter.setText("历史已变化，请重新打开搜索");
                return;
            }
            owner.invalidate();
            dialog.dismiss();
        });
        a.add(box, jump, 6);
        a.add(box, result, 8);
        Runnable reset = () -> {
            hits = java.util.Collections.emptyList();
            prev.setEnabled(false);
            next.setEnabled(false);
            jump.setVisibility(android.view.View.GONE);
            counter.setText("");
            result.setText("");
        };
        reset.run();
        result.setText(String.join("\n", lines));
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { reset.run(); }
            public void afterTextChanged(android.text.Editable value) {}
        });
        exact.setOnChanged(enabled -> reset.run());
        find.setOnClickListener(v -> {
            String term = input.getText().toString();
            boolean sensitive = exact.isChecked();
            reset.run();
            if (term.isEmpty()) {
                result.setText(String.join("\n", lines));
                return;
            }
            find.setEnabled(false);
            counter.setText("正在搜索…");
            new Thread(() -> {
                List<Match> found = matches(lines, term, sensitive);
                a.runOnUiThread(() -> {
                    if (!dialog.isShowing()) return;
                    find.setEnabled(true);
                    if (!term.contentEquals(input.getText()) || sensitive != exact.isChecked()) return;
                    hits = found;
                    needle = term;
                    index = 0;
                    prev.setEnabled(hits.size() > 1);
                    next.setEnabled(hits.size() > 1);
                    if (hits.isEmpty()) counter.setText("未找到匹配内容");
                    else {
                        jump.setVisibility(android.view.View.VISIBLE);
                        move(0);
                    }
                });
            }, "terminal-search").start();
        });
        dialog.keepOpen("清空", () -> { input.setText(""); result.setText(String.join("\n", lines)); }).action("关闭", false, null);
        dialog.show();
    }

    private void move(int delta) {
        if (hits.isEmpty()) return;
        index = Math.floorMod(index + delta, hits.size());
        Match hit = hits.get(index);
        counter.setText((index + 1) + " / " + hits.size());
        StringBuilder context = new StringBuilder();
        int offset = hit.offset();
        for (int i = Math.max(0, hit.row() - 2); i <= Math.min(lines.length - 1, hit.row() + 2); i++) {
            if (i == hit.row()) offset += context.length();
            context.append(lines[i]).append('\n');
        }
        SpannableString shown = new SpannableString(context);
        shown.setSpan(new BackgroundColorSpan(MainActivity.ACCENT), offset, offset + needle.length(), 33);
        shown.setSpan(new ForegroundColorSpan(MainActivity.BG), offset, offset + needle.length(), 33);
        result.setText(shown);
    }
}

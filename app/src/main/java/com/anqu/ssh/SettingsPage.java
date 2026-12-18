package com.anqu.ssh;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

final class SettingsPage {
    private static final String REPOSITORY = "https://github.com/nailao11/qizhou";

    private final MainActivity activity;
    private final AppPreferences preferences;
    private final LinearLayout page;

    SettingsPage(MainActivity activity, AppPreferences preferences, LinearLayout page,
                 Runnable back, Runnable background) {
        this.activity = activity;
        this.preferences = preferences;
        this.page = page;
        this.leave = back;
        this.background = background;
        home();
    }

    private final Runnable leave, background;
    private boolean nested;
    private String route = "";
    boolean isAbout() { return route.equals("关于栖舟"); }
    String route() { return route; }
    void restore(String name) {
        switch (name) {
            case "关于栖舟" -> about();
            case "终端设置" -> terminal();
            case "界面主题" -> appearance();
            case "安全与数据" -> security();
            case "文件管理" -> files();
            case "连接设置" -> connections();
            case "系统设置" -> system();
        }
    }
    private TextView preview;

    boolean back() {
        if (!nested) return false;
        home();
        return true;
    }

    private void start(String title, boolean child) {
        if (isAbout()) activity.leaveAbout();
        route = title;
        nested = child;
        page.removeAllViews();
        activity.pageHeader(page, title, leave);
        page.post(() -> {
            if (page.getParent() instanceof android.widget.ScrollView scroll) scroll.scrollTo(0, 0);
        });
    }

    private void home() {
        start("应用设置", false);
        LinearLayout tools = section("外观与操作");
        entry(tools, UiIcon.Kind.SCREEN, "界面主题", MainActivity.PALETTES[activity.palette()], this::appearance);
        entry(tools, UiIcon.Kind.TERMINAL, "终端设置", preferences.terminalSize() + " sp", this::terminal);
        entry(tools, UiIcon.Kind.FOLDER, "文件管理", preferences.fileOrder().label, this::files);
        LinearLayout network = section("连接与系统");
        entry(network, UiIcon.Kind.LINK, "连接设置", "默认参数", this::connections);
        entry(network, UiIcon.Kind.BELL, "系统设置", "后台与通知", this::system);
        entry(network, UiIcon.Kind.SERVER, "安全与数据", "指纹与备份", this::security);
        entry(section("应用"), UiIcon.Kind.INFO, "关于栖舟", "v" + version(), this::about);
    }

    private void entry(LinearLayout group, UiIcon.Kind kind, String title, String detail, Runnable open) {
        row(group, title, () -> detail, refresh -> open.run());
        LinearLayout line = (LinearLayout) group.getChildAt(group.getChildCount() - 1);
        android.widget.ImageView icon = new android.widget.ImageView(activity);
        icon.setImageDrawable(new UiIcon(kind, MainActivity.ACCENT));
        LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(activity.dp(19), activity.dp(19));
        box.setMarginEnd(activity.dp(12));
        line.addView(icon, 0, box);
    }

    private void appearance() {
        start("界面主题", true);
        LinearLayout body = section("配色");
        for (int i = 0; i < MainActivity.PALETTES.length; i++) {
            int index = i;
            boolean selected = index == activity.palette();
            row(body, MainActivity.PALETTES[i], () -> selected ? "当前" : "", refresh -> {
                if (!selected) {
                    activity.setPalette(index);
                    appearance();
                }
            });
            LinearLayout item = (LinearLayout) body.getChildAt(body.getChildCount() - 1);
            android.view.View dot = new android.view.View(activity);
            dot.setBackground(activity.surface(MainActivity.HUES[i], MainActivity.HUES[i], 9));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(activity.dp(14), activity.dp(14));
            size.setMarginEnd(activity.dp(14));
            item.addView(dot, 0, size);
            item.removeViewAt(item.getChildCount() - 1);
            item.setSelected(selected);
        }
    }

    void terminal() {
        start("终端设置", true);
        preview = activity.text("user@server:~$ pwd\n/home/user\nuser@server:~$ ▌", preferences.terminalSize(), TerminalState.INK[preferences.scheme()], false);
        preview.setTypeface(Typeface.MONOSPACE);
        int gap = activity.dp(16);
        preview.setPadding(gap, gap, gap, gap);
        preview.setBackground(activity.surface(TerminalState.PAPER[preferences.scheme()], MainActivity.BORDER, 14));
        activity.add(page, preview, 16);
        LinearLayout terminal = section("终端");
        row(terminal, "终端配色", () -> TerminalState.NAMES[preferences.scheme()], refresh -> {
            QizhouDialog picker = new QizhouDialog(activity, "终端配色");
            for (int i = 0; i < TerminalState.NAMES.length; i++) {
                int index = i;
                picker.option(TerminalState.NAMES[i], index == preferences.scheme() ? UiIcon.Kind.CHECK : null,
                    () -> { preferences.scheme(index); terminal(); });
            }
            picker.action("取消", false, null).show();
        });
        row(terminal, "终端字号", () -> preferences.terminalSize() + " sp", this::chooseSize);
        toggle(terminal, "显示快捷键栏", "隐藏时仍可从「按键」打开快捷键。", preferences.shortcutBar(),
            preferences::shortcutBar);
        toggle(terminal, "保持亮屏", "仅在显示终端时生效", preferences.enabled("awake"), v -> preferences.enable("awake", v));
        toggle(terminal, "粘贴前确认", "多行内容始终确认", preferences.enabled("confirm_paste"), v -> preferences.enable("confirm_paste", v));
    }

    private void files() {
        start("文件管理", true);
        LinearLayout files = section("文件管理");
        row(files, "文件排序", () -> preferences.fileOrder().label, this::chooseOrder);
        toggle(files, "显示隐藏文件", "显示名称以点开头的文件和文件夹", !preferences.enabled("hide_dot"),
            enabled -> preferences.enable("hide_dot", !enabled));
        toggle(files, "返回上级目录", "关闭后返回键直接退出文件管理", !preferences.enabled("back_exit"),
            enabled -> preferences.enable("back_exit", !enabled));
    }

    private void connections() {
        start("连接设置", true);
        LinearLayout connections = section("新服务器默认设置");
        row(connections, "SSH 心跳间隔", () -> preferences.defaultHeartbeat() + " 秒", this::chooseHeartbeat);
        toggle(connections, "加密保存登录凭据", "可在添加服务器时单独修改。", preferences.rememberDefault(),
            preferences::rememberDefault);
    }

    private void security() {
        start("安全与数据", true);
        LinearLayout guard = section("隐私");
        toggle(guard, "屏幕保护", "限制截屏与最近任务预览", preferences.enabled("secure"), enabled -> {
            preferences.enable("secure", enabled);
            activity.privacy();
        });
        row(guard, "已信任的主机", null, refresh -> trusted());
        LinearLayout backup = section("迁移");
        row(backup, "导出连接配置", null, refresh ->
            new QizhouDialog(activity, "导出明文配置？")
                .message("包含名称、分组、收藏、地址、用户名和连接参数。请妥善保管文件。密码、私钥与信任记录不会导出。")
                .action("取消", false, null).action("导出", true, () -> ConfigTransfer.pick(activity, true)).show());
        row(backup, "导入连接配置", null, refresh -> ConfigTransfer.pick(activity, false));
        note(backup, "仅导入栖舟 JSON 文件，最多 500 条、1 MB。");
    }

    private void trusted() {
        var pins = activity.getSharedPreferences("host_keys", 0);
        QizhouDialog dialog = new QizhouDialog(activity, "已信任的主机");
        var hosts = new java.util.TreeSet<>(pins.getAll().keySet());
        if (hosts.isEmpty()) dialog.message("暂无已信任的主机");
        for (String host : hosts) {
            String fingerprint = pins.getString(host, "");
            dialog.option(host, UiIcon.Kind.SERVER, () ->
                new QizhouDialog(activity, host).message(fingerprint + "\n\n移除后需重新核对指纹。请先通过可信渠道确认主机密钥变更。")
                    .action("保留", false, null).destructive("移除信任", () -> {
                        if (fingerprint.equals(pins.getString(host, ""))) pins.edit().remove(host).apply();
                        trusted();
                    }).show());
        }
        dialog.action("关闭", false, null).show();
    }

    private void system() {
        start("系统设置", true);
        LinearLayout system = section("系统");
        toggle(system, "启动时检查更新", "仅发现新版时提醒",
            activity.getSharedPreferences("updates", 0).getBoolean("auto", true),
            enabled -> activity.getSharedPreferences("updates", 0).edit().putBoolean("auto", enabled).apply());
        row(system, "后台联网", null, refresh -> background.run());
        row(system, "通知设置", null, refresh -> activity.startActivity(
            new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName())));
    }

    private void about() {
        start("关于栖舟", true);
        android.widget.ImageView mark = new android.widget.ImageView(activity);
        mark.setImageResource(R.drawable.qizhou_sail);
        LinearLayout.LayoutParams logo = new LinearLayout.LayoutParams(activity.dp(54), activity.dp(54));
        logo.gravity = Gravity.CENTER_HORIZONTAL;
        logo.topMargin = activity.dp(24);
        page.addView(mark, logo);
        centered("栖舟", 24, MainActivity.TEXT, 10);
        centered("Android SSH 客户端   ·   v" + version(), 13, MainActivity.MUTED, 5);
        android.widget.Button check = activity.button("检查更新", true);
        check.setOnClickListener(v -> activity.checkUpdates(true));
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-2, -2);
        place.gravity = Gravity.CENTER_HORIZONTAL;
        place.topMargin = activity.dp(22);
        check.setPadding(activity.dp(34), 0, activity.dp(34), 0);
        page.addView(check, place);
        TextView status = centered("", 13, MainActivity.MUTED, 10);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);

        activity.bindUpdateStatus(status);

        LinearLayout links = section("项目");
        ((LinearLayout.LayoutParams) links.getLayoutParams()).topMargin = activity.dp(26);
        entry(links, UiIcon.Kind.LOG, "版本记录", "", () -> visit("/releases"));
        entry(links, UiIcon.Kind.EDIT, "反馈问题", "", () -> visit("/issues/new"));
        entry(links, UiIcon.Kind.CODE, "源代码", "GitHub", () -> visit(""));
        entry(links, UiIcon.Kind.FILE, "开源许可", "GPL v3", () -> visit("/blob/main/LICENSE"));
    }

    private void visit(String path) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPOSITORY + path)));
        } catch (android.content.ActivityNotFoundException unavailable) {
            android.widget.Toast.makeText(activity, "未找到浏览器", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private TextView centered(String title, int size, int color, int margin) {
        TextView text = activity.text(title, size, color, size > 18);
        text.setGravity(Gravity.CENTER);
        activity.add(page, text, margin);
        return text;
    }

    private LinearLayout section(String title) {
        TextView heading = activity.text(title, 13, MainActivity.MUTED, false);
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        if (!nested || title.equals("新服务器默认设置")) activity.add(page, heading, 19);
        LinearLayout body = activity.column();
        body.setPadding(0, 0, 0, 0);
        body.setBackground(activity.surface(MainActivity.PANEL, MainActivity.PANEL, 18));
        body.setClipToOutline(true);
        activity.add(page, body, 9);
        return body;
    }

    private void row(LinearLayout parent, String title, TextValue value, RowAction action) {
        LinearLayout row = new LinearLayout(activity);
        row.setMinimumHeight(activity.dp(56));
        row.setPadding(activity.dp(16), activity.dp(8), activity.dp(14), activity.dp(8));
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = activity.text(title, 15, MainActivity.TEXT, false);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        TextView detail = activity.text(value == null ? "" : value.get(), 14, MainActivity.MUTED, false);
        detail.setMaxEms(7);
        detail.setGravity(Gravity.END);
        detail.setTextSize(13);
        row.addView(detail);
        if (action != null) {
            row.setBackground(activity.feedback(0));
            row.setFocusable(true);
            row.setOnClickListener(view -> action.run(() -> {
                if (value != null) detail.setText(value.get());
            }));
            android.widget.ImageView arrow = new android.widget.ImageView(activity);
            arrow.setImageDrawable(new UiIcon(UiIcon.Kind.FORWARD, MainActivity.MUTED));
            LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(activity.dp(17), activity.dp(17));
            space.setMarginStart(activity.dp(7));
            row.addView(arrow, space);
        }
        if (parent.getChildCount() > 0) {
            android.view.View divider = new android.view.View(activity);
            divider.setBackgroundColor(MainActivity.BORDER);
            LinearLayout.LayoutParams rule = new LinearLayout.LayoutParams(-1, 1);
            rule.setMargins(activity.dp(nested ? 16 : 47), 0, activity.dp(16), 0);
            parent.addView(divider, rule);
        }
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void toggle(LinearLayout parent, String title, String subtitle, boolean checked, ToggleAction action) {
        Switch control = new Switch(activity);
        control.setText(title);
        control.setPadding(activity.dp(16), 0, activity.dp(16), 0);
        control.setBackground(activity.feedback(0));
        control.setTextColor(MainActivity.TEXT);
        control.setTextSize(15);
        control.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
        android.content.res.ColorStateList tint = new android.content.res.ColorStateList(
            new int[][]{{android.R.attr.state_checked}, {}}, new int[]{MainActivity.ACCENT, MainActivity.MUTED});
        control.setThumbTintList(tint);
        control.setTrackTintList(tint.withAlpha(90));
        control.setMinimumHeight(activity.dp(50));
        control.setChecked(checked);
        control.setOnCheckedChangeListener((button, enabled) -> action.run(enabled));
        activity.add(parent, control, 1);
        note(parent, subtitle);
    }

    private void note(LinearLayout parent, String content) {
        TextView note = activity.text(content, 12, MainActivity.MUTED, false);
        note.setPadding(activity.dp(16), 0, activity.dp(16), activity.dp(14));
        activity.add(parent, note, 0);
    }

    private void chooseSize(Runnable refresh) {
        QizhouDialog dialog = new QizhouDialog(activity, "终端字号");
        LinearLayout box = activity.column();
        TextView sample = activity.text("", 13, MainActivity.TEXT, false);
        sample.setTypeface(Typeface.MONOSPACE);
        sample.setMinHeight(activity.dp(64));
        sample.setGravity(Gravity.CENTER);
        android.widget.SeekBar slider = new android.widget.SeekBar(activity);
        slider.setContentDescription("终端字号");
        slider.setMin(10);
        slider.setMax(28);
        slider.setThumbTintList(android.content.res.ColorStateList.valueOf(MainActivity.ACCENT));
        slider.setProgressTintList(android.content.res.ColorStateList.valueOf(MainActivity.ACCENT));
        slider.setMinimumHeight(activity.dp(48));
        slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar bar, int value, boolean user) {
                sample.setText("$ ls    " + value + " sp");
                sample.setTextSize(value);
            }
            public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            public void onStopTrackingTouch(android.widget.SeekBar bar) {}
        });
        slider.setProgress(preferences.terminalSize());
        sample.setText("$ ls    " + slider.getProgress() + " sp");
        sample.setTextSize(slider.getProgress());
        activity.add(box, sample, 0);
        activity.add(box, slider, 4);
        LinearLayout step = new LinearLayout(activity);
        activity.addTool(step, "减小", () -> slider.incrementProgressBy(-1));
        activity.addTool(step, "默认", () -> slider.setProgress(13));
        activity.addTool(step, "增大", () -> slider.incrementProgressBy(1));
        activity.add(box, step, 6);
        dialog.content(box).action("取消", false, null).action("应用", true, () -> {
            preferences.terminalSize(slider.getProgress());
            preview.setTextSize(slider.getProgress());
            refresh.run();
        }).show();
    }

    private void chooseHeartbeat(Runnable refresh) {
        QizhouDialog dialog = new QizhouDialog(activity, "SSH 心跳间隔");
        for (int value : AppPreferences.HEARTBEATS) {
            dialog.option(value + " 秒", value == preferences.defaultHeartbeat() ? UiIcon.Kind.CHECK : null, () -> {
                preferences.defaultHeartbeat(value);
                refresh.run();
            });
        }
        dialog.action("取消", false, null).show();
    }

    private void chooseOrder(Runnable refresh) {
        QizhouDialog dialog = new QizhouDialog(activity, "文件排序");
        for (AppPreferences.FileOrder order : AppPreferences.FileOrder.values()) {
            dialog.option(order.label, order == preferences.fileOrder() ? UiIcon.Kind.CHECK : null, () -> {
                preferences.fileOrder(order);
                refresh.run();
            });
        }
        dialog.action("取消", false, null).show();
    }

    private String version() {
        try {
            return activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException unavailable) {
            return "";
        }
    }

    private interface TextValue { String get(); }
    private interface RowAction { void run(Runnable refresh); }
    private interface ToggleAction { void run(boolean enabled); }
}

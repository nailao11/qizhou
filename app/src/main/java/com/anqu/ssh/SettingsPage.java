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
    private TextView preview;

    boolean back() {
        if (!nested) return false;
        home();
        return true;
    }

    private void start(String title, boolean child) {
        nested = child;
        page.removeAllViews();
        activity.pageHeader(page, title, leave);
        page.post(() -> {
            if (page.getParent() instanceof android.widget.ScrollView scroll) scroll.scrollTo(0, 0);
        });
    }

    private void home() {
        start("应用设置", false);
        LinearLayout tools = section("使用体验");
        entry(tools, UiIcon.Kind.TERMINAL, "终端设置", preferences.terminalSize() + " sp", this::terminal);
        entry(tools, UiIcon.Kind.FOLDER, "文件管理", preferences.fileOrder().label, this::files);
        LinearLayout network = section("连接与系统");
        entry(network, UiIcon.Kind.LINK, "连接设置", "新服务器默认值", this::connections);
        entry(network, UiIcon.Kind.BELL, "系统设置", "后台与通知", this::system);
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

    private void terminal() {
        start("终端设置", true);
        preview = activity.text("user@server:~$ pwd\n/home/user\nuser@server:~$ ▌", preferences.terminalSize(), 0xffa9e8d2, false);
        preview.setTypeface(Typeface.MONOSPACE);
        int gap = activity.dp(16);
        preview.setPadding(gap, gap, gap, gap);
        preview.setBackground(activity.surface(0xff080c11, MainActivity.BORDER, 14));
        activity.add(page, preview, 16);
        LinearLayout terminal = section("终端");
        row(terminal, "终端字号", () -> preferences.terminalSize() + " sp", this::chooseSize);
        toggle(terminal, "显示快捷键栏", "隐藏时仍可从「按键」打开快捷键。", preferences.shortcutBar(),
            preferences::shortcutBar);
    }

    private void files() {
        start("文件管理", true);
        LinearLayout files = section("文件管理");
        row(files, "文件排序", () -> preferences.fileOrder().label, this::chooseOrder);
        note(files, "文件夹始终排在文件前面。");
    }

    private void connections() {
        start("连接设置", true);
        LinearLayout connections = section("新服务器默认设置");
        row(connections, "SSH 心跳间隔", () -> preferences.defaultHeartbeat() + " 秒", this::chooseHeartbeat);
        toggle(connections, "加密保存登录凭据", "可在添加服务器时单独修改。", preferences.rememberDefault(),
            preferences::rememberDefault);
    }

    private void system() {
        start("系统设置", true);
        LinearLayout system = section("系统");
        row(system, "后台联网", null, refresh -> background.run());
        row(system, "通知设置", null, refresh -> activity.startActivity(
            new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName())));
    }

    private void about() {
        start("关于栖舟", true);
        android.widget.ImageView mark = new android.widget.ImageView(activity);
        mark.setImageResource(R.drawable.qizhou_sail);
        LinearLayout.LayoutParams logo = new LinearLayout.LayoutParams(activity.dp(60), activity.dp(60));
        logo.gravity = Gravity.CENTER_HORIZONTAL;
        logo.topMargin = activity.dp(24);
        page.addView(mark, logo);
        LinearLayout about = section("关于栖舟");
        TextView versionBadge = activity.text("栖舟  ·  v" + version(), 18, MainActivity.ACCENT, true);
        versionBadge.setPadding(activity.dp(12), activity.dp(12), activity.dp(12), activity.dp(12));
        versionBadge.setBackground(activity.surface(0xff142737, MainActivity.BORDER, 12));
        activity.add(about, versionBadge, 10);
        row(about, "检查更新", null, refresh -> activity.checkUpdates(true));
        TextView status = activity.text("", 13, MainActivity.MUTED, false);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(0, 0, 0, activity.dp(12));
        activity.bindUpdateStatus(status);
        activity.add(about, status, 0);
        row(about, "源代码与许可证", null,
            refresh -> activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPOSITORY))));

    }

    private LinearLayout section(String title) {
        TextView heading = activity.text(title, 14, MainActivity.ACCENT, true);
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        if (!nested || title.equals("新服务器默认设置")) activity.add(page, heading, 19);
        LinearLayout body = activity.column();
        body.setPadding(activity.dp(13), activity.dp(4), activity.dp(13), activity.dp(5));
        body.setBackground(activity.surface(MainActivity.PANEL, MainActivity.BORDER, 17));
        activity.add(page, body, 7);
        return body;
    }

    private void row(LinearLayout parent, String title, TextValue value, RowAction action) {
        LinearLayout row = new LinearLayout(activity);
        row.setMinimumHeight(activity.dp(54));
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = activity.text(title, 15, MainActivity.TEXT, true);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        TextView detail = activity.text(value == null ? "" : value.get(), 14, MainActivity.MUTED, false);
        detail.setMaxEms(6);
        detail.setGravity(Gravity.END);
        if (value != null) detail.setTextColor(MainActivity.ACCENT);
        row.addView(detail);
        if (action != null) {
            activity.applySelectableBackground(row);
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
        if (parent.getChildCount() > 0 && !"检查更新".equals(title)) {
            android.view.View divider = new android.view.View(activity);
            divider.setBackgroundColor(MainActivity.BORDER);
            parent.addView(divider, new LinearLayout.LayoutParams(-1, 1));
        }
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void toggle(LinearLayout parent, String title, String subtitle, boolean checked, ToggleAction action) {
        Switch control = new Switch(activity);
        control.setText(title);
        control.setTextColor(MainActivity.TEXT);
        control.setTextSize(15);
        control.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        control.setMinimumHeight(activity.dp(52));
        control.setChecked(checked);
        control.setOnCheckedChangeListener((button, enabled) -> action.run(enabled));
        activity.add(parent, control, 1);
        note(parent, subtitle);
    }

    private void note(LinearLayout parent, String content) {
        TextView note = activity.text(content, 12, MainActivity.MUTED, false);
        note.setPadding(0, 0, 0, activity.dp(7));
        activity.add(parent, note, 0);
    }

    private void chooseSize(Runnable refresh) {
        QizhouDialog dialog = new QizhouDialog(activity, "终端字号");
        for (int size : AppPreferences.TERMINAL_SIZES) {
            dialog.option(size + " sp", size == preferences.terminalSize() ? UiIcon.Kind.CHECK : null, () -> {
                preferences.terminalSize(size);
                preview.setTextSize(size);
                refresh.run();
            });
        }
        dialog.action("取消", false, null).show();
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

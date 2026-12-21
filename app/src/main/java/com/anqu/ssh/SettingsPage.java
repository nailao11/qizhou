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
        int offset = title.equals(route) && page.getParent() instanceof android.widget.ScrollView host ? host.getScrollY() : 0;
        if (isAbout()) activity.leaveAbout();
        route = title;
        nested = child;
        page.removeAllViews();
        activity.navigation(child ? -1 : 2);
        if (child) activity.pageHeader(page, title, leave);
        else activity.add(page,activity.text("设置",20,MainActivity.TEXT,true),8);
        page.post(() -> {
            if (page.getParent() instanceof android.widget.ScrollView scroll) scroll.scrollTo(0, offset);
        });
    }

    private void home() {
        start("应用设置", false);
        LinearLayout tools = section("外观");
        entry(tools, UiIcon.Kind.PALETTE, "界面主题", MainActivity.PALETTES[activity.palette()], this::appearance);
        shortcuts("终端设置",UiIcon.Kind.CONSOLE,this::terminal,"会话管理",UiIcon.Kind.LINK,activity::showSessions);
        shortcuts("安全与数据",UiIcon.Kind.SHIELD,this::security,"连接设置",UiIcon.Kind.LINK,this::connections);
        LinearLayout system = section("应用");
        entry(system, UiIcon.Kind.FOLDER, "文件管理", preferences.fileOrder().label, this::files);
        entry(system, UiIcon.Kind.BELL, "系统设置", "后台与通知", this::system);
        entry(system, UiIcon.Kind.INFO, "关于栖舟", "v" + version(), this::about);
    }

    private void shortcuts(String left, UiIcon.Kind a, Runnable first, String right, UiIcon.Kind b, Runnable second) {
        LinearLayout strip = new LinearLayout(activity);
        for (int i=0;i<2;i++) {
            LinearLayout item = activity.shortcut(i==0?left:right,i==0?a:b,MainActivity.TEXT,i==0?first:second);
            ((TextView) item.getChildAt(1)).setTextSize(14);
            item.setMinimumHeight(activity.dp(74));
            item.setBackground(activity.panel());
            item.setForeground(activity.feedback(MainActivity.CARD));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0,-2,1);
            if (i==1) size.setMarginStart(activity.dp(10));
            strip.addView(item,size);
        }
        activity.add(page,strip,10);
    }

    private void entry(LinearLayout group, UiIcon.Kind kind, String title, String detail, Runnable open) {
        row(group, title, () -> detail, refresh -> open.run());
        LinearLayout line = (LinearLayout) group.getChildAt(group.getChildCount() - 1);
        android.widget.ImageView icon = new android.widget.ImageView(activity);
        icon.setImageDrawable(new UiIcon(kind, MainActivity.TEXT));
        LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(activity.dp(19), activity.dp(19));
        box.setMarginEnd(activity.dp(12));
        line.addView(icon, 0, box);
        if (nested) ((android.widget.ImageView) line.getChildAt(line.getChildCount() - 1))
            .setImageDrawable(new UiIcon(UiIcon.Kind.EXTERNAL, MainActivity.MUTED));
    }

    private void appearance() {
        start("界面主题", true);
        LinearLayout body = section("配色");
        for (int i = 0; i < MainActivity.PALETTES.length; i++) {
            int index = i;
            boolean selected = index == activity.palette();
            row(body, MainActivity.PALETTES[i], null, refresh -> {
                if (!selected) {
                    activity.setPalette(index);
                    appearance();
                }
            });
            LinearLayout item = (LinearLayout) body.getChildAt(body.getChildCount() - 1);
            LinearLayout swatch = activity.column();
            int base = new int[]{0xff222b38, 0xff1b302e, 0xff000000, 0xfff3f5fa, MainActivity.PANEL}[i];
            swatch.setBackground(activity.surface(base, MainActivity.BORDER, 7));
            swatch.setPadding(activity.dp(6), activity.dp(6), activity.dp(6), activity.dp(6));
            for (int width : new int[]{20, 12}) {
                android.view.View bar = new android.view.View(activity);
                bar.setBackground(activity.surface(i == 4 ? MainActivity.MUTED : MainActivity.HUES[i], 0, 2));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(activity.dp(width), activity.dp(3));
                if (width == 12) p.topMargin = activity.dp(4);
                swatch.addView(bar, p);
            }
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(activity.dp(32), activity.dp(22));
            size.setMarginEnd(activity.dp(12));
            item.addView(swatch, 0, size);
            item.removeViewAt(item.getChildCount() - 1);
            if (selected) {
                item.setBackground(activity.surface(MainActivity.tone(MainActivity.ACCENT), MainActivity.ACCENT, 10));
                item.setForeground(activity.feedback(10));
                LinearLayout.LayoutParams bounds = (LinearLayout.LayoutParams) item.getLayoutParams();
                bounds.setMargins(activity.dp(5),activity.dp(4),activity.dp(5),activity.dp(4));
                item.setPaddingRelative(activity.dp(11),activity.dp(8),activity.dp(9),activity.dp(8));
                android.widget.ImageView check = new android.widget.ImageView(activity);
                check.setImageDrawable(new UiIcon(UiIcon.Kind.CHECK, MainActivity.ACCENT));
                item.addView(check, new LinearLayout.LayoutParams(activity.dp(20), activity.dp(20)));
            }
            item.setSelected(selected);
        }
        var prefs = activity.getSharedPreferences("appearance",0);
        LinearLayout colors = section("主题色");
        LinearLayout strip = new LinearLayout(activity);
        int[] tones = MainActivity.PANEL == -1 ? MainActivity.LIGHT_ACCENTS : MainActivity.DARK_ACCENTS;
        String[] names = {"蓝","青","绿","紫","橙","粉"};
        for (int i=0;i<tones.length;i++) {
            int choice = i;
            android.widget.FrameLayout target = new android.widget.FrameLayout(activity);
            boolean active = prefs.getInt("accent",-1)==i;
            android.widget.ImageView dot = new android.widget.ImageView(activity);
            if (active) dot.setImageDrawable(new UiIcon(UiIcon.Kind.CHECK, MainActivity.PANEL));
            dot.setPadding(activity.dp(6), activity.dp(6), activity.dp(6), activity.dp(6));
            target.setFocusable(true);
            dot.setBackground(activity.surface(tones[i],0,18));
            target.addView(dot,new android.widget.FrameLayout.LayoutParams(activity.dp(32),activity.dp(32),Gravity.CENTER));
            target.setContentDescription(names[i]+"色");
            target.setSelected(active);
            target.setBackground(activity.feedback(12));
            target.setOnClickListener(v -> {
                prefs.edit().putInt("accent",choice).apply();
                activity.setPalette(activity.palette());
                appearance();
            });
            strip.addView(target,new LinearLayout.LayoutParams(0,activity.dp(52),1));
        }
        colors.addView(strip);
        row(colors,"恢复主题默认色",null,refresh -> {
            prefs.edit().remove("accent").apply();
            activity.setPalette(activity.palette());
            appearance();
        });
        toggle(section("首页布局"),"双列卡片","关闭后使用单列列表",prefs.getBoolean("grid",true),
            enabled -> prefs.edit().putBoolean("grid",enabled).apply());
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
        LinearLayout brand = activity.column();
        brand.setBackground(activity.panel());
        int inset = activity.dp(16);
        brand.setPadding(inset, inset, inset, inset);
        LinearLayout identity = new LinearLayout(activity);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.addView(mark, new LinearLayout.LayoutParams(activity.dp(46), activity.dp(46)));
        LinearLayout caption = activity.column();
        caption.setPadding(inset, 0, 0, 0);
        activity.add(caption, activity.text("栖舟", 20, MainActivity.TEXT, true), 0);
        activity.add(caption, activity.text("Android SSH 客户端 · v" + version(), 13, MainActivity.MUTED, false), 3);
        identity.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
        activity.add(brand, identity, 0);
        activity.add(page, brand, 12);
        LinearLayout check = new LinearLayout(activity);
        check.setBackground(activity.panel());
        check.setForeground(activity.feedback(MainActivity.CARD));
        check.setPadding(inset,0,inset,0);
        check.setGravity(Gravity.CENTER_VERTICAL);
        check.setMinimumHeight(activity.dp(56));
        check.addView(activity.text("检查更新",15,MainActivity.TEXT,false),new LinearLayout.LayoutParams(0,-2,1));
        TextView status = activity.text("",13,MainActivity.ACCENT,false);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setGravity(Gravity.END);
        status.setSingleLine();
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        check.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        check.setOnClickListener(v -> activity.checkUpdates(true));
        activity.add(page,check,14);
        activity.bindUpdateStatus(status);

        LinearLayout links = section("项目与支持");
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
        heading.setPadding(activity.dp(4), 0, 0, 0);
        activity.add(page, heading, 14);
        LinearLayout body = activity.column();
        body.setPadding(0, 0, 0, 0);
        body.setBackground(activity.panel());
        body.setClipToOutline(true);
        activity.add(page, body, 7);
        return body;
    }

    private void row(LinearLayout parent, String title, TextValue value, RowAction action) {
        LinearLayout row = new LinearLayout(activity);
        row.setMinimumHeight(activity.dp(54));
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
        divider(parent);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void divider(LinearLayout parent) {
        if (parent.getChildCount() > 0) {
            android.view.View divider = new android.view.View(activity);
            divider.setBackgroundColor(MainActivity.BORDER);
            LinearLayout.LayoutParams rule = new LinearLayout.LayoutParams(-1, 1);
            rule.setMargins(activity.dp(nested ? 16 : 47), 0, activity.dp(16), 0);
            parent.addView(divider, rule);
        }
    }

    private void toggle(LinearLayout parent, String title, String subtitle, boolean checked, ToggleAction action) {
        Switch control = new Switch(activity);
        divider(parent);
        android.text.SpannableString copy = new android.text.SpannableString(title + "\n" + subtitle);
        int start = title.length() + 1;
        copy.setSpan(new android.text.style.RelativeSizeSpan(.83f), start, copy.length(), 0);
        copy.setSpan(new android.text.style.ForegroundColorSpan(MainActivity.MUTED), start, copy.length(), 0);
        control.setText(copy);
        control.setLineSpacing(activity.dp(3), 1f);
        control.setSwitchPadding(activity.dp(12));
        control.setPadding(activity.dp(16), activity.dp(12), activity.dp(16), activity.dp(12));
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

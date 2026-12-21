package com.anqu.ssh;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.IDN;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

import com.anqu.ssh.ServerProfiles.Credentials;
import com.anqu.ssh.ServerProfiles.Profile;
import com.anqu.ssh.ServerProfiles.Protocol;

public final class MainActivity extends Activity {
    private static final int KEY_PICKER = 101;
    private static final int NOTIFICATION_PERMISSION = 102;
    private static final int MAX_KEY_BYTES = 131_072;
    static int BG = 0xff0b0f16;
    static int PANEL = 0xff151c26;
    static int ELEVATED = 0xff1e2736;
    static int BORDER = 0xff283446;
    static int TEXT = 0xfff0f4fa;
    static int MUTED = 0xff8f9fb5;
    static int ACCENT = 0xff82dafa;
    static int DANGER = 0xffff9e94;
    static int SUCCESS = 0xff65dda8;
    private static int AMBER = 0xffffcd7a;
    private static final int[] HEARTBEATS = AppPreferences.HEARTBEATS;
    private final Runnable observer = this::refresh;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((SshService.LocalBinder) binder).service();
            service.setActivityVisible(visible);
            if (resumeTerminal && service.active() && filePage == null && !editing && !details && !showingSettings) showTerminal();
            resumeTerminal = true;
            service.observe(observer);
            refreshHomeResume();
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            service = null;
            if (showingTerminal) showHome();
            else refreshHomeResume();
        }
    };

    private SshService service;
    private boolean bound;
    private boolean resumed;
    private final ReleaseUpdates updates = new ReleaseUpdates(this);

    void leaveAbout() { updates.detach(); }
    void bindUpdateStatus(TextView view) { updates.bind(view); }

    void checkUpdates(boolean manual) { updates.check(manual); }

    boolean canShowManualUpdate() {
        return resumed && showingSettings && settingsPage != null && settingsPage.isAbout() && !isFinishing() && !isDestroyed() && root.hasWindowFocus();
    }

    boolean canShowUpdate() {
        return resumed && !isFinishing() && !isDestroyed() && fingerprintDialog == null
            && !showingTerminal && !showingSettings && !editing && !details && filePage == null
            && root != null && root.hasWindowFocus();
    }

    private boolean visible;
    private boolean showingTerminal;
    private boolean showingSettings;
    private boolean settingsFromTerminal;
    private LinearLayout root;
    private SharedPreferences settings;
    private AppPreferences preferences;
    private ServerProfiles profiles;
    private Profile editingProfile;
    private boolean editing;
    private boolean removedKey;
    private FilePage filePage;
    private boolean returnToTerminal;
    private EditText displayName;
    private EditText group;
    private String filter = "";
    private String activeChip = "";
    private boolean details;
    private String detailId, restoredDirectory;
    private boolean editorFiles;
    private boolean editorFromTerminal;
    private String editorFromDetail;
    private String filesFromDetail;
    private int restoredProtocol = -1;
    private boolean resumeTerminal = true;

    private String groupOf(Profile profile) {
        return profile == null ? "" : getSharedPreferences("groups", MODE_PRIVATE).getString(profile.id(), "");
    }
    private int selectedProtocolIndex;
    private boolean useKeyAuth;
    private Runnable refreshProtocolUi;
    private Runnable refreshAuthUi;
    private ToggleControl remember;
    private EditText host;
    private EditText port;
    private EditText user;
    private EditText secret;
    private ToggleControl tmux;
    private Spinner heartbeat;
    private Button keyButton;
    private TextView formMessage;
    private SshService.Status lastStatus;
    private TextView statusTitle;
    private TextView statusDetail;
    private View statusDot;
    private View jumpBottom;
    private Button terminalAction;
    private ImageButton pasteButton;
    private TerminalView terminalView;

    private LinearLayout dock, sessionList;
    private String sessionStamp;
    private final Runnable sessionClock = new Runnable() {
        @Override public void run() {
            if (!sessionTab || !visible) return;
            renderSessions();
            root.postDelayed(this, 30000);
        }
    };
    private boolean sessionTab;
    private TextView recentTitle;
    private TextView recentSub;
    private LinearLayout recentCard, searchBar;

    LinearLayout shortcut(String label, UiIcon.Kind glyph, int color, Runnable run) {
        LinearLayout group = column();
        group.setGravity(Gravity.CENTER);
        group.setMinimumHeight(dp(56));
        group.setPaddingRelative(dp(4), dp(8), dp(4), dp(8));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new UiIcon(glyph, color));
        group.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView caption = text(label, 12, color, false);
        caption.setGravity(Gravity.CENTER);
        caption.setIncludeFontPadding(false);
        add(group, caption, 5);
        group.setForeground(feedback(CARD));
        group.setFocusable(true);
        group.setOnClickListener(v -> run.run());
        return group;
    }

    void navigation(int selected) {
        if (dock != null) root.removeView(dock);
        dock = null;
        if (selected < 0) return;
        LinearLayout.LayoutParams content = new LinearLayout.LayoutParams(-1, 0, 1);
        root.getChildAt(0).setLayoutParams(content);
        dock = new LinearLayout(this);
        dock.setBackground(surface(PANEL, BORDER, 28));
        dock.setElevation(dp(PANEL == 0xffffffff ? 6 : 4));
        dock.setPadding(dp(8), dp(5), dp(8), dp(5));
        dock.setClipToOutline(true);
        String[] labels = {"服务器", "会话", "设置"};
        UiIcon.Kind[] icons = {UiIcon.Kind.NODES, UiIcon.Kind.LINK, UiIcon.Kind.SETTINGS};
        for (int i = 0; i < 3; i++) {
            int pos = i;
            boolean active = i == selected;
            int tint = active ? ACCENT : MUTED;
            LinearLayout tab = column();
            tab.setGravity(Gravity.CENTER);
            tab.setMinimumHeight(dp(54));
            tab.setPaddingRelative(dp(4), dp(5), dp(4), dp(5));
            tab.setForeground(feedback(20));
            tab.setFocusable(true);
            tab.setOnClickListener(v -> {
                if (pos == selected) return;
                if (pos == 0) showHome();
                else if (pos == 1) showSessions();
                else showSettings();
            });
            android.widget.FrameLayout pill = new android.widget.FrameLayout(this);
            if (active) pill.setBackground(surface(tone(ACCENT), 0, 15));
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(new UiIcon(icons[i], tint));
            android.widget.FrameLayout.LayoutParams iconSize = new android.widget.FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER);
            pill.addView(icon, iconSize);
            tab.addView(pill, new LinearLayout.LayoutParams(dp(54), dp(30)));
            TextView caption = text(labels[i], 12, tint, active);
            caption.setGravity(Gravity.CENTER);
            caption.setIncludeFontPadding(false);
            add(tab, caption, 3);
            if (i == 2) tab.setContentDescription("应用设置");
            tab.setSelected(active);
            dock.addView(tab, new LinearLayout.LayoutParams(0, -2, 1));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(dp(18), dp(4), dp(18), dp(10));
        root.addView(dock, params);
    }

    void showSessions() {
        showingSettings = false;
        settingsPage = null;
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
        LinearLayout page = scrollPage();
        sessionTab = true;
        syncBack();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text("会话", 22, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(tonalIconButton(UiIcon.Kind.PLUS, "新建连接", () -> showEditor(null, false)),
            new LinearLayout.LayoutParams(dp(44), dp(44)));
        add(page, head, 0);
        sessionList = column();
        add(page, sessionList, 0);
        sessionStamp = null;
        root.removeCallbacks(sessionClock);
        sessionClock.run();
        navigation(1);
    }

    private void renderSessions() {
        if (!sessionTab || sessionList == null) return;
        if (service == null) {
            sessionList.removeAllViews();
            sessionStamp = null;
            add(sessionList, text("正在连接会话服务…", 14, MUTED, false), 20);
            return;
        }
        var live = service.sessions();
        var ended = service.recentlyClosed();
        StringBuilder key = new StringBuilder(ended.toString());
        for (var s : live) key.append('|').append(s.number).append(s.status().title()).append(s.profileTitle()).append(s.duration());
        if (key.toString().equals(sessionStamp)) return;
        sessionStamp = key.toString();
        sessionList.removeAllViews();
        for (int group = 0; group < 3; group++) {
            LinearLayout block = column();
            block.setBackground(panel());
            block.setClipToOutline(true);
            for (var s : live) {
                boolean online = s.status().phase() == SshService.Phase.ONLINE;
                if (group != (online ? 0 : 1)) continue;
                Runnable open = () -> {
                    if (service != null && service.select(s)) showTerminal();
                    else toast("会话已结束");
                };
                sessionRow(block, s.profileTitle(), s.endpoint(), online ? s.duration() : s.status().title(),
                    online ? SUCCESS : AMBER, open,
                    () -> new QizhouDialog(this, s.profileTitle()).option("打开终端", UiIcon.Kind.TERMINAL, open)
                        .option("断开连接", UiIcon.Kind.CLOSE, () -> new QizhouDialog(this, "断开当前会话？")
                            .action("取消", false, null).action("断开", true, s::stopConnection).show()).show());
            }
            if (group == 2) for (String id : ended) {
                Profile p = profiles.find(id);
                if (p == null || p.protocol() != Protocol.SSH) continue;
                sessionRow(block, p.title(), p.user() + "@" + p.address(), "重连", MUTED,
                    () -> openProfile(p, false), () -> serviceForget(id));
            }
            if (block.getChildCount() == 0) continue;
            add(sessionList, text(new String[]{"已连接", "连接中", "已断开"}[group] + "  " + block.getChildCount(), 13, MUTED, true), 20);
            add(sessionList, block, 8);
        }
        if (sessionList.getChildCount() == 0) {
            LinearLayout empty = column();
            empty.setBackground(panel());
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(dp(24), dp(28), dp(24), dp(24));
            ImageView badge = new ImageView(this);
            badge.setImageDrawable(new UiIcon(UiIcon.Kind.LINK, ACCENT));
            badge.setBackground(surface(tone(ACCENT), 0, 14));
            badge.setPadding(dp(12), dp(12), dp(12), dp(12));
            empty.addView(badge, new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView heading = text("暂无会话", 17, TEXT, true);
            heading.setGravity(Gravity.CENTER);
            add(empty, heading, 14);
            TextView hint = text("从服务器列表发起 SSH 连接后，活动会话会集中在这里管理。", 13, MUTED, false);
            hint.setGravity(Gravity.CENTER);
            hint.setLineSpacing(dp(3), 1f);
            add(empty, hint, 6);
            Button choose = button("选择服务器", true);
            choose.setOnClickListener(v -> showHome());
            LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(-1, -2);
            btnParams.topMargin = dp(18);
            empty.addView(choose, btnParams);
            add(sessionList, empty, 18);
        }
    }

    private void serviceForget(String id) {
        new QizhouDialog(this, "会话记录").option("移除此记录", UiIcon.Kind.CLOSE, () -> {
            if (service != null) service.forgetClosed(id);
            renderSessions();
        }).show();
    }

    private void sessionRow(LinearLayout group, String title, String endpoint, String action, int dot, Runnable open, Runnable more) {
        if (group.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(BORDER);
            LinearLayout.LayoutParams rule = new LinearLayout.LayoutParams(-1, strokePx());
            rule.setMargins(dp(64), 0, dp(16), 0);
            group.addView(divider, rule);
        }
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(11), dp(4), dp(11));
        row.setBackground(feedback(0));
        row.setOnClickListener(v -> open.run());
        android.widget.FrameLayout badge = new android.widget.FrameLayout(this);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new UiIcon(UiIcon.Kind.CONSOLE, dot == MUTED ? MUTED : ACCENT));
        icon.setBackground(surface(tone(dot == MUTED ? MUTED : ACCENT), 0, 11));
        icon.setPadding(dp(8), dp(8), dp(8), dp(8));
        badge.addView(icon, new android.widget.FrameLayout.LayoutParams(dp(38), dp(38)));
        View status = new View(this);
        status.setBackground(surface(dot, PANEL, 6));
        badge.addView(status, new android.widget.FrameLayout.LayoutParams(dp(10), dp(10), Gravity.BOTTOM | Gravity.END));
        row.addView(badge, new LinearLayout.LayoutParams(dp(38), dp(38)));
        LinearLayout info = column();
        info.setPadding(dp(12), 0, dp(8), 0);
        add(info, text(title, 15, TEXT, true), 0);
        TextView value = text(endpoint, 12, MUTED, false);
        value.setSingleLine();
        value.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        add(info, value, 3);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        boolean reconnect = action.equals("重连");
        TextView pill = text(action, 12, reconnect ? ACCENT : dot == SUCCESS ? SUCCESS : MUTED, reconnect);
        pill.setPadding(dp(10), dp(4), dp(10), dp(4));
        pill.setBackground(surface(tone(reconnect ? ACCENT : dot), 0, 10));
        row.addView(pill);
        row.addView(iconButton(UiIcon.Kind.MORE, title + "更多操作", more), new LinearLayout.LayoutParams(dp(44), dp(44)));
        group.addView(row);
    }

    private byte[] keyBytes;
    private String keyName;
    private QizhouDialog fingerprintDialog;
    private SshService.Verify shownVerification;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UpdateDownload.clean(this);
        applyPalette();
        root = new LinearLayout(this) {
            private boolean trackingBack;

            @Override public boolean dispatchKeyEventPreIme(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && showingTerminal && (compact || trackingBack || !keyboardVisible())) {
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        if (event.getRepeatCount() == 0) trackingBack = true;
                        return true;
                    }
                    if (event.getAction() == KeyEvent.ACTION_UP && trackingBack) {
                        trackingBack = false;
                        if (!event.isCanceled()) navigateBack();
                        return true;
                    }
                }
                return super.dispatchKeyEventPreIme(event);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFocusableInTouchMode(true);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime));
                return insets;
            });
        }
        setContentView(root);
        settings = getSharedPreferences("connection", MODE_PRIVATE);
        preferences = new AppPreferences(this);
        privacy();
        profiles = new ServerProfiles(this);
        showHome();
        if (savedInstanceState != null) restorePage(savedInstanceState);
        bound = bindService(new Intent(this, SshService.class), connection, BIND_AUTO_CREATE);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (SshService.SHOW_TERMINAL.equals(intent.getAction()) && service != null
            && service.hasSessions() && filePage == null && !editing && !showingSettings) {
            if (service.active()) showTerminal();
            else sessions();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("sessions", sessionTab);
        out.putString("filter", filter);
        out.putString("chip", activeChip);
        out.putBoolean("terminal", showingTerminal);
        if (showingSettings && settingsPage != null) {
            out.putString("settings", settingsPage.route());
            out.putBoolean("fromTerminal", settingsFromTerminal);
        } else if (editing) {
            out.putString("editor", editingProfile == null ? "" : editingProfile.id());
            out.putBoolean("files", editorFiles);
            out.putBoolean("editorTerminal", editorFromTerminal);
            out.putString("editorDetail", editorFromDetail);
            out.putStringArray("draft", new String[]{displayName.getText().toString(), group.getText().toString(),
                host.getText().toString(), port.getText().toString(), user.getText().toString()});
            out.putInt("protocol", selectedProtocolIndex);
            out.putBoolean("useKeyAuth", useKeyAuth);
            out.putInt("heartbeat", heartbeat.getSelectedItemPosition());
            out.putBoolean("tmux", tmux.isChecked());
            out.putBoolean("remember", remember.isChecked());
            out.putBoolean("removed", removedKey);
        } else if (filePage != null) {
            out.putString("fileServer", filePage.serverId());
            out.putString("directory", filePage.directory());
        } else if (details) out.putString("detail", detailId);
    }

    private void restorePage(Bundle state) {
        resumeTerminal = state.getBoolean("terminal");
        filter = state.getString("filter", "");
        activeChip = state.getString("chip", "");
        if (state.getBoolean("sessions")) { showSessions(); return; }
        if (state.containsKey("settings")) {
            showSettings();
            settingsFromTerminal = state.getBoolean("fromTerminal");
            settingsPage.restore(state.getString("settings", ""));
        } else if (state.containsKey("editor")) {
            Profile saved = profiles.find(state.getString("editor"));
            showEditor(saved, state.getBoolean("files"));
            editorFromTerminal = state.getBoolean("editorTerminal");
            editorFromDetail = state.getString("editorDetail");
            String[] draft = state.getStringArray("draft");
            if (draft == null || draft.length != 5) return;
            restoredProtocol = state.getInt("protocol");
            selectedProtocolIndex = restoredProtocol;
            useKeyAuth = state.getBoolean("useKeyAuth");
            if (refreshProtocolUi != null) refreshProtocolUi.run();
            if (refreshAuthUi != null) refreshAuthUi.run();
            heartbeat.setSelection(state.getInt("heartbeat"));
            remember.setChecked(state.getBoolean("remember"));
            tmux.setChecked(state.getBoolean("tmux"));
            removedKey = state.getBoolean("removed");
            EditText[] fields = {displayName, group, host, port, user};
            for (int i = 0; i < fields.length; i++) fields[i].setText(draft[i]);
            updateKeyLabel();
        } else if (state.containsKey("fileServer")) {
            showHome();
            Profile p = profiles.find(state.getString("fileServer"));
            if (p != null) new QizhouDialog(this, "恢复文件目录？")
                .message(p.title() + "\n" + state.getString("directory", "/"))
                .action("取消", false, null).action("重新连接", true, () -> {
                    if (p.protocol() != Protocol.FTP && p.hasSavedLogin()) restoredDirectory = state.getString("directory");
                    connectProfile(p, true);
                    restoredDirectory = null;
                }).show();
        } else if (state.containsKey("detail")) {
            Profile p = profiles.find(state.getString("detail"));
            if (p != null) serverDetails(p, getSharedPreferences("favorites", MODE_PRIVATE).getBoolean(p.id(), false));
        } else if (!filter.isEmpty() || !activeChip.isEmpty()) showHome();
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        if (sessionTab) {
            root.removeCallbacks(sessionClock);
            sessionClock.run();
        }
        syncBack();
        if (service != null) service.setActivityVisible(true);
    }

    @Override protected void onStop() {
        visible = false;
        root.removeCallbacks(sessionClock);
        syncBack();
        if (service != null) service.setActivityVisible(false);
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        refresh();
        updates.showPending();
        checkUpdates(false);
    }

    @Override protected void onPause() {
        resumed = false;
        dismissFingerprint();
        super.onPause();
    }

    @Override protected void onDestroy() {
        dismissFingerprint();
        if (service != null) service.unobserve(observer);
        if (bound) unbindService(connection);
        clearKey();
        closeFiles();
        super.onDestroy();
    }

    private LinearLayout scrollPage() {
        root.removeCallbacks(sessionClock);
        sessionTab = false;
        sessionList = null;
        dock = null;
        recentCard = null;
        recentSub = null;
        searchBar = null;
        statusDot = null;
        jumpBottom = null;
        syncBack();
        root.removeAllViews();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout page = column();
        page.setPadding(dp(20), dp(16), dp(20), dp(20));
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        return page;
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) applySystemBars();
        if (focused && (canShowUpdate() || canShowManualUpdate())) updates.showPending();
    }

    private void showHome() {
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        details = false;
        if (root != null) getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
        if (root != null) root.post(updates::showPending);
        closeFiles();
        clearKey();
        if (editing && secret != null) secret.setText("");
        editing = false;
        showingTerminal = false;
        showingSettings = false;
        terminalView = null;
        LinearLayout page = scrollPage();
        LinearLayout masthead = new LinearLayout(this);
        masthead.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.qizhou_sail);
        masthead.addView(mark, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView title = text("栖舟", 22, TEXT, true);
        title.setPadding(dp(10), 0, 0, 0);
        masthead.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton find = tonalIconButton(UiIcon.Kind.SEARCH, "搜索服务器", () -> {
            if (searchBar == null) return;
            boolean open = searchBar.getVisibility() != View.VISIBLE;
            searchBar.setVisibility(open ? View.VISIBLE : View.GONE);
            if (open) {
                View input = searchBar.getChildAt(1);
                input.requestFocus();
                getSystemService(InputMethodManager.class).showSoftInput(input, 0);
            } else {
                ((EditText) searchBar.getChildAt(1)).setText("");
                getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
            }
        });
        LinearLayout.LayoutParams findSpace = new LinearLayout.LayoutParams(dp(44), dp(44));
        findSpace.setMarginEnd(dp(8));
        masthead.addView(find, findSpace);
        masthead.addView(tonalIconButton(UiIcon.Kind.PLUS, "添加服务器", () -> showEditor(null, false)),
            new LinearLayout.LayoutParams(dp(44), dp(44)));
        add(page, masthead, 0);

        recentCard = column();
        recentCard.setBackground(surface(tone(ACCENT), androidx.core.graphics.ColorUtils.setAlphaComponent(ACCENT, 76), CARD));
        recentCard.setForeground(feedback(CARD));
        recentCard.setClipToOutline(true);
        recentCard.setPadding(dp(14), dp(12), dp(12), dp(12));
        recentCard.setContentDescription("活动会话");
        recentCard.setOnClickListener(v -> sessions());
        LinearLayout recent = new LinearLayout(this);
        recent.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.FrameLayout recentBadge = new android.widget.FrameLayout(this);
        ImageView recentIcon = new ImageView(this);
        recentIcon.setImageDrawable(new UiIcon(UiIcon.Kind.CONSOLE, ACCENT));
        recentIcon.setBackground(surface(tone(ACCENT), 0, 11));
        recentIcon.setPadding(dp(8), dp(8), dp(8), dp(8));
        recentBadge.addView(recentIcon, new android.widget.FrameLayout.LayoutParams(dp(38), dp(38)));
        View liveDot = new View(this);
        liveDot.setBackground(surface(SUCCESS, PANEL, 5));
        recentBadge.addView(liveDot, new android.widget.FrameLayout.LayoutParams(dp(10), dp(10), Gravity.BOTTOM | Gravity.END));
        LinearLayout.LayoutParams badgePlace = new LinearLayout.LayoutParams(dp(38), dp(38));
        badgePlace.setMarginEnd(dp(12));
        recent.addView(recentBadge, badgePlace);

        LinearLayout recentText = column();
        TextView recentLabel = text("最近会话", 11, ACCENT, true);
        add(recentText, recentLabel, 0);
        recentTitle = text("", 15, TEXT, true);
        recentTitle.setSingleLine(true);
        recentTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(recentText, recentTitle, 1);
        recentSub = text("", 12, MUTED, false);
        recentSub.setSingleLine(true);
        recentSub.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        add(recentText, recentSub, 1);
        recent.addView(recentText, new LinearLayout.LayoutParams(0, -2, 1));

        Button resume = button("继续会话", true);
        resume.setMinHeight(dp(40));
        resume.setMinimumHeight(dp(40));
        resume.setPadding(dp(14), dp(6), dp(14), dp(6));
        resume.setOnClickListener(v -> {
            if (service != null && service.hasSessions() && (service.active() || service.select(service.sessions().get(0)))) showTerminal();
            else showSessions();
        });
        LinearLayout.LayoutParams resumePlace = new LinearLayout.LayoutParams(-2, -2);
        resumePlace.setMarginStart(dp(8));
        recent.addView(resume, resumePlace);
        recentCard.addView(recent);
        add(page, recentCard, 14);
        refreshHomeResume();

        TextView servers = text("服务器", 18, TEXT, true);
        if (android.os.Build.VERSION.SDK_INT >= 28) servers.setAccessibilityHeading(true);
        add(page, servers, 20);
        if (profiles.damaged()) add(page, text("部分配置损坏，已暂停写入。请导出可读取的连接。", 14, AMBER, false), 10);
        var saved = profiles.all();
        var pins = getSharedPreferences("favorites", MODE_PRIVATE);
        saved.sort(java.util.Comparator.comparing((Profile p) -> !pins.getBoolean(p.id(), false))
            .thenComparing(this::groupOf, String.CASE_INSENSITIVE_ORDER));
        find.setVisibility(saved.size() > 1 ? View.VISIBLE : View.GONE);
        if (saved.isEmpty()) {
            activeChip = "";
            LinearLayout welcome = column();
            welcome.setGravity(Gravity.CENTER_HORIZONTAL);
            welcome.setPadding(dp(24), dp(28), dp(24), dp(24));
            welcome.setBackground(panel());
            ImageView emptyIcon = new ImageView(this);
            emptyIcon.setImageDrawable(new UiIcon(UiIcon.Kind.SERVER, ACCENT));
            emptyIcon.setBackground(surface(tone(ACCENT), 0, 14));
            emptyIcon.setPadding(dp(12), dp(12), dp(12), dp(12));
            welcome.addView(emptyIcon, new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView heading = text("暂无服务器", 17, TEXT, true);
            heading.setGravity(Gravity.CENTER);
            add(welcome, heading, 14);
            TextView hint = text("添加连接后，就能在这里打开终端或管理文件。", 14, MUTED, false);
            hint.setGravity(Gravity.CENTER);
            add(welcome, hint, 6);
            Button create = button("添加第一台服务器", true);
            create.setOnClickListener(v -> showEditor(null, false));
            add(welcome, create, 18);
            add(page, welcome, 12);
        } else {
            servers.setText("服务器 · " + saved.size());
            LinearLayout results = column();
            java.util.LinkedHashSet<String> groups = new java.util.LinkedHashSet<>();
            boolean hasPinned = false;
            for (Profile p : saved) {
                if (pins.getBoolean(p.id(), false)) hasPinned = true;
                String g = groupOf(p).trim();
                if (!g.isEmpty()) groups.add(g);
            }
            if (!activeChip.isEmpty() && !"__fav".equals(activeChip) && !groups.contains(activeChip)) {
                activeChip = "";
            }
            if ("__fav".equals(activeChip) && !hasPinned) activeChip = "";

            if (saved.size() > 1) {
                LinearLayout bar = new LinearLayout(this);
                bar.setGravity(Gravity.CENTER_VERTICAL);
                bar.setBackground(surface(PANEL, BORDER, 14));
                bar.setPaddingRelative(dp(12), 0, dp(4), 0);
                ImageView searchGlyph = new ImageView(this);
                searchGlyph.setImageDrawable(new UiIcon(UiIcon.Kind.SEARCH, MUTED));
                LinearLayout.LayoutParams glyphPlace = new LinearLayout.LayoutParams(dp(18), dp(18));
                glyphPlace.setMarginEnd(dp(8));
                bar.addView(searchGlyph, glyphPlace);
                EditText search = new EditText(widgetContext());
                search.setSingleLine(true);
                search.setHint("搜索名称、分组、地址或用户");
                search.setContentDescription("搜索服务器");
                search.setTextSize(14);
                search.setTextColor(TEXT);
                search.setHintTextColor(MUTED);
                search.setBackground(null);
                search.setMinHeight(dp(46));
                search.setPadding(0, dp(8), 0, dp(8));
                search.setSaveEnabled(false);
                search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
                bar.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
                ImageButton clear = iconButton(UiIcon.Kind.CLOSE, "清空", () -> search.setText(""));
                clear.setVisibility(View.GONE);
                bar.addView(clear, new LinearLayout.LayoutParams(dp(40), dp(40)));
                searchBar = bar;
                bar.setVisibility(filter.isEmpty() ? View.GONE : View.VISIBLE);
                add(page, bar, 12);

                HorizontalScrollView chipScroll = new HorizontalScrollView(this);
                chipScroll.setHorizontalScrollBarEnabled(false);
                LinearLayout chipRow = new LinearLayout(this);
                chipScroll.addView(chipRow);
                boolean showChips = hasPinned || !groups.isEmpty();
                chipScroll.setVisibility(showChips ? View.VISIBLE : View.GONE);
                add(page, chipScroll, 10);

                TextView none = text("没有匹配的服务器，试试其他关键词", 14, MUTED, false);
                none.setGravity(Gravity.CENTER);
                none.setVisibility(View.GONE);
                add(page, none, 24);

                Runnable[] applyFilter = new Runnable[1];
                Runnable renderChips = () -> {
                    var currentPins = getSharedPreferences("favorites", MODE_PRIVATE);
                    boolean pinnedNow = false;
                    for (Profile p : saved) if (currentPins.getBoolean(p.id(), false)) { pinnedNow = true; break; }
                    if ("__fav".equals(activeChip) && !pinnedNow) activeChip = "";
                    chipScroll.setVisibility(pinnedNow || !groups.isEmpty() ? View.VISIBLE : View.GONE);
                    chipRow.removeAllViews();
                    java.util.List<String[]> chipDefs = new java.util.ArrayList<>();
                    chipDefs.add(new String[]{"", "全部"});
                    if (pinnedNow) chipDefs.add(new String[]{"__fav", "已收藏"});
                    for (String g : groups) chipDefs.add(new String[]{g, g});
                    for (int i = 0; i < chipDefs.size(); i++) {
                        String key = chipDefs.get(i)[0];
                        String label = chipDefs.get(i)[1];
                        boolean selected = key.equals(activeChip);
                        TextView chip = text(label, 13, selected ? ACCENT : MUTED, selected);
                        chip.setPadding(dp(14), dp(7), dp(14), dp(7));
                        chip.setMinHeight(dp(34));
                        chip.setGravity(Gravity.CENTER);
                        chip.setBackground(selected
                            ? surface(tone(ACCENT), androidx.core.graphics.ColorUtils.setAlphaComponent(ACCENT, 120), 18)
                            : surface(PANEL, BORDER, 18));
                        chip.setForeground(feedback(18));
                        chip.setOnClickListener(v -> {
                            activeChip = key;
                            applyFilter[0].run();
                        });
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                        if (i > 0) lp.setMarginStart(dp(8));
                        chipRow.addView(chip, lp);
                    }
                };

                applyFilter[0] = () -> {
                    renderChips.run();
                    String query = filter.trim().toLowerCase(java.util.Locale.ROOT);
                    var currentPins = getSharedPreferences("favorites", MODE_PRIVATE);
                    java.util.List<Profile> ordered = new java.util.ArrayList<>(saved);
                    ordered.sort(java.util.Comparator.comparing((Profile p) -> !currentPins.getBoolean(p.id(), false))
                        .thenComparing(this::groupOf, String.CASE_INSENSITIVE_ORDER));
                    java.util.List<Profile> filtered = new java.util.ArrayList<>();
                    for (Profile p : ordered) {
                        if ("__fav".equals(activeChip) && !currentPins.getBoolean(p.id(), false)) continue;
                        if (!activeChip.isEmpty() && !"__fav".equals(activeChip) && !activeChip.equals(groupOf(p).trim())) continue;
                        String haystack = (p.title() + " " + p.user() + "@" + p.address() + " "
                            + p.protocol().label + " " + groupOf(p)).toLowerCase(java.util.Locale.ROOT);
                        if (haystack.contains(query)) filtered.add(p);
                    }
                    renderProfiles(results, filtered, () -> applyFilter[0].run());
                    int matches = filtered.size();
                    servers.setText("服务器 · " + matches + (query.isEmpty() && activeChip.isEmpty() ? "" : " / " + saved.size()));
                    clear.setVisibility(filter.isEmpty() ? View.GONE : View.VISIBLE);
                    none.setVisibility(matches == 0 ? View.VISIBLE : View.GONE);
                };

                search.addTextChangedListener(new android.text.TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    public void afterTextChanged(android.text.Editable value) {
                        filter = value.toString();
                        syncBack();
                        applyFilter[0].run();
                    }
                });
                search.setText(filter);
                search.setSelection(search.length());
                applyFilter[0].run();
            } else {
                filter = "";
                activeChip = "";
                syncBack();
                renderProfiles(results, saved, this::showHome);
            }
            add(page, results, 10);
        }
        navigation(0);
        root.requestFocus();
    }

    private boolean hasActiveSession(Profile p) {
        if (service == null || p == null) return false;
        for (var s : service.sessions()) if (s.matches(p)) return true;
        return false;
    }

    private void renderProfiles(LinearLayout results, java.util.List<Profile> items, Runnable onFavoriteChanged) {
        results.removeAllViews();
        android.content.res.Configuration config = getResources().getConfiguration();
        boolean single = config.screenWidthDp < 350 || config.fontScale > 1.18f
            || !getSharedPreferences("appearance", 0).getBoolean("grid", true);
        if (single || items.size() == 1) {
            boolean detailPrimary = !single && items.size() == 1;
            for (Profile p : items) add(results, serverCard(p, detailPrimary, onFavoriteChanged), 10);
            return;
        }
        for (int i = 0; i < items.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            for (int k = 0; k < 2; k++) {
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
                if (k > 0) size.setMarginStart(dp(10));
                row.addView(i + k < items.size() ? tile(items.get(i + k), onFavoriteChanged) : new View(this), size);
            }
            add(results, row, 10);
        }
    }

    private TextView protocolTag(Protocol protocol) {
        TextView tag = text(protocol.label, 10, ACCENT, true);
        tag.setPadding(dp(7), dp(2), dp(7), dp(2));
        tag.setBackground(surface(tone(ACCENT), 0, 6));
        return tag;
    }

    private View tile(Profile p, Runnable onFavoriteChanged) {
        boolean pinned = getSharedPreferences("favorites", 0).getBoolean(p.id(), false);
        boolean online = hasActiveSession(p);
        LinearLayout card = column();
        card.setBackground(panel());
        card.setClipToOutline(true);
        card.setForeground(feedback(CARD));
        card.setPadding(dp(14), dp(4), dp(4), dp(14));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.FrameLayout iconBox = new android.widget.FrameLayout(this);
        ImageView glyph = new ImageView(this);
        glyph.setImageDrawable(new UiIcon(p.protocol() == Protocol.SSH ? UiIcon.Kind.RACK : UiIcon.Kind.FOLDER, ACCENT));
        glyph.setBackground(surface(tone(ACCENT), 0, 10));
        glyph.setPadding(dp(7), dp(7), dp(7), dp(7));
        iconBox.addView(glyph, new android.widget.FrameLayout.LayoutParams(dp(32), dp(32)));
        if (online) {
            View dot = new View(this);
            dot.setBackground(surface(SUCCESS, PANEL, 5));
            iconBox.addView(dot, new android.widget.FrameLayout.LayoutParams(dp(9), dp(9), Gravity.BOTTOM | Gravity.END));
        }
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(dp(32), dp(32));
        boxLp.setMarginEnd(dp(8));
        top.addView(iconBox, boxLp);
        top.addView(protocolTag(p.protocol()));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        ImageButton star = iconButton(pinned ? UiIcon.Kind.STAR_FILLED : UiIcon.Kind.STAR, pinned ? "取消收藏" : "收藏", () -> {
            getSharedPreferences("favorites", 0).edit().putBoolean(p.id(), !pinned).apply();
            onFavoriteChanged.run();
        });
        star.setImageDrawable(new UiIcon(pinned ? UiIcon.Kind.STAR_FILLED : UiIcon.Kind.STAR, pinned ? AMBER : MUTED));
        star.setSelected(pinned);
        star.setPadding(dp(13), dp(13), dp(13), dp(13));
        top.addView(star, new LinearLayout.LayoutParams(dp(44), dp(44)));
        add(card, top, 0);
        TextView name = text(p.title(), 15, TEXT, true);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(0, 0, dp(10), 0);
        add(card, name, 6);
        TextView hostLabel = text(p.user() + "@" + p.address(), 12, MUTED, false);
        hostLabel.setSingleLine();
        hostLabel.setPadding(0, 0, dp(10), 0);
        hostLabel.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        add(card, hostLabel, 2);
        card.setContentDescription(p.title() + "的详情");
        card.setOnClickListener(v -> serverDetails(p, pinned));
        card.setOnLongClickListener(v -> { serverOptions(p, pinned); return true; });
        return card;
    }

    private View serverCard(Profile profile, boolean detailPrimary, Runnable onFavoriteChanged) {
        LinearLayout card = column();
        card.setBackground(panel());
        card.setClipToOutline(true);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(6), dp(12));
        applySelectableBackground(row);
        boolean pinned = getSharedPreferences("favorites", MODE_PRIVATE).getBoolean(profile.id(), false);
        boolean online = hasActiveSession(profile);
        android.widget.FrameLayout iconBox = new android.widget.FrameLayout(this);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new UiIcon(pinned ? UiIcon.Kind.STAR_FILLED : profile.protocol() == Protocol.SSH ? UiIcon.Kind.RACK : UiIcon.Kind.FOLDER,
            pinned ? AMBER : ACCENT));
        icon.setBackground(surface(tone(pinned ? AMBER : ACCENT), 0, 12));
        icon.setPadding(dp(9), dp(9), dp(9), dp(9));
        iconBox.addView(icon, new android.widget.FrameLayout.LayoutParams(dp(40), dp(40)));
        if (online) {
            View dot = new View(this);
            dot.setBackground(surface(SUCCESS, PANEL, 5));
            iconBox.addView(dot, new android.widget.FrameLayout.LayoutParams(dp(10), dp(10), Gravity.BOTTOM | Gravity.END));
        }
        row.addView(iconBox, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout info = column();
        info.setPadding(dp(12), 0, dp(6), 0);
        LinearLayout titleLine = new LinearLayout(this);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(profile.title(), 16, TEXT, true);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-2, -2);
        titleLp.setMarginEnd(dp(8));
        titleLine.addView(title, titleLp);
        titleLine.addView(protocolTag(profile.protocol()));
        add(info, titleLine, 0);
        TextView address = text(profile.user() + "@" + profile.address()
            + (groupOf(profile).isEmpty() ? "" : "  ·  " + groupOf(profile)), 12, MUTED, false);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);
        address.setMaxLines(1);
        address.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        add(info, address, 3);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        if (detailPrimary) {
            row.setContentDescription(profile.title() + "的详情");
            row.setOnClickListener(v -> serverDetails(profile, pinned));
            ImageButton star = iconButton(pinned ? UiIcon.Kind.STAR_FILLED : UiIcon.Kind.STAR, pinned ? "取消收藏" : "收藏", () -> {
                getSharedPreferences("favorites", 0).edit().putBoolean(profile.id(), !pinned).apply();
                onFavoriteChanged.run();
            });
            star.setImageDrawable(new UiIcon(pinned ? UiIcon.Kind.STAR_FILLED : UiIcon.Kind.STAR, pinned ? AMBER : MUTED));
            row.addView(star, new LinearLayout.LayoutParams(dp(44), dp(44)));
        } else {
            row.setOnClickListener(v -> openProfile(profile, profile.protocol() != Protocol.SSH));
            row.addView(iconButton(UiIcon.Kind.FORWARD, profile.title() + "的详情",
                () -> serverDetails(profile, pinned)), new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        row.setOnLongClickListener(v -> { serverOptions(profile, pinned); return true; });
        card.addView(row);
        return card;
    }

    private void serverDetails(Profile p, boolean pinned) {
        details = true;
        detailId = p.id();
        LinearLayout page = scrollPage();
        pageHeader(page, "服务器详情", this::showHome);
        LinearLayout summary = column();
        summary.setPadding(dp(18), dp(18), dp(18), dp(18));
        summary.setBackground(panel());
        LinearLayout hero = new LinearLayout(this);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        ImageView heroIcon = new ImageView(this);
        heroIcon.setImageDrawable(new UiIcon(p.protocol() == Protocol.SSH ? UiIcon.Kind.RACK : UiIcon.Kind.FOLDER, ACCENT));
        heroIcon.setBackground(surface(tone(ACCENT), 0, 14));
        heroIcon.setPadding(dp(11), dp(11), dp(11), dp(11));
        LinearLayout.LayoutParams heroIconLp = new LinearLayout.LayoutParams(dp(46), dp(46));
        heroIconLp.setMarginEnd(dp(14));
        hero.addView(heroIcon, heroIconLp);
        LinearLayout heroText = column();
        add(heroText, text(p.title(), 20, TEXT, true), 0);
        TextView address = text(p.user() + "@" + p.address(), 14, MUTED, false);
        address.setTextIsSelectable(true);
        add(heroText, address, 3);
        hero.addView(heroText, new LinearLayout.LayoutParams(0, -2, 1));
        add(summary, hero, 0);

        LinearLayout badges = new LinearLayout(this);
        badges.setGravity(Gravity.CENTER_VERTICAL);
        badges.addView(protocolTag(p.protocol()));
        if (!groupOf(p).isEmpty()) {
            TextView groupPill = text(groupOf(p), 11, TEXT, false);
            groupPill.setPadding(dp(8), dp(2), dp(8), dp(2));
            groupPill.setBackground(surface(ELEVATED, BORDER, 6));
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-2, -2);
            gp.setMarginStart(dp(8));
            badges.addView(groupPill, gp);
        }
        add(summary, badges, 12);

        long last = getSharedPreferences("last_online", MODE_PRIVATE).getLong(p.id(), 0);
        if (last > 0) add(summary, text("最近连接  " + java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(new java.util.Date(last)), 12, MUTED, false), 10);
        if (service != null) {
            long count = service.sessions().stream().filter(item -> item.matches(p)).count();
            if (count > 0) {
                Button active = button("活动会话  ·  " + count, false);
                active.setOnClickListener(v -> sessions());
                add(summary, active, 12);
            }
        }
        add(page, summary, 14);
        if (p.protocol() == Protocol.SSH) {
            LinearLayout actions = new LinearLayout(this);
            actions.setBackground(panel());
            actions.setClipToOutline(true);
            actions.setPadding(dp(4), dp(4), dp(4), dp(4));
            actions.addView(shortcut("终端", UiIcon.Kind.CONSOLE, ACCENT, () -> openProfile(p, false)), new LinearLayout.LayoutParams(0, -2, 1));
            View div1 = new View(this);
            div1.setBackgroundColor(BORDER);
            LinearLayout.LayoutParams d1 = new LinearLayout.LayoutParams(strokePx(), dp(28));
            d1.gravity = Gravity.CENTER_VERTICAL;
            actions.addView(div1, d1);
            actions.addView(shortcut("文件", UiIcon.Kind.FOLDER, TEXT, () -> openProfile(p, true)), new LinearLayout.LayoutParams(0, -2, 1));
            View div2 = new View(this);
            div2.setBackgroundColor(BORDER);
            LinearLayout.LayoutParams d2 = new LinearLayout.LayoutParams(strokePx(), dp(28));
            d2.gravity = Gravity.CENTER_VERTICAL;
            actions.addView(div2, d2);
            actions.addView(shortcut("编辑", UiIcon.Kind.EDIT, TEXT, () -> showEditor(p, false)), new LinearLayout.LayoutParams(0, -2, 1));
            add(page, actions, 12);
        } else {
            Button files = button("文件管理", true);
            files.setOnClickListener(v -> openProfile(p, true));
            add(page, files, 12);
        }
        LinearLayout infoCard = column();
        infoCard.setBackground(panel());
        infoCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        add(infoCard, text("登录方式", 12, MUTED, true), 0);
        add(infoCard, text((p.keyName().isEmpty() ? "密码" : "私钥") + (p.hasSavedLogin() ? "  ·  已加密保存" : "  ·  连接时输入"), 15, TEXT, false), 4);
        if (p.protocol() == Protocol.SSH) {
            View rule = new View(this);
            rule.setBackgroundColor(BORDER);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, strokePx());
            rp.topMargin = dp(12);
            rp.bottomMargin = dp(12);
            infoCard.addView(rule, rp);
            String fp = getSharedPreferences("host_keys", MODE_PRIVATE).getString(p.address(), "");
            add(infoCard, text("主机指纹", 12, MUTED, true), 0);
            TextView hash = text(fp.isEmpty() ? "尚未记录" : fp, 13, TEXT, false);
            hash.setTypeface(Typeface.MONOSPACE);
            hash.setTextIsSelectable(true);
            add(infoCard, hash, 4);
        }
        add(page, infoCard, 12);
        Button manage = button("管理服务器", false);
        manage.setOnClickListener(v -> serverOptions(p, pinned));
        add(page, manage, 16);
    }

    private void serverOptions(Profile profile, boolean pinned) {
        QizhouDialog panel = new QizhouDialog(this, profile.title())
            .message(profile.protocol().label + "  ·  " + profile.user() + "@" + profile.address()
                + (profile.hasSavedLogin() ? "\n凭据已保存" : ""));
        if (profile.protocol() == Protocol.SSH)
            panel.option("打开终端", UiIcon.Kind.TERMINAL, () -> openProfile(profile, false));
        panel.option("文件管理", UiIcon.Kind.FOLDER, () -> openProfile(profile, true))
            .option(pinned ? "取消收藏" : "收藏并置顶", pinned ? UiIcon.Kind.STAR_FILLED : UiIcon.Kind.STAR, () -> {
                getSharedPreferences("favorites", MODE_PRIVATE).edit().putBoolean(profile.id(), !pinned).apply();
                showHome();
            })
            .option("复制主机地址", UiIcon.Kind.COPY, () -> {
                getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                    android.content.ClipData.newPlainText("主机地址", profile.host()));
                if (android.os.Build.VERSION.SDK_INT < 33) toast("已复制主机地址");
            })
            .option("复制用户名", UiIcon.Kind.COPY, () -> {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("用户名", profile.user()));
                if (Build.VERSION.SDK_INT < 33) toast("已复制用户名");
            })
            .option("复制配置", UiIcon.Kind.PLUS, () -> {
                showEditor(null, false);
                displayName.setText(profile.title() + " 副本");
                group.setText(groupOf(profile));
                restoredProtocol = profile.protocol().ordinal();
                selectedProtocolIndex = restoredProtocol;
                if (refreshProtocolUi != null) refreshProtocolUi.run();
                host.setText(profile.host());
                port.setText(Integer.toString(profile.port()));
                user.setText(profile.user());
                tmux.setChecked(profile.restore());
                for (int i = 0; i < HEARTBEATS.length; i++) if (HEARTBEATS[i] == profile.heartbeat()) heartbeat.setSelection(i);
            })
            .option("编辑服务器", UiIcon.Kind.EDIT, () -> showEditor(profile, false))
            .option("移除服务器", UiIcon.Kind.TRASH, () -> confirmRemove(profile))
            .action("关闭", false, null).show();
    }

    private void confirmRemove(Profile profile) {
        new QizhouDialog(this, "移除「" + profile.title() + "」？")
            .message("将关闭此服务器的所有会话，并移除本机配置与凭据。")
            .action("取消", false, null).destructive("移除", () -> {
                try {
                    profiles.remove(profile);
                    getSharedPreferences("last_online", MODE_PRIVATE).edit().remove(profile.id()).apply();
                    getSharedPreferences("groups", MODE_PRIVATE).edit().remove(profile.id()).apply();
                    getSharedPreferences("favorites", MODE_PRIVATE).edit().remove(profile.id()).apply();
                    if (service != null) for (SshService.Session session : service.sessions())
                        if (profile.id().equals(session.profileId())) session.stopConnection();
                    showHome();
                } catch (Exception error) {
                    toast("无法移除服务器");
                }
            }).show();
    }

    private void showEditor(Profile profile, boolean openFilesAfterSaving) {
        showingSettings = false;
        closeFiles();
        clearKey();
        removedKey = false;
        restoredProtocol = -1;
        editorFromTerminal = showingTerminal;
        editorFromDetail = details ? detailId : null;
        editorFiles = openFilesAfterSaving;
        details = false;
        editingProfile = profile;
        editing = true;
        showingTerminal = false;
        terminalView = null;
        LinearLayout page = scrollPage();
        pageHeader(page, profile == null ? "添加服务器" : "编辑服务器", this::leaveEditor);

        LinearLayout card = column();
        card.setPadding(dp(16), dp(14), dp(16), dp(16));
        card.setBackground(panel());
        add(page, card, 12);

        add(card, text("连接信息", 15, ACCENT, true), 2);
        displayName = field(card, "显示名称", "例如 家用服务器（可留空）",
            InputType.TYPE_CLASS_TEXT, profile == null ? "" : profile.name());
        group = field(card, "分组", "例如 工作、个人", InputType.TYPE_CLASS_TEXT, groupOf(profile));
        add(card, text("连接协议", 13, MUTED, true), 10);
        Protocol protocolValue = profile == null ? Protocol.SSH : profile.protocol();
        selectedProtocolIndex = protocolValue.ordinal();
        useKeyAuth = profile != null && !profile.keyName().isEmpty() && protocolValue == Protocol.SSH;

        Protocol[] options = Protocol.values();
        HorizontalScrollView protoScroll = new HorizontalScrollView(this);
        protoScroll.setHorizontalScrollBarEnabled(false);
        protoScroll.setContentDescription("连接协议");
        LinearLayout protoRow = new LinearLayout(this);
        protoScroll.addView(protoRow);
        TextView[] protoChips = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            TextView chip = text(options[i].label, 13, MUTED, false);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setMinHeight(dp(38));
            chip.setGravity(Gravity.CENTER);
            chip.setForeground(feedback(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) lp.setMarginStart(dp(8));
            protoRow.addView(chip, lp);
            protoChips[i] = chip;
        }
        add(card, protoScroll, 6);

        TextView ftpNote = text("FTP 会以明文传送登录信息和文件。", 13, AMBER, false);
        ftpNote.setPadding(dp(10), dp(8), dp(10), dp(8));
        ftpNote.setBackground(surface(tone(AMBER), 0, 10));
        ftpNote.setVisibility(protocolValue == Protocol.FTP ? View.VISIBLE : View.GONE);
        add(card, ftpNote, 8);

        LinearLayout addressRow = new LinearLayout(this);
        card.addView(addressRow);
        LinearLayout hostField = column();
        LinearLayout portField = column();
        LinearLayout.LayoutParams hostPlace = new LinearLayout.LayoutParams(0, -2, 1);
        hostPlace.rightMargin = dp(10);
        addressRow.addView(hostField, hostPlace);
        addressRow.addView(portField, new LinearLayout.LayoutParams(dp(getResources().getConfiguration().fontScale > 1.2f ? 104 : 86), -2));
        host = field(hostField, "服务器地址", "IP 或域名",
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, profile == null ? "" : profile.host());
        port = field(portField, "端口", Integer.toString(protocolValue.port), InputType.TYPE_CLASS_NUMBER,
            Integer.toString(profile == null ? protocolValue.port : profile.port()));

        LinearLayout authCard = column();
        authCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        authCard.setBackground(panel());
        add(page, authCard, 12);

        add(authCard, text("身份认证", 15, ACCENT, true), 2);
        user = field(authCard, "用户名", "输入用户名", InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, profile == null ? "" : profile.user());

        LinearLayout authSwitch = new LinearLayout(this);
        authSwitch.setBackground(surface(ELEVATED, BORDER, 12));
        authSwitch.setPadding(dp(3), dp(3), dp(3), dp(3));
        TextView pwdTab = text("密码", 13, TEXT, true);
        TextView keyTab = text("SSH 私钥", 13, MUTED, false);
        for (TextView tab : new TextView[]{pwdTab, keyTab}) {
            tab.setGravity(Gravity.CENTER);
            tab.setMinHeight(dp(38));
            tab.setForeground(feedback(10));
            authSwitch.addView(tab, new LinearLayout.LayoutParams(0, -2, 1));
        }
        add(authCard, authSwitch, 12);

        keyButton = button("", false);
        keyButton.setSingleLine(false);
        keyButton.setMaxLines(2);
        keyButton.setOnClickListener(view -> {
            if (keyBytes != null || usesSavedKey()) {
                clearKey();
                removedKey = true;
                secret.setText("");
                updateKeyLabel();
                return;
            }
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            startActivityForResult(picker, KEY_PICKER);
        });
        add(authCard, keyButton, 10);

        TextView secretLabel = text("服务器密码", 13, MUTED, true);
        add(authCard, secretLabel, 8);
        LinearLayout secretBox = new LinearLayout(this);
        secretBox.setGravity(Gravity.CENTER_VERTICAL);
        secret = new EditText(widgetContext());
        secret.setTextColor(TEXT);
        secret.setHintTextColor(MUTED);
        secret.setTextSize(16);
        secret.setSingleLine(true);
        secret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        secret.setHint("输入密码");
        secret.setTag(secretLabel);
        secret.setContentDescription("服务器密码");
        secret.setSaveEnabled(false);
        secret.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        secret.setBackground(null);
        secret.setMinHeight(dp(48));
        secret.setPadding(dp(12), dp(9), dp(4), dp(9));
        secretBox.addView(secret, new LinearLayout.LayoutParams(0, -2, 1));
        boolean[] secretVisible = {false};
        ImageButton eye = iconButton(UiIcon.Kind.EYE, "显示密码", null);
        eye.setPadding(dp(11), dp(11), dp(11), dp(11));
        eye.setImageDrawable(new UiIcon(UiIcon.Kind.EYE, MUTED));
        eye.setOnClickListener(v -> {
            secretVisible[0] = !secretVisible[0];
            int cursor = secret.getSelectionEnd();
            secret.setInputType(InputType.TYPE_CLASS_TEXT | (secretVisible[0]
                ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            if (cursor >= 0) secret.setSelection(Math.min(cursor, secret.length()));
            eye.setImageDrawable(new UiIcon(secretVisible[0] ? UiIcon.Kind.EYE_OFF : UiIcon.Kind.EYE,
                secretVisible[0] ? ACCENT : MUTED));
            eye.setContentDescription(secretVisible[0] ? "隐藏密码" : "显示密码");
        });
        secretBox.addView(eye, new LinearLayout.LayoutParams(dp(44), dp(44)));
        android.graphics.drawable.StateListDrawable secretBg = new android.graphics.drawable.StateListDrawable();
        secretBg.addState(new int[]{android.R.attr.state_focused}, surfaceThick(PANEL, ACCENT, CONTROL));
        secretBg.addState(new int[0], surface(ELEVATED, BORDER, CONTROL));
        secretBox.setBackground(secretBg);
        secret.setOnFocusChangeListener((v, hasFocus) -> secretBox.setBackground(
            hasFocus ? surfaceThick(PANEL, ACCENT, CONTROL) : surface(ELEVATED, BORDER, CONTROL)));
        add(authCard, secretBox, 4);

        remember = new ToggleControl(this, "本机加密保存凭据", null,
            profile == null ? preferences.rememberDefault() : profile.remember(), null);
        remember.compact();
        add(authCard, remember, 10);

        LinearLayout sshOptions = column();
        sshOptions.setPadding(dp(16), dp(8), dp(16), dp(12));
        sshOptions.setBackground(panel());
        add(page, sshOptions, 12);
        tmux = new ToggleControl(this, "断线恢复（需 tmux）", null, profile != null && profile.restore(), null);
        tmux.compact();
        tmux.setContentDescription("断线后恢复终端，服务器需安装 tmux");
        sshOptions.addView(tmux);

        LinearLayout interval = new LinearLayout(this);
        interval.setGravity(Gravity.CENTER_VERTICAL);
        TextView intervalTitle = text("SSH 心跳间隔", 14, TEXT, false);
        interval.addView(intervalTitle, new LinearLayout.LayoutParams(0, -2, 1));
        String[] labels = new String[HEARTBEATS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = HEARTBEATS[i] + " 秒";
        heartbeat = selector(labels);
        heartbeat.setContentDescription("SSH 心跳间隔");
        int currentHeartbeat = profile == null ? preferences.defaultHeartbeat() : profile.heartbeat();
        for (int i = 0; i < HEARTBEATS.length; i++) {
            if (HEARTBEATS[i] == currentHeartbeat) heartbeat.setSelection(i);
        }
        interval.addView(heartbeat, new LinearLayout.LayoutParams(-2, -2));
        if (getResources().getConfiguration().fontScale >= 1.2f
                && getResources().getConfiguration().screenWidthDp < 420) {
            interval.setOrientation(LinearLayout.VERTICAL);
            intervalTitle.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
            intervalTitle.setPadding(0, dp(6), 0, dp(6));
            heartbeat.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        }
        add(sshOptions, interval, 4);

        Button save = button("保存服务器", false);
        Button launch = button(openFilesAfterSaving ? "保存并打开文件" : "保存并连接", true);
        save.setOnClickListener(view -> saveProfile(false, false));
        launch.setOnClickListener(view -> saveProfile(true, openFilesAfterSaving));
        add(page, launch, 16);
        add(page, save, 10);
        formMessage = text("", 13, AMBER, false);
        formMessage.setVisibility(View.GONE);
        add(page, formMessage, 6);

        Protocol[] previous = {protocolValue};
        refreshAuthUi = () -> {
            boolean ssh = selectedProtocol() == Protocol.SSH;
            boolean keyActive = ssh && (useKeyAuth || keyBytes != null || usesSavedKey());
            authSwitch.setVisibility(ssh ? View.VISIBLE : View.GONE);
            pwdTab.setBackground(keyActive ? null : surface(PANEL, BORDER, 9));
            pwdTab.setTextColor(keyActive ? MUTED : ACCENT);
            pwdTab.setTypeface(Typeface.create(keyActive ? "sans-serif" : "sans-serif-medium", Typeface.NORMAL));
            keyTab.setBackground(keyActive ? surface(PANEL, BORDER, 9) : null);
            keyTab.setTextColor(keyActive ? ACCENT : MUTED);
            keyTab.setTypeface(Typeface.create(keyActive ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
            keyButton.setVisibility(keyActive ? View.VISIBLE : View.GONE);
            updateKeyLabel();
        };

        Runnable showOptions = () -> {
            Protocol mode = selectedProtocol();
            boolean ssh = mode == Protocol.SSH;
            for (int i = 0; i < protoChips.length; i++) {
                boolean active = i == selectedProtocolIndex;
                protoChips[i].setTextColor(active ? ACCENT : MUTED);
                protoChips[i].setTypeface(Typeface.create(active ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
                protoChips[i].setBackground(active
                    ? surface(tone(ACCENT), androidx.core.graphics.ColorUtils.setAlphaComponent(ACCENT, 120), 10)
                    : surface(ELEVATED, BORDER, 10));
            }
            if (mode != previous[0]) {
                if (mode.ordinal() != restoredProtocol && port.getText().toString().equals(Integer.toString(previous[0].port))) {
                    port.setText(Integer.toString(mode.port));
                }
                secret.setText("");
            }
            restoredProtocol = -1;
            previous[0] = mode;
            ftpNote.setVisibility(mode == Protocol.FTP ? View.VISIBLE : View.GONE);
            sshOptions.setVisibility(ssh ? View.VISIBLE : View.GONE);
            refreshAuthUi.run();
        };
        refreshProtocolUi = showOptions;

        for (int i = 0; i < protoChips.length; i++) {
            int pos = i;
            protoChips[i].setOnClickListener(v -> {
                if (selectedProtocolIndex == pos) return;
                selectedProtocolIndex = pos;
                showOptions.run();
            });
        }
        pwdTab.setOnClickListener(v -> {
            useKeyAuth = false;
            if (keyBytes != null || usesSavedKey()) {
                clearKey();
                removedKey = true;
                secret.setText("");
            }
            refreshAuthUi.run();
        });
        keyTab.setOnClickListener(v -> {
            useKeyAuth = true;
            refreshAuthUi.run();
        });

        for (EditText field : new EditText[]{host, port, user}) {
            field.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                    updateKeyLabel();
                }
                @Override public void afterTextChanged(android.text.Editable value) {}
            });
        }
        showOptions.run();
        initialForm = formValues();
        root.requestFocus();
    }

    private java.util.List<Object> initialForm;

    private java.util.List<Object> formValues() {
        return java.util.Arrays.<Object>asList(displayName.getText().toString(), group.getText().toString(),
            host.getText().toString(), port.getText().toString(), user.getText().toString(),
            selectedProtocol(), remember.isChecked(), tmux.isChecked(), heartbeat.getSelectedItemPosition());
    }

    private void returnToSource(boolean terminal, String id) {
        if (editing) {
            secret.setText("");
            clearKey();
            editing = false;
        }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
        Profile p = id == null ? null : profiles.find(id);
        if (terminal && service != null && service.active()) showTerminal();
        else if (p != null) serverDetails(p, getSharedPreferences("favorites", MODE_PRIVATE).getBoolean(p.id(), false));
        else showHome();
    }

    private void leaveEditor() {
        if (secret.length() == 0 && keyBytes == null && !removedKey && formValues().equals(initialForm)) {
            returnToSource(editorFromTerminal, editorFromDetail);
            return;
        }
        new QizhouDialog(this, "放弃未保存的更改？")
            .action("继续编辑", false, null)
            .destructive("放弃", () -> returnToSource(editorFromTerminal, editorFromDetail)).show();
    }

    private android.content.Context widgetContext() {
        return PANEL == 0xffffffff ? new android.view.ContextThemeWrapper(this, android.R.style.Theme_Material_Light_NoActionBar) : this;
    }

    private Spinner selector(String[] labels) {
        android.content.Context theme = widgetContext();
        Spinner selector = new Spinner(theme, Spinner.MODE_DROPDOWN);
        selector.setMinimumHeight(dp(44));
        selector.setBackground(surface(ELEVATED, BORDER, CONTROL));
        selector.setForeground(feedback(CONTROL));
        selector.setPopupBackgroundDrawable(surface(PANEL, BORDER, CONTROL));
        selector.setAdapter(new ArrayAdapter<String>(theme, android.R.layout.simple_spinner_item, labels) {
            private TextView choice(int position, boolean menu) {
                TextView value = text(getItem(position), 14, TEXT, false);
                value.setGravity(Gravity.CENTER_VERTICAL);
                value.setMinHeight(dp(46));
                value.setPaddingRelative(dp(12), dp(6), dp(12), dp(6));
                if (!menu || position == selector.getSelectedItemPosition()) {
                    UiIcon icon = new UiIcon(menu ? UiIcon.Kind.CHECK : UiIcon.Kind.DOWN, menu ? ACCENT : MUTED);
                    icon.setBounds(0, 0, dp(17), dp(17));
                    value.setCompoundDrawablePadding(dp(8));
                    value.setCompoundDrawablesRelative(null, null, icon, null);
                }
                if (menu) value.setBackground(feedback(CONTROL));
                return value;
            }
            @Override public View getView(int position, View recycled, android.view.ViewGroup parent) {
                return choice(position, false);
            }
            @Override public View getDropDownView(int position, View recycled, android.view.ViewGroup parent) {
                return choice(position, true);
            }
        });
        return selector;
    }

    private Protocol selectedProtocol() {
        Protocol[] all = Protocol.values();
        return all[Math.max(0, Math.min(all.length - 1, selectedProtocolIndex))];
    }

    private boolean sameFormLogin() {
        return editingProfile != null && selectedProtocol() == editingProfile.protocol()
            && host.getText().toString().trim().equalsIgnoreCase(editingProfile.host())
            && port.getText().toString().trim().equals(Integer.toString(editingProfile.port()))
            && user.getText().toString().trim().equals(editingProfile.user());
    }

    private boolean usesSavedKey() {
        return !removedKey && sameFormLogin() && !editingProfile.keyName().isEmpty()
            && selectedProtocol() == Protocol.SSH;
    }

    private void saveProfile(boolean launch, boolean files) {
        String hostname = host.getText().toString().trim();
        if (hostname.startsWith("[") && hostname.endsWith("]")) {
            hostname = hostname.substring(1, hostname.length() - 1);
        }
        try {
            if (hostname.indexOf(':') == -1) hostname = IDN.toASCII(hostname, IDN.USE_STD3_ASCII_RULES);
            hostname = hostname.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException error) {
            hostname = "";
        }
        if (!ServerProfiles.labelValid(displayName.getText().toString())) {
            displayName.setError("名称最多 256 个字符，不能包含控制字符");
            displayName.requestFocus();
            return;
        }
        if (!ServerProfiles.labelValid(group.getText().toString())) {
            group.setError("分组最多 256 个字符，不能包含控制字符");
            group.requestFocus();
            return;
        }
        if (hostname.length() > 255 || hostname.isEmpty() || !hostname.matches("[A-Za-z0-9._:%-]+")
            || (hostname.contains(":") && hostname.chars().filter(c -> c == ':').count() < 2)) {
            host.setError("请输入 IP 地址或域名");
            host.requestFocus();
            return;
        }
        int serverPort;
        try {
            serverPort = Integer.parseInt(port.getText().toString().trim());
        } catch (NumberFormatException error) {
            serverPort = 0;
        }
        if (serverPort < 1 || serverPort > 65535) {
            port.setError("端口须在 1 到 65535 之间");
            port.requestFocus();
            return;
        }
        String login = user.getText().toString().trim();
        if (login.isEmpty() || login.length() > 128 || login.codePoints().anyMatch(Character::isISOControl)) {
            user.setError("用户名不能为空，最多 128 个字符");
            user.requestFocus();
            return;
        }
        Protocol mode = selectedProtocol();
        Profile profile = new Profile(editingProfile == null ? UUID.randomUUID().toString() : editingProfile.id(),
            displayName.getText().toString().trim(), hostname, serverPort, login, mode, tmux.isChecked(),
            HEARTBEATS[heartbeat.getSelectedItemPosition()], remember.isChecked(), "", "");
        boolean canReuse = profile.sameLogin(editingProfile) && editingProfile.hasSavedLogin() && !removedKey;
        byte[] selectedKey = mode == Protocol.SSH ? keyBytes : null;
        boolean newLogin = selectedKey != null || secret.length() != 0
            || (mode == Protocol.FTP && "anonymous".equalsIgnoreCase(login) && !canReuse);
        Credentials credentials = null;
        try {
            String storedKeyName = "";
            if (selectedKey != null) storedKeyName = keyName;
            else if (canReuse) storedKeyName = editingProfile.keyName();
            if (newLogin) {
                byte[] privateKey = selectedKey == null ? null : selectedKey.clone();
                if (privateKey == null && !storedKeyName.isEmpty()) {
                    try (Credentials saved = profiles.unlock(editingProfile)) {
                        privateKey = saved.key().clone();
                    }
                }
                credentials = new Credentials(secret.getText().toString().getBytes(StandardCharsets.UTF_8),
                    privateKey);
            } else if (launch && canReuse) {
                credentials = profiles.unlock(editingProfile);
            }
            if (launch && credentials == null) {
                formError("请输入密码或选择该服务器的 SSH 私钥。");
                return;
            }
            profile = new Profile(profile.id(), profile.name(), profile.host(), profile.port(), profile.user(),
                profile.protocol(), profile.restore(), profile.heartbeat(), profile.remember(), storedKeyName,
                canReuse ? editingProfile.sealed() : "");
            profiles.save(profile, newLogin ? credentials : null, remember.isChecked());
            getSharedPreferences("groups", MODE_PRIVATE).edit().putString(profile.id(), group.getText().toString().trim()).apply();
            filter = "";
            Profile saved = profiles.find(profile.id());
            if (launch) {
                Credentials ready = credentials;
                credentials = null;
                showHome();
                launch(saved, files || mode != Protocol.SSH, ready);
            } else {
                showHome();
            }
        } catch (Exception error) {
            formError("无法读取或保存登录凭据。请重新输入登录信息。");
        } finally {
            if (credentials != null) credentials.close();
        }
    }

    private void openProfile(Profile profile, boolean files) {
        if (!files && service != null && service.resume(profile)) {
            showTerminal();
            return;
        }
        connectProfile(profile, files);
    }

    private void connectProfile(Profile profile, boolean files) {
        boolean wasTerminal = showingTerminal;
        try {
            Credentials login = profiles.unlock(profile);
            if (login != null) {
                launch(profile, files, login);
                return;
            }
        } catch (Exception error) {
            showEditor(profile, files);
            formError("无法解锁保存的登录信息，请重新输入。");
            return;
        }
        showEditor(profile, files);
        if (wasTerminal) formError(files ? "请输入登录信息以打开文件管理。" : "请输入登录信息以新建会话。");
    }

    private void launch(Profile profile, boolean files, Credentials credentials) {
        if (profile.protocol() == Protocol.FTP) {
            QizhouDialog warning = new QizhouDialog(this, "使用明文 FTP？")
                .message("用户名、密码和文件会以明文传输。")
                .action("取消", false, credentials::close)
                .action("连接", true, () -> openFiles(profile, credentials));
            warning.setOnCancelListener(dialog -> credentials.close());
            warning.show();
            return;
        }
        if (files) {
            openFiles(profile, credentials);
            return;
        }
        if (service == null) {
            credentials.close();
            toast("SSH 服务正在启动，请稍后重试");
            return;
        }
        startTerminal(profile, credentials);
    }

    private void startTerminal(Profile profile, Credentials login) {
        SshTransport.Config config;
        try (login) {
            config = login.ssh(profile);
        }
        try {
            startForegroundService(new Intent(this, SshService.class));
        } catch (IllegalStateException | SecurityException error) {
            config.clearSecrets();
            toast("系统阻止了后台服务启动，请检查应用的后台设置");
            return;
        }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
        service.begin(profile.id(), profile.title(), config);
        showTerminal();

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED && !settings.getBoolean("asked_notifications", false)) {
            settings.edit().putBoolean("asked_notifications", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
        }
    }

    private void openFiles(Profile profile, Credentials credentials) {
        filesFromDetail = details ? detailId : null;
        details = false;
        returnToTerminal = showingTerminal;
        showingTerminal = false;
        editing = false;
        closeFiles();
        clearKey();
        terminalView = null;
        root.removeAllViews();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
        filePage = new FilePage(this, root, profile, credentials, preferences.fileOrder(), restoredDirectory);
        syncBack();
        restoredDirectory = null;
    }

    void leaveFiles() {
        if (filePage != null && filePage.handleBack(this::closeFileScreen)) return;
        closeFileScreen();
    }

    void closeFileScreen() {
        closeFiles();
        returnToSource(returnToTerminal, filesFromDetail);
    }

    private void closeFiles() {
        if (filePage == null) return;
        filePage.close();
        filePage = null;
    }

    private Runnable unregisterBack;
    private int backMode;

    private boolean keyboardVisible() {
        if (Build.VERSION.SDK_INT >= 30 && root.getRootWindowInsets() != null)
            return root.getRootWindowInsets().isVisible(WindowInsets.Type.ime());
        android.graphics.Rect frame = new android.graphics.Rect();
        root.getWindowVisibleDisplayFrame(frame);
        return root.getRootView().getHeight() - frame.bottom > dp(112);
    }

    private void syncBack() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean nested = sessionTab || showingTerminal || filePage != null || showingSettings || editing || details || !filter.isEmpty();
        int mode = !visible || !nested ? 0 : showingTerminal && compact ? 2 : 1;
        if (backMode == mode) return;
        if (unregisterBack != null) unregisterBack.run();
        unregisterBack = null;
        backMode = mode;
        if (mode == 0) return;
        android.window.OnBackInvokedDispatcher dispatcher = getOnBackInvokedDispatcher();
        android.window.OnBackInvokedCallback callback = this::navigateBack;
        dispatcher.registerOnBackInvokedCallback(mode == 2
            ? android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY
            : android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
        unregisterBack = () -> dispatcher.unregisterOnBackInvokedCallback(callback);
    }

    @Override public void onBackPressed() {
        navigateBack();
    }

    private void navigateBack() {
        if (showingTerminal && compact) toggleCompact();
        else if (filePage != null) leaveFiles();
        else if (showingSettings) leaveSettings();
        else if (editing) leaveEditor();
        else if (sessionTab || details || showingTerminal) showHome();
        else if (!filter.isEmpty()) {
            filter = "";
            showHome();
        } else super.onBackPressed();
    }

    void imported() {
        leaveAbout();
        settingsPage = null;
        showHome();
        toast("已导入服务器配置");
    }

    void privacy() {
        int flag = android.view.WindowManager.LayoutParams.FLAG_SECURE;
        if (preferences.enabled("secure")) getWindow().addFlags(flag);
        else getWindow().clearFlags(flag);
    }

    private void showSettings() {
        dismissFingerprint();
        settingsFromTerminal = showingTerminal;
        showingTerminal = false;
        showingSettings = true;
        terminalView = null;
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
        settingsPage = new SettingsPage(this, preferences, scrollPage(), this::leaveSettings, this::showBackgroundSettings);
        if (settingsFromTerminal) settingsPage.terminal();
        root.requestFocus();
    }

    private SettingsPage settingsPage;

    private void leaveSettings() {
        if (!settingsFromTerminal && settingsPage != null && settingsPage.back()) return;
        settingsPage = null;
        showingSettings = false;
        if (settingsFromTerminal && service != null) showTerminal();
        else showHome();
    }

    static final String[] PALETTES = {"石墨蓝", "松青", "纯黑", "云白", "跟随系统"};
    static final int[] HUES = {0xff92b4ff, 0xff8be2c0, 0xffc5b6ff, 0xff1668b4, 0xff8194b0};

    static final int[] LIGHT_ACCENTS = {0xff2458cf, 0xff006f76, 0xff157047, 0xff7441be, 0xffa04c00, 0xffb2305f};
    static final int[] DARK_ACCENTS = {0xff92b4ff, 0xff6edbdf, 0xff84dca4, 0xffc5abff, 0xffffba72, 0xffff9abb};

    int palette() {
        int i = getSharedPreferences("appearance", MODE_PRIVATE).getInt("palette", 0);
        return i >= 0 && i < PALETTES.length ? i : 0;
    }

    private void applyPalette() {
        int i = palette();
        if (i == 4) i = (getResources().getConfiguration().uiMode & 0x30) == 0x20 ? 0 : 3;
        BG = new int[]{0xff0b0f16, 0xff0a1312, 0xff000000, 0xfff4f6fb}[i];
        PANEL = new int[]{0xff151c26, 0xff132220, 0xff111216, 0xffffffff}[i];
        ELEVATED = new int[]{0xff1e2736, 0xff1b302c, 0xff1c1e24, 0xffeef2f8}[i];
        BORDER = new int[]{0xff283446, 0xff25403b, 0xff272933, 0xffe0e7f1}[i];
        MUTED = new int[]{0xff8f9fb5, 0xff8eaba2, 0xff989aa8, 0xff5b6b80}[i];
        int tint = getSharedPreferences("appearance", 0).getInt("accent", -1);
        ACCENT = tint >= 0 && tint < LIGHT_ACCENTS.length ? (i == 3 ? LIGHT_ACCENTS : DARK_ACCENTS)[tint] : HUES[i];
        TEXT = i == 3 ? 0xff141e2c : 0xfff0f4fa;
        DANGER = i == 3 ? 0xffbd2c3d : 0xffff9e94;
        AMBER = i == 3 ? 0xff9a5800 : 0xffffcd7a;
        SUCCESS = i == 3 ? 0xff117a52 : new int[]{0xff65dda8, 0xff7ae6b5, 0xff6ee0ad, 0xff117a52}[i];
        applySystemBars();
    }

    private void applySystemBars() {
        boolean light = PANEL == android.graphics.Color.WHITE;
        if (Build.VERSION.SDK_INT >= 31) {
            android.view.WindowInsetsController controller = getWindow().getDecorView().getWindowInsetsController();
            if (controller != null) {
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(light ? mask : 0, mask);
            }
        } else {
            View decor = getWindow().getDecorView();
            int icons = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility(light ? decor.getSystemUiVisibility() | icons : decor.getSystemUiVisibility() & ~icons);
        }
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().setStatusBarColor(BG);
            getWindow().setNavigationBarColor(BG);
        }
    }

    void setPalette(int index) {
        getSharedPreferences("appearance", MODE_PRIVATE).edit().putInt("palette", index).apply();
        applyPalette();
        root.setBackgroundColor(BG);
    }

    int controlEdge() {
        return PANEL == 0xffffffff ? 0xffcbd5e3 : 0xff344357;
    }

    private int pressColor() {
        return (ACCENT & 0xffffff) | (PANEL == 0xffffffff ? 0x1c000000 : 0x22000000);
    }

    android.graphics.drawable.RippleDrawable feedback(int radius) {
        return new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(pressColor()), null,
            surface(0xffffffff, 0, radius));
    }

    android.graphics.drawable.Drawable buttonBackground(boolean primary) {
        boolean light = PANEL == 0xffffffff;
        android.graphics.drawable.StateListDrawable fills = new android.graphics.drawable.StateListDrawable();
        fills.addState(new int[]{-android.R.attr.state_enabled}, surface(PANEL, BORDER, CONTROL));
        fills.addState(new int[]{android.R.attr.state_selected}, surface(tone(ACCENT), ACCENT, CONTROL));
        fills.addState(new int[]{android.R.attr.state_focused}, surface(primary ? ACCENT : PANEL, TEXT, CONTROL));
        fills.addState(new int[0], primary ? surface(ACCENT, 0, CONTROL)
            : surface(ELEVATED, BORDER, CONTROL));
        return new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(primary ? (light ? 0x44000000 : 0x55ffffff) : (light ? 0x20142945 : 0x24000000)),
            fills, surface(0xffffffff, 0, CONTROL));
    }

    void applySelectableBackground(View view) {
        view.setBackground(feedback(12));
    }

    LinearLayout pageHeader(LinearLayout parent, String label, Runnable leave) {
        LinearLayout box = column();
        if (parent == root) box.setPadding(dp(18), dp(10), dp(18), dp(8));
        LinearLayout title = new LinearLayout(this);
        title.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton back = tonalIconButton(UiIcon.Kind.BACK, "返回", leave);
        title.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView name = text(label, 20, TEXT, true);
        if (android.os.Build.VERSION.SDK_INT >= 28) name.setAccessibilityHeading(true);
        LinearLayout.LayoutParams namePlace = new LinearLayout.LayoutParams(0, -2, 1);
        namePlace.leftMargin = dp(12);
        title.addView(name, namePlace);
        box.addView(title);
        parent.addView(box);
        return box;
    }

    private void formError(String message) {
        formMessage.setText(message);
        formMessage.setVisibility(View.VISIBLE);
    }

    private void sessions() {
        if (service == null) return;
        QizhouDialog menu = new QizhouDialog(this, "会话管理");
        if (service.hasSessions()) menu.section("活动连接");
        for (SshService.Session session : service.sessions()) {
            menu.option("#" + session.number + "  " + session.profileTitle() + " · " + session.status().title() + session.elapsed(),
                session.selectedNow() && showingTerminal ? UiIcon.Kind.CHECK : UiIcon.Kind.TERMINAL, () -> {
                    if (service != null && service.select(session)) showTerminal();
                    else toast("会话已结束");
                });
        }
        if (showingTerminal) {
            menu.section("当前终端");
            Profile profile = profiles.find(service.profileId());
            if (service.matches(profile) && !profile.restore()) {
                menu.option("新建同主机会话", UiIcon.Kind.PLUS, () -> connectProfile(profile, false));
            }
            if (service.status().phase() == SshService.Phase.RETRYING)
                menu.option("立即重连", UiIcon.Kind.REFRESH, service.selected()::retryNow);
            SshService.Session target = service.selected();
            if (target.active()) menu.option("重命名会话", UiIcon.Kind.EDIT, () -> {
                LinearLayout box = column();
                EditText name = field(box, "会话名称", "仅用于当前连接", InputType.TYPE_CLASS_TEXT, target.profileTitle());
                name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
                new QizhouDialog(this, "重命名会话").content(box)
                    .action("取消", false, null)
                    .action("确定", true, () -> {
                        String title = name.getText().toString().trim();
                        if (!title.isEmpty() && target.active() && target.selectedNow()) {
                            target.rename(title);
                            showTerminal();
                        }
                    }).show();
            });
            menu.option("隐藏标题栏", UiIcon.Kind.SCREEN, this::toggleCompact);
            menu.option("查找与复制历史输出", UiIcon.Kind.COPY, this::searchOutput);
            menu.option("回到最新输出", UiIcon.Kind.BOTTOM, () -> {
                if (terminalView != null && service != null) {
                    service.terminal().bottom();
                    terminalView.invalidate();
                    if (jumpBottom != null) jumpBottom.setVisibility(View.GONE);
                }
            });
            menu.option("终端设置", UiIcon.Kind.SETTINGS, this::showSettings);
            menu.section("服务器");
            menu.option("选择其他服务器", UiIcon.Kind.SERVER, this::showHome);
        }
        menu.action("关闭", false, null).show();
    }

    void searchOutput() {
        if (service != null && showingTerminal && terminalView != null)
            new HistorySearch(this, terminalView, service.terminal());
    }

    private boolean compact;
    private LinearLayout terminalHeader;
    private ImageButton restoreHeader;
    private void toggleCompact() {
        if (!showingTerminal || terminalHeader == null) return;
        compact = !compact;
        terminalHeader.setVisibility(compact ? View.GONE : View.VISIBLE);
        terminalView.restoreOnSwipe(compact ? () -> {
            if (showingTerminal && compact) toggleCompact();
        } : null);
        restoreHeader.setVisibility(compact ? View.VISIBLE : View.GONE);
        syncBack();
        if (compact) restoreHeader.announceForAccessibility("标题栏已隐藏，返回或点按显示标题栏可恢复");
    }

    private void showTerminal() {
        if (service == null) return;
        root.removeCallbacks(sessionClock);
        sessionTab = false;
        sessionList = null;
        closeFiles();
        details = false;
        editing = false;
        showingTerminal = true;
        showingSettings = false;
        lastStatus = null;
        root.removeAllViews();

        LinearLayout header = column();
        terminalHeader = header;
        compact = false;
        header.setBackgroundColor(PANEL);
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(4), dp(4), dp(12), dp(4));
        ImageButton back = iconButton(UiIcon.Kind.BACK, "服务器列表", () -> {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
            showHome();
        });
        LinearLayout.LayoutParams backPlace = new LinearLayout.LayoutParams(dp(46), dp(46));
        backPlace.rightMargin = dp(4);
        headerRow.addView(back, backPlace);

        LinearLayout status = column();
        headerRow.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        TextView target = text("#" + service.selected().number + "  " + service.profileTitle(), 15, TEXT, true);
        target.setSingleLine(true);
        target.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(status, target, 0);
        LinearLayout statusLine = new LinearLayout(this);
        statusLine.setGravity(Gravity.CENTER_VERTICAL);
        statusDot = new View(this);
        statusDot.setBackground(surface(AMBER, 0, 4));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(7), dp(7));
        dotLp.setMarginEnd(dp(6));
        statusLine.addView(statusDot, dotLp);
        statusTitle = text("", 12, ACCENT, true);
        statusLine.addView(statusTitle);
        add(status, statusLine, 1);
        statusDetail = text("", 11, MUTED, false);
        statusDetail.setMaxLines(2);
        statusDetail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(status, statusDetail, 1);

        ImageButton switcher = iconButton(UiIcon.Kind.SERVER, "会话管理", this::sessions);
        LinearLayout.LayoutParams switchLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        switchLp.setMarginEnd(dp(4));
        headerRow.addView(switcher, switchLp);

        terminalAction = button("", false);
        terminalAction.setMinWidth(dp(56));
        terminalAction.setMinimumWidth(dp(56));
        terminalAction.setMinHeight(dp(40));
        terminalAction.setMinimumHeight(dp(40));
        terminalAction.setPadding(dp(12), dp(6), dp(12), dp(6));
        terminalAction.setOnClickListener(view -> {
            if (service == null) return;
            if (service.active()) new QizhouDialog(this, "断开当前会话？")
                .message("将结束「" + service.profileTitle() + "」的 SSH 连接。返回首页可保留会话。")
                .action("取消", false, null)
                .destructive("断开", () -> { if (service == null) return;
                    service.stopConnection();
                    if (service.hasSessions() && service.select(service.sessions().get(0))) showTerminal(); }).show();
            else {
                getSystemService(InputMethodManager.class)
                    .hideSoftInputFromWindow(root.getWindowToken(), 0);
                showHome();
            }
        });
        headerRow.addView(terminalAction, new LinearLayout.LayoutParams(-2, -2));
        header.addView(headerRow);
        View topRule = new View(this);
        topRule.setBackgroundColor(BORDER);
        header.addView(topRule, new LinearLayout.LayoutParams(-1, strokePx()));
        root.addView(header);

        service.terminal().colors(preferences.scheme());
        android.widget.FrameLayout stage = new android.widget.FrameLayout(this);
        terminalView = new TerminalView(this, service.selected(), preferences.terminalSize());
        terminalView.setKeepScreenOn(preferences.enabled("awake"));
        stage.addView(terminalView, new android.widget.FrameLayout.LayoutParams(-1, -1));

        ImageButton jump = new ImageButton(this);
        jump.setImageDrawable(new UiIcon(UiIcon.Kind.BOTTOM, ACCENT));
        jump.setBackground(surface(PANEL, BORDER, 20));
        jump.setElevation(dp(4));
        jump.setPadding(dp(10), dp(10), dp(10), dp(10));
        jump.setScaleType(ImageView.ScaleType.FIT_CENTER);
        jump.setContentDescription("回到最新输出");
        jump.setVisibility(View.GONE);
        jump.setOnClickListener(v -> {
            if (service != null) {
                service.terminal().bottom();
                terminalView.invalidate();
                jump.setVisibility(View.GONE);
            }
        });
        android.widget.FrameLayout.LayoutParams jumpLp = new android.widget.FrameLayout.LayoutParams(dp(40), dp(40), Gravity.BOTTOM | Gravity.END);
        jumpLp.setMargins(dp(12), dp(12), dp(14), dp(14));
        stage.addView(jump, jumpLp);
        jumpBottom = jump;
        terminalView.onScrollChanged(() -> {
            if (service != null && jumpBottom != null) {
                jumpBottom.setVisibility(service.terminal().topRow() < 0 ? View.VISIBLE : View.GONE);
            }
        });
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));

        View bottomRule = new View(this);
        bottomRule.setBackgroundColor(BORDER);
        root.addView(bottomRule, new LinearLayout.LayoutParams(-1, strokePx()));

        LinearLayout tools = new LinearLayout(this);
        tools.setPadding(dp(8), dp(2), dp(8), dp(2));
        tools.setBackgroundColor(PANEL);
        restoreHeader = terminalTool(tools, UiIcon.Kind.RESTORE, "显示标题栏", this::toggleCompact);
        restoreHeader.setVisibility(View.GONE);
        syncBack();
        terminalTool(tools, UiIcon.Kind.KEYBOARD, "键盘", () -> terminalView.showKeyboard());
        pasteButton = terminalTool(tools, UiIcon.Kind.PASTE, "粘贴", this::pasteClipboard);
        terminalTool(tools, UiIcon.Kind.COPY, "复制", this::showScreenText);
        Profile connected = profiles.find(service.profileId());
        if (service.matches(connected)) {
            terminalTool(tools, UiIcon.Kind.FOLDER, "文件", () -> openProfile(connected, true));
        }
        if (!preferences.shortcutBar()) {
            terminalTool(tools, UiIcon.Kind.MORE, "按键", this::showExtraKeys);
        }
        root.addView(tools);
        if (preferences.shortcutBar()) addShortcutBar();
        root.requestFocus();
        refresh();
    }

    private ImageButton terminalTool(LinearLayout tools, UiIcon.Kind kind, String label, Runnable action) {
        ImageButton item = iconButton(kind, label, action);
        item.setPadding(dp(12), dp(12), dp(12), dp(12));
        tools.addView(item, new LinearLayout.LayoutParams(0, dp(44), 1));
        return item;
    }

    private void addShortcutBar() {
        HorizontalScrollView keys = new HorizontalScrollView(this);
        keys.setHorizontalScrollBarEnabled(false);
        keys.setBackgroundColor(PANEL);
        LinearLayout strip = new LinearLayout(this);
        strip.setPadding(dp(8), dp(2), dp(8), dp(6));
        keys.addView(strip, new HorizontalScrollView.LayoutParams(-2, -2));
        key(strip, "更多键", this::showExtraKeys);
        Button ctrl = key(strip, "Ctrl", () -> terminalView.toggleCtrl());
        Button alt = key(strip, "Alt", () -> terminalView.toggleAlt());
        terminalView.onModifiersChanged(() -> {
            boolean c = terminalView.ctrl();
            boolean a = terminalView.alt();
            ctrl.setSelected(c);
            alt.setSelected(a);
            int activeText = PANEL == 0xffffffff ? 0xffffffff : 0xff092135;
            ctrl.setTextColor(c ? activeText : TEXT);
            alt.setTextColor(a ? activeText : TEXT);
            ctrl.setBackground(keyCapBackground(c));
            alt.setBackground(keyCapBackground(a));
        });
        key(strip, "Esc", () -> terminalView.specialKey(KeyEvent.KEYCODE_ESCAPE));
        key(strip, "Tab", () -> terminalView.specialKey(KeyEvent.KEYCODE_TAB));
        key(strip, "←", () -> terminalView.specialKey(KeyEvent.KEYCODE_DPAD_LEFT));
        key(strip, "↑", () -> terminalView.specialKey(KeyEvent.KEYCODE_DPAD_UP));
        key(strip, "↓", () -> terminalView.specialKey(KeyEvent.KEYCODE_DPAD_DOWN));
        key(strip, "→", () -> terminalView.specialKey(KeyEvent.KEYCODE_DPAD_RIGHT));
        key(strip, "回车", () -> terminalView.specialKey(KeyEvent.KEYCODE_ENTER));
        key(strip, "/", () -> terminalView.sendText("/"));
        key(strip, "-", () -> terminalView.sendText("-"));
        key(strip, "|", () -> terminalView.sendText("|"));
        key(strip, "~", () -> terminalView.sendText("~"));
        root.addView(keys);
    }

    private void showExtraKeys() {
        if (terminalView == null) return;
        String[] labels = {"Ctrl+C（中断）", "Ctrl+D（EOF）", "Ctrl+Z（挂起）", "Ctrl+L（清屏）",
            "Home", "End", "PgUp", "PgDn", "Insert", "Delete", "退格", "回车",
            "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12"};
        int[] codes = {KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_MOVE_END, KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_INSERT, KeyEvent.KEYCODE_FORWARD_DEL,
            KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_F2,
            KeyEvent.KEYCODE_F3, KeyEvent.KEYCODE_F4, KeyEvent.KEYCODE_F5, KeyEvent.KEYCODE_F6,
            KeyEvent.KEYCODE_F7, KeyEvent.KEYCODE_F8, KeyEvent.KEYCODE_F9, KeyEvent.KEYCODE_F10,
            KeyEvent.KEYCODE_F11, KeyEvent.KEYCODE_F12};
        QizhouDialog dialog = new QizhouDialog(this, "终端快捷键");
        if (!preferences.shortcutBar()) {
            TerminalView view = terminalView;
            dialog.option(view.ctrl() ? "取消 Ctrl" : "Ctrl", view.ctrl() ? UiIcon.Kind.CHECK : null, view::toggleCtrl);
            dialog.option(view.alt() ? "取消 Alt" : "Alt", view.alt() ? UiIcon.Kind.CHECK : null, view::toggleAlt);
            String[] commonLabels = {"Esc", "Tab", "上", "下", "左", "右"};
            int[] commonCodes = {KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};
            for (int i = 0; i < commonLabels.length; i++) {
                int keyCode = commonCodes[i];
                dialog.option(commonLabels[i], null, () -> view.specialKey(keyCode));
            }
        }
        for (int i = 0; i < labels.length; i++) {
            int which = i;
            dialog.option(labels[i], null, () -> {
                if (terminalView == null) return;
                if (which < 4) terminalView.controlShortcut("cdzl".charAt(which));
                else terminalView.specialKey(codes[which - 4]);
            });
        }
        dialog.option("应用设置", UiIcon.Kind.SETTINGS, this::showSettings)
            .action("关闭", false, null).show();
    }

    private void refreshHomeResume() {
        if (sessionTab) { renderSessions(); return; }
        if (recentCard == null || showingTerminal || filePage != null) return;
        boolean active = service != null && service.hasSessions();
        recentCard.setVisibility(active ? View.VISIBLE : View.GONE);
        if (active) {
            var s = service.active() ? service.selected() : service.sessions().get(0);
            String title = s.profileTitle();
            String sub = s.status().phase() == SshService.Phase.ONLINE ? s.endpoint() : s.status().title();
            if (!title.contentEquals(recentTitle.getText())) recentTitle.setText(title);
            if (recentSub != null && !sub.contentEquals(recentSub.getText())) recentSub.setText(sub);
        }
    }

    private void refresh() {
        if (service == null) return;
        if (!showingTerminal) {
            refreshHomeResume();
            return;
        }
        SshService.Status status = service.status();
        if (status != lastStatus) {
            lastStatus = status;
            int statusColor = status.phase() == SshService.Phase.ONLINE ? SUCCESS
                : status.phase() == SshService.Phase.IDLE ? TEXT : AMBER;
            statusTitle.setText(status.title());
            statusTitle.setTextColor(statusColor);
            if (statusDot != null) statusDot.setBackground(surface(statusColor, 0, 4));
            statusDetail.setText(status.detail());
            statusDetail.setVisibility(status.detail().isEmpty() || "直接连接".equals(status.detail()) ? View.GONE : View.VISIBLE);
            terminalAction.setText(service.active() ? "断开" : "首页");
            pasteButton.setEnabled(status.phase() == SshService.Phase.ONLINE);
            pasteButton.setAlpha(pasteButton.isEnabled() ? 1f : 0.45f);
        }
        if (jumpBottom != null) {
            jumpBottom.setVisibility(service.terminal().topRow() < 0 ? View.VISIBLE : View.GONE);
        }
        terminalView.invalidate();
        if (resumed) displayFingerprint();
    }

    private void showBackgroundSettings() {
        boolean restricted = Build.VERSION.SDK_INT >= 28
            && getSystemService(ActivityManager.class).isBackgroundRestricted();
        boolean exempt = getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
        int dataSaver = getSystemService(ConnectivityManager.class).getRestrictBackgroundStatus();
        StringBuilder message = new StringBuilder(
            "在系统的应用信息中，将电池用量设为「允许后台活动」或「不受限制」。"
            + "如果启用了省流量，也请检查栖舟的后台数据权限。");
        if (restricted) message.append("\n\n安卓报告此应用受到后台限制。");
        if (exempt) message.append("\n\n此应用已设为忽略安卓电池优化。");
        if (dataSaver == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED) {
            message.append("\n\n安卓报告省流量模式限制此应用的后台数据。");
        }
        String report = service == null ? "" : service.lastLoss();
        if (!report.isEmpty()) message.append("\n\n上次断线\n").append(report);
        QizhouDialog dialog = new QizhouDialog(this, "后台联网").message(message.toString());
        if (!report.isEmpty()) {
            dialog.option("复制诊断", null, () -> getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("SSH 断线诊断", report)));
        }
        dialog.action("关闭", false, null).action("打开设置", true, () -> startActivity(
            new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null))));
        dialog.show();
    }

    private void displayFingerprint() {
        SshService.Verify pending = service.verification();
        if (shownVerification == pending) return;
        dismissFingerprint();
        if (pending == null || pending.reply().isDone()) return;
        shownVerification = pending;
        fingerprintDialog = new QizhouDialog(this, "核对服务器指纹")
            .message(pending.host() + "\n\n" + pending.fingerprint()
                + "\n\n请与服务器管理员提供的 SHA-256 指纹核对。")
            .action("取消连接", false, () -> pending.reply().complete(false))
            .action("确认并信任", true, () -> pending.reply().complete(true));
        fingerprintDialog.setOnCancelListener(dialog -> pending.reply().complete(false));
        fingerprintDialog.show();
    }

    private void dismissFingerprint() {
        if (fingerprintDialog != null) fingerprintDialog.dismiss();
        fingerprintDialog = null;
        shownVerification = null;
    }

    private void pasteClipboard() {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            toast("剪贴板没有文本");
            return;
        }
        CharSequence content = clip.getItemAt(0).getText();
        if (content == null || content.length() == 0) {
            toast("剪贴板没有文本");
            return;
        }
        if (content.length() > 32_768) {
            toast("单次粘贴最多 32,768 个字符");
            return;
        }
        String paste = content.toString();
        if (service == null || terminalView == null) return;
        SshService.Session target = service.selected();
        TerminalView destination = terminalView;
        if (preferences.enabled("confirm_paste") || paste.chars().anyMatch(Character::isISOControl)) {
            new QizhouDialog(this, "粘贴到远程终端？")
                .message("#" + target.number + "  " + target.profileTitle() + "\n" + target.endpoint()
                    + "\n\n" + paste.split("\\r\\n|\\r|\\n", -1).length + " 行 · " + paste.length() + " 个字符"
                    + "\n" + paste.substring(0, Math.min(240, paste.length())).replace("\t", "⇥").replace("\r", "␍")
                        .replaceAll("[\\p{Cc}&&[^\\n]]", "�") + (paste.length() > 240 ? "…" : "")
                    + "\n\n换行与控制字符可能执行命令。")
                .action("取消", false, null)
                .action("粘贴", true, () -> { if (destination == terminalView && target.selectedNow() && target.active()) destination.paste(paste);
                    else toast("会话已变化，已取消粘贴"); })
                .show();
        } else {
            terminalView.paste(paste);
        }
    }

    private void showScreenText() {
        if (service == null) return;
        String captured = service.terminal().visibleText();
        if (captured.isEmpty()) {
            toast("屏幕上没有可复制的文本");
            return;
        }
        TextView content = text(captured, 14, TEXT, false);
        content.setTypeface(Typeface.MONOSPACE);
        content.setTextIsSelectable(true);
        content.setPadding(dp(6), dp(6), dp(6), dp(6));
        new QizhouDialog(this, "当前屏幕文本").content(content)
            .action("关闭", false, null)
            .action("复制全部", true, () -> {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("SSH", captured));
                if (Build.VERSION.SDK_INT < 33) toast("已复制");
            }).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        if (request == FilePage.UPLOAD || request == FilePage.DOWNLOAD || request == FilePage.DOWNLOAD_BATCH) {
            if (filePage != null) filePage.onFilePicked(request, data);
            return;
        }
        Uri uri = data.getData();
        if ((request == ConfigTransfer.EXPORT || request == ConfigTransfer.IMPORT) && uri != null) {
            ConfigTransfer.open(this, profiles, uri, request == ConfigTransfer.EXPORT);
            return;
        }
        if (request != KEY_PICKER || !editing || uri == null) return;
        EditText owner = secret;
        new Thread(() -> {
            try {
                byte[] bytes = readKey(uri);
                String name = fileName(uri);
                runOnUiThread(() -> {
                    if (isDestroyed() || !editing || secret != owner || selectedProtocol() != Protocol.SSH) {
                        Arrays.fill(bytes, (byte) 0);
                        return;
                    }
                    clearKey();
                    keyBytes = bytes;
                    keyName = name;
                    removedKey = true;
                    useKeyAuth = true;
                    secret.setText("");
                    if (refreshAuthUi != null) refreshAuthUi.run();
                    else updateKeyLabel();
                });
            } catch (IOException | SecurityException error) {
                runOnUiThread(() -> {
                    if (!isDestroyed() && editing && secret == owner) formError("无法读取私钥。请选择小于 128 KiB 的私钥文件。");
                });
            }
        }, "read-private-key").start();
    }

    private byte[] readKey(Uri uri) throws IOException {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("File unavailable");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4_096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (bytes.size() + count > MAX_KEY_BYTES) throw new IOException("File too large");
                bytes.write(buffer, 0, count);
            }
            if (bytes.size() == 0) throw new IOException("Empty file");
            return bytes.toByteArray();
        }
    }

    String fileName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
            new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            String found = cursor != null && cursor.moveToFirst() ? cursor.getString(0) : null;
            return found == null || found.isEmpty() ? "未命名文件" : found;
        } catch (RuntimeException error) {
            return "未命名文件";
        }
    }

    private void updateKeyLabel() {
        boolean privateKey = selectedProtocol() == Protocol.SSH && (keyBytes != null || usesSavedKey());
        boolean saved = !removedKey && sameFormLogin() && editingProfile.hasSavedLogin();
        String currentKey = keyBytes == null && privateKey ? editingProfile.keyName() : keyName;
        keyButton.setText(privateKey ? "移除私钥 · " + currentKey : "使用 SSH 私钥");
        secret.setHint(saved ? "留空继续使用已保存的凭据" : privateKey || useKeyAuth ? "私钥未加密可留空" : "输入密码");
        TextView label = (TextView) secret.getTag();
        String labelText = privateKey || useKeyAuth ? "私钥口令" : "服务器密码";
        label.setText(labelText);
        secret.setContentDescription(labelText);
    }

    private void clearKey() {
        if (keyBytes == null) return;
        Arrays.fill(keyBytes, (byte) 0);
        keyBytes = null;
        keyName = null;
    }

    private void styleInput(EditText input) {
        input.setMinHeight(dp(48));
        input.setPadding(dp(12), dp(9), dp(12), dp(9));
        android.graphics.drawable.StateListDrawable background = new android.graphics.drawable.StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, surfaceThick(PANEL, ACCENT, CONTROL));
        background.addState(new int[0], surface(ELEVATED, BORDER, CONTROL));
        input.setBackground(background);
    }

    EditText field(LinearLayout parent, String title, String hint, int type, String value) {
        TextView label = text(title, 13, MUTED, true);
        add(parent, label, 8);
        EditText edit = new EditText(widgetContext());
        edit.setTextColor(TEXT);
        edit.setHintTextColor(MUTED);
        edit.setTextSize(16);
        edit.setSingleLine(true);
        edit.setInputType(type);
        edit.setHint(hint);
        edit.setText(value);
        edit.setTag(label);
        edit.setContentDescription(title);
        styleInput(edit);
        edit.setSaveEnabled(false);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-1, -2);
        place.topMargin = dp(4);
        parent.addView(edit, place);
        return edit;
    }

    private android.graphics.drawable.Drawable keyCapBackground(boolean active) {
        boolean light = PANEL == 0xffffffff;
        return new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(active ? (light ? 0x44000000 : 0x55ffffff) : pressColor()),
            active ? surface(ACCENT, 0, 8) : surface(ELEVATED, BORDER, 8),
            surface(0xffffffff, 0, 8));
    }

    private Button key(LinearLayout parent, String label, Runnable action) {
        Button key = button(label, false);
        key.setMinWidth(dp(42));
        key.setMinimumWidth(dp(42));
        key.setMinHeight(dp(38));
        key.setMinimumHeight(dp(38));
        key.setTextSize(13);
        key.setPadding(dp(11), dp(4), dp(11), dp(4));
        key.setBackground(keyCapBackground(false));
        key.setOnClickListener(view -> action.run());
        if ("←↑↓→".contains(label)) {
            TerminalView owner = terminalView;
            key.setOnLongClickListener(view -> {
                view.post(new Runnable() {
                    public void run() {
                        if (view.isPressed() && view.isAttachedToWindow() && owner == terminalView) {
                            action.run();
                            view.postDelayed(this, 80);
                        }
                    }
                });
                return true;
            });
        }
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-2, dp(38));
        place.topMargin = dp(2);
        place.bottomMargin = dp(2);
        place.rightMargin = dp(6);
        parent.addView(key, place);
        return key;
    }

    Button addTool(LinearLayout parent, String label, Runnable action) {
        Button button = button(label, false);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(0, -2, 1);
        place.setMargins(dp(3), 0, dp(3), 0);
        parent.addView(button, place);
        return button;
    }

    Button addTool(LinearLayout parent, UiIcon.Kind icon, String label, Runnable action) {
        Button item = button(label, false);
        item.setMinWidth(0);
        item.setMinimumWidth(0);
        item.setMinHeight(dp(46));
        item.setMinimumHeight(dp(46));
        item.setTextSize(11);
        item.setIncludeFontPadding(false);
        item.setPadding(dp(2), dp(7), dp(2), dp(7));
        android.graphics.drawable.StateListDrawable fills = new android.graphics.drawable.StateListDrawable();
        fills.addState(new int[]{android.R.attr.state_selected}, surface(tone(ACCENT), androidx.core.graphics.ColorUtils.setAlphaComponent(ACCENT, 110), 10));
        fills.addState(new int[0], surface(ELEVATED, 0, 10));
        item.setBackground(new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(pressColor()), fills, surface(0xffffffff, 0, 10)));
        UiIcon drawing = new UiIcon(icon, ACCENT);
        drawing.setBounds(0, 0, dp(17), dp(17));
        item.setCompoundDrawables(null, drawing, null, null);
        item.setCompoundDrawablePadding(dp(3));
        item.setOnClickListener(view -> action.run());
        item.setCompoundDrawableTintList(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
            new int[]{MUTED, ACCENT}));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
        size.setMargins(dp(3), 0, dp(3), 0);
        parent.addView(item, size);
        return item;
    }

    ImageButton tonalIconButton(UiIcon.Kind icon, String label, Runnable action) {
        ImageButton button = iconButton(icon, label, action);
        button.setPadding(dp(11), dp(11), dp(11), dp(11));
        button.setBackground(surface(ELEVATED, BORDER, 13));
        button.setForeground(feedback(13));
        return button;
    }

    ImageButton iconButton(UiIcon.Kind icon, String label, Runnable action) {
        ImageButton button = new ImageButton(this);
        button.setPadding(dp(13), dp(13), dp(13), dp(13));
        button.setBackground(feedback(CONTROL));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setImageDrawable(new UiIcon(icon, ACCENT));
        button.setContentDescription(label);
        button.setTooltipText(label);
        if (action != null) button.setOnClickListener(view -> action.run());
        return button;
    }

    void addButtonIcon(Button button, UiIcon.Kind icon, int color) {
        UiIcon drawing = new UiIcon(icon, color);
        drawing.setBounds(0, 0, dp(17), dp(17));
        button.setCompoundDrawablesRelative(drawing, null, null, null);
        button.setCompoundDrawablePadding(dp(6));
    }

    Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setStateListAnimator(null);
        button.setSingleLine(true);
        button.setEllipsize(android.text.TextUtils.TruncateAt.END);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextSize(14);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(12), dp(7), dp(12), dp(7));
        int active = primary ? (PANEL == 0xffffffff ? 0xffffffff : 0xff092135) : TEXT;
        button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled}, new int[0]},
            new int[]{MUTED, active}));
        button.setBackgroundTintList(null);
        button.setGravity(Gravity.CENTER);
        button.setBackground(buttonBackground(primary));
        return button;
    }

    TextView text(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextColor(color);
        text.setTextSize(size);
        if (bold) text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return text;
    }

    LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    void add(LinearLayout parent, View view, int above) {
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-1, -2);
        place.topMargin = dp(above);
        parent.addView(view, place);
    }

    static final int CONTROL = 12;
    static final int CARD = 16;

    static int tone(int color) {
        return androidx.core.graphics.ColorUtils.blendARGB(PANEL, color, PANEL == 0xffffffff ? .08f : .13f);
    }

    GradientDrawable panel() { return surface(PANEL, BORDER, CARD); }

    int strokePx() {
        return Math.max(1, Math.round(getResources().getDisplayMetrics().density * 0.65f));
    }

    GradientDrawable surface(int fill, int stroke, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0 && stroke != fill) shape.setStroke(strokePx(), stroke);
        return shape;
    }

    GradientDrawable surfaceThick(int fill, int stroke, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        int width = Math.max(1, Math.round(getResources().getDisplayMetrics().density * 1.4f));
        if (stroke != 0 && stroke != fill) shape.setStroke(width, stroke);
        return shape;
    }

    int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private void toast(String value) { Toast.makeText(this, value, Toast.LENGTH_SHORT).show(); }
}

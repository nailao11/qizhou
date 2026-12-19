package com.anqu.ssh;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;

final class ReleaseUpdates {
    private static final String RELEASES = "https://github.com/nailao11/qizhou/releases/tag/";
    private final MainActivity activity;
    private boolean busy;
    private boolean requested;
    private java.lang.ref.WeakReference<android.widget.TextView> label =
        new java.lang.ref.WeakReference<>(null);
    private Runnable pending;
    private boolean direct;

    private boolean abandoned;

    void detach() {
        label.clear();
        if (requested) abandoned = true;
        if (direct) pending = null;
        direct = false;
    }

    void bind(android.widget.TextView view) {
        label = new java.lang.ref.WeakReference<>(view);
        view.setVisibility(android.view.View.GONE);
        if (busy && requested && !abandoned) report("正在检查更新…");
    }

    private void report(String message) {
        android.widget.TextView view = label.get();
        if (view == null) return;
        view.setText(message);
        view.setVisibility(android.view.View.VISIBLE);
        if (!busy) view.postDelayed(() -> {
            if (!busy && message.contentEquals(view.getText())) view.setVisibility(android.view.View.GONE);
        }, 6000);
    }

    void showPending() {
        if (pending == null || !(direct ? activity.canShowManualUpdate() : activity.canShowUpdate())) return;
        if (!direct && !activity.getSharedPreferences("updates", 0).getBoolean("auto", true)) {
            pending = null;
            return;
        }
        Runnable display = pending;
        pending = null;
        display.run();
    }

    ReleaseUpdates(MainActivity activity) { this.activity = activity; }

    void check(boolean manual) {
        SharedPreferences prefs = activity.getSharedPreferences("updates", 0);
        if (!manual && !prefs.getBoolean("auto", true)) return;
        long now = System.currentTimeMillis();
        long elapsed = now - prefs.getLong("checked", 0);
        long attempt = now - prefs.getLong("attempt", 0);
        if (!manual && ((elapsed >= 0 && elapsed < 86400000L) || (attempt >= 0 && attempt < 900000L))) return;
        if (manual) {
            abandoned = false;
            report("正在检查更新…");
        }
        requested |= manual;
        if (busy) return;
        busy = true;

        prefs.edit().putLong("attempt", now).apply();
        new Thread(() -> {
            try {
                String installed = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
                ReleaseSource source = new ReleaseSource(new ReleaseSource.Http(), prefs.getLong("apiAfter", 0));
                ReleaseSource.Release release;
                try {
                    release = source.latest(installed, now);
                } finally {
                    prefs.edit().putLong("apiAfter", source.apiAfter()).apply();
                }
                String tag = release.tag();
                boolean newer = isNewer(tag, installed);
                long length = release.length();
                String notes = release.notes().trim();
                activity.runOnUiThread(() -> {
                    boolean feedback = finish();
                    if (activity.isDestroyed() || (feedback && (abandoned || !activity.canShowManualUpdate()))) return;
                    prefs.edit().putLong("checked", now).apply();
                    if (newer && (feedback || (prefs.getBoolean("auto", true) && !tag.equals(prefs.getString("ignored", ""))))) {
                        direct = feedback && activity.canShowManualUpdate();
                        if (feedback) report("发现新版本 " + tag);
                        pending = () -> {
                            QizhouDialog dialog = new QizhouDialog(activity, "栖舟 " + tag + " 可更新")
                            .message((length > 0 ? String.format(java.util.Locale.ROOT, "%.1f MB\n\n", length / 1048576.0) : "")
                                + (notes.isEmpty() ? "新版本已发布" : notes))
                            .option("忽略此版本", UiIcon.Kind.CLOSE, () -> prefs.edit().putString("ignored", tag).apply())
                            .action("稍后", false, null);
                            if (length > 0) dialog.option("GitHub 发布页", UiIcon.Kind.LINK, () -> open(tag))
                                .action("下载更新", true, () -> new UpdateDownload(activity, tag, length, () -> open(tag)).start());
                            else dialog.action("查看新版", true, () -> open(tag));
                            dialog.show();
                        };
                        showPending();
                    } else {
                        if (feedback) report("已是最新版本 · " + installed);
                    }
                });
            } catch (Exception error) {
                activity.runOnUiThread(() -> {
                    boolean feedback = finish();
                    if (activity.isDestroyed() || (feedback && (abandoned || !activity.canShowManualUpdate()))) return;
                    String reason = error instanceof java.net.UnknownHostException ? "无法解析 GitHub 地址"
                        : error instanceof java.net.ConnectException ? "无法连接 GitHub"
                        : error instanceof javax.net.ssl.SSLException ? "安全连接失败"
                        : error instanceof IllegalArgumentException ? "发布版本号格式异常"
                        : "HTTP 403".equals(error.getMessage()) ? "GitHub 拒绝了请求"
                        : "HTTP 429".equals(error.getMessage()) ? "GitHub 请求受限"
                        : error instanceof java.net.SocketTimeoutException
                        ? "连接超时" : "Missing APK".equals(error.getMessage())
                        ? "新版安装包尚未就绪" : "暂时无法获取版本信息";
                    if (feedback) report(reason + "，点击「检查更新」重试。");
                    if (feedback && activity.canShowManualUpdate()) {
                        new QizhouDialog(activity, reason)
                            .message("可以稍后重试，或在浏览器中查看 GitHub 正式发布记录。")
                            .action("关闭", false, null)
                            .action("查看发布页", true, () -> open(null)).show();
                    }
                });
            }
        }, "qizhou-release-check").start();
    }

    private boolean finish() {
        busy = false;
        boolean feedback = requested;
        requested = false;
        return feedback;
    }

    static boolean isNewer(String tag, String installed) {
        if (!tag.matches("v[0-9]{1,9}([.][0-9]{1,9}){2}")
                || !installed.matches("[0-9]{1,9}([.][0-9]{1,9}){2}"))
            throw new IllegalArgumentException("Expected vMAJOR.MINOR.PATCH");
        String[] remote = tag.substring(1).split("[.]");
        String[] local = installed.split("[.]");
        for (int i = 0; i < 3; i++) {
            int difference = Integer.parseInt(remote[i]) - Integer.parseInt(local[i]);
            if (difference != 0) return difference > 0;
        }
        return false;
    }

    private void open(String tag) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(tag == null ? "https://github.com/nailao11/qizhou/releases" : RELEASES + tag)));
        } catch (ActivityNotFoundException missing) {
            toast("请用浏览器打开栖舟的 GitHub 发布页");
        }
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }
}

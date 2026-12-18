package com.anqu.ssh;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class ReleaseUpdates {
    private static final String API = "https://api.github.com/repos/nailao11/qizhou/releases/latest";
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
        if (!manual && elapsed >= 0 && elapsed < 86400000L) return;
        if (manual) {
            abandoned = false;
            report("正在检查更新…");
        }
        requested |= manual;
        if (busy) return;
        busy = true;

        new Thread(() -> {
            try {
                JSONObject release = latest();
                String installed = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0).versionName;
                String tag = release == null ? "" : release.getString("tag_name");
                boolean newer = release != null && isNewer(tag, installed);
                if (newer && !hasApk(release.getJSONArray("assets")))
                    throw new IOException("Missing APK");
                long length = newer ? apkLength(release.optJSONArray("assets"), tag) : 0;
                String notes = newer ? release.optString("body", "").trim() : "";
                activity.runOnUiThread(() -> {
                    boolean feedback = finish();
                    if (activity.isDestroyed() || (feedback && (abandoned || !activity.canShowManualUpdate()))) return;
                    prefs.edit().putLong("checked", now).apply();
                    if (newer && (feedback || (prefs.getBoolean("auto", true) && !tag.equals(prefs.getString("ignored", ""))))) {
                        direct = feedback && activity.canShowManualUpdate();
                        if (feedback) report("发现新版本 " + tag + "，可前往发布页下载。");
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
                        if (feedback) report(release == null ? "暂无正式版本，稍后可再次检查。" : "已是最新版本 · " + installed);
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
                        : ("HTTP 403".equals(error.getMessage()) || "HTTP 429".equals(error.getMessage())) ? "GitHub 请求受限"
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

    private static long apkLength(JSONArray assets, String tag) throws Exception {
        String apk = "qizhou-" + tag + ".apk";
        long size = 0;
        boolean checksum = false;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject item = assets.getJSONObject(i);
            if (!"uploaded".equals(item.optString("state"))) continue;
            if (apk.equals(item.optString("name"))) size = item.optLong("size");
            if ((apk + ".sha256").equals(item.optString("name"))) checksum = true;
        }
        return checksum && size > 0 && size <= 134217728 ? size : 0;
    }

    private static boolean hasApk(JSONArray assets) throws Exception {
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if ("uploaded".equals(asset.optString("state"))
                    && asset.optString("name").endsWith(".apk")) return true;
        }
        return false;
    }

    private static JSONObject latest() throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(API).openConnection();
        try {
            connection.setUseCaches(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setRequestProperty("User-Agent", "Qizhou-Android");
            int status = connection.getResponseCode();
            if (status == 404) return null;
            if (status != 200) throw new IOException("HTTP " + status);
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (body.size() + count > 1048576) throw new IOException("Release too large");
                    body.write(buffer, 0, count);
                }
                return new JSONObject(new String(body.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally {
            connection.disconnect();
        }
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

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

    ReleaseUpdates(MainActivity activity) { this.activity = activity; }

    void check(boolean manual) {
        SharedPreferences prefs = activity.getSharedPreferences("updates", 0);
        long now = System.currentTimeMillis();
        long elapsed = now - prefs.getLong("checked", 0);
        if (!manual && elapsed >= 0 && elapsed < 86400000L) return;
        requested |= manual;
        if (busy) return;
        busy = true;
        if (manual) toast("正在检查更新…");
        new Thread(() -> {
            try {
                JSONObject release = latest();
                String installed = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0).versionName;
                String tag = release == null ? "" : release.getString("tag_name");
                boolean newer = release != null && isNewer(tag, installed);
                if (newer && !hasApk(release.getJSONArray("assets")))
                    throw new IOException("Missing APK");
                String notes = newer ? release.optString("body", "").trim() : "";
                activity.runOnUiThread(() -> {
                    boolean feedback = finish();
                    if (!activity.canShowUpdate()) return;
                    prefs.edit().putLong("checked", now).apply();
                    if (newer) {
                        new QizhouDialog(activity, "栖舟 " + tag + " 可更新")
                            .message(notes.isEmpty() ? "前往发布页查看新版并下载安装包。" : notes)
                            .action("稍后", false, null)
                            .action("查看新版", true, () -> open(tag)).show();
                    } else if (feedback) toast(release == null ? "暂时没有正式发布的版本" : "已是最新版本");
                });
            } catch (Exception error) {
                activity.runOnUiThread(() -> {
                    boolean feedback = finish();
                    if (activity.canShowUpdate() && feedback) toast("暂时无法检查更新，请稍后重试");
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
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(6000);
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
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES + tag)));
        } catch (ActivityNotFoundException missing) {
            toast("请用浏览器打开栖舟的 GitHub 发布页");
        }
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }
}

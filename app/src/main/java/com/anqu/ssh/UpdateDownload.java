package com.anqu.ssh;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.net.ssl.HttpsURLConnection;

final class UpdateDownload {
    private final MainActivity activity;
    private final String tag;
    private final long size;
    private final Runnable browser;
    private volatile boolean cancelled;
    private QizhouDialog panel;
    private TextView status;

    UpdateDownload(MainActivity activity, String tag, long size, Runnable browser) {
        this.activity = activity;
        this.tag = tag;
        this.size = size;
        this.browser = browser;
    }

    void start() {
        status = activity.text("正在获取校验文件…", 14, MainActivity.MUTED, false);
        panel = new QizhouDialog(activity, "下载 " + tag).content(status)
            .action("取消", false, () -> cancelled = true);
        panel.setOnCancelListener(d -> cancelled = true);
        panel.show();
        new Thread(this::download, "release-download").start();
    }

    private HttpsURLConnection connect(String name) throws IOException {
        URL url = new URL("https://github.com/nailao11/qizhou/releases/download/" + tag + "/" + name);
        for (int i = 0; i < 5; i++) {
            String host = url.getHost();
            if (!"https".equals(url.getProtocol()) ||
                !(host.equals("github.com") || host.endsWith(".githubusercontent.com"))) throw new IOException();
            HttpsURLConnection conn = (HttpsURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(20000);
            try {
                int code = conn.getResponseCode();
                if (code == 200) return conn;
                String location = conn.getHeaderField("Location");
                if (code < 300 || code >= 400 || location == null) throw new IOException();
                url = new URL(url, location);
            } catch (IOException error) {
                conn.disconnect();
                throw error;
            }
            conn.disconnect();
        }
        throw new IOException();
    }

    private String checksum(String name) throws IOException {
        HttpsURLConnection conn = connect(name + ".sha256");
        try (InputStream in = conn.getInputStream()) {
            byte[] bytes = new byte[512];
            int n = 0;
            while (n < bytes.length) {
                int read = in.read(bytes, n, bytes.length - n);
                if (read < 0) break;
                n += read;
            }
            String[] fields = new String(bytes, 0, n, StandardCharsets.US_ASCII).trim().split("\\s+");
            if (n == bytes.length || fields.length != 2 || !name.equals(fields[1])
                || !fields[0].matches("[A-Fa-f0-9]{64}")) throw new IOException();
            return fields[0];
        } finally {
            conn.disconnect();
        }
    }

    static void clean(MainActivity activity) {
        File cache = activity.getCacheDir();
        new Thread(() -> {
            long cutoff = System.currentTimeMillis() - 86400000L;
            for (File dir : new File[]{cache, new File(cache, "verified")}) {
                File[] files = dir.listFiles();
                if (files == null) continue;
                for (File file : files) {
                    String name = file.getName();
                    if ((name.startsWith("qizhou-v") || name.startsWith("release-"))
                        && name.endsWith(".apk") && file.lastModified() < cutoff) file.delete();
                }
            }
        }, "clear-old-releases").start();
    }

    private boolean visible() {
        return !cancelled && !activity.isDestroyed() && !activity.isFinishing() && panel.isShowing();
    }

    private void download() {
        File tmp = null;
        try {
            String name = "qizhou-" + tag + ".apk";
            String expected = checksum(name);
            if (cancelled) return;
            tmp = File.createTempFile("release-", ".apk", activity.getCacheDir());
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            HttpsURLConnection conn = connect(name);
            try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                long count = 0;
                int previous = -1;
                byte[] buffer = new byte[32768];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (cancelled || activity.isDestroyed()) return;
                    count += n;
                    if (count > size) throw new IOException();
                    digest.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                    int percent = (int) (count * 100 / size);
                    if (previous != percent) activity.runOnUiThread(() -> {
                        if (visible()) status.setText(percent == 100 ? "正在校验签名…" : "已下载 " + percent + "%");
                    });
                    previous = percent;
                }
                if (count != size) throw new IOException();
            } finally {
                conn.disconnect();
            }
            String actual = String.format(java.util.Locale.ROOT, "%064x", new java.math.BigInteger(1, digest.digest()));
            if (!expected.equalsIgnoreCase(actual) || !matches(tmp)) throw new SecurityException();
            if (cancelled) return;
            File dir = new File(activity.getCacheDir(), "verified");
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
            File apk = new File(dir, name);
            if (!tmp.renameTo(apk)) throw new IOException();
            activity.runOnUiThread(() -> {
                if (!visible()) return;
                panel.dismiss();
                offer(apk);
            });
        } catch (Exception error) {
            activity.runOnUiThread(() -> {
                if (!visible()) return;
                panel.dismiss();
                new QizhouDialog(activity, "更新未完成")
                    .message(error instanceof SecurityException ? "安装包校验未通过，已停止安装。" : "下载失败，请检查网络或存储空间。")
                    .option("GitHub 发布页", UiIcon.Kind.LINK, browser)
                    .action("取消", false, null)
                    .action("重试", true, () -> new UpdateDownload(activity, tag, size, browser).start()).show();
            });
        } finally {
            if (tmp != null) tmp.delete();
        }
    }

    private boolean matches(File apk) throws Exception {
        PackageManager manager = activity.getPackageManager();
        String id = activity.getPackageName();
        int flags = android.os.Build.VERSION.SDK_INT >= 28
            ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo local = manager.getPackageInfo(id, flags);
        PackageInfo next = manager.getPackageArchiveInfo(apk.getPath(), flags);
        if (next == null || !id.equals(next.packageName) || !tag.equals("v" + next.versionName)) return false;
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            return next.getLongVersionCode() > local.getLongVersionCode() && next.signingInfo != null
                && local.signingInfo != null && local.signingInfo.getApkContentsSigners().length > 0
                && Arrays.equals(next.signingInfo.getApkContentsSigners(), local.signingInfo.getApkContentsSigners());
        }
        return next.versionCode > local.versionCode && local.signatures != null && local.signatures.length > 0
            && Arrays.equals(next.signatures, local.signatures);
    }

    private void offer(File apk) {
        QizhouDialog dialog = new QizhouDialog(activity, "安装 " + tag)
            .message("已核对版本、应用签名与 SHA-256。安装时应用将重启，请先保存工作。");
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            dialog.option("允许安装应用", UiIcon.Kind.SETTINGS, () -> {
                try {
                    activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName())));
                    offer(apk);
                } catch (RuntimeException unavailable) {
                    browser.run();
                }
            });
        }
        dialog.action("稍后", false, null).action("安装", true, () -> {
            try {
                Uri uri = UpdateProvider.getUriForFile(activity, activity.getPackageName() + ".updates", apk);
                activity.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            } catch (RuntimeException unavailable) {
                browser.run();
            }
        }).show();
    }
}

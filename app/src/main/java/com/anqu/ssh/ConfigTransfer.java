package com.anqu.ssh;

import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

final class ConfigTransfer {
    static final int EXPORT = 501;
    static final int IMPORT = 502;

    static void pick(MainActivity activity, boolean export) {
        Intent picker = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(export ? "application/json" : "*/*");
        if (export) picker.putExtra(Intent.EXTRA_TITLE, "qizhou-servers.json");
        try {
            activity.startActivityForResult(picker, export ? EXPORT : IMPORT);
        } catch (android.content.ActivityNotFoundException missing) {
            Toast.makeText(activity, "未找到文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    static void open(MainActivity activity, ServerProfiles profiles, Uri uri, boolean export) {
        new Thread(() -> {
            try {
                if (export) {
                    byte[] data = new ServerProfiles(activity).exportJson().getBytes(StandardCharsets.UTF_8);
                    try (OutputStream out = activity.getContentResolver().openOutputStream(uri, "wt")) {
                        if (out == null) throw new java.io.IOException();
                        out.write(data);
                    }
                    activity.runOnUiThread(() -> Toast.makeText(activity, "连接配置已导出", Toast.LENGTH_SHORT).show());
                } else {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
                        if (in == null) throw new java.io.IOException();
                        byte[] buffer = new byte[8192];
                        int n;
                        while ((n = in.read(buffer)) != -1) {
                            if (bytes.size() + n > 1048576) throw new java.io.IOException();
                            bytes.write(buffer, 0, n);
                        }
                    }
                    var list = new ServerProfiles(activity).readBackup(bytes.toString("UTF-8"));
                    activity.runOnUiThread(() -> {
                        if (activity.isDestroyed() || activity.isFinishing()) return;
                        if (list.isEmpty()) {
                            Toast.makeText(activity, "没有新的服务器配置", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        new QizhouDialog(activity, "导入 " + list.size() + " 台服务器？")
                            .message("跳过重复连接，保留已有配置。首次连接需要重新认证。")
                            .action("取消", false, null).action("导入", true, () -> {
                                try {
                                    profiles.merge(list);
                                    activity.imported();
                                } catch (Exception error) {
                                    Toast.makeText(activity, "无法保存配置", Toast.LENGTH_SHORT).show();
                                }
                            }).show();
                    });
                }
            } catch (Exception failure) {
                activity.runOnUiThread(() -> Toast.makeText(activity,
                    export ? "导出失败" : "无法读取配置，请检查文件格式与大小", Toast.LENGTH_LONG).show());
            }
        }, "config-transfer").start();
    }
}

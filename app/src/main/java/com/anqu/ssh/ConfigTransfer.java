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
                            if (bytes.size() + n > ServerProfiles.MAX_BYTES) throw new java.io.IOException();
                            bytes.write(buffer, 0, n);
                        }
                    }
                    var backup = new ServerProfiles(activity).readBackup(bytes.toString("UTF-8"));
                    activity.runOnUiThread(() -> {
                        if (activity.isDestroyed() || activity.isFinishing()) return;
                        var items = backup.items();
                        int fresh = items.size() - backup.duplicates();
                        QizhouDialog dialog = new QizhouDialog(activity, "导入连接配置")
                            .message("新增 " + fresh + "  ·  重复 " + backup.duplicates() + "  ·  无效 " + backup.invalid()
                                + "\n无效记录将跳过。新连接需要重新认证。已有密码、私钥和信任记录不会被替换。");
                        java.util.function.Consumer<ServerProfiles.Conflict> apply = policy -> {
                            try {
                                profiles.merge(items, policy);
                                activity.imported();
                            } catch (Exception error) {
                                Toast.makeText(activity, "无法保存，请检查存储空间和 500 条上限", Toast.LENGTH_LONG).show();
                            }
                        };
                        if (backup.duplicates() > 0) {
                            dialog.option("保留两份", UiIcon.Kind.COPY, () -> apply.accept(ServerProfiles.Conflict.COPY))
                                .option("更新重复项的名称、分组、收藏和连接参数", UiIcon.Kind.EDIT, () ->
                                    new QizhouDialog(activity, "更新已有配置？")
                                        .message("同一连接出现多次时采用最后一条记录。")
                                        .action("取消", false, null)
                                        .action("更新", true, () -> apply.accept(ServerProfiles.Conflict.UPDATE)).show());
                        }
                        dialog.action("取消", false, null);
                        if (fresh > 0) dialog.action("仅导入新增", true, () -> apply.accept(ServerProfiles.Conflict.SKIP));
                        dialog.show();
                    });
                }
            } catch (Exception failure) {
                activity.runOnUiThread(() -> Toast.makeText(activity,
                    export ? "导出失败，请检查配置、存储权限及 500 条、1 MB 上限" : "无法读取配置，请检查文件格式与大小", Toast.LENGTH_LONG).show());
            }
        }, "config-transfer").start();
    }
}

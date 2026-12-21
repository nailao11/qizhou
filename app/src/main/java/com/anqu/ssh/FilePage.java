package com.anqu.ssh;

import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.MimeTypeMap;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.SftpException;

import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLException;

final class FilePage implements AutoCloseable {
    static final int UPLOAD = 201;
    static final int DOWNLOAD = 202;
    static final int DOWNLOAD_BATCH = 203;

    private final MainActivity activity;
    private final ServerProfiles.Credentials credentials;
    private final FileSession session;
    private AppPreferences.FileOrder fileOrder;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LinearLayout folderBar;
    private final LinearLayout breadcrumbRow;
    private final android.widget.HorizontalScrollView breadcrumbScroll;
    private final TextView pathLabel;
    private final TextView status;
    private final TextView empty;
    private final ProgressBar progress;
    private final LinearLayout toolbar;
    private final Button upButton;
    private final Button refreshButton;
    private final Button createButton;
    private final Button uploadButton;
    private final Button selectionButton;
    private final Button searchButton;
    private final LinearLayout selectionBar;
    private final TextView selectionCount;
    private final Button selectAll;
    private final Button batchDelete;
    private final Button batchDownload;
    private final ListView rows;
    private final FolderAdapter adapter = new FolderAdapter();
    private final Map<String, RemoteFiles.Entry> selected = new LinkedHashMap<>();
    private List<RemoteFiles.Entry> entries = Collections.emptyList();
    private volatile boolean closed;
    private boolean busy;
    private boolean changing;
    private boolean selecting;
    private String path;
    private String query = "";
    private List<RemoteFiles.Entry> contents = Collections.emptyList();
    private final String serverId;
    String serverId() { return serverId; }
    String directory() { return path; }
    private long started;
    private long total;
    private final AppPreferences preferences;
    private RemoteFiles.Entry downloading;
    private List<RemoteFiles.Entry> downloadQueue = Collections.emptyList();
    private QizhouDialog trustDialog;
    private volatile CompletableFuture<Boolean> trustReply;
    private String trustError;
    private long nextProgress;

    FilePage(MainActivity activity, LinearLayout root, ServerProfiles.Profile profile,
             ServerProfiles.Credentials credentials, AppPreferences.FileOrder fileOrder, String startPath) {
        serverId = profile.id();
        preferences = new AppPreferences(activity);
        this.activity = activity;
        this.credentials = credentials;
        this.fileOrder = fileOrder;
        session = new FileSession(profile, credentials, this::verify);
        LinearLayout title = activity.pageHeader(root, "文件管理", activity::leaveFiles);
        LinearLayout navigation = (LinearLayout) title.getChildAt(0);
        ImageButton sortBtn = activity.tonalIconButton(UiIcon.Kind.SORT, "排序", this::chooseSort);
        LinearLayout.LayoutParams sortLp = new LinearLayout.LayoutParams(activity.dp(44), activity.dp(44));
        sortLp.setMarginEnd(activity.dp(8));
        navigation.addView(sortBtn, sortLp);
        navigation.addView(activity.tonalIconButton(UiIcon.Kind.CLOSE, "退出文件管理", () -> {
            if (busy && changing) handleBack(activity::closeFileScreen);
            else activity.closeFileScreen();
        }), new LinearLayout.LayoutParams(activity.dp(44), activity.dp(44)));

        folderBar = activity.column();
        folderBar.setForeground(activity.feedback(14));
        folderBar.setPadding(activity.dp(14), activity.dp(10), activity.dp(14), activity.dp(10));
        folderBar.setBackground(activity.panel());
        TextView server = activity.text(profile.title() + " · " +
            (profile.protocol() == ServerProfiles.Protocol.SSH ? "SFTP" : profile.protocol().label),
            12, MainActivity.ACCENT, true);
        server.setSingleLine(true);
        server.setEllipsize(TextUtils.TruncateAt.END);
        activity.add(folderBar, server, 0);

        pathLabel = activity.text("正在连接", 14, MainActivity.TEXT, true);
        pathLabel.setSingleLine(true);
        pathLabel.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        breadcrumbScroll = new android.widget.HorizontalScrollView(activity);
        breadcrumbScroll.setHorizontalScrollBarEnabled(false);
        breadcrumbScroll.setVisibility(View.GONE);
        breadcrumbRow = new LinearLayout(activity);
        breadcrumbRow.setGravity(Gravity.CENTER_VERTICAL);
        breadcrumbScroll.addView(breadcrumbRow);

        folderBar.setOnClickListener(view -> openPath());
        folderBar.setContentDescription("当前目录");
        LinearLayout pathRow = new LinearLayout(activity);
        pathRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout pathContainer = activity.column();
        pathContainer.addView(pathLabel);
        pathContainer.addView(breadcrumbScroll);
        pathRow.addView(pathContainer, new LinearLayout.LayoutParams(0, -2, 1));
        TextView jump = activity.text("跳转", 12, MainActivity.ACCENT, true);
        jump.setPadding(activity.dp(10), activity.dp(4), activity.dp(4), activity.dp(4));
        pathRow.addView(jump);
        activity.add(folderBar, pathRow, 4);
        activity.add(title, folderBar, 10);

        toolbar = new LinearLayout(activity);
        upButton = activity.addTool(toolbar, UiIcon.Kind.UP, "上级", () -> {
            if (path != null && !path.equals("/")) reload(RemoteFiles.parent(path));
        });
        refreshButton = activity.addTool(toolbar, UiIcon.Kind.REFRESH, "刷新", () -> reload(path));
        createButton = activity.addTool(toolbar, UiIcon.Kind.PLUS, "新建", () -> changeName(null));
        uploadButton = activity.addTool(toolbar, UiIcon.Kind.UPLOAD, "上传", this::pickUpload);
        selectionButton = activity.addTool(toolbar, UiIcon.Kind.SELECT, "多选", () -> setSelecting(!selecting));
        searchButton = activity.addTool(toolbar, UiIcon.Kind.SEARCH, "搜索", this::search);
        android.widget.HorizontalScrollView tools = new android.widget.HorizontalScrollView(activity);
        tools.setHorizontalScrollBarEnabled(false);
        tools.setFillViewport(true);
        int toolWidth = Math.max(activity.dp(52), Math.round(28 * activity.getResources().getDisplayMetrics().scaledDensity) + activity.dp(12));
        toolbar.setMinimumWidth((toolWidth + activity.dp(6)) * toolbar.getChildCount());
        for (int i = 0; i < toolbar.getChildCount(); i++) toolbar.getChildAt(i).getLayoutParams().width = toolWidth;
        tools.addView(toolbar, new android.widget.HorizontalScrollView.LayoutParams(-2, -2));
        activity.add(title, tools, 10);

        progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressPlace = new LinearLayout.LayoutParams(-1, activity.dp(4));
        progressPlace.topMargin = activity.dp(6);
        title.addView(progress, progressPlace);
        status = activity.text("", 13, MainActivity.MUTED, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setMaxLines(3);
        activity.add(title, status, 6);

        rows = new ListView(activity);
        rows.setSelector(android.R.color.transparent);
        rows.setDivider(null);
        rows.setDividerHeight(activity.dp(6));
        rows.setClipToPadding(false);
        rows.setPadding(activity.dp(16), activity.dp(4), activity.dp(16), activity.dp(12));
        root.addView(rows, new LinearLayout.LayoutParams(-1, 0, 1));
        rows.setAdapter(adapter);
        empty = activity.text("", 15, MainActivity.MUTED, false);
        empty.setGravity(Gravity.CENTER);
        root.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
        rows.setEmptyView(empty);

        selectionBar = activity.column();
        selectionBar.setPadding(activity.dp(16), dp(10), activity.dp(16), activity.dp(12));
        selectionBar.setBackgroundColor(MainActivity.PANEL);
        selectionCount = activity.text("", 13, MainActivity.ACCENT, true);
        activity.add(selectionBar, selectionCount, 0);
        LinearLayout buttons = new LinearLayout(activity);
        selectAll = activity.addTool(buttons, "全选", this::toggleAll);
        batchDownload = activity.addTool(buttons, "下载", this::pickBatchDownload);
        batchDelete = activity.addTool(buttons, "删除", () -> delete(selection()));
        batchDelete.setTextColor(new android.content.res.ColorStateList(
            new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{MainActivity.MUTED, MainActivity.DANGER}));
        activity.add(selectionBar, buttons, 6);
        root.addView(selectionBar);
        selectionBar.setVisibility(View.GONE);
        reload(startPath);
    }

    private int dp(int v) { return activity.dp(v); }

    private void chooseSort() {
        if (busy || path == null) return;
        QizhouDialog dialog = new QizhouDialog(activity, "文件排序");
        for (AppPreferences.FileOrder order : AppPreferences.FileOrder.values()) {
            dialog.option(order.label, order == fileOrder ? UiIcon.Kind.CHECK : null, () -> {
                if (fileOrder == order) return;
                fileOrder = order;
                preferences.fileOrder(order);
                reload(path);
            });
        }
        dialog.action("取消", false, null).show();
    }

    void onFilePicked(int request, Intent data) {
        if (closed || data == null || busy || path == null) return;
        if (request == UPLOAD) {
            Set<Uri> picked = new LinkedHashSet<>();
            if (data.getData() != null) picked.add(data.getData());
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) {
                    Uri uri = clip.getItemAt(i).getUri();
                    if (uri != null) picked.add(uri);
                }
            }
            if (!picked.isEmpty()) batch("上传", new ArrayList<>(picked), true, this::upload);
        } else if (request == DOWNLOAD && data.getData() != null && downloading != null) {
            RemoteFiles.Entry item = downloading;
            Uri target = data.getData();
            downloading = null;
            start("正在下载", path, false, (files, directory) -> {
                download(files, item, target);
                return new Result(null, "已保存到手机");
            }, " · 本地文件可能不完整");
        } else if (request == DOWNLOAD_BATCH && data.getData() != null && !downloadQueue.isEmpty()) {
            Uri tree = data.getData();
            List<RemoteFiles.Entry> queue = downloadQueue;
            downloadQueue = Collections.emptyList();
            batch("下载", queue, false, (files, item) -> downloadToFolder(files, item, tree));
        }
    }

    private void upload(RemoteFiles files, Uri uri) throws Exception {
        String fileName = activity.fileName(uri);
        if (!RemoteFiles.validName(fileName)) throw new IOException("所选文件的名称无法上传。");
        long length = -1;
        try (android.database.Cursor cursor = activity.getContentResolver().query(uri,
            new String[]{android.provider.OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) length = cursor.getLong(0);
        } catch (RuntimeException unavailable) {
            length = -1;
        }
        beginTransfer(length);
        try (InputStream source = activity.getContentResolver().openInputStream(uri)) {
            if (source == null) throw new IOException("无法读取所选文件。");
            files.upload(fileName, new FilterInputStream(source) {
                long bytes;
                @Override public int read(byte[] b, int offset, int length) throws IOException {
                    int count = in.read(b, offset, length);
                    if (count > 0) reportProgress("上传 · " + fileName, bytes += count);
                    return count;
                }

                @Override public int read() throws IOException {
                    int value = in.read();
                    if (value >= 0) reportProgress("上传 · " + fileName, ++bytes);
                    return value;
                }
            });
        }
    }

    private void download(RemoteFiles files, RemoteFiles.Entry item, Uri uri) throws Exception {
        beginTransfer(item.bytes());
        try (OutputStream target = activity.getContentResolver().openOutputStream(uri, "wt")) {
            if (target == null) throw new IOException("无法写入所选位置。");
            files.download(item.name(), new FilterOutputStream(target) {
                long bytes;
                @Override public void write(byte[] b, int offset, int count) throws IOException {
                    out.write(b, offset, count);
                    reportProgress("下载 · " + item.name(), bytes += count);
                }

                @Override public void write(int value) throws IOException {
                    out.write(value);
                    reportProgress("下载 · " + item.name(), ++bytes);
                }
            });
        }
    }

    private void downloadToFolder(RemoteFiles files, RemoteFiles.Entry item, Uri tree) throws Exception {
        String mime = mimeType(item.name());
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        Uri created = DocumentsContract.createDocument(activity.getContentResolver(), parent, mime, item.name());
        if (created == null) throw new IOException("手机无法新建文件。");
        try {
            download(files, item, created);
        } catch (Exception error) {
            try {
                DocumentsContract.deleteDocument(activity.getContentResolver(), created);
            } catch (Exception ignored) {
            }
            throw error;
        }
    }

    private static String mimeType(String name) {
        int dot = name.lastIndexOf('.');
        String mime = dot < 0 ? null : MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(name.substring(dot + 1).toLowerCase(Locale.ROOT));
        return mime == null ? "application/octet-stream" : mime;
    }

    private void pickUpload() {
        if (busy || path == null) return;
        activity.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), UPLOAD);
    }

    private void pickDownload(RemoteFiles.Entry item) {
        if (busy || item.directory()) return;
        downloading = item;
        activity.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(mimeType(item.name()))
            .putExtra(Intent.EXTRA_TITLE, item.name()), DOWNLOAD);
    }

    private void pickBatchDownload() {
        if (busy) return;
        List<RemoteFiles.Entry> queue = selection();
        if (queue.isEmpty() || queue.stream().anyMatch(RemoteFiles.Entry::directory)) return;
        downloadQueue = queue;
        activity.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), DOWNLOAD_BATCH);
    }

    private void render(RemoteFiles.Folder directory) {
        boolean different = !directory.path().equals(path);
        path = directory.path();
        pathLabel.setText(path);
        folderBar.setContentDescription("当前目录 " + path + "，点按跳转");
        contents = directory.entries();
        if (different) query = "";
        filter();
        if (different) {
            selecting = false;
            selected.clear();
        } else {
            selected.keySet().retainAll(entries.stream()
                .map(RemoteFiles.Entry::name).collect(java.util.stream.Collectors.toSet()));
            for (RemoteFiles.Entry item : entries) selected.replace(item.name(), item);
            if (selected.isEmpty() && entries.isEmpty()) selecting = false;
        }
        adapter.notifyDataSetChanged();
        if (different) rows.setSelection(0);
    }

    private void renderBreadcrumbs() {
        breadcrumbRow.removeAllViews();
        if (path == null || !query.isEmpty()) {
            breadcrumbScroll.setVisibility(View.GONE);
            pathLabel.setVisibility(View.VISIBLE);
            return;
        }
        breadcrumbScroll.setVisibility(View.VISIBLE);
        pathLabel.setVisibility(View.GONE);
        String[] parts = "/".equals(path) ? new String[0] : path.substring(1).split("/");
        StringBuilder accum = new StringBuilder();
        for (int i = -1; i < parts.length; i++) {
            if (i >= 0) {
                accum.append('/').append(parts[i]);
                ImageView sep = new ImageView(activity);
                sep.setImageDrawable(new UiIcon(UiIcon.Kind.CHEVRON_RIGHT, MainActivity.MUTED));
                LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(dp(14), dp(14));
                sepLp.setMargins(dp(2), 0, dp(2), 0);
                breadcrumbRow.addView(sep, sepLp);
            }
            String segmentTarget = i < 0 ? "/" : accum.toString();
            String label = i < 0 ? "/" : parts[i];
            boolean current = i == parts.length - 1;
            TextView crumb = activity.text(label, 13, current ? MainActivity.TEXT : MainActivity.MUTED, current);
            crumb.setPadding(dp(7), dp(3), dp(7), dp(3));
            crumb.setBackground(activity.surface(current ? MainActivity.ELEVATED : android.graphics.Color.TRANSPARENT, 0, 8));
            crumb.setForeground(activity.feedback(8));
            if (!current) crumb.setOnClickListener(v -> {
                if (!busy) reload(segmentTarget);
            });
            breadcrumbRow.addView(crumb);
        }
        breadcrumbScroll.post(() -> breadcrumbScroll.fullScroll(View.FOCUS_RIGHT));
    }

    private void filter() {
        entries = new ArrayList<>();
        boolean hide = preferences.enabled("hide_dot");
        String needle = query.toLowerCase(Locale.ROOT);
        for (RemoteFiles.Entry item : contents) {
            if (hide && item.name().startsWith(".")) continue;
            if (item.name().toLowerCase(Locale.ROOT).contains(needle)) entries.add(item);
        }
        pathLabel.setText(query.isEmpty() ? path : query + "  ·  " + entries.size() + " 项");
        renderBreadcrumbs();
        empty.setText(!query.isEmpty() ? "未找到匹配项目" : contents.isEmpty() ? "此文件夹为空" : "隐藏文件已过滤");
    }

    private void applyQuery(String value) {
        if (closed || busy) return;
        query = value;
        filter();
        adapter.notifyDataSetChanged();
        rows.setSelection(0);
        updateControls();
    }

    private void search() {
        if (busy || selecting) return;
        LinearLayout box = activity.column();
        EditText field = activity.field(box, "文件名", "输入名称的一部分", InputType.TYPE_CLASS_TEXT, query);
        new QizhouDialog(activity, "搜索当前目录").content(box)
            .action("清除", false, () -> applyQuery(""))
            .action("搜索", true, () -> applyQuery(field.getText().toString().trim())).show();
    }

    private static UiIcon.Kind fileType(String name) {
        return switch (name.substring(name.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT)) {
            case "json", "js", "java", "py", "xml", "sh", "kt", "css", "html" -> UiIcon.Kind.CODE;
            case "zip", "gz", "tar", "7z", "rar" -> UiIcon.Kind.ARCHIVE;
            case "png", "jpg", "jpeg", "webp", "gif" -> UiIcon.Kind.IMAGE;
            case "log" -> UiIcon.Kind.LOG;
            default -> UiIcon.Kind.FILE;
        };
    }

    private static int fileTint(UiIcon.Kind kind) {
        boolean light = MainActivity.PANEL == android.graphics.Color.WHITE;
        return switch (kind) {
            case FOLDER -> MainActivity.ACCENT;
            case CODE -> MainActivity.SUCCESS;
            case ARCHIVE -> light ? 0xff9a5800 : 0xffffba72;
            case IMAGE -> light ? 0xff7441be : 0xffc5abff;
            case LINK -> light ? 0xff006f76 : 0xff6edbdf;
            default -> MainActivity.MUTED;
        };
    }

    private final class FolderAdapter extends BaseAdapter {
        @Override public int getCount() { return entries.size(); }
        @Override public RemoteFiles.Entry getItem(int index) { return entries.get(index); }
        @Override public long getItemId(int index) { return index; }
        @Override public View getView(int index, View convertView, ViewGroup parent) {
            FileRow row = convertView instanceof FileRow existing ? existing : new FileRow();
            row.bind(getItem(index));
            return row;
        }
    }

    private final class FileRow extends LinearLayout {
        private final ImageView fileIcon;
        private final TextView name;
        private final TextView detail;
        private final ImageButton menu;

        FileRow() {
            super(activity);
            setGravity(Gravity.CENTER_VERTICAL);
            setForeground(activity.feedback(MainActivity.CARD));
            setPadding(activity.dp(10), activity.dp(9), activity.dp(6), activity.dp(9));
            setMinimumHeight(activity.dp(62));
            fileIcon = new ImageView(activity);
            fileIcon.setPadding(activity.dp(10), activity.dp(10), activity.dp(10), activity.dp(10));
            fileIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams iconPlace = new LinearLayout.LayoutParams(activity.dp(40), activity.dp(40));
            iconPlace.rightMargin = activity.dp(12);
            addView(fileIcon, iconPlace);
            LinearLayout labels = activity.column();
            addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            name = activity.text("", 15, MainActivity.TEXT, true);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            activity.add(labels, name, 0);
            detail = activity.text("", 12, MainActivity.MUTED, false);
            activity.add(labels, detail, 2);
            menu = activity.iconButton(UiIcon.Kind.MORE, "操作", null);
            menu.setFocusable(false);
            addView(menu, new LinearLayout.LayoutParams(activity.dp(44), activity.dp(44)));
        }

        void bind(RemoteFiles.Entry item) {
            boolean checked = selected.containsKey(item.name());
            UiIcon.Kind kind = checked ? UiIcon.Kind.CHECK : item.directory() ? UiIcon.Kind.FOLDER
                : item.link() ? UiIcon.Kind.LINK : fileType(item.name());
            int tint = checked ? MainActivity.ACCENT : fileTint(kind);
            fileIcon.setImageDrawable(new UiIcon(kind, checked ? MainActivity.BG : tint));
            fileIcon.setBackground(activity.surface(checked ? MainActivity.ACCENT : MainActivity.tone(tint), 0, MainActivity.CONTROL));
            setBackground(activity.surface(checked ? MainActivity.tone(MainActivity.ACCENT) : MainActivity.PANEL,
                checked ? MainActivity.ACCENT : MainActivity.BORDER, MainActivity.CARD));
            name.setText(item.name());
            detail.setText(item.directory() ? "文件夹" : item.link() ? "链接" : size(item.bytes()));
            setOnClickListener(view -> {
                if (busy) return;
                if (selecting) toggle(item);
                else if (item.directory()) reload(RemoteFiles.child(path, item.name()));
                else openMenu(item);
            });
            setOnLongClickListener(view -> {
                if (busy) return false;
                if (!selecting) setSelecting(true);
                toggle(item);
                return true;
            });
            menu.setVisibility(selecting ? View.GONE : View.VISIBLE);
            menu.setContentDescription(item.name() + "的操作");
            menu.setOnClickListener(view -> openMenu(item));
        }
    }

    private void setSelecting(boolean value) {
        if (busy) return;
        selecting = value;
        if (!value) selected.clear();
        updateSelection();
    }

    private void toggle(RemoteFiles.Entry item) {
        if (selected.putIfAbsent(item.name(), item) != null) selected.remove(item.name());
        updateSelection();
    }

    private void toggleAll() {
        if (selected.size() == entries.size()) selected.clear();
        else for (RemoteFiles.Entry item : entries) selected.put(item.name(), item);
        updateSelection();
    }

    private List<RemoteFiles.Entry> selection() {
        return new ArrayList<>(selected.values());
    }

    private void updateSelection() {
        searchButton.setEnabled(!selecting && !busy && path != null);
        selectionBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        selectionButton.setSelected(selecting);
        selectionButton.setText(selecting ? "完成" : "多选");
        int count = selected.size();
        selectionCount.setText("已选 " + count + " / " + entries.size() + " 项");
        selectAll.setText(count > 0 && count == entries.size() ? "取消全选" : "全选");
        selectAll.setEnabled(!busy && !entries.isEmpty());
        batchDelete.setEnabled(!busy && count > 0);
        boolean folders = count > 0 && selected.values().stream().anyMatch(RemoteFiles.Entry::directory);
        batchDownload.setEnabled(!busy && count > 0 && !folders);
        batchDownload.setContentDescription(folders ? "下载，仅支持选中的文件" : "下载所选文件");
        adapter.notifyDataSetChanged();
    }

    private void openMenu(RemoteFiles.Entry item) {
        if (busy) return;
        new QizhouDialog(activity, item.name())
            .option(item.directory() ? "打开文件夹" : "下载到手机",
                item.directory() ? UiIcon.Kind.FOLDER : UiIcon.Kind.DOWNLOAD, () -> {
                    if (item.directory()) reload(RemoteFiles.child(path, item.name()));
                    else pickDownload(item);
                })
            .option("重命名", UiIcon.Kind.EDIT, () -> changeName(item))
            .option("删除", UiIcon.Kind.TRASH, () -> delete(Collections.singletonList(item)))
            .action("关闭", false, null).show();
    }

    private void openPath() {
        if (busy || path == null) return;
        LinearLayout form = activity.column();
        EditText input = activity.field(form, "目录路径", "/", InputType.TYPE_CLASS_TEXT, path);
        QizhouDialog dialog = new QizhouDialog(activity, "跳转目录").content(form);
        dialog.action("取消", false, null).keepOpen("跳转", () -> {
            String destination = input.getText().toString();
            if (!destination.startsWith("/") || destination.codePoints().anyMatch(Character::isISOControl)) {
                input.setError("请输入有效的绝对路径");
                return;
            }
            dialog.dismiss();
            reload(destination);
        }).show();
    }

    private void changeName(RemoteFiles.Entry item) {
        if (busy || path == null) return;
        LinearLayout form = activity.column();
        EditText input = activity.field(form, "名称", "文件夹名称", InputType.TYPE_CLASS_TEXT,
            item == null ? "" : item.name());
        QizhouDialog dialog = new QizhouDialog(activity, item == null ? "新建文件夹" : "重命名").content(form);
        dialog.action("取消", false, null).keepOpen("保存", () -> {
            String name = input.getText().toString();
            if (!RemoteFiles.validName(name)) {
                input.setError("请输入有效名称");
                return;
            }
            dialog.dismiss();
            if (item != null && name.equals(item.name())) return;
            start(item == null ? "正在新建" : "正在重命名", path, false, (files, directory) -> {
                files.ensureAvailable(name);
                if (item == null) files.makeDirectory(name);
                else files.move(item.name(), name);
                return new Result(readFolder(files, directory), "操作完成");
            }, " · 刷新可核对服务器状态");
        }).show();
    }

    private void delete(List<RemoteFiles.Entry> targets) {
        if (busy || targets.isEmpty()) return;
        boolean hasFolder = targets.stream().anyMatch(RemoteFiles.Entry::directory);
        String heading = targets.size() == 1 ? "删除此项目？" : "删除选中的 " + targets.size() + " 项？";
        String note = targets.size() == 1 ? targets.get(0).name() + "\n" : "";
        note += hasFolder ? "服务器上的文件和空文件夹会被删除。非空文件夹会跳过。" : "选中的文件会从服务器删除。";
        new QizhouDialog(activity, heading).message(note)
            .action("取消", false, null)
            .destructive("确认删除", () -> batch("删除", targets, true,
                (files, item) -> files.remove(item.name(), item.directory())))
            .show();
    }

    private <T> void batch(String label, List<T> targets, boolean refresh, ItemAction<T> action) {
        start("正在" + label, path, false, (files, directory) -> {
            FileBatch.Report report = FileBatch.run(files, targets, () -> closed,
                count -> showProgress(label + " · " + count), this::describe, item -> action.run(files, item));
            RemoteFiles.Folder folder = null;
            if (refresh) {
                try {
                    folder = readFolder(files, directory);
                } catch (Exception error) {
                    throw new FileBatch.Interrupted(report.summary() + "\n目录未能刷新，请手动刷新。", error);
                }
            }
            return new Result(folder, report.summary());
        }, "");
    }

    private void reload(String directory) {
        start("正在读取目录", directory, true,
            (files, canonical) -> new Result(readFolder(files, canonical), ""), "");
    }

    private void start(String message, String directory, boolean readOnly, FileSession.Task<Result> work,
                       String suffix) {
        if (closed || busy) return;
        busy = true;
        changing = !readOnly;
        updateControls();
        setStatus(message);
        nextProgress = 0;
        worker.execute(() -> {
            trustError = null;
            try {
                Result result = session.execute(directory, readOnly, work);
                activity.runOnUiThread(() -> {
                    if (closed) return;
                    if (result.folder() != null) render(result.folder());
                    end(result.status());
                });
            } catch (Exception error) {
                String detail = describe(error) + suffix;
                activity.runOnUiThread(() -> {
                    if (closed) return;
                    end(detail);
                });
            }
        });
    }

    private RemoteFiles.Folder readFolder(RemoteFiles files, String directory) throws Exception {
        return fileOrder == AppPreferences.FileOrder.SIZE
            ? files.readFolder(directory, RemoteFiles.LARGEST_FIRST) : files.readFolder(directory);
    }

    private void end(String message) {
        busy = false;
        changing = false;
        setStatus(message);
        updateControls();
    }

    private void setStatus(String message) {
        status.setText(message);
        status.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private String describe(Exception error) {
        if (trustError != null) return trustError;
        if (error instanceof FileBatch.Interrupted) return error.getMessage();
        if (error instanceof SSLException) return "FTPS 验证或加密连接失败，请检查证书和 TLS 模式。";
        if (error instanceof SshTransport.AuthenticationFailed) return "登录失败，请检查用户名和密码。";
        if (error instanceof SshTransport.InvalidKey) return "无法读取私钥，请检查文件和口令。";
        if (error instanceof SftpException sftp) {
            return switch (sftp.id) {
                case ChannelSftp.SSH_FX_NO_SUCH_FILE -> "文件或目录已不存在。";
                case ChannelSftp.SSH_FX_PERMISSION_DENIED -> "服务器拒绝了该文件操作。";
                case ChannelSftp.SSH_FX_OP_UNSUPPORTED -> "服务器不支持此操作。";
                default -> "SFTP 操作失败（状态 " + sftp.id + "）。";
            };
        }
        if (error instanceof IOException && error.getMessage() != null
            && error.getMessage().matches("^[\\u4e00-\\u9fff].*")) return error.getMessage();
        return "文件连接或操作失败，请检查网络后刷新。";
    }

    private boolean verify(String host, byte[] digest) {
        if (closed) return false;
        String fp = HostPins.fingerprint(digest);
        SharedPreferences pins = activity.getSharedPreferences("host_keys", android.content.Context.MODE_PRIVATE);
        String saved = pins.getString(host, null);
        if (fp.equals(saved)) return true;
        if (saved != null) {
            trustError = "服务器指纹已变化，连接已停止。";
            return false;
        }
        CompletableFuture<Boolean> reply = new CompletableFuture<>();
        trustReply = reply;
        activity.runOnUiThread(() -> {
            if (closed || reply.isDone()) return;
            trustDialog = new QizhouDialog(activity, "核对服务器指纹")
                .message(host + "\n\n" + fp + "\n\n请和服务器管理员提供的 SHA-256 指纹核对。")
                .action("取消", false, () -> reply.complete(false))
                .action("信任", true, () -> reply.complete(true));
            trustDialog.setOnCancelListener(dialog -> reply.complete(false));
            trustDialog.show();
        });
        try {
            if (reply.get(90, TimeUnit.SECONDS) && !closed) {
                if (HostPins.confirm(pins, host, fp)) return true;
                trustError = "无法保存或确认服务器指纹。";
                return false;
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
        } finally {
            reply.complete(false);
            activity.runOnUiThread(() -> {
                if (trustDialog != null) trustDialog.dismiss();
                trustDialog = null;
            });
            trustReply = null;
        }
        trustError = "未确认服务器指纹。";
        return false;
    }

    private void updateControls() {
        boolean ready = !busy && path != null;
        upButton.setEnabled(ready && !"/".equals(path));
        refreshButton.setEnabled(!busy);
        createButton.setEnabled(ready);
        uploadButton.setEnabled(ready);
        selectionButton.setEnabled(ready && (selecting || !entries.isEmpty()));
        searchButton.setEnabled(ready && !selecting);
        if (!busy) progress.setIndeterminate(true);
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        updateSelection();
    }

    private void beginTransfer(long length) {
        total = length;
        started = System.nanoTime();
        nextProgress = 0;
    }

    private void reportProgress(String prefix, long bytes) {
        long now = System.nanoTime();
        if (now < nextProgress) return;
        nextProgress = now + TimeUnit.MILLISECONDS.toNanos(250);
        long speed = (long) (bytes * 1e9 / Math.max(1, now - started));
        int percent = total <= 0 ? -1 : (int) Math.min(100, bytes * 100.0 / total);
        String remaining = percent >= 0 && speed > 0 && now - started > 1_000_000_000L && total > bytes
            ? " · 剩余约 " + ((total - bytes - 1) / speed + 1) + " 秒" : "";
        String message = prefix + "\n" + size(bytes) + (percent < 0 ? "" : " · " + percent + "%")
            + (now - started >= 250_000_000L ? " · " + size(speed) + "/s" : "") + remaining;
        activity.runOnUiThread(() -> {
            if (closed || !busy) return;
            progress.setIndeterminate(percent < 0);
            if (percent >= 0) progress.setProgress(percent);
            setStatus(message);
        });
    }

    private void showProgress(String message) {
        activity.runOnUiThread(() -> { if (!closed && busy) setStatus(message); });
    }

    boolean handleBack(Runnable leave) {
        if (busy && changing) {
            new QizhouDialog(activity, "结束文件操作？")
                .message("已完成的操作会保留。关闭连接可能中断当前项目。")
                .action("继续操作", false, null).destructive("结束并离开", leave).show();
            return true;
        }
        if (selecting) {
            selecting = false;
            selected.clear();
            updateSelection();
            return true;
        }
        if (!busy && !query.isEmpty()) {
            applyQuery("");
            return true;
        }
        if (!busy && !preferences.enabled("back_exit") && path != null && !"/".equals(path)) {
            String parent = RemoteFiles.parent(path);
            if (parent != null) {
                reload(parent);
                return true;
            }
        }
        return false;
    }

    private static String size(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
        return String.format(Locale.ROOT, "%.1f GB", bytes / (1024.0 * 1024 * 1024));
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        CompletableFuture<Boolean> reply = trustReply;
        if (reply != null) reply.complete(false);
        if (trustDialog != null) trustDialog.dismiss();
        new Thread(session::close, "file-connection-close").start();
        worker.execute(credentials::close);
        worker.shutdown();
    }

    private record Result(RemoteFiles.Folder folder, String status) {}
    private interface ItemAction<T> { void run(RemoteFiles files, T item) throws Exception; }
}

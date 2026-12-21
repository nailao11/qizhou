package com.anqu.ssh;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class ReleaseSource {
    static final String BASE = "https://github.com/nailao11/qizhou/releases/";
    static final String API = "https://api.github.com/repos/nailao11/qizhou/releases/latest";
    static final String MANIFEST = BASE + "latest/download/qizhou-update.json";
    static final String LATEST = BASE + "latest";
    static final String TAG = BASE + "tag/";
    static final long MAX = 134217728;

    record Release(String tag, long length, String notes) {}
    record Reply(int code, String body, String location, long bytes, long retryAt) {}
    interface Network { Reply get(String url, boolean head) throws IOException; }

    private final Network network;
    private long apiAfter;

    ReleaseSource(Network network, long apiAfter) {
        this.network = network;
        this.apiAfter = apiAfter;
    }

    long apiAfter() { return apiAfter; }

    private static String valid(String tag) throws IOException {
        if (!tag.matches("v[0-9]{1,9}([.][0-9]{1,9}){2}")) throw new IOException("Invalid tag");
        return tag;
    }

    private static JSONObject json(Reply reply) throws Exception {
        if (reply.code != 200) throw new IOException("HTTP " + reply.code);
        return new JSONObject(reply.body);
    }

    private static Release manifest(Reply reply) throws Exception {
        JSONObject data = json(reply);
        String tag = valid(data.getString("tag"));
        long bytes = data.getLong("size");
        if (bytes <= 0 || bytes > MAX || !data.getString("apk").equals("qizhou-" + tag + ".apk")
            || !data.getString("sha256").matches("[0-9a-f]{64}")) throw new IOException("Invalid manifest");
        return new Release(tag, bytes, data.optString("notes", ""));
    }

    private static Release api(Reply reply) throws Exception {
        JSONObject data = json(reply);
        if (data.optBoolean("draft") || data.optBoolean("prerelease")) throw new IOException("Not stable");
        String tag = valid(data.getString("tag_name"));
        String name = "qizhou-" + tag + ".apk";
        JSONArray assets = data.getJSONArray("assets");
        long bytes = 0;
        boolean checksum = false;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (!"uploaded".equals(asset.optString("state"))) continue;
            if (name.equals(asset.optString("name"))) bytes = asset.optLong("size");
            if ((name + ".sha256").equals(asset.optString("name"))) checksum = true;
        }
        if (bytes <= 0 || bytes > MAX || !checksum) throw new IOException("Missing APK");
        return new Release(tag, bytes, data.optString("body", ""));
    }

    Release latest(String installed, long now) throws Exception {
        Release first = null;
        boolean confirmed = false;
        try {
            first = manifest(network.get(MANIFEST, false));
            if (ReleaseUpdates.isNewer(first.tag, installed)) return first;
        } catch (Exception unavailable) {
            if (Thread.currentThread().isInterrupted()) throw unavailable;
        }
        Exception failure = null;
        if (apiAfter <= now) {
            try {
                Reply reply = network.get(API, false);
                if (reply.code == 403 || reply.code == 429) {
                    apiAfter = Math.min(now + 3600000L, Math.max(now + 60000L, reply.retryAt));
                }
                Release candidate = api(reply);
                if (ReleaseUpdates.isNewer(candidate.tag, installed)) return candidate;
                confirmed = first != null && first.tag.equals(candidate.tag);
                if (first == null) first = candidate;
            } catch (Exception unavailable) {
                failure = unavailable;
            }
        }
        boolean foundNewer = false;
        try {
            Reply page = network.get(LATEST, false);
            if (page.code < 300 || page.code >= 400 || !page.location.startsWith(TAG))
                throw new IOException("HTTP " + page.code);
            String tag = valid(page.location.substring(TAG.length()));
            if (!ReleaseUpdates.isNewer(tag, installed)) {
                if (first == null) return new Release(tag, 0, "");
                if (first.tag.equals(tag)) return first;
                throw new IOException("Conflicting releases");
            }
            foundNewer = true;
            String apk = BASE + "download/" + tag + "/qizhou-" + tag + ".apk";
            Reply file = network.get(apk, true);
            if (file.code != 200 || file.bytes <= 0 || file.bytes > MAX
                || network.get(apk + ".sha256", true).code != 200) throw new IOException("Missing APK");
            return new Release(tag, file.bytes, "");
        } catch (IOException unavailable) {
            if (foundNewer || "Conflicting releases".equals(unavailable.getMessage())) throw unavailable;
            if (confirmed) return first;
            if (failure == null) throw unavailable;
            if (failure instanceof IOException io) throw io;
            throw new IOException("Invalid release response", failure);
        }
    }

    static final class Http implements Network {
        private final long deadline = System.nanoTime() + 18000000000L;

        @Override public Reply get(String url, boolean head) throws IOException {
            URL endpoint = new URL(url.equals(MANIFEST) || url.equals(LATEST)
                ? url + "?check=" + System.currentTimeMillis() : url);
            for (int hop = 0; hop < 5; hop++) {
                String host = endpoint.getHost().toLowerCase(Locale.ROOT);
                if (!"https".equals(endpoint.getProtocol()) || !(host.equals("github.com") ||
                    host.equals("api.github.com") || host.endsWith(".githubusercontent.com")))
                    throw new IOException("Unexpected origin");
                int timeout = (int) Math.min(4500, (deadline - System.nanoTime()) / 1000000);
                if (timeout <= 0) throw new java.net.SocketTimeoutException();
                HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
                try {
                    connection.setInstanceFollowRedirects(false);
                    connection.setUseCaches(false);
                    connection.setConnectTimeout(timeout);
                    connection.setReadTimeout(timeout);
                    connection.setRequestProperty("User-Agent", "Qizhou-Android");
                    connection.setRequestProperty("Cache-Control", "no-cache");
                    if (head) connection.setRequestMethod("HEAD");
                    int code = connection.getResponseCode();
                    String location = connection.getHeaderField("Location");
                    if (location != null && code >= 300 && code < 400 && !LATEST.equals(url)) {
                        endpoint = new URL(endpoint, location);
                        continue;
                    }
                    long retry = connection.getHeaderFieldLong("X-RateLimit-Reset", 0) * 1000L;
                    int seconds = connection.getHeaderFieldInt("Retry-After", 0);
                    if (seconds > 0) retry = System.currentTimeMillis() + seconds * 1000L;
                    String body = "";
                    if (!head && code == 200) {
                        try (InputStream input = connection.getInputStream()) {
                            ByteArrayOutputStream data = new ByteArrayOutputStream();
                            byte[] buffer = new byte[8192];
                            int n;
                            while ((n = input.read(buffer)) != -1) {
                                if (System.nanoTime() > deadline) throw new java.net.SocketTimeoutException();
                                if (data.size() + n > 1048576) throw new IOException("Release too large");
                                data.write(buffer, 0, n);
                            }
                            body = data.toString(StandardCharsets.UTF_8.name());
                        }
                    }
                    return new Reply(code, body, location == null ? "" : location, connection.getContentLengthLong(), retry);
                } finally {
                    connection.disconnect();
                }
            }
            throw new IOException("Too many redirects");
        }
    }
}

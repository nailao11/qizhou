package com.anqu.ssh;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class ServerProfiles {
    enum Protocol {
        SSH("SSH / SFTP", 22), FTP("FTP", 21), FTPS("FTPS 显式", 21), IMPLICIT_FTPS("FTPS 隐式", 990);

        final String label;
        final int port;

        Protocol(String label, int port) {
            this.label = label;
            this.port = port;
        }
    }

    record Profile(String id, String name, String host, int port, String user, Protocol protocol,
                   boolean restore, int heartbeat, boolean remember, String keyName, String sealed) {
        String address() { return (host.contains(":") ? "[" + host + "]" : host) + ":" + port; }
        String title() { return name.isEmpty() ? host : name; }
        boolean hasSavedLogin() { return !sealed.isEmpty(); }
        boolean sameLogin(Profile other) {
            return other != null && host.equals(other.host) && port == other.port
                && user.equals(other.user) && protocol == other.protocol;
        }
    }

    record Credentials(byte[] password, byte[] key) implements AutoCloseable {
        SshTransport.Config ssh(Profile profile) {
            return new SshTransport.Config(profile.host(), profile.port(), profile.user(),
                profile.restore(), profile.heartbeat(), key == null ? null : key.clone(), password.clone());
        }

        @Override public void close() {
            Arrays.fill(password, (byte) 0);
            if (key != null) Arrays.fill(key, (byte) 0);
        }
    }

    private static final String ALIAS = "qizhou-profile-login-v1";
    private final SharedPreferences prefs;
    private final SharedPreferences groups;
    private final SharedPreferences favorites;
    private boolean damaged;
    boolean damaged() { return damaged; }
    private final ArrayList<Profile> profiles = new ArrayList<>();

    ServerProfiles(Context context) {
        groups = context.getSharedPreferences("groups", Context.MODE_PRIVATE);
        favorites = context.getSharedPreferences("favorites", Context.MODE_PRIVATE);
        prefs = context.getSharedPreferences("servers", Context.MODE_PRIVATE);
        if (!prefs.contains("profiles")) migrate(context);
        load();
    }

    List<Profile> all() { return new ArrayList<>(profiles); }

    Profile find(String id) {
        for (Profile item : profiles) if (item.id().equals(id)) return item;
        return null;
    }

    void save(Profile profile, Credentials credentials, boolean remember) throws Exception {
        String sealed = remember && credentials != null ? encrypt(profile, credentials)
            : remember ? profile.sealed() : "";
        Profile entry = new Profile(profile.id(), profile.name(), profile.host(), profile.port(),
            profile.user(), profile.protocol(), profile.restore(), profile.heartbeat(), remember,
            sealed.isEmpty() ? "" : profile.keyName(), sealed);
        ArrayList<Profile> next = new ArrayList<>(profiles);
        Profile existing = find(profile.id());
        if (existing == null && next.size() >= MAX_COUNT) throw new IOException();
        if (existing == null) next.add(entry);
        else next.set(next.indexOf(existing), entry);
        commit(next);
    }

    void remove(Profile profile) throws Exception {
        ArrayList<Profile> next = new ArrayList<>(profiles);
        next.removeIf(p -> p.id().equals(profile.id()));
        commit(next);
    }

    Credentials unlock(Profile profile) throws Exception {
        if (!profile.hasSavedLogin()) return null;
        byte[] blob = Base64.decode(profile.sealed(), Base64.NO_WRAP);
        if (blob.length < 28) throw new IOException("Invalid credentials");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, blob, 0, 12));
        cipher.updateAAD(associatedData(profile));
        byte[] clear = cipher.doFinal(blob, 12, blob.length - 12);
        try {
            ByteBuffer data = ByteBuffer.wrap(clear);
            int passwordSize = data.getInt();
            if (passwordSize < 0 || passwordSize > data.remaining()) throw new IOException("Invalid credentials");
            byte[] password = new byte[passwordSize];
            data.get(password);
            byte[] privateKey = data.hasRemaining() ? new byte[data.remaining()] : null;
            if (privateKey != null) data.get(privateKey);
            return new Credentials(password, privateKey);
        } finally {
            Arrays.fill(clear, (byte) 0);
        }
    }

    private String encrypt(Profile profile, Credentials credentials) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        cipher.updateAAD(associatedData(profile));
        byte[] key = credentials.key();
        ByteBuffer data = ByteBuffer.allocate(4 + credentials.password().length + (key == null ? 0 : key.length));
        data.putInt(credentials.password().length).put(credentials.password());
        if (key != null) data.put(key);
        try {
            byte[] encrypted = cipher.doFinal(data.array());
            byte[] iv = cipher.getIV();
            if (iv.length != 12) throw new IOException("Unexpected encryption IV");
            return Base64.encodeToString(ByteBuffer.allocate(iv.length + encrypted.length)
                .put(iv).put(encrypted).array(), Base64.NO_WRAP);
        } finally {
            Arrays.fill(data.array(), (byte) 0);
        }
    }

    private byte[] associatedData(Profile p) {
        return (p.id() + "\n" + p.protocol().name() + "\n" + p.address() + "\n" + p.user())
            .getBytes(StandardCharsets.UTF_8);
    }

    private SecretKey key(boolean create) throws Exception {
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        SecretKey key = (SecretKey) keys.getKey(ALIAS, null);
        if (key != null) return key;
        if (!create) throw new IOException("Keystore entry unavailable");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    private void load() {
        try {
            JSONArray list = new JSONArray(prefs.getString("profiles", "[]"));
            for (int i = 0; i < list.length(); i++) {
                JSONObject p = list.optJSONObject(i);
                if (p == null) { damaged = true; continue; }
                try {
                    profiles.add(new Profile(p.getString("id"), p.optString("name"), p.getString("host"),
                        p.getInt("port"), p.getString("user"), Protocol.valueOf(p.getString("protocol")),
                        p.optBoolean("restore"), p.optInt("heartbeat", 5), p.optBoolean("remember", true),
                        p.optString("key"), p.optString("sealed")));
                } catch (org.json.JSONException | IllegalArgumentException malformed) {
                    damaged = true;
                    android.util.Log.w("QizhouProfiles", "Skipped malformed saved profile");
                }
            }
        } catch (org.json.JSONException malformed) {
                    damaged = true;
            android.util.Log.w("QizhouProfiles", "Could not read saved profiles");
        }
    }

    static boolean labelValid(String value) {
        return value.length() <= 256 && value.chars().noneMatch(Character::isISOControl);
    }

    static final int MAX_BYTES = 1048576;
    static final int MAX_COUNT = 500;
    String exportJson() throws Exception {
        if ((damaged && profiles.isEmpty()) || profiles.size() > MAX_COUNT) throw new IOException();
        JSONArray list = new JSONArray();
        for (Profile p : profiles) {
            list.put(new JSONObject().put("name", p.name()).put("host", p.host())
                .put("user", p.user()).put("port", p.port()).put("protocol", p.protocol().name())
                .put("group", groups.getString(p.id(), "")).put("favorite", favorites.getBoolean(p.id(), false))
                .put("restore", p.restore()).put("heartbeat", p.heartbeat()));
        }
        String data = new JSONObject().put("format", "qizhou-1").put("servers", list).toString();
        if (data.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_BYTES || readBackup(data).invalid() > 0)
            throw new IOException();
        return data;
    }

    record BackupEntry(Profile profile, String group, boolean favorite) {}

    enum Conflict { SKIP, COPY, UPDATE }
    record Backup(List<BackupEntry> items, int duplicates, int invalid) {}

    Backup readBackup(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        if (!"qizhou-1".equals(root.getString("format"))) throw new IOException();
        JSONArray entries = root.getJSONArray("servers");
        if (entries.length() > MAX_COUNT) throw new IOException();
        List<BackupEntry> imported = new ArrayList<>();
        int duplicates = 0;
        int invalid = 0;
        for (int i = 0; i < entries.length(); i++) {
            try {
                JSONObject p = entries.getJSONObject(i);
                String host = p.getString("host");
                int port = p.getInt("port");
                String user = p.getString("user");
                String name = p.getString("name");
                int heartbeat = p.getInt("heartbeat");
                if (host.length() > 255 || !host.matches("[A-Za-z0-9._:%-]+") || port < 1 || port > 65535
                    || user.trim().isEmpty() || user.length() > 128 || !labelValid(name)
                    || (name + user).chars().anyMatch(Character::isISOControl)
                    || Arrays.stream(AppPreferences.HEARTBEATS).noneMatch(v -> v == heartbeat)) throw new IOException();
                Profile candidate = new Profile(UUID.randomUUID().toString(), name, host, port, user,
                    Protocol.valueOf(p.getString("protocol")), p.getBoolean("restore"), heartbeat, false, "", "");
                String group = p.optString("group", "").trim();
                if (!labelValid(group)) throw new IOException();
                if (profiles.stream().anyMatch(candidate::sameLogin)
                    || imported.stream().anyMatch(entry -> candidate.sameLogin(entry.profile()))) duplicates++;
                imported.add(new BackupEntry(candidate, group, p.optBoolean("favorite", false)));
            } catch (org.json.JSONException | IllegalArgumentException | IOException badEntry) {
                invalid++;
            }
        }
        return new Backup(imported, duplicates, invalid);
    }

    void merge(List<BackupEntry> imported, Conflict policy) throws Exception {
        List<Profile> next = all();
        SharedPreferences.Editor labels = groups.edit();
        SharedPreferences.Editor pins = favorites.edit();
        for (BackupEntry entry : imported) {
            Profile p = entry.profile();
            Profile old = next.stream().filter(p::sameLogin).findFirst().orElse(null);
            if (old != null && policy == Conflict.SKIP) continue;
            if (old != null && policy == Conflict.UPDATE) {
                p = new Profile(old.id(), p.name(), old.host(), old.port(), old.user(), old.protocol(),
                    p.restore(), p.heartbeat(), old.remember(), old.keyName(), old.sealed());
                next.set(next.indexOf(old), p);
            } else next.add(p);
            labels.putString(p.id(), entry.group());
            pins.putBoolean(p.id(), entry.favorite());
        }
        if (next.size() > MAX_COUNT) throw new IOException();
        commit(next);
        labels.apply();
        pins.apply();
    }

    private void commit(List<Profile> next) throws Exception {
        if (damaged) throw new IOException("配置损坏，已阻止覆盖");
        JSONArray list = new JSONArray();
        for (Profile p : next) {
            list.put(new JSONObject().put("id", p.id()).put("name", p.name()).put("host", p.host())
                .put("port", p.port()).put("user", p.user()).put("protocol", p.protocol().name())
                .put("restore", p.restore()).put("heartbeat", p.heartbeat()).put("remember", p.remember())
                .put("key", p.keyName()).put("sealed", p.sealed()));
        }
        if (!prefs.edit().putString("profiles", list.toString()).commit()) {
            throw new IOException("Could not save profiles");
        }
        profiles.clear();
        profiles.addAll(next);
    }

    private void migrate(Context context) {
        SharedPreferences old = context.getSharedPreferences("connection", Context.MODE_PRIVATE);
        String host = old.getString("host", "");
        if (host.isEmpty()) return;
        try {
            int legacyInterval = switch (old.getInt("heartbeat", 0)) {
                case 1 -> 30;
                case 2 -> 60;
                default -> 5;
            };
            commit(Collections.singletonList(new Profile(UUID.randomUUID().toString(), "", host,
                Integer.parseInt(old.getString("port", "22")), old.getString("user", ""), Protocol.SSH,
                old.getBoolean("tmux", false), old.getInt("heartbeat_seconds", legacyInterval), true, "", "")));
            profiles.clear();
        } catch (Exception error) {
            android.util.Log.w("QizhouProfiles", "Could not migrate the previous connection");
        }
    }
}

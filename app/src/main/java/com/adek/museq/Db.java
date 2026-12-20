package com.adek.museq;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/** Penyimpanan lokal MuseQ (SQLite di perangkat). */
public class Db extends SQLiteOpenHelper {
    public static final int MAX_SLOTS = 50;
    public static final String DEFAULT_HEARTBEAT_URL =
            "https://preview--muse-q-11acda3a.base44.app/api/public-routes/muse-heartbeat";

    public Db(Context ctx) {
        super(ctx, "museq.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE accounts(" +
                "slot INTEGER PRIMARY KEY, name TEXT, email TEXT, role TEXT," +
                "account_status TEXT, login_status TEXT, connector_status TEXT," +
                "token_hash TEXT, last_heartbeat INTEGER, last_activity INTEGER, notes TEXT)");
        db.execSQL("CREATE TABLE tasks(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, description TEXT," +
                "priority TEXT, due TEXT, slot INTEGER, status TEXT, result TEXT," +
                "created_at INTEGER, updated_at INTEGER)");
        db.execSQL("CREATE TABLE messages(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, channel TEXT, sender TEXT," +
                "body TEXT, ts INTEGER, read_flag INTEGER)");
        db.execSQL("CREATE TABLE logs(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, type TEXT, message TEXT)");
        db.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT)");
        seed(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        // v1: belum ada migrasi.
    }

    private void seed(SQLiteDatabase db) {
        long now = System.currentTimeMillis();
        for (int i = 1; i <= MAX_SLOTS; i++) {
            ContentValues v = new ContentValues();
            v.put("slot", i);
            v.put("name", i == 1 ? "Manager" : "");
            v.put("email", "");
            v.put("role", i == 1 ? "Manager" : "Worker");
            v.put("account_status", i == 1 ? "active" : "empty");
            // Jujur: login Muse tidak pernah dianggap terverifikasi oleh MuseQ.
            v.put("login_status", "Belum Terverifikasi");
            v.put("connector_status", "Offline");
            v.put("token_hash", "");
            v.put("last_heartbeat", 0);
            v.put("last_activity", now);
            v.put("notes", "");
            db.insertWithOnConflict("accounts", null, v, SQLiteDatabase.CONFLICT_IGNORE);
        }
        ContentValues s = new ContentValues();
        s.put("key", "heartbeat_url");
        s.put("value", DEFAULT_HEARTBEAT_URL);
        db.insertWithOnConflict("settings", null, s, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void resetAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("tasks", null, null);
        db.delete("messages", null, null);
        db.delete("logs", null, null);
        db.delete("accounts", null, null);
        db.delete("settings", null, null);
        seed(db);
        log("sistem", "Semua data lokal direset.");
    }

    // ---------- model sederhana ----------
    public static class Account {
        public int slot;
        public String name, email, role, accountStatus, loginStatus, connectorStatus, tokenHash, notes;
        public long lastHeartbeat, lastActivity;
        public boolean registered() {
            return name != null && !name.trim().isEmpty()
                    || email != null && !email.trim().isEmpty();
        }
        /** Status konektor diturunkan secara jujur dari token + heartbeat nyata. */
        public String derivedConnectorStatus() {
            if (tokenHash == null || tokenHash.isEmpty()) return "Offline";
            if (lastHeartbeat <= 0) return "Menunggu Heartbeat";
            long age = System.currentTimeMillis() - lastHeartbeat;
            if (age < 2 * 60 * 1000L) return "Connected";
            return "Stale";
        }
    }

    public static class Task {
        public long id;
        public String title, description, priority, due, status, result;
        public int slot;
        public long createdAt, updatedAt;
    }

    public static class Msg {
        public long id, ts;
        public String channel, sender, body;
        public boolean read;
    }

    public static class LogRow {
        public long id, ts;
        public String type, message;
    }

    // ---------- accounts ----------
    private Account readAccount(Cursor c) {
        Account a = new Account();
        a.slot = c.getInt(0);
        a.name = c.getString(1); a.email = c.getString(2); a.role = c.getString(3);
        a.accountStatus = c.getString(4); a.loginStatus = c.getString(5);
        a.connectorStatus = c.getString(6); a.tokenHash = c.getString(7);
        a.lastHeartbeat = c.getLong(8); a.lastActivity = c.getLong(9);
        a.notes = c.getString(10);
        return a;
    }

    private static final String ACC_COLS =
            "slot,name,email,role,account_status,login_status,connector_status,token_hash,last_heartbeat,last_activity,notes";

    public List<Account> accounts(String query) {
        List<Account> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c;
        if (query == null || query.trim().isEmpty()) {
            c = db.rawQuery("SELECT " + ACC_COLS + " FROM accounts ORDER BY slot", null);
        } else {
            String q = "%" + query.trim() + "%";
            c = db.rawQuery("SELECT " + ACC_COLS + " FROM accounts WHERE name LIKE ? OR email LIKE ?" +
                    " OR CAST(slot AS TEXT) LIKE ? ORDER BY slot", new String[]{q, q, q});
        }
        while (c.moveToNext()) out.add(readAccount(c));
        c.close();
        return out;
    }

    public Account account(int slot) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + ACC_COLS + " FROM accounts WHERE slot=?",
                new String[]{String.valueOf(slot)});
        Account a = c.moveToFirst() ? readAccount(c) : null;
        c.close();
        return a;
    }

    public void saveAccount(int slot, String name, String email, String notes) {
        ContentValues v = new ContentValues();
        v.put("name", name.trim());
        v.put("email", email.trim());
        v.put("notes", notes.trim());
        boolean registered = !name.trim().isEmpty() || !email.trim().isEmpty();
        Account cur = account(slot);
        if (registered && "empty".equals(cur.accountStatus)) v.put("account_status", "active");
        if (!registered && slot != 1) v.put("account_status", "empty");
        v.put("last_activity", System.currentTimeMillis());
        getWritableDatabase().update("accounts", v, "slot=?", new String[]{String.valueOf(slot)});
        log("akun", "Slot " + slot + " diperbarui" + (registered ? " (" + name.trim() + ")" : "") + ".");
    }

    public void setAccountStatus(int slot, String status) {
        ContentValues v = new ContentValues();
        v.put("account_status", status);
        v.put("last_activity", System.currentTimeMillis());
        getWritableDatabase().update("accounts", v, "slot=?", new String[]{String.valueOf(slot)});
        log("akun", "Slot " + slot + " menjadi " + status + ".");
    }

    /** Kosongkan worker (slot 1 Manager tidak boleh dihapus). Token ikut dicabut. */
    public boolean clearWorker(int slot) {
        if (slot == 1) return false;
        ContentValues v = new ContentValues();
        v.put("name", ""); v.put("email", ""); v.put("notes", "");
        v.put("account_status", "empty");
        v.put("login_status", "Belum Terverifikasi");
        v.put("connector_status", "Offline");
        v.put("token_hash", ""); v.put("last_heartbeat", 0);
        v.put("last_activity", System.currentTimeMillis());
        getWritableDatabase().update("accounts", v, "slot=?", new String[]{String.valueOf(slot)});
        log("akun", "Worker slot " + slot + " dikosongkan.");
        return true;
    }

    // ---------- connector token ----------
    /** Buat token aman; yang disimpan hanya hash SHA-256. Token mentah dikembalikan sekali. */
    public String generateToken(int slot) {
        byte[] raw = new byte[32];
        new SecureRandom().nextBytes(raw);
        StringBuilder sb = new StringBuilder("mq_");
        for (byte b : raw) sb.append(String.format("%02x", b));
        String token = sb.toString();
        ContentValues v = new ContentValues();
        v.put("token_hash", sha256(token));
        v.put("connector_status", "Menunggu Heartbeat");
        v.put("last_heartbeat", 0);
        v.put("last_activity", System.currentTimeMillis());
        getWritableDatabase().update("accounts", v, "slot=?", new String[]{String.valueOf(slot)});
        log("konektor", "Token konektor slot " + slot + " dibuat (hanya hash yang disimpan).");
        return token;
    }

    public void revokeToken(int slot) {
        ContentValues v = new ContentValues();
        v.put("token_hash", "");
        v.put("connector_status", "Offline");
        v.put("last_heartbeat", 0);
        v.put("last_activity", System.currentTimeMillis());
        getWritableDatabase().update("accounts", v, "slot=?", new String[]{String.valueOf(slot)});
        log("konektor", "Token konektor slot " + slot + " dicabut.");
    }

    public static String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    // ---------- tasks ----------
    public long createTask(String title, String desc, String priority, String due, int slot, String status) {
        ContentValues v = new ContentValues();
        long now = System.currentTimeMillis();
        v.put("title", title.trim()); v.put("description", desc.trim());
        v.put("priority", priority); v.put("due", due.trim());
        v.put("slot", slot); v.put("status", status); v.put("result", "");
        v.put("created_at", now); v.put("updated_at", now);
        long id = getWritableDatabase().insert("tasks", null, v);
        log("tugas", "Tugas #" + id + " dibuat untuk slot " + slot + ": " + title.trim());
        return id;
    }

    public List<Task> tasks(Integer slotFilter, String statusFilter) {
        StringBuilder sql = new StringBuilder(
                "SELECT id,title,description,priority,due,slot,status,result,created_at,updated_at FROM tasks WHERE 1=1");
        List<String> args = new ArrayList<>();
        if (slotFilter != null) { sql.append(" AND slot=?"); args.add(String.valueOf(slotFilter)); }
        if (statusFilter != null && !"Semua".equals(statusFilter)) {
            sql.append(" AND status=?"); args.add(statusFilter);
        }
        sql.append(" ORDER BY id DESC");
        Cursor c = getReadableDatabase().rawQuery(sql.toString(), args.toArray(new String[0]));
        List<Task> out = new ArrayList<>();
        while (c.moveToNext()) {
            Task t = new Task();
            t.id = c.getLong(0); t.title = c.getString(1); t.description = c.getString(2);
            t.priority = c.getString(3); t.due = c.getString(4); t.slot = c.getInt(5);
            t.status = c.getString(6); t.result = c.getString(7);
            t.createdAt = c.getLong(8); t.updatedAt = c.getLong(9);
            out.add(t);
        }
        c.close();
        return out;
    }

    public void updateTask(long id, String status, String result) {
        ContentValues v = new ContentValues();
        v.put("status", status);
        if (result != null) v.put("result", result.trim());
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("tasks", v, "id=?", new String[]{String.valueOf(id)});
        log("tugas", "Tugas #" + id + " -> " + status + ".");
    }

    public void editTask(long id, String title, String desc, String priority, String due, int slot) {
        ContentValues v = new ContentValues();
        v.put("title", title.trim()); v.put("description", desc.trim());
        v.put("priority", priority); v.put("due", due.trim()); v.put("slot", slot);
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("tasks", v, "id=?", new String[]{String.valueOf(id)});
        log("tugas", "Tugas #" + id + " diedit.");
    }

    public void deleteTask(long id) {
        getWritableDatabase().delete("tasks", "id=?", new String[]{String.valueOf(id)});
        log("tugas", "Tugas #" + id + " dihapus.");
    }

    /** Beban tugas terbuka per slot worker. */
    public int openTaskCount(int slot) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM tasks WHERE slot=? AND status NOT IN ('Done','Failed')",
                new String[]{String.valueOf(slot)});
        int n = c.moveToFirst() ? c.getInt(0) : 0;
        c.close();
        return n;
    }

    // ---------- chat ----------
    public void sendMessage(String channel, String sender, String body) {
        ContentValues v = new ContentValues();
        v.put("channel", channel); v.put("sender", sender); v.put("body", body.trim());
        v.put("ts", System.currentTimeMillis()); v.put("read_flag", 0);
        getWritableDatabase().insert("messages", null, v);
        log("chat", "Pesan baru di " + channel + " dari " + sender + ".");
    }

    public List<Msg> messages(String channel) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,channel,sender,body,ts,read_flag FROM messages WHERE channel=? ORDER BY ts ASC",
                new String[]{channel});
        List<Msg> out = new ArrayList<>();
        while (c.moveToNext()) {
            Msg m = new Msg();
            m.id = c.getLong(0); m.channel = c.getString(1); m.sender = c.getString(2);
            m.body = c.getString(3); m.ts = c.getLong(4); m.read = c.getInt(5) == 1;
            out.add(m);
        }
        c.close();
        return out;
    }

    public int unreadCount() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM messages WHERE read_flag=0", null);
        int n = c.moveToFirst() ? c.getInt(0) : 0;
        c.close();
        return n;
    }

    public void markChannelRead(String channel) {
        ContentValues v = new ContentValues();
        v.put("read_flag", 1);
        getWritableDatabase().update("messages", v, "channel=?", new String[]{channel});
    }

    // ---------- logs & settings ----------
    public void log(String type, String message) {
        ContentValues v = new ContentValues();
        v.put("ts", System.currentTimeMillis()); v.put("type", type); v.put("message", message);
        getWritableDatabase().insert("logs", null, v);
    }

    public List<LogRow> logs(int limit) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,ts,type,message FROM logs ORDER BY id DESC LIMIT ?",
                new String[]{String.valueOf(limit)});
        List<LogRow> out = new ArrayList<>();
        while (c.moveToNext()) {
            LogRow r = new LogRow();
            r.id = c.getLong(0); r.ts = c.getLong(1); r.type = c.getString(2); r.message = c.getString(3);
            out.add(r);
        }
        c.close();
        return out;
    }

    public String setting(String key, String def) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT value FROM settings WHERE key=?", new String[]{key});
        String v = c.moveToFirst() ? c.getString(0) : def;
        c.close();
        return v == null || v.isEmpty() ? def : v;
    }

    public void putSetting(String key, String value) {
        ContentValues v = new ContentValues();
        v.put("key", key); v.put("value", value.trim());
        getWritableDatabase().insertWithOnConflict("settings", null, v,
                SQLiteDatabase.CONFLICT_REPLACE);
    }
}

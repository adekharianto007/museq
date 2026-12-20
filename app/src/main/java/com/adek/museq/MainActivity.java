package com.adek.museq;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * MuseQ — command center lokal untuk mengelola 1 Manager + 49 Worker.
 * Semua data tersimpan di SQLite perangkat. Status login/konektor tidak
 * pernah dipalsukan: integrasi langsung ke Meta Muse = Not Supported
 * sampai ada mekanisme resmi.
 */
public class MainActivity extends Activity {
    static final int BG = Color.parseColor("#0B1220");
    static final int CARD = Color.parseColor("#16213A");
    static final int CARD2 = Color.parseColor("#1E2C4D");
    static final int TEXT = Color.parseColor("#E5E7EB");
    static final int MUTED = Color.parseColor("#94A3B8");
    static final int ACCENT = Color.parseColor("#38BDF8");
    static final int VIOLET = Color.parseColor("#A78BFA");
    static final int GREEN = Color.parseColor("#34D399");
    static final int AMBER = Color.parseColor("#FBBF24");
    static final int RED = Color.parseColor("#F87171");
    static final int GRAY = Color.parseColor("#64748B");

    static final String[] TASK_STATUSES =
            {"Backlog", "Assigned", "In Progress", "Review", "Done", "Blocked", "Failed"};
    static final String[] PRIORITIES = {"Rendah", "Normal", "Tinggi", "Kritis"};

    Db db;
    LinearLayout content;
    TextView titleView;
    String page = "Dashboard";
    String accountQuery = "";
    Integer taskSlotFilter = null;
    String taskStatusFilter = "Semua";
    String chatChannel = "pengumuman";
    List<String> aiProposalTitles = new ArrayList<>();
    List<Integer> aiProposalSlots = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = new Db(this);
        db.accounts(null); // memicu pembuatan DB + seed 50 slot

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(14), dp(16), dp(8));
        TextView logo = tv("MQ", 18, BG, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(round(ACCENT, 10));
        header.addView(logo, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(12), 0, 0, 0);
        titles.addView(tv("MuseQ Command Center", 19, TEXT, true));
        titleView = tv("Dashboard", 13, MUTED, false);
        titles.addView(titleView);
        header.addView(titles);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(6), dp(14), dp(20));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(CARD);
        nav.setPadding(dp(4), dp(6), dp(4), dp(6));
        String[] pages = {"Dashboard", "Akun", "Tugas", "Chat", "Monitor", "Lainnya"};
        for (String p : pages) {
            Button b = navButton(p);
            b.setOnClickListener(v -> show(p));
            nav.addView(b, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(nav);
        setContentView(root);
        show("Dashboard");
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    Button btn(String s, int bg, int fg) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(13);
        b.setTextColor(fg);
        b.setAllCaps(false);
        b.setBackground(round(bg, 10));
        b.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), dp(8), dp(4));
        b.setLayoutParams(lp);
        return b;
    }

    Button navButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(12);
        b.setTextColor(TEXT);
        b.setAllCaps(false);
        b.setBackgroundColor(Color.TRANSPARENT);
        return b;
    }

    EditText input(String hint, String value, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setText(value == null ? "" : value);
        e.setTextColor(TEXT);
        e.setTextSize(14);
        e.setBackground(round(CARD2, 10));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (multiline) {
            e.setMinLines(4);
            e.setGravity(Gravity.TOP);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, dp(8));
        e.setLayoutParams(lp);
        return e;
    }

    Spinner spinner(String[] items, String selected) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, items);
        sp.setAdapter(ad);
        sp.setBackground(round(CARD2, 10));
        if (selected != null) {
            for (int i = 0; i < items.length; i++)
                if (items[i].equals(selected)) sp.setSelection(i);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, dp(8));
        sp.setLayoutParams(lp);
        return sp;
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, 14));
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        c.setLayoutParams(lp);
        return c;
    }

    LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    void confirm(String title, String msg, Runnable onYes) {
        new AlertDialog.Builder(this)
                .setTitle(title).setMessage(msg)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Ya", (d, w) -> onYes.run())
                .show();
    }

    String fmt(long ts) {
        if (ts <= 0) return "—";
        return new SimpleDateFormat("dd MMM yyyy HH:mm", new Locale("id", "ID"))
                .format(new Date(ts));
    }

    int statusColor(String s) {
        if (s == null) return GRAY;
        switch (s) {
            case "active": case "Connected": case "Done": return GREEN;
            case "inactive": case "Stale": case "Blocked": case "Review": return AMBER;
            case "Failed": return RED;
            case "In Progress": case "Assigned": case "Menunggu Heartbeat": return ACCENT;
            default: return GRAY;
        }
    }

    TextView dot(int color) {
        TextView t = tv("● ", 13, color, false);
        return t;
    }

    void show(String p) {
        page = p;
        titleView.setText(p + (db.unreadCount() > 0 ? "  •  " + db.unreadCount() + " pesan belum dibaca" : ""));
        content.removeAllViews();
        switch (p) {
            case "Akun": pageAccounts(); break;
            case "Tugas": pageTasks(); break;
            case "Chat": pageChat(); break;
            case "Monitor": pageMonitor(); break;
            case "Lainnya": pageMore(); break;
            default: pageDashboard();
        }
    }

    // ================= DASHBOARD =================
    void pageDashboard() {
        List<Db.Account> accs = db.accounts(null);
        List<Db.Task> tasks = db.tasks(null, null);
        int registered = 0, verified = 0, connActive = 0, online = 0, offline = 0;
        for (Db.Account a : accs) {
            if (a.registered()) registered++;
            if ("Terverifikasi".equals(a.loginStatus)) verified++;
            String cs = a.derivedConnectorStatus();
            if ("Connected".equals(cs)) { connActive++; online++; }
            else if (a.slot > 1) offline++;
        }
        int running = 0, done = 0, failed = 0;
        for (Db.Task t : tasks) {
            if ("In Progress".equals(t.status)) running++;
            if ("Done".equals(t.status)) done++;
            if ("Failed".equals(t.status)) failed++;
        }
        String[][] stats = {
                {"Total Slot", String.valueOf(accs.size())},
                {"Akun Terdaftar", String.valueOf(registered)},
                {"Login Terverifikasi", String.valueOf(verified)},
                {"Konektor Aktif", String.valueOf(connActive)},
                {"Worker Online", String.valueOf(online)},
                {"Worker Offline", String.valueOf(offline)},
                {"Total Tugas", String.valueOf(tasks.size())},
                {"Berjalan", String.valueOf(running)},
                {"Selesai", String.valueOf(done)},
                {"Gagal", String.valueOf(failed)},
        };
        content.addView(tv("Ringkasan Armada (data lokal nyata)", 16, TEXT, true));
        LinearLayout grid = null;
        for (int i = 0; i < stats.length; i++) {
            if (i % 3 == 0) {
                grid = row();
                content.addView(grid);
            }
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setBackground(round(CARD, 12));
            c.setPadding(dp(10), dp(10), dp(10), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            c.setLayoutParams(lp);
            c.addView(tv(stats[i][1], 20, ACCENT, true));
            c.addView(tv(stats[i][0], 11, MUTED, false));
            grid.addView(c);
        }
        TextView note = tv("Catatan jujur: login Muse tidak diverifikasi oleh MuseQ, dan pengiriman tugas langsung ke Meta Muse berstatus Not Supported sampai ada integrasi resmi. Heartbeat bukan bukti login Muse.",
                12, AMBER, false);
        note.setPadding(0, dp(8), 0, dp(4));
        content.addView(note);

        content.addView(tv("50 Slot (ketuk untuk detail)", 16, TEXT, true));
        LinearLayout srow = null;
        for (int i = 0; i < accs.size(); i++) {
            if (i % 5 == 0) {
                srow = row();
                content.addView(srow);
            }
            Db.Account a = accs.get(i);
            int col = a.slot == 1 ? VIOLET
                    : !a.registered() ? GRAY
                    : "active".equals(a.accountStatus) ? GREEN : AMBER;
            Button b = new Button(this);
            b.setText((a.slot == 1 ? "M\n" : "") + a.slot);
            b.setTextSize(13);
            b.setTextColor(BG);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setBackground(round(col, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            b.setLayoutParams(lp);
            final int slot = a.slot;
            b.setOnClickListener(v -> accountDetail(slot));
            srow.addView(b);
        }
        content.addView(tv("Ungu = Manager • Hijau = worker aktif • Kuning = nonaktif • Abu = kosong",
                11, MUTED, false));

        content.addView(tv("Aktivitas Terakhir", 16, TEXT, true));
        List<Db.LogRow> logs = db.logs(10);
        if (logs.isEmpty()) content.addView(tv("Belum ada aktivitas.", 13, MUTED, false));
        for (Db.LogRow r : logs) {
            LinearLayout c = card();
            c.addView(tv("[" + r.type + "] " + r.message, 13, TEXT, false));
            c.addView(tv(fmt(r.ts), 11, MUTED, false));
            content.addView(c);
        }
    }

    // ================= AKUN =================
    void pageAccounts() {
        content.addView(tv("Akun Muse (1 Manager + 49 Worker)", 16, TEXT, true));
        EditText q = input("Cari nama, email, atau nomor slot…", accountQuery, false);
        content.addView(q);
        Button search = btn("Cari", ACCENT, BG);
        search.setOnClickListener(v -> { accountQuery = q.getText().toString(); show("Akun"); });
        content.addView(search);
        List<Db.Account> accs = db.accounts(accountQuery);
        if (accs.isEmpty()) content.addView(tv("Tidak ada akun yang cocok.", 13, MUTED, false));
        for (Db.Account a : accs) {
            LinearLayout c = card();
            LinearLayout r = row();
            r.addView(dot(statusColor(a.registered() ? a.accountStatus : "empty")));
            r.addView(tv("Slot " + a.slot + " — " + a.role
                    + (a.registered() ? " • " + a.name : " • (kosong)"), 15, TEXT, true));
            c.addView(r);
            if (!a.email.isEmpty()) c.addView(tv(a.email, 12, MUTED, false));
            c.addView(tv("Status akun: " + a.accountStatus
                    + " • Login Muse: " + a.loginStatus
                    + " • Konektor: " + a.derivedConnectorStatus(), 12, MUTED, false));
            c.setOnClickListener(v -> accountDetail(a.slot));
            content.addView(c);
        }
    }

    void accountDetail(int slot) {
        Db.Account a = db.account(slot);
        if (a == null) { toast("Slot tidak ditemukan"); return; }
        titleView.setText("Detail Slot " + slot);
        content.removeAllViews();
        Button back = btn("← Kembali", CARD2, TEXT);
        back.setOnClickListener(v -> show(page));
        content.addView(back);

        LinearLayout c = card();
        c.addView(tv("Slot " + a.slot + " — " + a.role, 18, TEXT, true));
        c.addView(tv("Nama: " + (a.name.isEmpty() ? "(kosong)" : a.name), 14, TEXT, false));
        c.addView(tv("Email: " + (a.email.isEmpty() ? "—" : a.email), 14, TEXT, false));
        c.addView(tv("Status akun: " + a.accountStatus, 14, TEXT, false));
        c.addView(tv("Login Muse: " + a.loginStatus, 14, AMBER, false));
        c.addView(tv("Konektor: " + a.derivedConnectorStatus(), 14,
                statusColor(a.derivedConnectorStatus()), true));
        c.addView(tv("Token: " + (a.tokenHash.isEmpty() ? "belum dibuat" : "ada (hanya hash SHA-256 disimpan)"), 13, MUTED, false));
        c.addView(tv("Heartbeat terakhir: " + fmt(a.lastHeartbeat), 13, MUTED, false));
        c.addView(tv("Aktivitas terakhir: " + fmt(a.lastActivity), 13, MUTED, false));
        if (!a.notes.isEmpty()) c.addView(tv("Catatan: " + a.notes, 13, TEXT, false));
        content.addView(c);

        content.addView(tv("Edit Akun", 15, TEXT, true));
        EditText name = input("Nama tampilan", a.name, false);
        EditText email = input("Email akun (tanpa kata sandi!)", a.email, false);
        email.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText notes = input("Catatan", a.notes, true);
        content.addView(name); content.addView(email); content.addView(notes);
        LinearLayout r1 = row();
        Button save = btn("Simpan", ACCENT, BG);
        save.setOnClickListener(v -> {
            db.saveAccount(slot, name.getText().toString(),
                    email.getText().toString(), notes.getText().toString());
            toast("Slot " + slot + " disimpan");
            accountDetail(slot);
        });
        r1.addView(save);
        if (!"active".equals(a.accountStatus)) {
            Button act = btn("Aktifkan", GREEN, BG);
            act.setOnClickListener(v -> { db.setAccountStatus(slot, "active"); accountDetail(slot); });
            r1.addView(act);
        } else {
            Button deact = btn("Nonaktifkan", AMBER, BG);
            deact.setOnClickListener(v -> { db.setAccountStatus(slot, "inactive"); accountDetail(slot); });
            r1.addView(deact);
        }
        content.addView(r1);

        LinearLayout c2 = card();
        c2.addView(tv("Login Muse", 15, TEXT, true));
        c2.addView(tv("Login dilakukan di situs resmi Muse melalui browser. MuseQ tidak meminta, melihat, atau menyimpan kata sandi/OTP/cookie, dan tidak dapat memverifikasi status login tersebut.",
                12, MUTED, false));
        Button login = btn("Buka muse.ai (resmi)", VIOLET, BG);
        login.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://muse.ai")));
                db.log("akun", "Slot " + slot + ": membuka situs resmi Muse untuk login manual.");
            } catch (Exception e) { toast("Tidak ada browser untuk membuka tautan"); }
        });
        c2.addView(login);
        content.addView(c2);

        LinearLayout c3 = card();
        c3.addView(tv("Konektor & Heartbeat", 15, TEXT, true));
        c3.addView(tv("APK mandiri tidak punya endpoint server publik, jadi penerima heartbeat memerlukan backend (mis. Base44/server). Status Connected hanya muncul bila ada timestamp heartbeat nyata < 2 menit. Pengiriman tugas langsung ke Meta Muse: Not Supported.",
                12, MUTED, false));
        LinearLayout r2 = row();
        Button gen = btn(a.tokenHash.isEmpty() ? "Buat Token" : "Buat Token Baru", ACCENT, BG);
        gen.setOnClickListener(v -> {
            String token = db.generateToken(slot);
            EditText tok = new EditText(this);
            tok.setText(token);
            tok.setTextIsSelectable(true);
            new AlertDialog.Builder(this)
                    .setTitle("Token Konektor Slot " + slot)
                    .setMessage("Simpan sekarang — token mentah hanya ditampilkan sekali. MuseQ hanya menyimpan hash SHA-256-nya.")
                    .setView(tok)
                    .setNegativeButton("Tutup", (d, w) -> accountDetail(slot))
                    .setPositiveButton("Salin", (d, w) -> {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("MuseQ token", token));
                        toast("Token disalin");
                        accountDetail(slot);
                    }).show();
        });
        r2.addView(gen);
        if (!a.tokenHash.isEmpty()) {
            Button revoke = btn("Cabut Token", RED, BG);
            revoke.setOnClickListener(v -> confirm("Cabut token?",
                    "Token slot " + slot + " akan dicabut dan status konektor menjadi Offline.",
                    () -> { db.revokeToken(slot); accountDetail(slot); }));
            r2.addView(revoke);
        }
        c3.addView(r2);
        Button check = btn("Periksa Koneksi (heartbeat URL)", CARD2, TEXT);
        check.setOnClickListener(v -> checkConnection(slot));
        c3.addView(check);
        content.addView(c3);

        if (slot != 1) {
            Button del = btn("Kosongkan Worker Ini", RED, BG);
            del.setOnClickListener(v -> confirm("Kosongkan slot " + slot + "?",
                    "Nama, email, catatan, dan token worker ini akan dihapus dari perangkat.",
                    () -> { db.clearWorker(slot); toast("Slot " + slot + " dikosongkan"); show("Akun"); }));
            content.addView(del);
        } else {
            content.addView(tv("Slot 1 adalah Manager dan tidak dapat dihapus.", 12, MUTED, false));
        }
    }

    /** HTTPS GET nyata ke heartbeat URL; hanya uji konektivitas, bukan bukti login. */
    void checkConnection(Integer slot) {
        String url = db.setting("heartbeat_url", Db.DEFAULT_HEARTBEAT_URL);
        toast("Memeriksa koneksi…");
        new Thread(() -> {
            String result;
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestMethod("GET");
                int code = conn.getResponseCode();
                StringBuilder body = new StringBuilder();
                try {
                    BufferedReader br = new BufferedReader(new InputStreamReader(
                            code >= 400 ? conn.getErrorStream() : conn.getInputStream()));
                    String line;
                    while ((line = br.readLine()) != null && body.length() < 500)
                        body.append(line).append('\n');
                    br.close();
                } catch (Exception ignored) { }
                result = "HTTP " + code + (body.length() > 0 ? "\n\n" + body.toString().trim() : "");
                conn.disconnect();
            } catch (Exception e) {
                result = "Gagal terhubung: " + e.getMessage();
            }
            final String res = result;
            db.log("konektor", "Periksa koneksi" + (slot != null ? " slot " + slot : "")
                    + " ke " + url + " -> " + res.split("\n")[0]);
            runOnUiThread(() -> new AlertDialog.Builder(this)
                    .setTitle("Hasil Periksa Koneksi")
                    .setMessage("URL: " + url + "\n\n" + res
                            + "\n\nIni hanya uji konektivitas endpoint, bukan bukti login Muse.")
                    .setPositiveButton("OK", null).show());
        }).start();
    }

    // ================= MONITOR =================
    void pageMonitor() {
        content.addView(tv("Monitor Konektor", 16, TEXT, true));
        content.addView(tv("Status diturunkan jujur dari token + heartbeat nyata. Tanpa backend penerima heartbeat, status tidak akan menjadi Connected. Integrasi Meta Muse langsung: Not Supported.",
                12, AMBER, false));
        Button check = btn("Periksa Koneksi Heartbeat URL", ACCENT, BG);
        check.setOnClickListener(v -> checkConnection(null));
        content.addView(check);
        for (Db.Account a : db.accounts(null)) {
            String cs = a.derivedConnectorStatus();
            LinearLayout c = card();
            LinearLayout r = row();
            r.addView(dot(statusColor(cs)));
            r.addView(tv("Slot " + a.slot + " " + a.role
                    + (a.registered() ? " • " + a.name : "") + " — " + cs, 14, TEXT, true));
            c.addView(r);
            c.addView(tv("Token: " + (a.tokenHash.isEmpty() ? "tidak ada" : "ada (hash)")
                    + " • Heartbeat: " + fmt(a.lastHeartbeat), 12, MUTED, false));
            c.setOnClickListener(v -> accountDetail(a.slot));
            content.addView(c);
        }
    }

    // ================= TUGAS =================
    void pageTasks() {
        content.addView(tv("Task Manager & Worker Queue", 16, TEXT, true));
        LinearLayout r = row();
        Button add = btn("+ Tugas Baru", ACCENT, BG);
        add.setOnClickListener(v -> taskForm(null));
        r.addView(add);
        Button bulk = btn("Bulk Dispatch", VIOLET, BG);
        bulk.setOnClickListener(v -> bulkForm());
        r.addView(bulk);
        content.addView(r);

        content.addView(tv("Filter antrean worker (kosongkan = semua slot):", 12, MUTED, false));
        EditText slotF = input("Nomor slot, mis. 2",
                taskSlotFilter == null ? "" : String.valueOf(taskSlotFilter), false);
        slotF.setInputType(InputType.TYPE_CLASS_NUMBER);
        content.addView(slotF);
        String[] statusItems = new String[TASK_STATUSES.length + 1];
        statusItems[0] = "Semua";
        System.arraycopy(TASK_STATUSES, 0, statusItems, 1, TASK_STATUSES.length);
        Spinner statusSp = spinner(statusItems, taskStatusFilter);
        content.addView(statusSp);
        Button apply = btn("Terapkan Filter", CARD2, TEXT);
        apply.setOnClickListener(v -> {
            String s = slotF.getText().toString().trim();
            try { taskSlotFilter = s.isEmpty() ? null : Integer.parseInt(s); }
            catch (NumberFormatException e) { taskSlotFilter = null; }
            taskStatusFilter = String.valueOf(statusSp.getSelectedItem());
            show("Tugas");
        });
        content.addView(apply);

        List<Db.Task> tasks = db.tasks(taskSlotFilter, taskStatusFilter);
        if (tasks.isEmpty())
            content.addView(tv("Belum ada tugas. Buat tugas baru atau gunakan Bulk Dispatch.", 13, MUTED, false));
        for (Db.Task t : tasks) {
            LinearLayout c = card();
            LinearLayout rr = row();
            rr.addView(dot(statusColor(t.status)));
            rr.addView(tv("#" + t.id + " " + t.title, 15, TEXT, true));
            c.addView(rr);
            c.addView(tv("Slot " + t.slot + " • " + t.status + " • Prioritas " + t.priority
                    + (t.due.isEmpty() ? "" : " • Tenggat " + t.due), 12, MUTED, false));
            if (!t.description.isEmpty()) c.addView(tv(t.description, 13, TEXT, false));
            if (!t.result.isEmpty()) c.addView(tv("Hasil: " + t.result, 13, GREEN, false));
            c.setOnClickListener(v -> taskDetail(t.id));
            content.addView(c);
        }
    }

    Db.Task findTask(long id) {
        for (Db.Task t : db.tasks(null, null)) if (t.id == id) return t;
        return null;
    }

    void taskForm(Db.Task existing) {
        titleView.setText(existing == null ? "Tugas Baru" : "Edit Tugas #" + existing.id);
        content.removeAllViews();
        Button back = btn("← Kembali", CARD2, TEXT);
        back.setOnClickListener(v -> show("Tugas"));
        content.addView(back);
        EditText title = input("Judul tugas", existing == null ? "" : existing.title, false);
        EditText desc = input("Deskripsi / instruksi", existing == null ? "" : existing.description, true);
        Spinner prio = spinner(PRIORITIES, existing == null ? "Normal" : existing.priority);
        EditText due = input("Tenggat (teks, mis. 25 Des 2026)", existing == null ? "" : existing.due, false);
        EditText slot = input("Slot tujuan (1-50)", existing == null ? "2" : String.valueOf(existing.slot), false);
        slot.setInputType(InputType.TYPE_CLASS_NUMBER);
        Spinner status = spinner(TASK_STATUSES, existing == null ? "Assigned" : existing.status);
        content.addView(tv("Judul", 12, MUTED, false)); content.addView(title);
        content.addView(tv("Deskripsi", 12, MUTED, false)); content.addView(desc);
        content.addView(tv("Prioritas", 12, MUTED, false)); content.addView(prio);
        content.addView(tv("Tenggat", 12, MUTED, false)); content.addView(due);
        content.addView(tv("Slot", 12, MUTED, false)); content.addView(slot);
        if (existing == null) {
            content.addView(tv("Status awal", 12, MUTED, false)); content.addView(status);
        }
        Button save = btn("Simpan Tugas", ACCENT, BG);
        save.setOnClickListener(v -> {
            String ttl = title.getText().toString().trim();
            if (ttl.isEmpty()) { toast("Judul wajib diisi"); return; }
            int sl;
            try { sl = Integer.parseInt(slot.getText().toString().trim()); }
            catch (Exception e) { sl = 2; }
            if (sl < 1 || sl > 50) { toast("Slot harus 1-50"); return; }
            if (existing == null) {
                db.createTask(ttl, desc.getText().toString(),
                        String.valueOf(prio.getSelectedItem()), due.getText().toString(),
                        sl, String.valueOf(status.getSelectedItem()));
                toast("Tugas dibuat di antrean internal");
            } else {
                db.editTask(existing.id, ttl, desc.getText().toString(),
                        String.valueOf(prio.getSelectedItem()), due.getText().toString(), sl);
                toast("Tugas diperbarui");
            }
            show("Tugas");
        });
        content.addView(save);
        content.addView(tv("Tugas tersimpan di antrean internal MuseQ. Pengiriman eksternal ke Muse: Not Supported tanpa integrasi resmi.",
                12, AMBER, false));
    }

    void taskDetail(long id) {
        Db.Task t = findTask(id);
        if (t == null) { toast("Tugas tidak ditemukan"); show("Tugas"); return; }
        titleView.setText("Tugas #" + id);
        content.removeAllViews();
        Button back = btn("← Kembali", CARD2, TEXT);
        back.setOnClickListener(v -> show("Tugas"));
        content.addView(back);
        LinearLayout c = card();
        c.addView(tv("#" + t.id + " " + t.title, 17, TEXT, true));
        c.addView(tv("Slot " + t.slot + " • " + t.status + " • Prioritas " + t.priority
                + (t.due.isEmpty() ? "" : " • Tenggat " + t.due), 13, MUTED, false));
        if (!t.description.isEmpty()) c.addView(tv(t.description, 14, TEXT, false));
        c.addView(tv("Dibuat " + fmt(t.createdAt) + " • Diperbarui " + fmt(t.updatedAt), 11, MUTED, false));
        content.addView(c);

        content.addView(tv("Aksi Worker Queue", 15, TEXT, true));
        EditText result = input("Ringkasan hasil / alasan terhambat", t.result, true);
        content.addView(result);
        LinearLayout r = row();
        Button start = btn("Mulai", ACCENT, BG);
        start.setOnClickListener(v -> { db.updateTask(id, "In Progress", null); taskDetail(id); });
        r.addView(start);
        Button review = btn("Kirim Hasil (Review)", VIOLET, BG);
        review.setOnClickListener(v -> {
            db.updateTask(id, "Review", result.getText().toString()); taskDetail(id);
        });
        r.addView(review);
        content.addView(r);
        LinearLayout r2 = row();
        Button doneB = btn("Selesai (Done)", GREEN, BG);
        doneB.setOnClickListener(v -> {
            db.updateTask(id, "Done", result.getText().toString()); taskDetail(id);
        });
        r2.addView(doneB);
        Button blocked = btn("Terhambat", AMBER, BG);
        blocked.setOnClickListener(v -> {
            db.updateTask(id, "Blocked", result.getText().toString()); taskDetail(id);
        });
        r2.addView(blocked);
        Button failed = btn("Gagal", RED, BG);
        failed.setOnClickListener(v -> {
            db.updateTask(id, "Failed", result.getText().toString()); taskDetail(id);
        });
        r2.addView(failed);
        content.addView(r2);

        content.addView(tv("Ubah status manual:", 12, MUTED, false));
        Spinner st = spinner(TASK_STATUSES, t.status);
        content.addView(st);
        LinearLayout r3 = row();
        Button setSt = btn("Terapkan Status", CARD2, TEXT);
        setSt.setOnClickListener(v -> {
            db.updateTask(id, String.valueOf(st.getSelectedItem()), result.getText().toString());
            taskDetail(id);
        });
        r3.addView(setSt);
        Button edit = btn("Edit Tugas", CARD2, TEXT);
        edit.setOnClickListener(v -> taskForm(t));
        r3.addView(edit);
        content.addView(r3);

        Button del = btn("Hapus Tugas", RED, BG);
        del.setOnClickListener(v -> confirm("Hapus tugas #" + id + "?",
                "Tugas ini akan dihapus permanen dari perangkat.",
                () -> { db.deleteTask(id); show("Tugas"); }));
        content.addView(del);
    }

    /** Worker terdaftar+aktif lebih dulu, lalu slot berurutan. */
    List<Integer> workerPool(int count) {
        List<Integer> pool = new ArrayList<>();
        for (Db.Account a : db.accounts(null))
            if (a.slot > 1 && a.registered() && "active".equals(a.accountStatus)) pool.add(a.slot);
        for (int i = 2; i <= 50 && pool.size() < count; i++)
            if (!pool.contains(i)) pool.add(i);
        if (pool.size() > count) pool = new ArrayList<>(pool.subList(0, count));
        return pool;
    }

    void bulkForm() {
        titleView.setText("Bulk Dispatch");
        content.removeAllViews();
        Button back = btn("← Kembali", CARD2, TEXT);
        back.setOnClickListener(v -> show("Tugas"));
        content.addView(back);
        content.addView(tv("Satu tugas per baris. Tugas dibagikan round-robin ke worker slot 2–50 (worker terdaftar & aktif diprioritaskan) dan masuk antrean internal saja. Pengiriman eksternal ke Muse: Not Supported.",
                12, AMBER, false));
        EditText lines = input("Tugas 1\nTugas 2\nTugas 3", "", true);
        lines.setMinLines(8);
        EditText workers = input("Jumlah worker yang dipakai (1-49)", "5", false);
        workers.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText maxPer = input("Maks. tugas per worker (0 = tanpa batas)", "0", false);
        maxPer.setInputType(InputType.TYPE_CLASS_NUMBER);
        Spinner prio = spinner(PRIORITIES, "Normal");
        content.addView(tv("Daftar tugas", 12, MUTED, false)); content.addView(lines);
        content.addView(tv("Jumlah worker", 12, MUTED, false)); content.addView(workers);
        content.addView(tv("Maks per worker", 12, MUTED, false)); content.addView(maxPer);
        content.addView(tv("Prioritas", 12, MUTED, false)); content.addView(prio);
        Button go = btn("Bagikan ke Antrean", VIOLET, BG);
        go.setOnClickListener(v -> {
            List<String> titles = new ArrayList<>();
            for (String l : lines.getText().toString().split("\n"))
                if (!l.trim().isEmpty()) titles.add(l.trim());
            if (titles.isEmpty()) { toast("Isi minimal satu tugas"); return; }
            int w, mp;
            try { w = Integer.parseInt(workers.getText().toString().trim()); } catch (Exception e) { w = 5; }
            try { mp = Integer.parseInt(maxPer.getText().toString().trim()); } catch (Exception e) { mp = 0; }
            w = Math.max(1, Math.min(49, w));
            List<Integer> pool = workerPool(w);
            int capacity = mp > 0 ? pool.size() * mp : titles.size();
            int n = Math.min(titles.size(), capacity);
            for (int i = 0; i < n; i++) {
                int slot = pool.get(i % pool.size());
                db.createTask(titles.get(i), "", String.valueOf(prio.getSelectedItem()),
                        "", slot, "Assigned");
            }
            db.log("tugas", "Bulk dispatch: " + n + " tugas ke " + pool.size() + " worker.");
            toast(n + " tugas dibagikan" + (n < titles.size()
                    ? " (" + (titles.size() - n) + " melebihi kapasitas)" : ""));
            show("Tugas");
        });
        content.addView(go);
    }

    // ================= CHAT =================
    void pageChat() {
        content.addView(tv("Team Chat (lokal)", 16, TEXT, true));
        content.addView(tv("Pesan tersimpan di perangkat ini. Sinkronisasi realtime antar-perangkat memerlukan backend.",
                12, AMBER, false));
        List<String> channels = new ArrayList<>();
        channels.add("pengumuman");
        for (int i = 2; i <= 50; i++) channels.add("slot-" + i);
        Spinner ch = spinner(channels.toArray(new String[0]), chatChannel);
        content.addView(tv("Kanal (pengumuman / slot worker)", 12, MUTED, false));
        content.addView(ch);
        Button open = btn("Buka Kanal", CARD2, TEXT);
        open.setOnClickListener(v -> {
            chatChannel = String.valueOf(ch.getSelectedItem());
            show("Chat");
        });
        content.addView(open);

        int unreadBefore = db.unreadCount();
        List<Db.Msg> msgs = db.messages(chatChannel);
        content.addView(tv("Kanal: " + chatChannel + " • Belum dibaca (semua kanal): " + unreadBefore,
                13, TEXT, true));
        if (msgs.isEmpty()) content.addView(tv("Belum ada pesan di kanal ini.", 13, MUTED, false));
        for (Db.Msg m : msgs) {
            LinearLayout c = card();
            c.addView(tv(m.sender + " • " + fmt(m.ts) + (m.read ? "" : " • baru"), 11,
                    "Manager".equals(m.sender) ? VIOLET : ACCENT, true));
            c.addView(tv(m.body, 14, TEXT, false));
            content.addView(c);
        }
        db.markChannelRead(chatChannel);

        Spinner sender = spinner(new String[]{"Manager", "Worker"}, "Manager");
        EditText body = input("Tulis pesan…", "", true);
        content.addView(tv("Kirim sebagai", 12, MUTED, false));
        content.addView(sender);
        content.addView(body);
        Button send = btn("Kirim Pesan", ACCENT, BG);
        send.setOnClickListener(v -> {
            String b = body.getText().toString().trim();
            if (b.isEmpty()) { toast("Pesan kosong"); return; }
            String s = String.valueOf(sender.getSelectedItem());
            if ("Worker".equals(s) && chatChannel.startsWith("slot-"))
                s = "Worker " + chatChannel.substring(5);
            db.sendMessage(chatChannel, s, b);
            show("Chat");
        });
        content.addView(send);
    }

    // ================= LAINNYA =================
    void pageMore() {
        content.addView(tv("Lainnya", 16, TEXT, true));
        Button ai = btn("🤖 Manager AI (di perangkat)", VIOLET, BG);
        ai.setOnClickListener(v -> pageManagerAi());
        content.addView(ai);
        Button log = btn("📜 Log Aktivitas", CARD2, TEXT);
        log.setOnClickListener(v -> pageLogs());
        content.addView(log);
        Button set = btn("⚙ Pengaturan & Tentang", CARD2, TEXT);
        set.setOnClickListener(v -> pageSettings());
        content.addView(set);
    }

    void pageManagerAi() {
        titleView.setText("Manager AI");
        content.removeAllViews();
        Button back = btn("← Kembali", CARD2, TEXT);
        back.setOnClickListener(v -> show("Lainnya"));
        content.addView(back);
        content.addView(tv("Asisten koordinasi di perangkat: memecah pekerjaan besar (satu baris = satu tugas), mengusulkan pembagian berdasarkan beban nyata, dan memberi rekomendasi. Ia tidak menjalankan pekerjaan di Muse eksternal.",
                12, MUTED, false));

        // Ringkasan progres + rekomendasi dari data nyata
        List<Db.Task> tasks = db.tasks(null, null);
        int done = 0, blocked = 0, failed = 0, running = 0;
        for (Db.Task t : tasks) {
            if ("Done".equals(t.status)) done++;
            if ("Blocked".equals(t.status)) blocked++;
            if ("Failed".equals(t.status)) failed++;
            if ("In Progress".equals(t.status)) running++;
        }
        LinearLayout sum = card();
        sum.addView(tv("Progres: " + done + "/" + tasks.size() + " selesai • "
                + running + " berjalan • " + blocked + " terhambat • " + failed + " gagal",
                14, TEXT, true));
        StringBuilder rec = new StringBuilder("Rekomendasi:\n");
        boolean any = false;
        for (Db.Account a : db.accounts(null)) {
            if (a.slot == 1) continue;
            int load = db.openTaskCount(a.slot);
            if (load >= 5) { rec.append("• Slot ").append(a.slot).append(" kelebihan beban (")
                    .append(load).append(" tugas terbuka).\n"); any = true; }
            else if (load == 0 && a.registered() && "active".equals(a.accountStatus)) {
                rec.append("• Slot ").append(a.slot).append(" menganggur, siap menerima tugas.\n");
                any = true;
            }
        }
        if (blocked > 0) { rec.append("• Ada ").append(blocked)
                .append(" tugas terhambat — periksa alasannya di Task Manager.\n"); any = true; }
        if (failed > 0) { rec.append("• Ada ").append(failed)
                .append(" tugas gagal — pertimbangkan penugasan ulang.\n"); any = true; }
        if (!any) rec.append("• Beban seimbang, tidak ada masalah menonjol.");
        sum.addView(tv(rec.toString().trim(), 13, TEXT, false));
        content.addView(sum);

        EditText big = input("Pekerjaan besar, satu tugas per baris…", "", true);
        big.setMinLines(8);
        content.addView(tv("Pekerjaan besar", 12, MUTED, false));
        content.addView(big);
        TextView proposal = tv("", 13, TEXT, false);
        Button analyze = btn("Analisis & Usulkan Pembagian", ACCENT, BG);
        analyze.setOnClickListener(v -> {
            aiProposalTitles.clear(); aiProposalSlots.clear();
            List<String> titles = new ArrayList<>();
            for (String l : big.getText().toString().split("\n"))
                if (!l.trim().isEmpty()) titles.add(l.trim());
            if (titles.isEmpty()) { toast("Isi minimal satu baris tugas"); return; }
            // Pilih worker berbeban paling ringan secara bergilir (greedy).
            List<Integer> pool = workerPool(49);
            int[] load = new int[51];
            for (int s : pool) load[s] = db.openTaskCount(s);
            StringBuilder sb = new StringBuilder("Usulan pembagian:\n");
            for (String t : titles) {
                int best = pool.get(0);
                for (int s : pool) if (load[s] < load[best]) best = s;
                load[best]++;
                aiProposalTitles.add(t);
                aiProposalSlots.add(best);
                sb.append("• Slot ").append(best).append(" ← ").append(t).append('\n');
            }
            proposal.setText(sb.toString().trim());
        });
        content.addView(analyze);
        content.addView(proposal);
        Button create = btn("Buat Tugas Sesuai Usulan", GREEN, BG);
        create.setOnClickListener(v -> {
            if (aiProposalTitles.isEmpty()) { toast("Analisis dulu untuk membuat usulan"); return; }
            confirm("Buat " + aiProposalTitles.size() + " tugas?",
                    "Tugas akan dibuat di antrean internal sesuai usulan Manager AI.",
                    () -> {
                        for (int i = 0; i < aiProposalTitles.size(); i++)
                            db.createTask(aiProposalTitles.get(i),
                                    "Dibuat oleh Manager AI (di perangkat).",
                                    "Normal", "", aiProposalSlots.get(i), "Assigned");
                        db.log("manager-ai", aiProposalTitles.size() + " tugas dibuat dari usulan.");
                        aiProposalTitles.clear(); aiProposalSlots.clear();
                        toast("Tugas dibuat");
                        show("Tugas");
                    });
        });
        content.addView(create);
    }

    void pageLogs() {
        titleView.setText("Log Aktivitas");
        content.removeAllViews();
        Button back = btn("← Kembali", CARD2, TEXT);
        back.setOnClickListener(v -> show("Lainnya"));
        content.addView(back);
        List<Db.LogRow> logs = db.logs(200);
        if (logs.isEmpty()) content.addView(tv("Belum ada log.", 13, MUTED, false));
        for (Db.LogRow r : logs) {
            LinearLayout c = card();
            c.addView(tv("[" + r.type + "] " + r.message, 13, TEXT, false));
            c.addView(tv(fmt(r.ts), 11, MUTED, false));
            content.addView(c);
        }
    }

    void pageSettings() {
        titleView.setText("Pengaturan");
        content.removeAllViews();
        Button back = btn("← Kembali", CARD2, TEXT);
        back.setOnClickListener(v -> show("Lainnya"));
        content.addView(back);

        content.addView(tv("Heartbeat URL", 15, TEXT, true));
        EditText url = input("https://…/muse-heartbeat",
                db.setting("heartbeat_url", Db.DEFAULT_HEARTBEAT_URL), false);
        content.addView(url);
        Button save = btn("Simpan URL", ACCENT, BG);
        save.setOnClickListener(v -> {
            db.putSetting("heartbeat_url", url.getText().toString());
            db.log("sistem", "Heartbeat URL diperbarui.");
            toast("URL disimpan");
        });
        content.addView(save);
        Button check = btn("Periksa Koneksi", CARD2, TEXT);
        check.setOnClickListener(v -> checkConnection(null));
        content.addView(check);

        LinearLayout about = card();
        about.addView(tv("Tentang MuseQ v1.0 (standalone lokal)", 15, TEXT, true));
        about.addView(tv(
                "MuseQ mengelola 1 Manager + 49 Worker di perangkat ini (SQLite). " +
                "Keterbatasan jujur versi ini:\n" +
                "• Login multi-pengguna, RLS, sinkronisasi realtime, dan endpoint heartbeat publik memerlukan backend (mis. Base44/server).\n" +
                "• Integrasi langsung ke Meta Muse: Not Supported sampai ada mekanisme resmi. MuseQ tidak menyimpan kata sandi/OTP/cookie Muse dan tidak memalsukan status login/koneksi.\n" +
                "• Heartbeat bukan bukti login Muse.\n" +
                "• Token konektor hanya disimpan sebagai hash SHA-256.",
                13, TEXT, false));
        content.addView(about);

        Button reset = btn("Reset Semua Data Lokal", RED, BG);
        reset.setOnClickListener(v -> confirm("Reset semua data?",
                "Semua akun, tugas, chat, token, dan log di perangkat ini akan dihapus dan 50 slot dibuat ulang. Tindakan ini tidak dapat dibatalkan.",
                () -> { db.resetAll(); toast("Data direset"); show("Dashboard"); }));
        content.addView(reset);
    }
}

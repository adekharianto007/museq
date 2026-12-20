# MuseQ — APK Android (Standalone Lokal)

MuseQ adalah aplikasi Android native (Java, tanpa AndroidX/Gradle) untuk
mengelola **1 Manager + 49 Worker (50 slot)** akun Muse dari satu command
center gelap. Semua data tersimpan di **SQLite di perangkat** dan bertahan
setelah aplikasi ditutup/dibuka lagi.

- Label: **MuseQ** • Package: `com.adek.museq` • Versi 1.0 (versionCode 1)
- minSdk 24 (Android 7.0) • targetSdk 34 (Android 14)

## Fitur

- **Dashboard** — kartu statistik dari data lokal nyata (total slot, akun
  terdaftar, login terverifikasi, konektor aktif, worker online/offline,
  total/berjalan/selesai/gagal tugas), grid 50 slot berwarna status
  (ketuk untuk detail), aktivitas terakhir.
- **Akun** — cari, tambah/edit worker (nama, email, catatan),
  aktif/nonaktif, kosongkan worker (slot 1 Manager tidak bisa dihapus),
  dialog konfirmasi untuk tindakan destruktif. Tombol **Login Muse**
  membuka situs resmi https://muse.ai di browser.
- **Konektor per slot** — buat token aman (SecureRandom), hanya hash
  SHA-256 yang disimpan, token mentah ditampilkan sekali dengan tombol
  salin, cabut token. Status jujur: Offline / Menunggu Heartbeat /
  Connected (hanya bila heartbeat nyata < 2 menit) / Stale.
  **Periksa Koneksi** melakukan HTTPS GET nyata ke heartbeat URL dan
  melaporkan kode HTTP sebenarnya.
- **Task Manager** — buat/edit/hapus tugas (judul, instruksi, prioritas,
  tenggat, slot tujuan), status Backlog/Assigned/In Progress/Review/
  Done/Blocked/Failed, ringkasan hasil.
- **Bulk Dispatch** — satu tugas per baris, jumlah worker & maks tugas
  per worker, dibagikan round-robin ke slot 2–50 (worker terdaftar &
  aktif diprioritaskan) ke antrean internal.
- **Worker Queue** — filter tugas per slot; mulai, kirim hasil (Review),
  selesai (Done), laporkan terhambat (Blocked).
- **Team Chat lokal** — kanal pengumuman + kanal per worker slot,
  tersimpan di SQLite dengan timestamp dan penghitung belum dibaca.
- **Manager AI (di perangkat)** — memecah pekerjaan besar per baris,
  mengusulkan pembagian menurut beban nyata, membuat tugas setelah
  konfirmasi, ringkasan progres + rekomendasi (kelebihan beban,
  menganggur, terhambat/gagal).
- **Log Aktivitas** dan **Pengaturan** (heartbeat URL, reset semua data
  lokal dengan konfirmasi, tentang/keterbatasan).

## Cara Install

1. Unduh `MuseQ.apk` ke HP Android.
2. Buka file-nya; bila diminta, izinkan **"Install aplikasi tidak
   dikenal / Install unknown apps"** untuk aplikasi Files/browser kamu
   (Pengaturan → Aplikasi → Akses khusus → Install aplikasi tidak dikenal).
3. Ketuk **Install**, lalu buka MuseQ.

APK ditandatangani dengan keystore debug/self-signed, jadi Android akan
menampilkan peringatan sumber tidak dikenal — itu normal untuk APK di
luar Play Store.

## Keterbatasan (jujur)

- Ini aplikasi **standalone lokal v1**: login multi-pengguna, RLS,
  sinkronisasi realtime antar-perangkat, dan endpoint heartbeat publik
  memerlukan backend (mis. Base44/server). APK mandiri tidak punya
  server publik, jadi penerima heartbeat belum ada di dalam APK.
- **Integrasi langsung ke Meta Muse: Not Supported** sampai ada
  mekanisme resmi. MuseQ tidak meminta/menyimpan kata sandi, OTP, atau
  cookie Muse, tidak memalsukan status login/koneksi, dan heartbeat
  **bukan** bukti login Muse. Status login default selalu
  "Belum Terverifikasi".
- Pengiriman tugas eksternal ke Muse tidak dilakukan; tugas hanya masuk
  antrean internal MuseQ.

## Cara Build

Butuh JDK 17 dan Android SDK (platform android-34, build-tools 34.0.0):

```bash
export JAVA_HOME=/path/ke/jdk-17
export ANDROID_HOME=/path/ke/android-sdk
./build.sh
# hasil: ./MuseQ.apk
```

`build.sh` memakai aapt2 + javac + d8 + zipalign + apksigner (tanpa
Gradle) dan membuat `debug.keystore` bila belum ada. Keystore dan hasil
build sudah masuk `.gitignore` — jangan commit keystore/rahasia.

### Build via GitHub Actions

Repo ini siap di-push ke GitHub. Workflow
`.github/workflows/build-apk.yml` berjalan saat push ke `main` atau
manual (**Actions → Build MuseQ APK → Run workflow**), memakai JDK 17
dan Android SDK runner, menjalankan `./build.sh`, memverifikasi tanda
tangan, lalu mengunggah `MuseQ.apk` sebagai artifact yang bisa diunduh
dari halaman run tersebut.

## Struktur Repo

```
museq-apk/
├── .github/workflows/build-apk.yml
├── .gitignore
├── README.md
├── build.sh
└── app/src/main/
    ├── AndroidManifest.xml
    ├── java/com/adek/museq/
    │   ├── MainActivity.java   # seluruh UI (programmatic, dark)
    │   └── Db.java             # SQLite: akun, tugas, chat, log, settings
    └── res/
        ├── mipmap-*/ic_launcher.png
        └── values/strings.xml
```

# PotaTube

Aplikasi Android (`com.potatube.app`), Kotlin + Jetpack Compose. Gaya UI diambil dari DynaLock.

## Status
Kode lengkap untuk semua fitur sudah ditulis. **Belum pernah dikompilasi atau diuji di perangkat** (lingkungan penulisan tidak punya Android SDK). Jika build GitHub Actions gagal, kirim potongan log yang berisi baris `e:` atau `* What went wrong`.

## Struktur
```
.github/workflows/build.yml   build APK di GitHub Actions
firestore.rules               aturan keamanan database
app/build.gradle.kts          dependensi
app/debug.keystore            kunci debug tetap (jangan dipakai untuk rilis publik)
app/src/main/java/com/potatube/app/
  PotaApp.kt, MainActivity.kt      inisialisasi, PiP, layar penuh
  data/Youtube.kt                  NewPipeExtractor: beranda, cari, channel, komentar, Shorts
  data/Cloud.kt                    Firebase: akun, subscribe, like, simpan, chat
  player/PlayerHub.kt              ExoPlayer, resolusi, sumber stream
  player/PlaybackService.kt        background play + notifikasi media
  ui/Theme.kt, Liquid.kt           warna DynaLock, kaca, pil pegas, slider, circle reveal
  ui/Common.kt                     kartu, tombol, kolom input
  ui/AppRoot.kt                    navigasi, top bar, nav bar 3 tab
  ui/HomeScreen.kt                 beranda, pencarian, channel
  ui/PlayerScreen.kt               pemutar kustom, komentar, kirim ke chat
  ui/ShortsScreen.kt               Shorts vertikal
  ui/UserScreen.kt, ChatScreen.kt  daftar/login, profil, global chat, DM
```

## Build APK di GitHub
Cara paling mudah dari HP:
1. Buat repositori baru, lalu unggah `PotaTube.zip` apa adanya (Add file → Upload files).
2. Add file → Create new file, beri nama `.github/workflows/build.yml`, tempel isi file itu dari dalam ZIP, lalu Commit.
3. Buka tab **Actions** → *Build APK* → tunggu hijau → unduh artifact **PotaTube-APK**.

Bisa juga mengunggah isi ZIP yang sudah diekstrak (isinya harus berada di akar repo).

## Memasang google-services.json (wajib untuk akun dan chat)
Tanpa file ini APK tetap jadi dan video bisa ditonton, tetapi login, subscribe, like, simpan, dan chat nonaktif.

1. Buka console.firebase.google.com → Add project.
2. Tambah aplikasi **Android** dengan package name `com.potatube.app`, lalu unduh `google-services.json`.
3. Authentication → Sign-in method → **Email/Password** → Enable. Username disimpan sebagai `username@potatube.example.com`.
4. Firestore Database → Create database → tab **Rules** → tempel isi `firestore.rules` → **Publish**.
5. Masukkan file dengan salah satu cara:
   - (disarankan) GitHub repo → Settings → Secrets and variables → Actions → New repository secret, nama `GOOGLE_SERVICES_JSON`, isi = seluruh teks file; atau
   - unggah file ke `app/google-services.json` (atau ke akar repo).
6. Actions → *Build APK* → **Run workflow**, lalu pasang APK baru.

## Catatan
- Ekstraktor YouTube bisa rusak saat YouTube berubah. Naikkan versi `NewPipeExtractor` di `app/build.gradle.kts` ke rilis terbaru.
- Resolusi di atas 360p memutar video dan audio terpisah yang digabung; jika gagal, aplikasi otomatis turun ke stream gabungan.
- "Populer" dan Shorts dibentuk dari hasil pencarian, bukan feed resmi YouTube.
- APK ini untuk pemakaian pribadi. NewPipeExtractor berlisensi GPL-3.0, dan memutar YouTube di luar aplikasi resmi bertentangan dengan ketentuan YouTube (tidak layak Play Store).

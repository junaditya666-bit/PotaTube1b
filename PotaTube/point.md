# point.md: catatan lanjutan PotaTube (29 Des 2026)

## Status
**Kode sedang ditulis.** Selesai: Gradle, workflow, manifest, resource, rules, App, PlaybackService, Yt, Playback, Cloud. Belum: Ui, NavBar, MainActivity, Home, Player, Shorts, User, Chat, PROGRESS.md. Jika terputus: di akun lain unggah point.md + PotaTube.zip, lalu tulis "Lanjutkan proyek PotaTube sesuai point.md, kemas jadi 1 ZIP."

## Permintaan
- App Android **PotaTube** (`com.potatube.app`), Kotlin + Compose, 1 ZIP + `.github/workflows/build.yml` (APK dibuild GitHub Actions).
- Hemat token: jangan baca LibreTube; `junaditya666-bit/DynaLock-app_2` hanya rujukan gaya (sudah dirangkum di bawah).
- NewPipeExtractor (tanpa API key, tanpa WebView, tanpa iklan); Media3 UI kustom: play/pause, seekbar, resolusi, background play, PiP otomatis.
- Nav bar liquid glass melayang (Beranda, Shorts, Pengguna): blur Android 12+, fallback semi-transparan, border 1dp; pil membesar saat ditahan, melar + getar saat digeser, memantul saat dilepas.
- Firebase Auth + Firestore: username + password (unik), subscribe/like/simpan di server; Beranda acak dari langganan (atau populer).
- Shorts vertikal autoplay + loop: Subscribe, Like, Komentar (bottom sheet), Simpan, Share.
- Tombol chat di Top App Bar: Global Chat + DM (cari username); "Kirim ke Chat" di pemutar.
- PROGRESS.md (struktur + pasang google-services.json).

## Gaya DynaLock
- Terang: bg #f8fafd, card #fff, teks #1f1f1f, primary #0b57d0, tonal #d3e3fd. Gelap: #131314, #1e1f20, #e3e3e3, #a8c7fa, #004a77.
- Pendar radial biru #6c8cff (kiri atas), pink #ff7aa8 (kanan tengah); judul 32sp ExtraBold; kartu 24dp, sub 18dp.
- Tombol kaca: gradien putih + rim terang; ditekan membesar dan tertarik ke jari.
- Pegas: posisi k=380 (damping 0,77), membesar k=900; stretch dari kecepatan; circle reveal bezier(0,0,.58,1); slider 6dp knob pil.

## Versi (sudah dicek)
AGP 8.13.2, Gradle 8.14.3, Kotlin 2.3.21, compileSdk 36 / target 35 / min 26, Media3 1.8.0, NewPipeExtractor v0.27.1 (terbaru; wajib Java 17 + `desugar_jdk_libs_nio`), Firebase BoM 35.3.0 + google-services 4.6.0 (firebase-firestore: exclude truth, junit, mockito, jackson-databind).

## Keputusan teknis
- Satu ExoPlayer di `App`, dipakai `PlaybackService` (MediaSessionService); Shorts punya pemutar sendiri.
- Resolusi: video-only + audio digabung (`MergingMediaSource` + `YoutubeProgressiveDashManifestCreator`).
- Username dipetakan ke `username@potatube.app`; koleksi `usernames`, `users/{uid}/{subs,likes,saved}`, `global`, `dms/{room}/messages`, `comments/{video}/items`.
- google-services diterapkan hanya jika `google-services.json` ada (build tetap jalan tanpanya).
- "Populer" memakai pencarian, karena halaman Trending YouTube sudah tidak ada.

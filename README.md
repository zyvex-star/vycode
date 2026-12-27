# Vycode

Editor kode untuk Android dengan terminal dan asisten AI, dibuat oleh **Zyvex Dev** dengan Kotlin dan Jetpack Compose.

**[Website](https://zyvex-star.github.io/vycode/)** · **[Unduh APK](https://github.com/zyvex-star/vycode/releases/latest/download/VycodeStudio.apk)** · **[Semua rilis](https://github.com/zyvex-star/vycode/releases)**

<p>
  <img src="docs/beranda.webp" width="240" alt="Daftar file proyek">
  <img src="docs/terminal.webp" width="240" alt="Terminal Vycode">
</p>

## Fitur

| Bagian | Isi |
|---|---|
| Editor | Mesin Ace, banyak tab, saran kode, penanda error, `!` lalu Enter untuk kerangka HTML |
| File | Pohon folder, folder HP, ganti nama, salin, pindah, impor dan ekspor ZIP |
| Terminal | Alpine Linux lewat proot, Node.js, npm, `Ctrl+C` |
| Run dan Preview | Jalankan file aktif, lihat HTML atau server `localhost` |
| Git | Init, clone, status, pull, commit, push |
| AI | Cakra dengan banyak provider, tombol Fix AI, riwayat chat. Karsa masih dalam perbaikan |
| Pengaturan | Tema, warna aksen, opsi editor dan terminal, pemasangan bahasa |

## Pemasangan

1. Unduh `VycodeStudio.apk`.
2. Buka filenya dan izinkan pemasangan dari sumber tersebut.
3. Ketuk **Instal**. Play Protect bisa memberi peringatan karena APK dipasang di luar Play Store.

**Syarat:** Android 7.0 ke atas. Terminal dan AI butuh HP arm64, serta internet saat penyiapan pertama.

## Terminal

| Perintah | Fungsi |
|---|---|
| `vyd i <paket>` | Pasang paket |
| `vyd rm <paket>` | Hapus paket |
| `vyd s <nama>` | Cari paket |
| `vyd up` | Perbarui semua paket |
| `vyd ls` | Daftar paket terpasang |

Folder proyek adalah folder awal terminal. Folder HP ada di `/root/hp`.

## Memakai AI

Buka **Pengaturan > Asisten AI**, pilih provider, isi API key dan model, lalu buka tab **AI**. Cakra meminta izin sebelum menulis file atau menjalankan perintah. API key disimpan terenkripsi dengan Android Keystore.

## Build

GitHub Actions membuat APK dan rilis setiap ada push ke `main`. Build lokal (JDK 17, Android SDK 35, Gradle 8.9):

```bash
gradle assembleDebug
```

Nomor versi ada di `app/build.gradle.kts`. Popup di dalam aplikasi diatur lewat `pengumuman.json`.

## Struktur

```
app/src/main/java/com/zyvex/vycode/   kode Kotlin
app/src/main/assets/                  editor, terminal, logo, agen Cakra
docs/                                 website (GitHub Pages)
.github/workflows/build.yml           build dan rilis
```

## Catatan

- APK saat ini adalah build **debug**, dan kunci tanda tangannya ada di repo publik. Cocok untuk uji coba, belum untuk distribusi resmi.
- Terminal memakai `targetSdk 28`, jadi aplikasi belum bisa masuk Play Store.

## Komponen pihak ketiga

[Ace](https://ace.c9.io), [xterm.js](https://xtermjs.org), [Devicon](https://devicon.dev), [proot](https://github.com/green-green-avk/build-proot-android), dan [Alpine Linux](https://alpinelinux.org), masing-masing dengan lisensinya sendiri.

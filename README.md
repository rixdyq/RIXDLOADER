# RIXDLOADER

Pengunduh video dan audio untuk Android, memakai yt-dlp dan FFmpeg. Dibangun sepenuhnya di Termux.

## Fitur
- Unduh foto publik (satu gambar per link)
- Video sesuai resolusi yang disediakan sumber, diutamakan MP4
- Audio: Asli, M4A, atau MP3
- Album/EP atau playlist diunduh berurutan ke subfolder sendiri
- Perkiraan ukuran (jika sumber menyediakan datanya)
- Riwayat dengan sampul: buka, bagikan, hapus
- Antrean dengan notifikasi progres dan tombol batal
- 9 tema warna, folder video dan musik terpisah (SAF)

## Requirements
| Komponen | Versi |
|---|---|
| HP | Android 8.0+, arm64 |
| JDK | 17 atau 21 |
| Gradle | 8.13 |
| Android SDK Platform | 34 atau lebih baru |
| Android Build Tools | misalnya 35.0.0 |
| aapt2 | dari paket Termux |

Diambil otomatis oleh Gradle: Android Gradle Plugin 8.11.0, Kotlin 2.1.20, youtubedl-android 0.18.1.

## Persiapan
Lewati bagian yang sudah Anda punya.

### 1. Paket Termux
    pkg install openjdk-21 aapt2 git curl unzip
    termux-setup-storage

### 2. Gradle 8.13
    cd ~
    curl -LO https://services.gradle.org/distributions/gradle-8.13-bin.zip
    unzip gradle-8.13-bin.zip
    export PATH="$HOME/gradle-8.13/bin:$PATH"

### 3. Android SDK
Unduh "Command line tools only" (Linux) dari https://developer.android.com/studio dan ekstrak sehingga ada `~/android-sdk/cmdline-tools/latest/bin/sdkmanager`. Lalu:

    export ANDROID_HOME="$HOME/android-sdk"
    $ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager "platforms;android-34" "build-tools;35.0.0"

Agar `export` tersimpan untuk sesi berikutnya, tambahkan baris tersebut ke `~/.bashrc`.

## Build
    git clone https://github.com/rixdyq/RIXDLOADER.git
    cd RIXDLOADER
    bash check-env.sh
    bash build.sh

Hasil: `app/build/outputs/apk/release/app-release.apk`

Salin ke Download:

    cp app/build/outputs/apk/release/app-release.apk /sdcard/Download/RIXDLOADER.apk

Script lain: `bash clean.sh` dan `bash rebuild.sh`.

Proyek harus berada di home Termux, bukan di `/sdcard`.

## Masalah umum
- `[GAGAL] Gradle`: tambahkan folder `bin` Gradle 8.13 ke `PATH`.
- `[GAGAL] Android SDK`: set `ANDROID_HOME` atau isi `sdk.dir` di `local.properties`.
- Error aapt2 saat memuat `android.jar`: `COMPILE_SDK=34 bash build.sh`
- Unduhan gagal: buka Settings, tekan "Perbarui yt-dlp".

## Cara pakai
1. Perbarui yt-dlp di Settings dan pilih folder.
2. Tempel link, tekan "Cek media".
3. Pilih kualitas.

## Keterbatasan
- Spotify dan konten ber-DRM tidak didukung.
- Dukungan situs bergantung pada yt-dlp dan bisa berubah.
- APK ditandatangani dengan kunci debug.

## Penggunaan dan lisensi
Unduh hanya konten milik Anda atau yang diizinkan. Banyak platform melarang unduhan tanpa izin.
Lisensi: GPL-3.0 (mengikuti youtubedl-android).
## Screenshot
<img src="screenshots/1.jpg" width="220">
<img src="screenshots/2.jpg" width="220">
<img src="screenshots/3.jpg" width="220">

## Note!
Kalau misalkan terjadi error pada saat pengunduhan, pergi ke settings
lalu update yt-dlp nya

# ZER0

Pembersih cache Android dengan Kotlin dan Jetpack Compose. Android 10+, JDK 17, SDK 35, Gradle 8.11.1.

## Unduhan
[APK v0.2.0](https://github.com/yohandeku32/ZER0/releases/download/v0.2.0/ZER0-v0.2.0.apk)

Rilis awal ini memakai kunci sementara dari runner. Jika tanda tangan berbeda, copot versi sebelumnya terlebih dahulu. Untuk penandatanganan berkelanjutan, atur secret ZERO_KEYSTORE_BASE64 (PKCS12, alias zero) dan ZERO_STORE_PASSWORD sebelum rilis berikutnya.

## Membangun
Jalankan `./gradlew :app:assembleDebug` dari akar proyek. APK ada di app/build/outputs/apk/debug/.

## Penggunaan
Saat pertama dibuka, pilih Non-root atau Root. Ubah pilihan lewat Pengaturan → Mode. Berikan akses penggunaan untuk membaca statistik cache aplikasi yang terlihat di launcher pada profil aktif. ZER0 melewati UID bersama dan aplikasinya sendiri. Pada Non-root, ketuk baris untuk membuka Info aplikasi lalu pilih Penyimpanan & cache → Hapus cache. Pada Root, ketuk baris untuk memilih atau membatalkan. Tahan baris untuk membuka info aplikasi dan membersihkan cache secara manual. Gunakan roda gigi untuk pindai ulang atau memilih semua.

Pembersihan massal memerlukan izin root dan dukungan perintah cache-only dari Android. Tanpa keduanya gunakan info aplikasi. ZER0 tidak menyertakan perintah penghapusan data penuh. Angka saat membersihkan menunjukkan sisa antrean berdasarkan estimasi awal, bukan ruang yang dijamin kembali. Pindai ulang untuk memperbarui statistik.

## Uji perangkat
- Tolak akses penggunaan lalu berikan kembali. Pastikan daftar dimuat setelah kembali.
- Ubah pilihan, urutkan, gulir turun dan kembali. Periksa total dan tombol tetap.
- Batalkan konfirmasi dan tolak root. Pastikan tidak ada aplikasi yang dibersihkan.
- Pada perangkat uji pilih satu aplikasi berisi cache, konfirmasi dan periksa data utama tetap ada. Periksa juga hasil saat perintah tidak tersedia.

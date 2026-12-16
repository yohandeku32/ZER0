# ZER0

Pembersih cache Android dengan Kotlin dan Jetpack Compose. Android 10+, JDK 17, SDK 35, Gradle 8.11.1.

## Unduhan
[APK v0.5.0](https://github.com/yohandeku32/ZER0/releases/download/v0.5.0/ZER0-v0.5.0.apk)

Rilis awal ini memakai kunci sementara dari runner. Jika tanda tangan berbeda, copot versi sebelumnya terlebih dahulu. Untuk penandatanganan berkelanjutan, atur secret ZERO_KEYSTORE_BASE64 (PKCS12, alias zero) dan ZERO_STORE_PASSWORD sebelum rilis berikutnya.

## Membangun
Jalankan `./gradlew :app:assembleDebug` dari akar proyek. APK ada di app/build/outputs/apk/debug/.

## Penggunaan
Saat pertama dibuka, pilih Non-root atau Root. Ubah pilihan lewat Pengaturan → Mode. Berikan akses penggunaan untuk membaca statistik cache aplikasi yang terlihat di launcher pada profil aktif. ZER0 melewati UID bersama dan aplikasinya sendiri. Pada Non-root, ketuk baris untuk membuka Info aplikasi lalu pilih Penyimpanan & cache → Hapus cache. Pada Root, ketuk baris untuk memilih atau membatalkan. Tahan baris untuk membuka info aplikasi dan membersihkan cache secara manual. Gunakan Scan ulang untuk menyegarkan seluruh dashboard.

Pembersihan massal memerlukan izin root dan dukungan perintah cache-only dari Android. Tanpa keduanya gunakan info aplikasi. ZER0 tidak menyertakan perintah penghapusan data penuh. Ukuran cache pilihan diukur sebelum dan setelah pembersihan. Jika perintah berhasil tetapi masih ada cache, pembersihan diulang maksimal dua kali. Hasil pengukuran tidak lengkap dikecualikan dari total laporan. Jika pembacaan akhir gagal, ukuran sebelumnya tetap ditampilkan di dashboard.

## Uji perangkat
- Tolak akses penggunaan lalu berikan kembali. Pastikan daftar dimuat setelah kembali.
- Ubah pilihan, urutkan, gulir turun dan kembali. Periksa total dan tombol tetap.
- Batalkan konfirmasi dan tolak root. Pastikan tidak ada aplikasi yang dibersihkan.
- Pada perangkat uji pilih satu aplikasi berisi cache, konfirmasi dan periksa data utama tetap ada. Periksa juga hasil saat perintah tidak tersedia.

## Berkas
Ketuk kartu File sementara, Sampah atau Folder kosong untuk memberi akses berkas dan membuka detailnya. Kartu Cache aplikasi menampilkan daftar aplikasi. Tombol Scan ulang di dalam lingkaran memeriksa cache dan berkas sesuai izin. Total mencakup semua kandidat, sedangkan tombol bawah menunjukkan tindakan untuk pilihan saat ini. Fitur opsional ini memerlukan akses penyimpanan bersama utama (Android 11+ memakai akses semua file). Berfungsi tanpa izin penggunaan aplikasi dan tanpa root. Tidak memindai kartu SD tambahan, Android, direktori privat atau direktori tersembunyi biasa. Deteksi sampah memakai pola nama seperti .Trash, .recyclebin dan .trashed-<angka>-*. Tidak semua tempat sampah galeri dapat diakses. Temp dibatasi pada .tmp dan .temp yang tidak berubah minimal 7 hari. Ini perkiraan, bukan bukti file sudah tidak diperlukan.

Semua kategori awalnya tidak dipilih. Periksa jalur, ukuran dan tanggal. Penghapusan permanen memeriksa ulang metadata dan tidak menghapus folder secara rekursif. Pindai ulang setelah pembersihan untuk menemukan folder yang baru kosong.

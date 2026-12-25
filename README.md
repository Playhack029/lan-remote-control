# LAN Remote Control // Local Override v3

> *No cloud. No trace. Just raw TCP packets dominating your local subnet.*

Utilitas kendali jarak jauh berbasis Android (Kotlin) untuk mengambil alih navigasi, menangkap visual layar, mengeksekusi perintah sistem, dan memantau telemetri *node* target dalam satu jaringan Wi-Fi lokal melalui **TCP Socket** dan **AccessibilityService**.

## [!] Active Modules (Capabilities)
* **Ghost Input & Hijack Navigation:** Injeksi kontrol tombol sistem (*Back, Home, Recents*) dan manipulasi koordinat layar (`TAP:x,y`, `SWIPE:x1,y1,x2,y2`) secara *real-time*.
* **Visual Intercept (`SCREENSHOT`):** Jepret tampilan layar *node* target tanpa jejak berlebih, kompres ke *Base64 JPEG*, lalu tampilkan langsung di konsol pengontrol (*Android 11+*).
* **Payload Execution:** Paksa *node* target meluncurkan aplikasi spesifik (`OPEN:<package>`) atau suntikkan string langsung ke clipboard (`CLIP:<teks>`).
* **Live Telemetry Recon:** Tarik data vital perangkat target—persentase baterai, suhu perangkat, hingga sisa kapasitas penyimpanan (`STATUS`).
* **Acoustic Ping:** Picu sinyal alarm/dering darurat pada perangkat target untuk melacak posisi fisik *node* (`RING`).

## [>] Deployment
1. **Link Subnet:** Pastikan kedua perangkat terkoneksi pada satu jaringan Wi-Fi atau *hotspot* yang sama.
2. **Target Node:** Aktifkan *AccessibilityService*, jalankan **Server Target (Port 8888)**, lalu kunci alamat IP lokalnya.
3. **Controller Node:** Masukkan IP target, tembakkan *payload* perintah, dan ambil alih kendali penuh.

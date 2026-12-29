[🇬🇧 English](README.md) | [🇹🇷 Türkçe](README.tr.md)

# AirMouse (Wear OS)

![Sürüm](https://img.shields.io/badge/s%C3%BCr%C3%BCm-v1.7.4-00D2FF)
![Platform](https://img.shields.io/badge/platform-Wear%20OS%203%2B-brightgreen)
![Min SDK](https://img.shields.io/badge/minSdk-30-blue)
![Target SDK](https://img.shields.io/badge/targetSdk-36-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-purple)

**AirMouse**, akıllı saatinizi herhangi bir USB alıcıya veya hedef cihazda çalışan ek sunucu yazılımına ihtiyaç duymadan, doğrudan Android'in yerleşik `BluetoothHidDevice` API'sini kullanarak donanımsal bir **Bluetooth HID Fare, Klavye, Medya ve Kısayol Kumandası**na dönüştüren bağımsız bir Wear OS uygulamasıdır.

### `v1.7.4` Yenilikleri
- **100Hz Düşük Gecikmeli İmleç:** `GyroSensorThread` üzerinde 100Hz (`maxReportLatencyUs = 0`) örnekleme, adaptif EMA filtresi (`0.35 → 0.85`) ve `6ms` sıfır-jitter HID rapor gönderimi.
- **2x / 3x Çimdik Tıklama:** İzole `PinchSensorThread` (`2x Çimdik → Sol Tık`, `3x Çimdik → Sağ Tık`, `320ms` ritim penceresi ve `320ms` mikro-titreme sönümleme).
- **Avuç Yukarı (Palm-Up) Sürükle-Bırak:** Avucunu yukarı çevirerek (`TYPE_GRAVITY`) sol tuşu basılı tutup pencere/dosya sürükleme (otomatik eksen çevrimiyle); elini normale çevirince bırakma.
- **Canlı Klavye (TR-Q / EN):** Wear OS klavyesinden yazılan her harfin, sınırsız Backspace ve Enter tuşlarının anlık Bluetooth HID ile PC'ye aktarımı.
- **WowMouse Tarzı Canlı Dış Halkalı GUI:** Bağlıyken yeşil, tıkta cyan, sürüklerken turuncu parlayan dış halka, canlı sol/sağ tık gösteren merkez fare ikonu ve tek dokunuşla klasik tuşlar modu.
- **Nova Watch Hub Köprüsü:** İmza korumalı `HubBridgeReceiver` ile telefondan canlı DPI, çimdik hassasiyeti, Now Bar ve kısayol düzenleme.

---

## ✨ Özellikler

- **Kompozit Bluetooth HID Profili**: Tek bir Bluetooth bağlantısı üzerinden kendini aynı anda 5 tuşlu fare, standart klavye ve medya (Consumer Control) kumandası olarak tanıtır.
- **Jiroskop ile Hava Faresi (Air Mouse)**: Saatin jiroskop sensörünü arka plan iş parçacığında ~60 Hz hızında okur; EMA (Exponential Moving Average) yumuşatma ve ölü bölge (dead-zone) filtresiyle (saniyede ~83 Hz'e kadar HID raporu) pürüzsüz imleç kontrolü sağlar.
- **Ekran Üstü Fare Kontrolleri ve El Hareketleri**:
  - Dokunsal ve görsel geri bildirimli **Sol Tık**, **Sağ Tık**, **Çift Tık (`2x`)**, **Geri** ve **İleri** butonları.
  - Opsiyonel **Universal Gestures** tuş yakalama desteği (Tek Sıkıştırma → Sol Tık, Çift Sıkıştırma → Sağ Tık, Yumruk → Geri, Çift Yumruk → İleri).
  - Fare ekranı üzerinden veya Ayarlar'dan anlık değiştirilebilen **DPI hassasiyeti** (`5`–`50`).
- **Döner Çerçeve / Kadran (Rotary) ile Kaydırma**: Saatin döner çerçevesi veya tepe tuşu ile fare tekerleği kaydırması (Scroll); ayarlanabilir kaydırma hızı ve **Ters Kaydırma** seçeneği.
- **Uzun Basma ile Masaüstünü Göster**: Fare ekranında herhangi bir yere uzun basıldığında hedef cihaza `Super+D` (`Win+D`) kısayolunu gönderir.
- **3 Sayfalık Kısayollar, Uygulama Başlatıcı ve Medya Kumandası**:
  - **Kısayollar (`3-5-3` ızgara)**: 11 adet özelleştirilebilir kısayol yuvası (değiştirici + tuş kombinasyonları, medya tuşları veya şifre/metin makroları — düzenlemek için ilgili tuşa uzun basın).
  - **Uygulamalar (`3-3` ızgara)**: 6 adet özelleştirilebilir uygulama başlatma makrosu (`Super` → uygulama adını yaz → `Enter`).
  - **Medya & Sunum**: Ses Kıs/Aç, Oynat/Duraklat, Önceki/Sonraki parça ve Sunum Slayt İleri (`Sağ Ok`) kontrolleri.
- **Wear OS Tile ve Now Bar (Ongoing Activity)**:
  - Saat kadranı yanındaki döngüden uygulamayı tek dokunuşla başlatmak için **Wear OS Tile** (`AirMouseTileService`).
  - Canlı bağlantı durumunu gösteren kalıcı **Ongoing Activity / Now Bar** bildirimi (`HidService`) ve Ana Ekran'dan aç/kapat anahtarı.
- **Ergonomi ve Hızlı Kullanım**: **Solak Modu** ve son bağlanılan cihaza tek dokunuşla bağlanan **Hızlı Bağlan** özelliği.

---

## 📋 Gereksinimler

### Akıllı Saat
- **Wear OS 3.0 veya üzeri** (Android API 30+)
- Dahili **Jiroskop** sensörü (`android.hardware.sensor.gyroscope`)
- **Bluetooth HID Device** profilini destekleyen Bluetooth donanımı

### Hedef Cihaz
- Standart Bluetooth HID fare ve klavye destekleyen tüm cihazlar: **Windows**, **Linux**, **macOS** veya **Android**

### Derleme Ortamı (Kaynak Koddan)
- **JDK 17**
- **Android SDK** (`compileSdk = 36`, `minSdk = 30`, `targetSdk = 36`)
- **Gradle Wrapper** (projeye dahildir: Gradle `9.7.1`, Android Gradle Plugin `9.3.0`)

---

## 🛠️ 0'dan Derleme ve Kurulum

### 1. Depoyu Klonlayın
```bash
git clone <repository-url>
cd airmouse
```

### 2. Release APK Derleyin
Release yapılandırması doğrudan derlenebilecek şekilde hazırdır; Gradle Wrapper ile APK oluşturabilirsiniz:
```bash
./gradlew assembleRelease
```
Oluşturulan APK dosyası şu konumda yer alır:
```text
app/build/outputs/apk/release/app-release.apk
```

### 3. Saatte Geliştirici Seçeneklerini ve Kablosuz Hata Ayıklamayı Açın
1. Saatinizde **Ayarlar > Saat hakkında > Yazılım bilgisi** menüsüne gidin.
2. **Yazılım sürümü** (Yapı numarası) alanına art arda 7 kez dokunarak **Geliştirici seçenekleri**'ni açın.
3. **Ayarlar > Geliştirici seçenekleri** menüsüne girin.
4. **ADB hata ayıklama** ve **Kablosuz hata ayıklama** seçeneklerini etkinleştirin.

### 4. ADB ile Saate Bağlanın ve Yükleyin
Kablosuz hata ayıklama ekranındaki IP ve port bilgilerini kullanarak saate bağlanın:
```bash
# İlk kez eşleştirme (daha önce eşleştirilmediyse)
adb pair <SAAT_IP>:<ESLESTIRME_PORTU>

# Saate bağlan
adb connect <SAAT_IP>:<PORT>

# APK'yı yükle
adb install -r app/build/outputs/apk/release/app-release.apk
```

---

## 🔗 Bluetooth Eşleştirme ve İzinler

### Çalışma Zamanı İzinleri
AirMouse ilk açılışta Bluetooth HID cihazı olarak çalışabilmek ve Now Bar bildirimini gösterebilmek için şu izinleri ister:
- **Yakındaki Cihazlar** (`BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_SCAN` — Android 12+)
- **Bildirimler** (`POST_NOTIFICATIONS` — Android 13+, Now Bar / ön plan servisi için)
- **Yüksek Örnekleme Hızlı Sensörler** (`HIGH_SAMPLING_RATE_SENSORS` — ~60 Hz jiroskop okuması için manifestte tanımlıdır)

### Eşleştirme ve Bağlantı Adımları
1. Saatinizde **AirMouse** uygulamasını açın ve istenen tüm izinleri onaylayın.
2. Hedef bilgisayar veya tabletinizin **Bluetooth Ayarları**'na girip yeni cihaz aratın.
3. Listeden saatinizi seçerek Bluetooth eşleştirmesini tamamlayın.
4. Saatte **Cihaz Seçimi** (veya daha önce bağlandıysanız **Hızlı Bağlan**) üzerinden hedef cihazı seçin.
5. Üstteki durum göstergesi yeşile (**Bağlı**) döndüğünde bileğinizi hareket ettirerek imleci kontrol etmeye başlayabilirsiniz.

> **İpucu:** Saatinizin Erişilebilirlik ayarlarında sistem düzeyinde **Universal Gestures** (Evrensel Hareketler) açıksa ve tıklamalarla çakışıyorsa, çakışmayı önlemek için sistem hareketlerini kapatın veya yapılandırın.

---

## 🗂️ Proje Yapısı

```text
app/src/main/java/com/airmouse/
├── AirMouseApp.kt               # Compose arayüzü (Ana Sayfa, Cihaz Seçimi, Fare, Kısayollar, Ayarlar, Kılavuz)
├── MainActivity.kt              # İzin akışı, servis bağlama, KeyEvent yakalama
├── SettingsManager.kt           # SharedPreferences ve StateFlow ayar yönetimi
├── gesture/
│   ├── CustomShortcut.kt        # Kısayol ve makro veri modeli + JSON serileştirme
│   └── GestureHandler.kt        # Tıklama, kaydırma, kısayol ve Universal Gestures eşlemesi
├── hid/
│   ├── HidDescriptors.kt        # Kompozit HID rapor tanımlayıcısı (Fare + Klavye + Medya)
│   ├── HidManager.kt            # BluetoothHidDevice kaydı ve bağlantı yaşam döngüsü
│   └── HidReportSender.kt       # Thread-safe HID rapor ve makro gönderici
├── sensor/
│   └── GyroscopeManager.kt      # ~60 Hz arka plan jiroskop örneklemesi ve EMA yumuşatma
├── service/
│   └── HidService.kt            # Ön plan servisi ve Wear OS Ongoing Activity (Now Bar)
└── tile/
    └── AirMouseTileService.kt   # Saat kadranından hızlı başlatma için Wear OS Tile
```

---

## 📦 Sürüm

- **Güncel Sürüm**: `v1.1.1` (`versionCode = 3`, `versionName = "1.1.1"`)

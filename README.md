<div align="center">

# 🗺️ LMapRegen

**Seçili alanları `.schem` olarak kaydeden, kontrollü ve kesintisiz şekilde yenileyen Paper harita regenerasyon eklentisi.**

[![Paper](https://img.shields.io/badge/Paper-1.21.x-00B4D8?style=for-the-badge&logo=minecraft&logoColor=white)](https://papermc.io)
[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://adoptium.net)
[![Gradle](https://img.shields.io/badge/Gradle-Kotlin%20DSL-02303A?style=for-the-badge&logo=gradle&logoColor=white)](https://gradle.org)
[![Version](https://img.shields.io/badge/version-1.0.0-2ea44f?style=for-the-badge)](build.gradle.kts)

</div>

---

## 📖 İçindekiler

- [Genel Bakış](#-genel-bakış)
- [Özellikler](#-özellikler)
- [Gereksinimler](#-gereksinimler)
- [Kurulum](#-kurulum)
- [Hızlı Başlangıç](#-hızlı-başlangıç)
- [Komutlar](#-komutlar)
- [İzinler](#-izinler)
- [Yapılandırma](#-yapılandırma)
- [Mesajlar ve Renkler](#-mesajlar-ve-renkler)
- [Zamanlayıcı](#-zamanlayıcı)
- [Veri Klasörü ve Dosya Formatı](#-veri-klasörü-ve-dosya-formatı)
- [Mimari](#-mimari)
- [Geliştirici API'si](#-geliştirici-apisi)
- [Güvenlik ve Tutarlılık](#-güvenlik-ve-tutarlılık)
- [Performans Ayarları](#-performans-ayarları)
- [Geliştirme ve Test](#-geliştirme-ve-test)
- [Sorun Giderme](#-sorun-giderme)

---

## 🔎 Genel Bakış

**LMapRegen**, bir sunucudaki yapıları (lobi, harita, minigame alanı, farm vb.) oyun içinden seçip `.schem` dosyası olarak kaydetmenizi ve dilediğiniz zaman **aşama aşama, tick bütçesine uyarak** orijinal hâline döndürmenizi sağlar.

Klasik WorldEdit `//paste` yaklaşımından farkı:

- 🧩 **Blok blok, tick'lere yayılmış** çalışır; tek tick'te sunucuyu kilitlemez.
- 💾 **Block entity verilerini** (sandık içerikleri, tabelalar, bannerlar, spawner'lar, kafalar, fırın durumları…) korur.
- 🎯 Değişmemiş blokları **atlar**, sadece farklı olanları yazar.
- 🧵 Chunk'ları **asenkron ön yükler**, işi bitince ticket'ları serbest bırakır.
- 🛡️ Aynı schematic üzerinde eşzamanlı işlemleri **kilitler**, hatalı dosyalara karşı **atomik yazma + geri alma** uygular.
- ⏱️ İsteğe bağlı **zamanlayıcı** ile belirli aralıklarla otomatik yenileme yapar.

---

## ✨ Özellikler

| | Özellik | Açıklama |
|---|---|---|
| 🪓 | **Özel seçim baltası** | `/mapregen alet` ile verilir. Sol tık `Pos1`, sağ tık `Pos2`. Kırılmaz, eşya hasarı almaz, yanlışlıkla blok kırmayı/varlığa vurmayı engeller. |
| 📸 | **Schematic oluşturma** | Seçim `.schem` (Sponge v2, GZip'li NBT) olarak `plugins/LMapRegen/schematic/` altına kaydedilir. |
| 🔁 | **Yenileme** | Kayıtlı schematic'i orijinal dünyasına, orijinal koordinatlarına geri uygular. |
| 🧱 | **Block entity desteği** | Envanterler, tabelalar, bannerlar, spawner, jukebox, lectern, fırın, brewing stand ve kafaların profilleri korunur. |
| ⚡ | **Tick bütçesi** | Blok sayısı sınırının yanında milisaniye cinsinden hedef süre; ağır bloklarda tick spike'ını engeller. |
| 📊 | **İlerleme göstergesi** | Action bar'da hazırlık, yüzde, işlenen/toplam blok bilgisi. |
| 🧹 | **Akıllı yenileme** | Mevcut blok hedefle aynıysa dokunulmaz; özet olarak değişen/atlanan sayısı raporlanır. |
| 🗂️ | **Listeleme** | Sayfalı liste, tıklanabilir ileri/geri butonları, dünya ve koordinat detayları. |
| 🗑️ | **Onaylı silme** | 20 saniyelik, token'lı, sadece isteği yapan oyuncunun kullanabileceği onay sistemi. |
| ⏰ | **Zamanlayıcı** | `config.yml` üzerinden her schematic için ayrı aralıkla otomatik yenileme. |
| 🔇 | **Debug modları** | `OFF`, `ERROR`, `USAGE`, `ALL` ile konsol gürültüsünü kontrol altında tutar. |
| 🔄 | **Sıcak yenileme** | `/mapregen yenile` çalışan işlemleri kesmeden ayarları ve mesajları yeniden yükler. |

---

## 📋 Gereksinimler

- **Sunucu:** Paper (veya Paper API uyumlu fork) **1.21+**
- **API sürümü:** `api-version: '1.21'`, geliştirme hedefi `1.21.11-R0.1-SNAPSHOT`
- **Java:** **21** (derleme ve çalışma zamanı)
- **Bağımlılık:** Yok — eklenti tek başına çalışır, WorldEdit gerekmez.

---

## 🚀 Kurulum

1. [Releases](../../releases) bölümünden veya kendi derlemenizden `LMapRegen-1.0.0.jar` dosyasını alın.
2. JAR'ı sunucunuzun `plugins/` klasörüne atın.
3. Sunucuyu başlatın. `plugins/LMapRegen/` altında şu dosyalar oluşur:
   ```text
   plugins/LMapRegen/
   ├── config.yml
   ├── message.yml
   ├── schematics.yml
   └── schematic/
   ```
4. Ayarları düzenlemek isterseniz `config.yml` / `message.yml` dosyalarını düzenleyip oyun içinden `/mapregen yenile` çalıştırın.

### Kendi JAR'ınızı derleme

```bash
git clone <repo-url> LMapRegen
cd LMapRegen
./gradlew build
# Çıktı: build/libs/LMapRegen-1.0.0.jar
```

---

## ⚡ Hızlı Başlangıç

```text
1) /mapregen alet                      → Seçim baltasını al
2) Sol tık = Pos1, Sağ tık = Pos2      → Alanı seç
3) /mapregen olustur lobi              → .schem olarak kaydet
4) ... alanı değiştir / boz ...
5) /mapregen sifirla lobi              → Orijinal hâline döndür
```

> 💡 İsimler otomatik olarak küçük harfe çevrilir. Geçerli karakterler: `a-z`, `0-9`, `_`, `-` (en fazla **48** karakter).
> Aynı isimde kayıt varsa üzerine yazmak için `/mapregen olustur <isim> onayla` gerekir.

---

## 🎮 Komutlar

Ana komut: **`/mapregen`** (takma ad yok). Yetki: **`lmapregen.admin`**. Tab tamamlama desteklenir.

| Komut | Oyuncu | Konsol | Açıklama |
|---|---|:---:|---|
| `/mapregen alet` | ✅ | ❌ | Envantere özel seçim baltasını ekler. Envanter doluysa hata verir. |
| `/mapregen olustur <isim>` | ✅ | ❌ | Seçimi `.schem` olarak kaydeder. Kayıt varsa onay ister. |
| `/mapregen olustur <isim> onayla` | ✅ | ❌ | Mevcut kaydın üzerine yazar. |
| `/mapregen sifirla <schematic>` | ✅ | ✅ | Schematic'i kayıtlı dünyasına ve koordinatlarına yeniden uygular. |
| `/mapregen sil <schematic>` | ✅ | ❌ | Silme onayı ister; sohbette `[Onayla]` / `[İptal]` butonları gösterilir. |
| `/mapregen sil <schematic> onayla <token>` | ✅ | ❌ | Silmeyi onaylar (butona tıklayınca çalışır). |
| `/mapregen sil <schematic> iptal <token>` | ✅ | ❌ | Silmeyi iptal eder. |
| `/mapregen list [sayfa]` | ✅ | ✅ | Kayıtlı schematic'leri sayfalı listeler. |
| `/mapregen yenile` | ✅ | ✅ | `config.yml`, `message.yml` ve zamanlayıcıyı yeniden yükler. |

### Komut notları

- **Seçim:** `Pos1` ve `Pos2` farklı dünyalarda olamaz; diğer dünya seçilirse eski nokta sıfırlanır.
- **Yenileme hedefi:** Schematic, oluşturulduğu dünyaya ve koordinatlara geri yazılır. O dünya yüklü değilse işlem başlamaz.
- **Eşzamanlılık:** Aynı isim üzerinde aynı anda yalnızca bir işlem (oluşturma / yenileme / silme) yürür. Aynı oyuncu aynı anda yalnızca bir oluşturma işi yapabilir. Farklı isimler paralel çalışabilir.
- **Silme onayı:** 20 saniye geçerlidir, token tek kullanımlıktır, sadece isteği yapan oyuncu kullanabilir. Onaydan önce schematic değiştiyse (örn. yeniden oluşturulduysa) onay **bayat** sayılır ve reddedilir.
- **`/mapregen yenile`:** Çalışan oluşturma/yenileme işlerini kesmez. Yeni ayarlar bir sonraki tick'ten itibaren geçerli olur (işler ayarları her tick yeniden okur). Zamanlayıcı görevleri yeniden kurulur.

---

## 🔐 İzinler

| İzin | Varsayılan | Açıklama |
|---|---|---|
| `lmapregen.admin` | `op` | Tüm komutlar, seçim baltası ve yenileme sırasında admin action bar ilerleme bildirimleri. |

Yetki eklentileriyle (LuckPerms vb.) yönetilebilir:

```text
/lp group moderator permission set lmapregen.admin true
```

---

## ⚙️ Yapılandırma

Dosya: `plugins/LMapRegen/config.yml` — değişiklik sonrası `/mapregen yenile`.

### `debug`

| Anahtar | Varsayılan | Değerler | Açıklama |
|---|---|---|---|
| `debug.mode` | `OFF` | `OFF`, `ERROR`, `USAGE`, `ALL` | `ERROR`: hata + hatalı kullanım logları. `USAGE`: komut ve işlem akışı logları. `ALL`: ikisi birlikte. Geçersiz değer `OFF`'a düşer. |

### `limits`

| Anahtar | Varsayılan | Aralık | Açıklama |
|---|---|---|---|
| `limits.max-blocks` | `250000` | 1 – 10.000.000 | Oluşturulabilecek/yenilenebilecek maksimum blok sayısı (`X·Y·Z`). |
| `limits.max-dimension` | `512` | 1 – 32767 | Her eksen için maksimum uzunluk. |

### `performance`

| Anahtar | Varsayılan | Aralık | Açıklama |
|---|---|---|---|
| `performance.blocks-per-tick` | `2000` | 1 – 100000 | Yenilemede tick başına en fazla blok. |
| `performance.capture-blocks-per-tick` | `2000` | 1 – 100000 | Oluşturmada tick başına en fazla okunacak blok. |
| `performance.target-tick-time-ms` | `5` | 1 – 40 | Yenilemede bir tick'te blok yazımına ayrılacak hedef süre (ms). |
| `performance.capture-target-tick-time-ms` | `5` | 1 – 40 | Oluşturmada bir tick'te blok okumaya ayrılacak hedef süre (ms). |
| `performance.max-concurrent-chunk-loads` | `4` | 1 – 32 | Aynı anda yüklenen chunk isteği sayısı. |
| `performance.chunk-loads-per-tick` | `4` | 1 – 32 | Tick başına başlatılacak chunk yükleme isteği. |
| `performance.max-schematic-file-size-mb` | `32` | 1 – 512 | Okunacak en büyük sıkıştırılmış `.schem` dosyası (MB). |

> **Not:** Aralık dışı sayılar otomatik olarak sınıra çekilir ve `/mapregen yenile` / konsol başlangıcında uyarı olarak raporlanır. Sayısal olmayan veya ondalıklı değerlerde varsayılan kullanılır.

### `progress`

| Anahtar | Varsayılan | Aralık | Açıklama |
|---|---|---|---|
| `progress.action-bar` | `true` | boolean | İşlem sırasında action bar ilerlemesi gösterilsin mi? |
| `progress.update-interval-ticks` | `10` | 1 – 200 | İlerleme mesajı güncelleme sıklığı (tick). |

- **Oluşturma:** İlerleme sadece işlemi başlatan oyuncuya gösterilir.
- **Yenileme:** İlerleme, çevrimiçi `lmapregen.admin` yetkililerine gösterilir.

### `list`

| Anahtar | Varsayılan | Aralık | Açıklama |
|---|---|---|---|
| `list.page-size` | `5` | 1 – 50 | `/mapregen list` sayfa başına kayıt. |

### `scheduler`

| Anahtar | Varsayılan | Açıklama |
|---|---|---|
| `scheduler.enabled` | `false` | Zamanlayıcıyı açar/kapatır. |
| `scheduler.tasks` | `[]` | Görev listesi. Her görev `schematic` ve `interval-seconds` içerir. |

Detaylar için [Zamanlayıcı](#-zamanlayıcı) bölümüne bakın.

---

## 🎨 Mesajlar ve Renkler

Tüm oyuncu mesajları `plugins/LMapRegen/message.yml` dosyasından gelir ve **MiniMessage** etiketleriyle yazılır (`<aqua>`, `<bold>`, `<gradient:...>` vb.).

- Dosyada eksik bir anahtar varsa JAR içindeki varsayılan kullanılır.
- `message.yml` bozuksa konsola uyarı yazılır ve varsayılan mesajlar kullanılır.
- Değişiklikler `/mapregen yenile` ile anında yüklenir.
- `prefix` anahtarı tüm bilgi/başarı/uyarı/hata mesajlarının başına eklenir.
- Mesajlardaki `{isim}` yer tutucuları (örn. `{name}`, `{max}`, `{dimensions}`, `{blocks}`) ilgili değerle değiştirilir; değerler MiniMessage olarak kaçışlanır (oyuncu girdisi enjeksiyonu engellenir).

---

## ⏰ Zamanlayıcı

`config.yml`:

```yaml
scheduler:
  enabled: true
  tasks:
    - schematic: "lobi"
      interval-seconds: 300     # 5 dakika
    - schematic: "minigame-arena"
      interval-seconds: 900     # 15 dakika
```

| Kural | Açıklama |
|---|---|
| İlk çalışma | Sunucu açıldıktan `interval-seconds` kadar sonra; ardından her aralıkta tekrar. |
| Aralık | `1` – `31.536.000` saniye (365 gün) arasında tam sayı. |
| Kayıt kontrolü | Kayıtlı olmayan schematic görevleri konsol uyarısıyla atlanır. |
| Çakışma | Aynı schematic o an meşgulse (yenileme/oluşturma/silme) o tetikleme atlanır, bir sonraki aralık beklenir. |
| Yinelenen görev | Aynı schematic için birden fazla görev tanımlanırsa ilki kabul edilir, geri kalanı uyarıyla atlanır. |
| İlerleme | Zamanlayıcı kaynaklı yenilemede action bar ilerlemesi adminlere yayınlanır. |
| Hata | Başarısız tetiklemeler `debug` seviyesine göre konsola yazılır. |

---

## 🗂️ Veri Klasörü ve Dosya Formatı

```text
plugins/LMapRegen/
├── config.yml                  # Eklenti ayarları
├── message.yml                 # MiniMessage mesaj şablonları
├── schematics.yml              # Schematic kayıt defteri (metadata)
└── schematic/
    ├── lobi.schem              # GZip'li Sponge v2 NBT
    └── minigame-arena.schem
```

### `schematics.yml`

```yaml
schematics:
  lobi:
    world: world
    pos1: { x: 100, y: 64, z: 200 }
    pos2: { x: 149, y: 80, z: 249 }
    size: { x: 50, y: 17, z: 50 }
    total-blocks: 42500
    file-size: 18234
    created-at: 1760000000000
    author: lilpekker
```

- Açılışta her kayıt doğrulanır: isim formatı, dünya alanı, koordinat/boyut tutarlılığı, dosyanın varlığı.
- Geçersiz veya dosyası eksik kayıtlar konsol uyarısıyla atlanır ve defter temizlenir.
- `schematics.yml` bozuksa `schematics.yml.corrupt-<zaman>` olarak yedeklenir ve boş defterle devam edilir.
- `pos1`/`pos2` her zaman küçük koordinatları (`min`) tutar; `size = max - min + 1`.

### `.schem` (Sponge v2, GZip'li NBT)

| NBT Anahtarı | Tip | Açıklama |
|---|---|---|
| `Version` | Int | `2` (Sponge v2). Başka sürümler reddedilir. |
| `DataVersion` | Int | Kayıt anındaki Minecraft veri sürümü. |
| `Metadata.Name` / `Author` / `Date` | String / String / Long | İsim, yazar, oluşturma zamanı (epoch ms). |
| `Metadata.WEOffsetX/Y/Z` | Int | `0`. |
| `Width` / `Height` / `Length` | Short | Boyutlar (1 – 32767). |
| `Offset` | Int[3] | `[0, 0, 0]`. |
| `PaletteMax` | Int | Palet boyutu. |
| `Palette` | Compound | `"minecraft:oak_stairs[facing=north,...]": <id>` eşlemesi. |
| `BlockData` | Byte[] | Palet indeksleri, **VarInt** kodlu. |
| `BlockEntities` | List\<Compound\> | `Id` (String), `Pos` (Int[3]), `LMapRegenData` (Byte[], özel). |

**Block entity verisi (`LMapRegenData`):** Standart Sponge `Data` alanı yerine sürümlenmiş (format v1), bit flag'li ikili bir zarf kullanılır. Desteklenen bölümler:

| Bölüm | Kapsanan bloklar | Kaydedilenler |
|---|---|---|
| Envanter | Sandık, fıçı, hopper, dispenser, dropper, shulker vb. `InventoryHolder` | Tüm eşyalar (`BukkitObjectOutputStream`). |
| Tabela | Tüm `*_SIGN` / `*_WALL_SIGN` | Mumlu durum, renk, parlayan yazı, her iki yüzde 4 satır (JSON bileşen). |
| Banner | Tüm `*_BANNER` / `*_WALL_BANNER` | Desen listesi (renk + desen kimliği). |
| Spawner | `SPAWNER` | Varlık türü, gecikme, min/max gecikme, sayı, yakın varlık limiti, oyuncu menzili, doğma menzili. |
| Jukebox | `JUKEBOX` | Çalan plak. |
| Lectern | `LECTERN` | Açık sayfa. |
| Fırın | `FURNACE`, `BLAST_FURNACE`, `SMOKER` | Yanma süresi, pişme süresi, toplam pişme süresi. |
| Brewing stand | `BREWING_STAND` | Demleme süresi, yakıt seviyesi. |
| Kafa | Tüm `*_HEAD` / `*_SKULL` | Profil UUID, isim, kaplama URL'si. |

> ⚠️ **Uyumluluk notu:** Dosya Sponge v2 yapısındadır ancak block entity içerikleri `LMapRegenData` altında özel formatta tutulur. Bu nedenle LMapRegen'in kaydettiği bir dosyayı WorldEdit'in block entity verisiyle birebir açması beklenmemelidir; blok paleti ve `BlockData` ise standarttır. LMapRegen yalnızca **Sponge v2** okur.

**Okuma güvenlik sınırları:** sıkıştırılmış dosya boyutu (`max-schematic-file-size-mb`), açılmış NBT boyutu (`maxCompressed × 32`, 64 MB – 512 MB arasına sıkıştırılır), toplam blok sayısı (`max-blocks`), palet kimliklerinin eksiksiz/tam sayı olması, indekslerin palet aralığında olması, block entity koordinatlarının sınır içinde ve benzersiz olması.

---

## 🏗️ Mimari

Tek Gradle modülü, Java 21, harici shaded bağımlılık yok (Adventure Paper ile gelir). Paketler sorumluluklarına göre ayrılmıştır:

```mermaid
flowchart TD
    CMD["command/<br/>MapregenCommand · DeleteConfirmationService · SchematicListRenderer"]
    SEL["selection/<br/>SelectionManager · SelectionListener · SelectionToolService"]
    CAP["capture/<br/>CaptureService · CaptureTask"]
    REG["regen/<br/>RegenerationService · RegenerationJob"]
    SCH["scheduler/<br/>SchedulerService"]
    SVC["operation/<br/>OperationGuard"]
    REPO["schematic/<br/>SchematicRepository · SchematicFormat · VarIntCodec"]
    NBT["nbt/<br/>NbtIO · NbtReader · NbtWriter · NbtTag"]
    BE["blockentity/<br/>BlockEntityCodec"]
    CH["chunk/<br/>ChunkPreloader · ChunkTicketManager"]
    CFG["config/<br/>SettingsLoader · PluginSettings · DebugMode"]
    UTIL["util/ · debug/ · progress/<br/>Messages · FormatUtil · DebugLogger · ProgressNotifier"]

    CMD --> SEL
    CMD --> CAP
    CMD --> REG
    CMD --> REPO
    SEL --> UTIL
    CAP --> SVC
    CAP --> CH
    CAP --> REPO
    CAP --> BE
    REG --> SVC
    REG --> CH
    REG --> REPO
    SCH --> REG
    REPO --> NBT
    REPO --> SVC
    CAP -. ayarlar .-> CFG
    REG -. ayarlar .-> CFG
    SCH -. ayarlar .-> CFG
```

### Paket rehberi

| Paket | Sorumluluk | Öne çıkan sınıflar |
|---|---|---|
| `org.lilpekker.lmapregen` | Eklenti yaşam döngüsü, servislerin kurulumu, IO executor, reload | `LMapRegen` |
| `command` | Komut yönlendirme, tab tamamlama, onay akışı, liste render | `MapregenCommand`, `DeleteConfirmationService`, `SchematicListRenderer` |
| `selection` | Seçim baltası üretimi/doğrulaması, event dinleme, RAM'de seçim tutma | `SelectionToolService`, `SelectionListener`, `SelectionManager`, `Selection`, `SelectionPoint` |
| `capture` | Seçimi tick'lere yayarak okuma, palet oluşturma, kaydetme | `CaptureService`, `CaptureTask` |
| `regen` | Schematic'i tick'lere yayarak uygulama, fark hesaplama, block entity geri yükleme | `RegenerationService`, `RegenerationJob` |
| `schematic` | Metadata deposu, asenkron dosya işlemleri, `.schem` dönüşümü, VarInt | `SchematicRepository`, `SchematicFormat`, `SchematicData`, `SchematicMetadata`, `LoadedSchematic`, `VarIntCodec`, `BlockEntityRecord` |
| `nbt` | Sıfırdan NBT okuyucu/yazıcı, GZip + boyut limitleri | `NbtIO`, `NbtReader`, `NbtWriter`, `NbtTag`, `NbtFormatException` |
| `blockentity` | Block state içeriklerinin ikili serileştirilmesi | `BlockEntityCodec` |
| `chunk` | Asenkron chunk ön yükleme, plugin chunk ticket yönetimi | `ChunkPreloader`, `ChunkTicketManager` |
| `operation` | İsim bazlı işlem kilidi | `OperationGuard` |
| `scheduler` | Zamanlanmış yenilemeler | `SchedulerService` |
| `config` | Ayarların doğrulanması ve varsayılanlara çekilmesi | `SettingsLoader`, `PluginSettings`, `DebugMode` |
| `progress` | Action bar ilerleme bildirimleri | `ProgressNotifier` |
| `debug` | Seviyeli loglama | `DebugLogger` |
| `util` | Mesajlar, biçimlendirme, atomik dosya taşıma, isim doğrulama | `Messages`, `FormatUtil`, `AtomicFiles`, `SchematicNames`, `SchedulerUtil`, `Send`, `Buttons` |

### Oluşturma (capture) akışı

```text
/mapregen olustur <isim>
        │
        ▼
CaptureService.start(player, name, overwrite)
  ├─ plugin açık mı? · oyuncu başka işte mi? · isim kayıtlı mı? · isim meşgul mü?
  ├─ seçim tamam mı? · dünya yüklü mü? · koordinat/yükseklik/boyut/hacim limitleri
  └─ OperationGuard.tryStartCapture(name)
        │
        ▼
CaptureTask (her tick, Bukkit scheduler)
  ├─ Aşama 1: ChunkPreloader → async chunk yükleme (tick başına + eşzamanlı limit)
  │             yüklenen chunk'lara ref-counted plugin ticket
  ├─ Aşama 2: Blokları X→Z→Y sırasıyla oku
  │             · BlockData.getAsString() → palet (dedupe)
  │             · aday tile entity'ler için BlockEntityCodec.capture()
  │             · tick başına blok bütçesi VE ms hedef süresi (16 blokta bir kontrol)
  └─ Bitince: ticket'ları bırak, RAM'i temizle
              OperationGuard.handoffCaptureToMutation(name)
              repository.createAsync(data, metadata) → IO thread
                   │
                   ▼
              main thread callback: kilit bırakılır, oyuncuya özet mesajı
```

### Yenileme (regeneration) akışı

```text
/mapregen sifirla <isim>  (veya zamanlayıcı)
        │
        ▼
RegenerationService.start(sender, name)
  ├─ metadata var mı / tutarlı mı? · boyut & hacim limitleri
  ├─ dünya yüklü mü? · koordinatlar dünya yüksekliğinde mi?
  └─ OperationGuard.tryStartRegeneration(name)
        │
        ▼
repository.loadAsync(name, maxFileBytes, maxBlocks)  [IO thread]
  ├─ GZip + boyut limitiyle NBT oku → SchematicFormat.fromNbt (Sponge v2 doğrulama)
  ├─ dosya boyutları metadata ile uyuşuyor mu?
  └─ palet BlockData'ya çevrilir: Bukkit.createBlockData(...)
        │
        ▼
RegenerationJob (her tick)
  ├─ Aşama 1: ChunkPreloader ile chunk'ları yükle
  └─ Aşama 2: Blokları X→Z→Y sırasıyla karşılaştır
               · current.equals(desired) → atla (skipped)
               · farklıysa setBlockData(desired, false) → değişti (changed)
               · aynı indekse düşen block entity kayıtlarını uygula
               · tick başına blok bütçesi + ms hedef süresi
  └─ Bitince: ticket'ları bırak, kilidi aç, özet gönder
              (değişen, atlanan, block entity, en yoğun tick, süre, bütçe aşımı)
```

### İş parçacığı (threading) modeli

| İş | Nerede çalışır |
|---|---|
| Komutlar, event'ler, blok okuma/yazma, chunk ticket işlemleri | Ana sunucu thread'i |
| `.schem` / `schematics.yml` okuma-yazma, silme | Tek dişli `LMapRegen-IO` daemon executor |
| Chunk yükleme | Paper'ın async chunk API'si (`getChunkAtAsync`) |
| IO tamamlanma callback'leri | `SchedulerUtil.runSync` ile ana thread'e döner (plugin kapanıyorsa sessizce atlanır) |

### Kapanış davranışı

`onDisable()` sırayla zamanlayıcıyı iptal eder, devam eden capture/regen işlerini iptal eder (ticket'ları bırakır, kilitleri temizler), silme onaylarını ve seçimleri temizler, ardından IO executor'ını en fazla 5 saniye bekleyip kapatır.

---

## 🧩 Geliştirici API'si

> ⚠️ **Durum:** LMapRegen'in ayrı bir `api` modülü veya kararlı, sürümlenmiş bir dış API'si **yoktur**. Aşağıdaki sınıflar `public` olsa da iç kullanım için tasarlanmıştır ve sürümler arasında değişebilir. Kendi eklentinizden çağıracaksanız sürüm sabitleyin.

### Ana eklenti sınıfı: `LMapRegen`

```java
LMapRegen plugin = (LMapRegen) Bukkit.getPluginManager().getPlugin("LMapRegen");

PluginSettings settings = plugin.settings();          // anlık ayar kopyası (immutable record)
OperationGuard guard = plugin.guard();                 // isim bazlı işlem kilidi
int activeRegens = plugin.activeRegenerationCount();   // süren yenileme sayısı
boolean capturing = plugin.isCaptureActive();          // süren oluşturma var mı?
LMapRegen.ReloadOutcome outcome = plugin.reloadPlugin(); // config + mesajlar + zamanlayıcı
```

`ReloadOutcome`, yeni `PluginSettings` ve doğrulama uyarılarını (`List<String> warnings`) taşır.

### Servisler

| Sınıf | Metot | Dönüş / Not |
|---|---|---|
| `CaptureService` | `start(Player player, String name, boolean overwrite)` | `StartResult` — `STARTED`, `ALREADY_EXISTS`, `PLAYER_BUSY`, `NAME_BUSY`, `NO_SELECTION`, `INCOMPLETE_SELECTION`, `WORLD_MISSING`, `INVALID_COORDINATES`, `OUTSIDE_WORLD_HEIGHT`, `TOO_WIDE`, `TOO_LARGE`, `DISABLED`, `FAILED` |
| | `isPlayerBusy(UUID)` / `isAnyActive()` / `shutdown()` | Durum sorguları ve kapanış |
| `RegenerationService` | `start(CommandSender sender, String name)` | `StartResult` — `STARTED`, `NOT_FOUND`, `NAME_BUSY`, `INVALID_METADATA`, `WORLD_MISSING`, `INVALID_COORDINATES`, `OUTSIDE_WORLD_HEIGHT`, `TOO_LARGE`, `DISABLED`, `FAILED`. `sender == null` zamanlayıcı modu (ilerleme adminlere yayınlanır). |
| | `isAnyActive()` / `activeJobCount()` / `shutdown()` | Durum ve kapanış |
| `SchematicRepository` | `exists(name)` / `get(name)` / `list()` | Önbellekten senkron metadata okuma |
| | `createAsync(data, baseMetadata)` | `CompletableFuture<SchematicMetadata>` |
| | `loadAsync(name, maxCompressedBytes, maxBlocks)` | `CompletableFuture<LoadedSchematic>` |
| | `deleteAsync(name)` | `CompletableFuture<DeleteResult>` (`removed`, `fileExisted`) |
| | `schematicPath(name)` | Güvenli, normalize edilmiş dosya yolu |
| `SchematicFormat` | `toNbt(SchematicData)` / `fromNbt(root, maxBlocks)` | Sponge v2 dönüşümü |
| `SchematicNames` | `normalize(raw)` / `isValid(name)` / `MAX_LENGTH` | İsim doğrulama (48 karakter) |
| `OperationGuard` | `tryStartCapture` / `tryStartRegeneration` / `tryStartMutation` ve `finish*` / `isBusy` | İsim başına kilitleme |
| `Messages` | `text` / `raw` / `info` / `success` / `warning` / `error` / `prefix` | MiniMessage bileşen üretimi |

### Örnek: eklentinizden yenileme başlatma

```java
// En güvenli yol: komutu konsol üzerinden yönlendirmek.
Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mapregen sifirla lobi");

// Alternatif: eklenti örneğine erişip durum sorgulamak.
LMapRegen plugin = (LMapRegen) Bukkit.getPluginManager().getPlugin("LMapRegen");
if (plugin != null && plugin.activeRegenerationCount() == 0 && !plugin.isCaptureActive()) {
    // güvenli pencere: şu anda çalışan işlem yok
}
```

Daha derin entegrasyon (örn. özel bir panelden yenileme tetikleme) için `LMapRegen` sınıfına `regenerationService()` / `captureService()` gibi bir erişimci eklemek yeterlidir; servisler zaten `start(...)` ile dışarıdan çağrılabilir tasarlanmıştır.

> `RegenerationService.start(sender, name)` yalnızca **ana thread'den** çağrılmalıdır (Bukkit API'sine ve `OperationGuard` akışına dokunur).

### Genişletme noktaları

- **Yeni block entity desteği:** `BlockEntityCodec` içinde yeni bir bölüm sabiti + `writeX`/`applyX` metotları ekleyin ve `CaptureTask.TILE_ENTITY_CANDIDATES` listesine ilgili materyali ekleyin.
- **Yeni ayar:** `SettingsLoader.load` içinde okuyup doğrulayın, `PluginSettings` record'una ekleyin, `config.yml`'a varsayılanı yazın.
- **Yeni mesaj:** `message.yml`'a MiniMessage anahtarını ekleyip `Messages.*("anahtar")` ile çağırın.
- **Yeni alt komut:** `MapregenCommand` içindeki `SUBCOMMANDS`, `switch` ve `onTabComplete` güncellenir.

---

## 🛡️ Güvenlik ve Tutarlılık

| Konu | Uygulama |
|---|---|
| **Atomik kayıt** | Önce `.schem.tmp` yazılır, dosya `ATOMIC_MOVE` ile yerine konur; eski dosya `.bak`'a kopyalanır. Metadata YAML'ı da aynı şekilde önce geçici dosyaya yazılıp atomik taşınır. |
| **Geri alma (rollback)** | Yazma sırasında hata olursa yeni dosya eski yedekten geri yüklenir veya silinir; metadata da eski hâline döner. |
| **Açılış temizliği** | Nokta ile başlayıp `.tmp` / `.bak` ile biten artık dosyalar açılışta temizlenir. |
| **Yol geçişi koruması** | İsimler `[a-z0-9_-]{1,48}` ile sınırlıdır; çözümlenen dosya yolunun plugin klasörü içinde kaldığı ayrıca doğrulanır. |
| **Boyut bombası koruması** | Sıkıştırılmış dosya boyutu, açılmış NBT boyutu, blok sayısı ve palet indeksleri okuma sırasında doğrulanır. |
| **İşlem kilidi** | `OperationGuard` aynı isim için oluşturma/yenileme/silme işlemlerini eşzamanlı engeller. Oluşturma tamamlanırken kilit `capturing → mutating` olarak devredilir. |
| **İşlem bütçesi** | Hem blok sayısı hem ms hedef süresi; bütçe aşımları özet mesajında raporlanır. |
| **Yetki** | Tüm komutlar `lmapregen.admin` ister; yetkisiz denemeler `command.no-permission` döner. |
| **Seçim baltası** | `PersistentDataContainer` ile işaretlenir; sahte elmas balta seçim aracı sayılmaz. Kırma, koyma, hasar alma, varlığa vurma ve varlıkla etkileşim engellenir. |
| **Silme onayı** | Rastgele token, sahiplik kontrolü, 20 sn zaman aşımı, `created-at` ile bayatlık kontrolü. |
| **Seçimler** | Yalnızca RAM'de tutulur; oyuncu çıkınca veya plugin kapanınca temizlenir. |

---

## 🚀 Performans Ayarları

Varsayılanlar çoğu sunucu için dengelidir. İpuçları:

- **TBS düşük / yoğun sunucu:** `blocks-per-tick` ve `capture-blocks-per-tick` değerlerini düşürün (örn. `500`), `target-tick-time-ms` değerini `2–3` yapın.
- **Büyük yapılar:** `limits.max-blocks` ve `limits.max-dimension` değerlerini artırın; kötüye kullanıma karşı yetkiyi sadece güvendiğiniz kişilere verin.
- **Chunk yükü:** Oyuncuların bulunduğu bölgelerde `max-concurrent-chunk-loads` / `chunk-loads-per-tick` değerlerini `2` yapmak chunk yükleme kaynaklı gecikmeleri azaltır.
- **Fazla log:** Production'da `debug.mode: "OFF"` veya `"ERROR"` kullanın.
- Aynı bölgede **farklı isimli** iki yenilemeyi aynı anda başlatmak teknik olarak mümkündür; aynı blokları hedefliyorlarsa sonuca son yazan işlem belirler.

---

## 🛠️ Geliştirme ve Test

### Gereksinimler

- JDK 21
- Gradle wrapper (`./gradlew` / `gradlew.bat`)

### Komutlar

```bash
./gradlew build        # Derle + test + JAR üret (build/libs/)
./gradlew test         # Sadece birim testleri
./gradlew runServer    # Paper 1.21.11 test sunucusu başlat (2 GB RAM)
```

`runServer` görevi `xyz.jpenilla.run-paper` eklentisiyle gelir; test sunucusu ilk çalıştırmada gerekli Paper sürümünü indirir.

### Test kapsamı (JUnit 5)

| Test | Kapsam |
|---|---|
| `SchematicNamesTest` | İsim normalizasyonu ve sınırlar |
| `SelectionTest` | Seçim noktaları, boyut/hacim, farklı dünya davranışı |
| `VarIntCodecTest` | VarInt kodlama/çözme uç durumları |
| `SchematicFormatTest` | Sponge v2 dönüşümü, bozuk veri reddi, limit kontrolleri |
| `NbtRoundTripTest` | NBT yazma/okuma gidiş-dönüşü |
| `OperationGuardTest` | Kilit durumları ve devir mantığı |

### Proje yapısı

```text
LMapRegen/
├── build.gradle.kts            # Paper API, JUnit 5, run-paper, kaynak filtreleme
├── gradle.properties           # sürüm ve Gradle cache ayarları
├── settings.gradle.kts
└── src/
    ├── main/
    │   ├── java/org/lilpekker/lmapregen/...
    │   └── resources/{plugin.yml, config.yml, message.yml, schematics.yml}
    └── test/java/org/lilpekker/lmapregen/...
```

---

## 🩺 Sorun Giderme

| Belirti | Olası neden / Çözüm |
|---|---|
| `Schematic oluşturulamadı: Chunklar yüklenemedi` | Bölge aşırı yüklü veya chunk sistemi hata verdi. `chunk-loads-per-tick` düşürüp tekrar deneyin. |
| `Seçim çok büyük` / `Seçim çok geniş` | `limits.max-blocks` / `limits.max-dimension` değerlerini artırın veya daha küçük seçim yapın. |
| `Schematic'in dünyası yüklü değil` | Schematic'in kaydedildiği dünya adı artık yüklü değil (silinmiş veya yeniden adlandırılmış olabilir). |
| `Schematic kaydı tutarsız görünüyor` | `schematics.yml` kaydı ile `.schem` dosyası uyuşmuyor. Kaydı silip yeniden oluşturun. |
| `list` boş görünüyor | `schematics.yml` silinmiş/bozuk olabilir; `schematic/` içindeki dosyalar tek başına listelenmez. |
| Silme butonu çalışmıyor | Onay 20 saniyede dolar veya schematic bu sürede değişmiş olabilir; `/mapregen sil <isim>` ile yeni onay alın. |
| Renkler/mesajlar bozuk | `message.yml` içinde geçersiz MiniMessage etiketi vardır; konsol uyarılarına bakın veya dosyayı silip `/mapregen yenile` ile varsayılanları geri yükleyin. |
| Değişiklikler uygulanmadı | `/mapregen yenile` çalıştırın; çalışan işlerin yeni ayarları bir sonraki tick'te aldığını unutmayın. |

Daha fazla ayrıntı için `debug.mode: "ALL"` açıp konsol çıktısını inceleyebilirsiniz.

---

<div align="center">

**LMapRegen** · `org.lilpekker.lmapregen` · [craftfix.com.tr](https://craftfix.com.tr) · Yazar: **lilpekker**

</div>

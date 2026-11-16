# Yugg Lord - Teknik Mimari (ARCHITECTURE.md)

Bu belge, **Yugg Lord** projesinin Oyun Tasarım Belgesi (GDD) doğrultusunda kurgulanan Veri Odaklı Tasarım (Data-Oriented Design / ECS) kararlarını ve bellek mimarisini kayıt altında tutar.

---

## 1. Harita, Jeoloji ve Grid Mimarisi (Faz 1)

### 1.1. Neden `Tile` Nesnesi Yok? (Structure of Arrays - SoA)
Java'da her nesne (Object) 12-16 byte başlık (header) ve 4-8 byte referans yükü oluşturur. Dağlık arazide binlerce Yugg, raylı vagon ve döküm kanalının saniyede 20 kez (20 TPS) sorguladığı bir haritada `Tile[][]` kullanmak CPU Cache Miss (önbellek ıskalaması) yaratır. Bu yüzden her `Chunk` (64x64 = 4096 kare, lokal indeks `0..63`) tüm verisini tek boyutlu ilkel (primitive) dizilerde tutar:
- **Boyut:** `CHUNK_SIZE = 64` ($2^6$, `0..63` lokal koordinatlar). Çarpma/bölme yerine Bitwise Shift (`<< 6`, `>> 6`, `& 63`) kullanılır.
- **1D İndeksleme:** `index = (localY << 6) | localX`
- **Chunk İçi İlkel Diziler (`TILES_PER_CHUNK = 4096`):**
  - `byte[] terrainTypes`: Zemin türü (Boşluk, Toprak, Dağ Kayası, Su, Engebeli Yamaç vb.).
  - `byte[] surfaceResourceTypes`: Yüzey kaynakları (`Mermer`, `Bakır`, `Bazalt`, `Yabani Mantar` vb.).
  - `short[] surfaceResourceAmounts`: Yüzey kaynağının kalan rezervi.
  - `byte[] occupancyFlags`: Bitmask bayrakları (`FLAG_SOLID`, `FLAG_HAS_BUILDING`, `FLAG_RESERVED`, `FLAG_CAVE_ENTRANCE`, `FLAG_CENTRAL_ALTAR`).
  - `int[] buildingEntities`: Karedeki bina, döküm kanalı, ray veya Sunak yapısının Entity ID'si (`-1` = boş).

### 1.2. Mağara (Cave) -> Maden Binası (Mine) Dönüşüm Mimarisi
- **Başlangıç Chunk Kuralı (`Chunk(0, 0)`):** Oyun başlarken açılan ilk Chunk'ta **sadece 1 adet doğal Mağara** bulunur (`STARTING_CHUNK_CAVE_COUNT = 1`).
- **Sonradan Açılan Chunk'lar:** Her İlahi Sunu tamamlandığında açılan yeni komşu Chunk'larda ise **en az 1, en fazla 3 adet doğal Mağara** bulunur (`MIN_CAVES_PER_CHUNK = 1`, `MAX_CAVES_PER_CHUNK = 3`).
- **Ayrı bir yeraltı haritası yoktur:** Mağaralar yeryüzü haritasındaki özel doğal noktalardır. Oyuncu kaynak harcayarak imar edene kadar adı ve durumu **"Mağara" (Cave)** olarak kalır.
- **Maden Binasına Dönüşüm:** Oyuncu mağarayı imar ettiğinde, mağara **"Maden" (Mine)** adında özel bir **bina** haline gelir (`buildingEntities` üzerinden yönetilir).
- **Maden Seviyesi (Katman Mantığı):** Maden binasının seviyesi (Level 1..6+) arttıkça yeni cevherlerin kilidi açılır. Üst seviyelerde **alt seviye madenlerin (örn. Bazalt, Kireç) çıkarılması devam ederken**, yeni açılan cevherler (örn. Demir ve evrene özgü cevherler) ilk başta düşük çıkma oranıyla üretim havuzuna eklenir. (Bu üretim tablosu ileride Maden Binası fazında eklenecektir).

### 1.3. `WorldGrid`, Tek Chunk Başlangıç ve Kara Bulutlar (Dinamik Genişleme)
- **Tek Chunk Başlangıç:** Oyun başlarken tüm Chunk'lar bellekte üretilmez; yalnızca `Chunk(0, 0)` (`64x64` kare, `0..63`) oluşturulur ve tam ortasına `(32, 32)` **Merkezi Altın İlahi Sunak (`CentralAltar`)** yerleştirilir.
- **Kara Bulutlar (Fog of War) ve Dinamik Chunk Üretimi:** Henüz açılmamış komşu Chunk'lar **Kara Bulutlar** ile kaplıdır ve bellekte yer kaplamaz. Her **İlahi Sunu (Divine Demand)** tamamlandığında, açık Chunk'ların 4 ana yöndeki kapalı komşularından **rastgele 1 tanesi** seçilir (`unlockRandomAdjacentChunk`), o sırada prosedürel olarak (1 ila 3 mağara ile) üretilir ve üzerindeki kara bulut kalkar.
- `(chunkX, chunkY)` koordinatları 64-bit `long` anahtarda birleştirilir: `((long) chunkX << 32) | (chunkY & 0xFFFFFFFFL)`.
- Auto-boxing (`Long` nesnesi) üretmeyen açık adreslemeli (open-addressed) ilkel hash tablosu kullanılır.

---

## 2. Ayrık Zaman Döngüsü (Simulation Tick vs Render Loop) ve Görsel Ölçek Mimarisi
- **Simulation Tick (Sabit 20 TPS / 50ms):** Oyun içi zamanı temsil eder. Madencilik, Yugg hareketleri, İtaat/Korku/İş Tatmini hesaplamaları, döküm kanalları, cüruf birikimi ve raylı vagon lojistiği sabit zaman adımlarıyla deterministik olarak çalışır. Oyuncu simülasyonu duraklattığında (`paused`) oyun içi zaman durur ancak kamera/UI (Render) 60 FPS akmaya devam eder.
- **Render Loop (60+ FPS):** Simülasyon durumunu salt-okunur (read-only) olarak çizer; Makro (Song of Syx şematik ısı/yoğunluk görünümü) ve Mikro (Mindustry kare/eşya ve mouse hover bilgi görünümü) katmanlarını yönetir.
- **Görsel Ölçek Standartları (2'nin Kuvvetleri - Bitwise Uyumlu):**
  - `32x32 px` (`TILE_PIXEL_SIZE = 32`): Zemin kareleri (`dirt_32.png`, `stone_32.png`), yüzey madenleri ve standart binalar (Mağara/Maden girişleri `cave_transparent.png` olarak `48x48 px` merkezli çizilir).
  - `128x128 px` (Görsel Boyut) / `1x1 Kare` (Mantıksal Etkileşim & Y-Sorting Pivotu): Merkezi Altın İlahi Sunak (`altar_golden_128.png`) görsel olarak `4x4` kare (`128x128 px`) heybetinde çizilir ancak `Chunk` dizisinde **yalnızca tek bir zemin karesi (`1x1`)** kaplar. **Y-Sorting / Custom Pivot (`Transparency Sort Axis`)** tekniği sayesinde sunağın etkileşim karesinin üstündeki (`Y < altarPivotY`) Yugg'lar heykelin arkasından geçer, etkileşim karesine (`Y >= altarPivotY`) gelen Yugg'lar ise sunağın ön merdivenlerinden yukarı çıkıyormuş gibi sunağın önünde/üstünde çizilir.
  - `16x16 px` (Dünya/Harita Çizim Ölçeği): Yugg işçileri (`yugg_walk_24x24.png` — 4 kare `96x24` yürüme animasyonu dokusu, GPU üzerinde `16x16` dünya birimi olarak çizilir), hayvanlar, mantarlar/küçük bitkiler ve vagonlar (32x32 karenin içinde ferah hareket alanı sağlar).
  - `8x8 px`: Taşınan cevherler ve mikro durum ikonları.

---

## 3. Veri Odaklı ECS: Yugg Kolonisi, Fauna ve Lojistik
1. **Yugg Veri Yapısı (1.000+ İşçi):**
   - `Individual Yugg` sınıfı/nesnesi yoktur. Tüm Yugg'lar düz dizilerde (`int[] tileX`, `int[] tileY`, `byte[] jobType`, `byte[] carriedItemType`, `short[] carriedItemAmount`, `byte[] fear`, `byte[] obedience`, `byte[] satisfaction`, `byte[] hunger`, `byte[] energy`) tutulur.
2. **Lojistik Evrimi (Sırtta Taşıma -> Döküm Kanalları -> Raylı Vagonlar):**
   - **Aşama 1 (Manuel):** Taşıyıcı Yugg'lar kaynakları sırtlarında taşır.
   - **Aşama 2 (Döküm Kanalları & Cüruf):** Madenden çıkan ham cevher dökümhaneye akar; arıtılmış metal Sunak/atölyeye giderken yan ürün olan **Cüruf (Slag)** atık sahasına yönlendirilir (darboğaz olursa üretim kilitlenir).
   - **Aşama 3 (Raylı Vagon & Lokomotifçi Yugg):** Yönlü ray ızgaraları üzerinde yüksek kapasiteli vagonlar hareket eder; yüzlerce taşıyıcı yerine sadece 3-5 lokomotifçi Yugg tüm ana hattı yönetir.
3. **Depolama Binaları (Storage) vs Merkezi Sunu Sunağı (`CentralAltar`) ve İlahi İstek Motoru:**
   - **Depolama Ayrımı:** Sunak genel bir koloni deposu değildir. Üretilen hammaddeler ve işlenmiş eşyalar **Depolama Binalarına (Storage)** veya diğer üretim zincirlerine taşınır; yalnızca Kadim Lord'un isteğine göre **Depodan -> Sunağa** taşınan materyaller ve kurban edilen Yugg'lar Sunak üzerinde İlahi Sunu olarak kaydedilir.
   - **İlahi Sunu Tamamlanması & Harita Genişlemesi:** Aktif İlahi İstek tamamlandığında yeni teknoloji/mucize kilidi açılır ve açık Chunk'ların komşularından rastgele 1 tanesinin üzerindeki **Kara Bulutlar** kalkarak o Chunk anında oluşturulur.
   - **Önemli Not (Test Değerleri):** İlahi İstek (Divine Demand) tablolarındaki kota miktarları **sadece test amaçlıdır ve daimi (nihai oyun dengesi) değildir**.

# Yugg Lord - Teknik Mimari (ARCHITECTURE.md)

Bu belge, **Yugg Lord** projesinin Oyun Tasarım Belgesi (GDD) doğrultusunda kurgulanan Veri Odaklı Tasarım (Data-Oriented Design / ECS) kararlarını ve bellek mimarisini kayıt altında tutar.

---

## 1. Harita, Jeoloji ve Grid Mimarisi (Faz 1)

### 1.1. Neden `Tile` Nesnesi Yok? (Structure of Arrays - SoA)
Java'da her nesne (Object) 12-16 byte başlık (header) ve 4-8 byte referans yükü oluşturur. Dağlık arazide binlerce Yugg, raylı vagon ve döküm kanalının saniyede 20 kez (20 TPS) sorguladığı bir haritada `Tile[][]` kullanmak CPU Cache Miss (önbellek ıskalaması) yaratır. Bu yüzden her `Chunk` (32x32 = 1024 kare) tüm verisini tek boyutlu ilkel (primitive) dizilerde tutar:
- **Boyut:** `CHUNK_SIZE = 32` ($2^5$). Çarpma/bölme yerine Bitwise Shift (`<< 5`, `>> 5`, `& 31`) kullanılır.
- **1D İndeksleme:** `index = (localY << 5) | localX`
- **Chunk İçi İlkel Diziler (~9 KB / Chunk):**
  - `byte[] terrainTypes`: Zemin türü (Boşluk, Toprak, Dağ Kayası, Su, Engebeli Yamaç vb.).
  - `byte[] surfaceResourceTypes`: Yüzey kaynakları (`Mermer`, `Bakır`, `Bazalt`, `Yabani Mantar` vb.).
  - `short[] surfaceResourceAmounts`: Yüzey kaynağının kalan rezervi.
  - `byte[] occupancyFlags`: Bitmask bayrakları (`FLAG_SOLID`, `FLAG_HAS_BUILDING`, `FLAG_RESERVED`, `FLAG_CAVE_ENTRANCE`).
  - `int[] buildingEntities`: Karedeki bina, döküm kanalı, ray veya Sunak yapısının Entity ID'si (`-1` = boş).

### 1.2. Mağara (Cave) -> Maden Binası (Mine) Dönüşüm Mimarisi
- Her Chunk'ta **en az 1, en fazla 3 adet doğal Mağara** bulunur (`MIN_CAVES_PER_CHUNK = 1`, `MAX_CAVES_PER_CHUNK = 3`).
- **Ayrı bir yeraltı haritası yoktur:** Mağaralar yeryüzü haritasındaki özel doğal noktalardır. Oyuncu kaynak harcayarak imar edene kadar adı ve durumu **"Mağara" (Cave)** olarak kalır.
- **Maden Binasına Dönüşüm:** Oyuncu mağarayı imar ettiğinde, mağara **"Maden" (Mine)** adında özel bir **bina** haline gelir (`buildingEntities` üzerinden yönetilir).
- **Maden Seviyesi (Katman Mantığı):** Maden binasının seviyesi (Level 1..6+) arttıkça yeni cevherlerin kilidi açılır. Üst seviyelerde **alt seviye madenlerin (örn. Bazalt, Kireç) çıkarılması devam ederken**, yeni açılan cevherler (örn. Demir ve evrene özgü cevherler) ilk başta düşük çıkma oranıyla üretim havuzuna eklenir. (Bu üretim tablosu ileride Maden Binası fazında eklenecektir).

### 1.3. `WorldGrid` ve Uzamsal Özetleme (Spatial Hashing)
- Haritanın tam merkezinde `(0, 0)` **Sunu Sunağı (Central Altar)** yer alır ve harita her yöne dinamik olarak genişler.
- `(chunkX, chunkY)` koordinatları 64-bit `long` anahtarda birleştirilir: `((long) chunkX << 32) | (chunkY & 0xFFFFFFFFL)`.
- Auto-boxing (`Long` nesnesi) üretmeyen açık adreslemeli (open-addressed) ilkel hash tablosu kullanılır.

---

## 2. Ayrık Zaman Döngüsü (Simulation Tick vs Render Loop) ve Görsel Ölçek Mimarisi
- **Simulation Tick (Sabit 20 TPS / 50ms):** Oyun içi zamanı temsil eder. Madencilik, Yugg hareketleri, İtaat/Korku/İş Tatmini hesaplamaları, döküm kanalları, cüruf birikimi ve raylı vagon lojistiği sabit zaman adımlarıyla deterministik olarak çalışır. Oyuncu simülasyonu duraklattığında (`paused`) oyun içi zaman durur ancak kamera/UI (Render) 60 FPS akmaya devam eder.
- **Render Loop (60+ FPS):** Simülasyon durumunu salt-okunur (read-only) olarak çizer; Makro (Song of Syx şematik ısı/yoğunluk görünümü) ve Mikro (Mindustry kare/eşya ve mouse hover bilgi görünümü) katmanlarını yönetir.
- **Görsel Ölçek Standartları (2'nin Kuvvetleri - Bitwise Uyumlu):**
  - `32x32 px` (`TILE_PIXEL_SIZE = 32`): Zemin kareleri (`dirt_32.png`, `stone_32.png`), yüzey madenleri ve standart binalar (Mağara/Maden girişleri `cave_transparent.png` olarak `48x48 px` merkezli çizilir).
  - `16x16 px`: Yugg işçileri, hayvanlar, mantarlar/küçük bitkiler ve vagonlar (32x32 karenin içinde ferah hareket alanı sağlar).
  - `8x8 px`: Taşınan cevherler ve mikro durum ikonları.

---

## 3. Veri Odaklı ECS: Yugg Kolonisi, Fauna ve Lojistik
1. **Yugg Veri Yapısı (1.000+ İşçi):**
   - `Individual Yugg` sınıfı/nesnesi yoktur. Tüm Yugg'lar düz dizilerde (`int[] tileX`, `int[] tileY`, `byte[] jobType`, `byte[] carriedItemType`, `short[] carriedItemAmount`, `byte[] fear`, `byte[] obedience`, `byte[] satisfaction`, `byte[] hunger`, `byte[] energy`) tutulur.
2. **Lojistik Evrimi (Sırtta Taşıma -> Döküm Kanalları -> Raylı Vagonlar):**
   - **Aşama 1 (Manuel):** Taşıyıcı Yugg'lar kaynakları sırtlarında taşır.
   - **Aşama 2 (Döküm Kanalları & Cüruf):** Madenden çıkan ham cevher dökümhaneye akar; arıtılmış metal Sunak/atölyeye giderken yan ürün olan **Cüruf (Slag)** atık sahasına yönlendirilir (darboğaz olursa üretim kilitlenir).
   - **Aşama 3 (Raylı Vagon & Lokomotifçi Yugg):** Yönlü ray ızgaraları üzerinde yüksek kapasiteli vagonlar hareket eder; yüzlerce taşıyıcı yerine sadece 3-5 lokomotifçi Yugg tüm ana hattı yönetir.
3. **Merkezi Sunu Sunağı ve İlahi İstek Motoru:**
   - Lord'un aktif taleplerini (Hammadde, Mantar Likörü, Anıt veya Yugg Kurbanı), teslim edilen miktarları ve açılan orta çağ/ilkel teknoloji ağacını takip eden veri yapısı.

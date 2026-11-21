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
- **Maden Binasına Dönüşüm (`MineManager` - SoA / Zero-GC):** Oyuncu mağarayı imar ettiğinde, mağara **"Maden" (Mine)** adında 6 seviyeli, tünelli ve iç rezervli özel bir **bina** haline gelir (`buildingEntities` üzerinden yönetilir).
- **6 Seviyeli Maden Cevher Tablosu:**
  - **1. Seviye:** `Bakır, Bazalt, Mermer`
  - **2. Seviye:** `Bakır, Bazalt, Mermer, Kömür`
  - **3. Seviye:** `Bakır, Bazalt, Mermer, Kömür, Kalay`
  - **4. Seviye:** `Bakır, Bazalt, Mermer, Kömür, Kalay, Demir`
  - **5. Seviye:** `Bakır, Bazalt, Mermer, Kömür, Kalay, Demir, Bramit (Evrene özgü element)`
  - **6. Seviye:** `Bakır, Bazalt, Mermer, Kömür, Kalay, Demir, Bramit, Ramtin (Evrene özgü element)`
- **Tünel Sistemi ve İçeride Çalışan Yugg Mimarisi:**
  - **Maksimum Tünel Sayısı:** Seviye 1'de `1 tünel` açıktır. Seviye 2 ve sonrasında kaynak karşılığında yeni tünel açılabilir ve maksimum tünel sayısı `Seviye + 2` formülüyle belirlenir (`S2: 4, S3: 5, S4: 6, S5: 7, S6: 8 tünel`). Her tünelden o seviyede açık olan herhangi bir kaynak seçilebilir (birden fazla tünel aynı cevheri veya farklı cevherleri çıkarabilir).
  - **Tünel Başına Yugg Sınırı:** İlk seviyede `5`, sonraki seviyelerde `5 * MadenSeviyesi` (`S1: 5, S2: 10, S3: 15, S4: 20, S5: 25, S6: 30`). 6. seviye bir madende `8 tünel * 30 Yugg = 240 Yugg` çalışabilir.
  - **Madene Giriş ve İç Rezerv (Stok):** Tünele atanan Yugg (`JOB_MINE_WORKER`) haritada yürüyerek madenin kapısına gider, içeri girdiği an (`STATE_INSIDE_MINE_WORKING`) haritada görünmez olur ve üretime başlar. İçeride Yugg olmadan üretim yapılmaz. Çıkarılan cevherler madenin kendi iç rezervinde (`internalReserves`) birikir ve **Maden Taşıyıcısı (`JOB_MINE_HAULER`)** Yugg gelip Depoya taşıyana kadar madende bekler.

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
  - `32x32 px` (`TILE_PIXEL_SIZE = 32`): Zemin kareleri (`dirt_32.png`, `stone_32.png`) ve standart binalar.
  - `48x48 .. 64x64 px` (Merkezli Bina Çizim Ölçeği): Doğal Mağara girişleri (`cave_transparent.png`), **3 Seviyeli Depolama Binaları** (`storage_lvl1..3.png` -> `48x48 px`) ve **6 Seviyeli Maden Binaları** (`mine_lvl1..6.png` — Seviye 1-2: `48x48 px`, Seviye 3-4: `56x56 px`, Seviye 5-6: `64x64 px`, etrafında sarı/renkli çerçeve olmadan ve üstünde sadece `MADEN` etiketiyle çizilir).
  - `24x24 px` (Yüzey Hammaddeleri ve Cevher İkonları): Doğal yüzey kaynakları ve maden cevheri ikonları (`copper_24.png`, `marble_24.png`, `basalt_24.png`, `mushroom_24.png`, `coal_24`, `tin_24`, `iron_24`, `bramit_24`, `ramtin_24`) `24x24 px` şeffaf PNG olarak `32x32` zemin karesinin tam ortasında (`+4, +4 px` ofset ile) çizilir; böylece hem zemin dokusu kenarlardan görünür kalır hem de Yugg doku çözünürlüğüyle (`24x24`) birebir aynı piksel yoğunluğu korunur.
  - `128x128 px` (Görsel Boyut) / `1x1 Kare` (Mantıksal Etkileşim & Y-Sorting Pivotu): Merkezi Altın İlahi Sunak (`altar_golden_128.png`) görsel olarak `4x4` kare (`128x128 px`) heybetinde çizilir ancak `Chunk` dizisinde **yalnızca tek bir zemin karesi (`1x1`)** kaplar. **Y-Sorting / Custom Pivot (`Transparency Sort Axis`)** tekniği sayesinde sunağın etkileşim karesinin üstündeki (`Y < altarPivotY`) Yugg'lar heykelin arkasından geçer, etkileşim karesine (`Y >= altarPivotY`) gelen Yugg'lar ise sunağın ön merdivenlerinden yukarı çıkıyormuş gibi sunağın önünde/üstünde çizilir.
  - `16x16 px` (Dünya/Harita Çizim Ölçeği): Yugg işçileri (`yugg_walk_24x24.png` — 4 kare `96x24` yürüme animasyonu dokusu, GPU üzerinde `16x16` dünya birimi olarak çizilir), hayvanlar, küçük bitkiler ve vagonlar (32x32 karenin içinde ferah hareket alanı sağlar).
  - `8x8 px`: Taşınan cevherler ve mikro durum ikonları.

### 2.1. UI / UX ve Görsel Panel Tasarım İlkeleri (Minimalist & Sıfır Yazı Kalabalığı Kuralı)
- **Gereksiz Yazı ve Açıklama Yasağı:** Oyun içi yönetim pencerelerinde (Maden, Depo, İşçi, Dökümhane vb.) oyuncuyu yoran uzun açıklama cümleleri, tablo sütun başlıkları (`TUNEL`, `CIKARILAN CEVHER`, `ICERIDEKI / ATANAN YUGG`), parantez içi talimatlar (`[Degistir]`, `(Tikla)`, `[Surukle]`, `Iceride:` vb.) veya pasif/gri uyarı kutuları **kesinlikle yazılmaz**.
- **Sıfır (`0`) Olan Stokların Gizlenmesi:** Maden iç rezervi, Depo veya üretim binalarının stok göstergelerinde miktarı `0` olan materyaller ekranda yer kaplamaz; **yalnızca mevcut miktarı `> 0` olan kaynaklar** gösterilir (hiç stok yoksa stok kutusu tamamen gizlenir).
- **Sayısal, İkon ve Açılır Menü (Dropdown) Odaklı Gösterim:** Kapasite ve işçi sayıları uzun kelimeler yerine doğrudan ikonlar ve net rakamlarla (`0 / 5`, `1.Tunel`, `2.Tunel`, `3.Tunel`) ifade edilir; kaynak seçimleri döngüsel tıklama yerine temiz **aşağı açılır (dropdown) seçim menüsüyle** yapılır.
- **Tipografi ve Renk Paleti:** Koyu arduvaz/gece mavisi arka planlar üzerinde göz yormayan, şık kontrastlı renkler (altın sarısı başlıklar, buz mavisi seviye bilgileri, zümrüt yeşili/yakut kırmızısı aksiyon butonları) kullanılır.

---

## 3. Veri Odaklı ECS: Kaynak İşleme, Lojistik (Faz 3), İlahi İstek/Lord Türleri (Faz 4) ve Koloni (Faz 5-7)
1. **3 Seviyeli Depolama Binaları (`StorageManager`), Maden/İşleme ve Basit Lojistik (`YuggColonyManager` - Faz 3):**
   - **3 Seviyeli Depo Mimarisi:** Depolar Seviye 1 olarak inşa edilir ve Seviye 2 -> Seviye 3 olarak yükseltilebilir (`storage_lvl1.png`, `storage_lvl2.png`, `storage_lvl3.png`). Test kapasiteleri (daimi değildir): Seviye 1 = `500`, Seviye 2 = `1.500`, Seviye 3 = `5.000`.
   - **İşçi Yönetim Paneli ve Lojistik Akışı:**
     - **Yüzey Toplayıcıları (`Kaynak -> Depo`):** Yönetim panelinden `Bakır`, `Mermer`, `Bazalt` veya `Yabani Mantar` toplama görevine (`+`/`-`) atanan Yugg'lar haritadaki en yakın kaynağa yürür, kazar, sırtında `10x10 px` kaynak ikonuyla en yakın boş Depoya götürüp bırakır.
     - **Madenciler & Dökümhane/İşleme (`Maden -> Depo -> İşleme -> Depo` - Faz 3.3 & 3.4):** Doğal mağaranın Maden binasına imar edilmesi, seviyeli cevher havuzu, Dökümhane (`Smeltery`) ile ham cevherin **Arıtılmış Metal** ve yan ürün **Cüruf (Slag)** olarak işlenmesi.
     - **Sunak Taşıyıcıları (`Depo -> Sunak`):** Yönetim panelinden `Sunak Taşıyıcısı` görevine atanan Yugg'lar, panelde seçili olan kaynağı Depodan çeker ve Merkezi Altın Sunağa `(32, 32)` götürerek Kadim Lord'a sunar.
2. **Merkezi Sunu Sunağı (`CentralAltar`), Kadim Lord Türleri ve Teknoloji Sistemi (Faz 4):**
   - Faz 3'te kurulan kaynak çıkarma ve işleme zincirine göre şekillenen farklı **Kadim Lord Türleri**, aşamalı İlahi İstek (`DivineDemand`) kotaları, teknoloji/mucize kilitleri ve her sunu tamamlandığında komşu Chunk'ın üzerindeki **Kara Bulutun** kalkması.
   - **Önemli Not (Test Değerleri):** Depo kapasiteleri ve İlahi İstek (Divine Demand) tablolarındaki kota miktarları **sadece test amaçlıdır ve daimi (nihai oyun dengesi) değildir**.
3. **Yugg Biyoloji/Psikoloji Motoru (Faz 5) ve İleri Lojistik Evrimi (Faz 6):**
   - `Individual Yugg` sınıfı/nesnesi yoktur. Tüm Yugg'lar düz dizilerde (`float[] tilePosX`, `float[] tilePosY`, `byte[] jobRoles`, `byte[] carriedItemType`, `short[] carriedItemAmount`, `byte[] fear`, `byte[] obedience`, `byte[] satisfaction`, `byte[] hunger`, `byte[] energy`) tutulur.
   - Manuel taşımadan (Faz 3) -> **Döküm Kanalları** ve **3-5 Lokomotifçi Yugg** tarafından işletilen **Raylı Vagon Hatlarına** (Faz 6) evrilir.

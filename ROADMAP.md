# Yugg Lord - Geliştirme Yol Haritası (ROADMAP.md)

Bu yol haritası, **Yugg Lord Oyun Tasarım Belgesi (GDD)** temel alınarak Veri Odaklı Tasarım (DOD/ECS) prensiplerine göre mikro-fazlara ayrılmıştır. Her faz benden onay alınarak kodlanır, birim testiyle doğrulanır ve GitHub'a commit edilir.

---

## Faz 1: Proje İskeleti, Chunk Grid Sistemi ve Yüzey Kaynakları [TAMAMLANDI]
- [x] **Faz 1.1 (Temel Grid & Mağara Altyapısı):** 64x64 SoA `Chunk`, sıfır-GC `WorldGrid`, yüzey madenleri (Mermer, Bakır) ve Chunk başına 1-3 Mağara sınırı (`35/35 Test Başarılı`).
- [x] **Faz 1.2 (Yüzey Kaynakları Güncellemesi & Mağara->Maden Sadeleştirmesi):**
  - Yüzey ve dağ kaynaklarına `Bazalt` ve `Yabani Mantar` eklendi.
  - `Chunk` içindeki mağara yapısı sadeleştirildi: Mağaralar imar edilene kadar doğal "Mağara", kaynak harcanıp imar edildiğinde ise "Maden Binası" (`convertCaveToMineBuilding` + `buildingEntityId`) olarak işaretleniyor (`42/42 Test Başarılı`).

## Faz 2: Ayrık Zaman Döngüsü (Simulation Tick vs Render Loop) ve Görsel Harita Önizleyici [TAMAMLANDI]
- [x] Sabit zaman adımlı (`SimulationClock` - 20 TPS oyun içi zaman) simülasyon motoru (`SimulationEngine`) ile değişken FPS'li çizim döngüsünün ayrılması (`8/8 Test Başarılı`).
- [x] Duraklatma (`Pause`), oyun hızlandırma (`SpeedMultiplier` 2x/5x) ve `Spiral of Death` (donma/lag anında kilitlenme) koruması.
- [x] Pixel Art doku işleme (`dirt`, `stone`, `cave`, `24x24` yüzey hammaddeleri: `copper_24`, `marble_24`, `basalt_24`, `mushroom_24`, `yugg_walk_24x24` ve `128x128` Y-Sort `altar_golden_128`) ve canlı 2D Görsel Harita Önizleyicisi (`MapPreviewApp` + `run_preview.bat`):
  - `WASD` kamera kontrolü, `Mouse Wheel` ile Makro (Song of Syx) ve Mikro (Mindustry) zoom geçişi.
  - `Mouse Hover` kare denetçisi (Dünya/Chunk koordinatı, zemin, yüzey kaynağı ve mağara/maden durumu).
  - `Sol Tık` ile doğal mağarayı "Maden Binası"na imar etme ve yüzey madeni kazma etkileşimi.

## Faz 3: Kaynakların Çıkarılıp İşlenmesi, 3 Seviyeli Depo, Maden Sistemi ve Lojistik Ağı
- [x] **Adım 3.1 (Merkezi Sunak, Tek Chunk Başlangıç ve Dinamik Kara Bulut Açılımı):**
  - Chunk boyutu `64x64` (`0..63` lokal indeks, `4096` kare) olarak güncellendi.
  - Oyun başlarken sadece **tek bir Chunk (`Chunk(0, 0)`)** açılır; tam ortasında `(32, 32)` `1x1` Y-Sort Pivot karesinde **Merkezi Altın İlahi Sunak (`CentralAltar`)** ve kural gereği başlangıç Chunk'ında **sadece 1 adet doğal Mağara** bulunur (`26/26 Test Başarılı`).
  - Açılmamış komşu Chunk'lar **Kara Bulutlar** ile kaplıdır; her İlahi Sunu tamamlandığında komşu Chunk'lardan rastgele 1 tanesi o sırada prosedürel olarak (**1 ila 3 doğal mağara** ile) üretilir ve açılır (`unlockRandomAdjacentChunk`).
- [x] **Adım 3.2 (Güncellenen Görseller, 3 Seviyeli Depo `StorageManager`, Basit Lojistik Ağı ve İşçi Yönetim Paneli):**
  - Yeni `24x24` yüzey kaynağı görselleri (`copper_24.png`, `marble_24.png`, `basalt_24.png`, `mushroom_24.png`) entegre edildi.
  - 3 Seviyeli Depo Binası (`Seviye 1: 500 -> Seviye 2: 1500 -> Seviye 3: 5000` test kapasiteli) ve 3 aşamalı izometrik pixel-art depo dokuları (`storage_lvl1.png`, `storage_lvl2.png`, `storage_lvl3.png`) entegre edildi (`24/24 Test Başarılı`).
  - Etkileşimli **İşçi, Toplama ve Depo Yönetim Paneli** (`TAB` tuşu veya nüfus barının hemen altındaki yeşil `[TAB: Isci & Depo]` kutucuğu): Boşta Yugg'ları `Bakır/Mermer/Bazalt/Mantar Toplayıcı (Kaynak -> Depo)` veya `Sunak Taşıyıcısı (Depo -> Sunak)` görevlerine `+`/`-` ile atama, Sunağa taşınacak kaynağı seçme ve Depo seviyesini yükseltme.
  - Üstte her zaman görünür `Yugg Nüfusu` göstergesi ve sadece `F11` tuşuna basıldığında açılan teknik bilgi pencereleri.
- [x] **Adım 3.3 (6 Seviyeli Tünelli Maden Binası `MineManager`, Derin Cevherler ve Maden Lojistiği):**
  - Doğal mağaranın kaynak harcanarak **Maden Binasına (Mine)** dönüştürülmesi ve 6 Seviyeli Maden Sistemi (`50/50 Test Başarılı`).
  - Seviyeye göre açılan maden cevherleri:
    - **1. Seviye:** `Bakır, Bazalt, Mermer`
    - **2. Seviye:** `Bakır, Bazalt, Mermer, Kömür`
    - **3. Seviye:** `Bakır, Bazalt, Mermer, Kömür, Kalay`
    - **4. Seviye:** `Bakır, Bazalt, Mermer, Kömür, Kalay, Demir`
    - **5. Seviye:** `Bakır, Bazalt, Mermer, Kömür, Kalay, Demir, Bramit (Evrene özgü element)`
    - **6. Seviye:** `Bakır, Bazalt, Mermer, Kömür, Kalay, Demir, Bramit, Ramtin (Evrene özgü element)`
  - **Tünel ve İçeride Çalışan Yugg Mimarisi:**
    - Seviye 1'de `1 tünel`, Seviye 2 ve sonrasında kaynak harcayarak `Seviye + 2` maksimum tünel açma (S2: 4, S3: 5, S4: 6, S5: 7, S6: 8 tünel) ve her tünelden istenilen açık cevheri (aynı veya farklı) çıkarabilme.
    - Tünel başına maksimum Yugg sınırı = `5 * Maden Seviyesi` (S1: 5, S2: 10, ..., S6: 30 -> S6 madende 8 tünel * 30 = maks `240 Yugg`).
    - Tünele atanan Yugg'un yürüyerek madene girmesi, içerideyken haritadan kaybolması (içeride Yugg yoksa üretim olmaması), çıkan cevherlerin madenin kendi iç rezervinde birikmesi ve **Maden Taşıyıcısı (`Maden -> Depo`)** Yugg'ların gelip rezervleri Depoya taşıması.
  - Madene tıklandığında yanında açılan, fareyle ekranın istenilen yerine taşınabilen **Sürüklenebilir Maden & Tünel Yönetim Penceresi** (Aşağı açılır `Dropdown` cevher seçim menüsü, sadece `> 0` olan iç rezervlerin gösterildiği ve gereksiz yazıların/başlıkların arındırıldığı sade UI standardı).
- [ ] **Adım 3.4 (Kaynakların İşlenmesi: Dökümhane, Taş Ocağı/Atölye ve Cüruf `Slag` Üretim Zinciri):**
  - Ham cevherlerin ve taşların işlenerek ileri materyallere (**Arıtılmış Metal, Bazalt Blok** vb.) dönüştürülmesi.
  - Dökümhane (Smeltery) yan ürünü olarak **Cüruf (Slag)** çıkması, atık sahasına tahliye edilmezse üretimin tıkanması (darboğaz mekaniği) ve lojistik akışının (`Depo -> İşleme Binası -> Depo`) tamamlanması.

## Faz 4: İlahi İstekler (Divine Demand), Kadim Lord Türleri ve Teknoloji Sistemi
- [ ] **Kadim Lord Türleri (Lord Archetypes):** Farklı karakter ve talep eğilimlerine sahip Kadim Lord türleri (örn. Savaş/Metal odaklı Lord, İnşa/Anıt odaklı Lord, Ritüel/Kurban ve Mantar İksiri odaklı Lord).
- [ ] **İlahi İstek (`DivineDemand`) ve Aşamalı Kota Veri Yapısı:** Faz 3'te kurulan hammadde, maden cevheri ve işlenmiş ürün zincirine göre şekillenen aşamalı kotalar ve Yugg kurban talepleri. *(Not: İstek miktarları test aşamasında geçici değerlerdir, daimi değildir!)*
- [ ] **Teknoloji & Mucize Sistemi ve Eskalasyon Döngüsü:** İlahi Sunu tamamlandığında yeni bina/üretim teknolojilerinin veya ilahi lütufların açılması, rastgele bir komşu Chunk'ın üzerindeki **Kara Bulutun** kalkması ve bir sonraki isteğin zorlaşarak gelmesi.
- [ ] **Görsel Önizleyici (`MapPreviewApp`) Lord & Teknoloji HUD Paneli:** Seçili Lord türü, aktif İlahi İstek ilerleme çubukları ve açılan teknolojilerin arayüzde gösterilmesi.

## Faz 5: Veri Odaklı Yugg Kolonisi (ECS: Biyoloji, Psikoloji, İtaat ve Nüfus Artışı)
- [ ] 1.000+ Yugg'u tekil nesne oluşturmadan (`SoA` ilkel dizilerle) yöneten biyoloji ve psikoloji motoru: **Korku**, **İtaat**, **İş Tatmini**, **Açlık** ve **Dinlenme**.
- [ ] **İtaat Barı Mekaniği:** Heykel/tapınak etkisi; itaat düştüğünde verim kaybı, panik, birbirine saldırma, delirme veya koloniyi terk etme durum makineleri.
- [ ] Göç ve Doğum sistemiyle nüfus artışı ve barınma ihtiyacı.

## Faz 6: İleri Lojistik Evrimi (Döküm Kanalları -> Raylı Vagonlar & Lokomotifçi Yugg)
- [ ] **Kademe 1 (Manuel Lojistik - Faz 3'te Temeli Kuruldu):** Taşıyıcı Yugg'ların Grid üzerinde çarpışma motoru olmadan sırtlarında materyal taşıması.
- [ ] **Kademe 2 (Döküm Kanalları):** Sıvı/eriyik veya dökme materyallerin yönlü ızgara kanallarından akışı.
- [ ] **Kademe 3 (Raylı Vagon & Lokomotif Sistemi):** Yönlü rayların inşası ve yüzlerce taşıyıcı Yugg yerine sadece **3-5 Lokomotifçi Yugg** tarafından işletilen yüksek kapasiteli vagonların hat üzerinde hareketi.

## Faz 7: Dağ Tarımı (Mantar Ekosistemi) ve Mağara Faunası (Böcek & Kertenkele)
- [ ] Dağ/engebe ve nemli mağara mantar çiftlikleri (Besin, Tıbbi Merhem, Mantar Likörü ve Makineler için Biyo-Yakıt üretimi).
- [ ] Mağara ve taşlık arazi faunası: Taş kabuklu böcek sürüleri ve fantastik kertenkelelerin avlanması (et/protein) veya evcilleştirilerek ağır yük taşımacılığında binek/yük hayvanı olarak kullanılması.

## Faz 8: LibGDX Görselleştirme, Makro/Mikro UI ve Mouse Hover Denetçisi
- [ ] Mikro Görünüm: Izgara kareleri, yönlü raylar/kanallar, Yugg sırtındaki ve vagonlardaki yüklerin görsel temsili + Mouse üzerine gelindiğinde (Hover) taşınan materyal ve miktarın gösterilmesi.
- [ ] Makro Görünüm: Uzaklaşıldığında ısı, lojistik yoğunluğu, tehlike bölgeleri ve verim haritaları + ekran kenarlarında sabit, şatafatsız veri panelleri (stoklar, ölüm/doğum, ilahi kota yüzdesi).

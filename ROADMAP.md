# Yugg Lord - Geliştirme Yol Haritası (ROADMAP.md)

Bu yol haritası, **Yugg Lord Oyun Tasarım Belgesi (GDD)** temel alınarak Veri Odaklı Tasarım (DOD/ECS) prensiplerine göre mikro-fazlara ayrılmıştır. Her faz benden onay alınarak kodlanır, birim testiyle doğrulanır ve GitHub'a commit edilir.

---

## Faz 1: Proje İskeleti, Chunk Grid Sistemi ve Yüzey Kaynakları [TAMAMLANDI]
- [x] **Faz 1.1 (Temel Grid & Mağara Altyapısı):** 32x32 SoA `Chunk`, sıfır-GC `WorldGrid`, yüzey madenleri (Mermer, Bakır) ve Chunk başına 1-3 Mağara sınırı (`35/35 Test Başarılı`).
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

## Faz 3: Merkezi Sunu Sunağı (Central Altar), 3 Seviyeli Depo, Toplama/Taşıma ve İlahi İstek (Lord) Sistemi
- [x] **Adım 3.1 (Merkezi Sunak, Tek Chunk Başlangıç ve Dinamik Kara Bulut Açılımı):**
  - Chunk boyutu `64x64` (`0..63` lokal indeks, `4096` kare) olarak güncellendi.
  - Oyun başlarken sadece **tek bir Chunk (`Chunk(0, 0)`)** açılır; tam ortasında `(32, 32)` `1x1` Y-Sort Pivot karesinde **Merkezi Altın İlahi Sunak (`CentralAltar`)** ve kural gereği başlangıç Chunk'ında **sadece 1 adet doğal Mağara** bulunur (`26/26 Test Başarılı`).
  - Açılmamış komşu Chunk'lar **Kara Bulutlar** ile kaplıdır; her İlahi Sunu tamamlandığında komşu Chunk'lardan rastgele 1 tanesi o sırada prosedürel olarak (**1 ila 3 doğal mağara** ile) üretilir ve açılır (`unlockRandomAdjacentChunk`).
- [x] **Adım 3.2 (Görsel İyileştirme, 3 Seviyeli Depo `StorageManager`, Basit Lojistik `YuggColonyManager` ve İşçi Yönetim Paneli):**
  - Yeni `24x24` yüzey kaynağı görselleri (`copper_24.png`, `marble_24.png`, `basalt_24.png`, `mushroom_24.png`) entegre edildi.
  - 3 Seviyeli Depo Binası (`Seviye 1: 500 -> Seviye 2: 1500 -> Seviye 3: 5000` test kapasiteli) ve 3 aşamalı izometrik pixel-art depo dokuları (`storage_lvl1.png`, `storage_lvl2.png`, `storage_lvl3.png`) entegre edildi (`24/24 Test Başarılı`).
  - Etkileşimli **İşçi, Toplama ve Depo Yönetim Paneli** (`TAB` tuşu veya nüfus barının hemen altındaki yeşil `[TAB: Isci & Depo]` kutucuğu): Boşta Yugg'ları `Bakır/Mermer/Bazalt/Mantar Toplayıcı (Kaynak -> Depo)` veya `Sunak Taşıyıcısı (Depo -> Sunak)` görevlerine `+`/`-` ile atama, Sunağa taşınacak kaynağı seçme ve Depo seviyesini yükseltme.
  - Üstte her zaman görünür `Yugg Nüfusu` göstergesi ve sadece `F11` tuşuna basıldığında açılan teknik bilgi pencereleri.
- [ ] **Adım 3.3 (İlahi İstek `DivineDemand` ve Kota Veri Yapısı + Eskalasyon Döngüsü):** Kadim Lord'un aşamalı hammadde/lüks mal kotaları, Yugg kurban talepleri ve istek tamamlandığında teknoloji/mucize kilidi açıp rastgele komşu Chunk'ın kara bulutunu kaldıran `20 TPS` simülasyon entegrasyonu. *(Not: İstek miktarları şu an sadece test amaçlıdır, daimi değildir!)*
- [ ] **Adım 3.4 (Görsel Önizleyici Sunak HUD Paneli ve Birim Testleri):** `MapPreviewApp` üzerinde aktif İlahi İstek çubuklarının gösterilmesi ve test etkileşimi.

## Faz 4: Veri Odaklı Yugg Kolonisi (ECS: Biyoloji, Psikoloji ve İş Gücü)
- [ ] 1.000+ Yugg'u tekil nesne oluşturmadan (`SoA` ilkel dizilerle) yöneten ECS yapısı.
- [ ] Psikoloji ve İhtiyaç Motoru: **Korku**, **İtaat**, **İş Tatmini**, **Açlık** ve **Dinlenme**.
- [ ] İtaat Barı mekaniği: Heykel/tapınak etkisi; itaat düştüğünde verim kaybı, panik, birbirine saldırma, delirme veya koloniyi terk etme durum makineleri.
- [ ] İş Gücü Hiyerarşisi ve Atama: Yugg'ları yönetim panelinden veya doğrudan kapasiteli binalara/hatlara atama sistemi (`Madenci`, `Taşıyıcı`, `Mantar Çiftçisi`, `Dökümcü`, `Lokomotifçi`).
- [ ] Göç ve Doğum sistemiyle nüfus artışı.

## Faz 5: Maden Binası (Mağara İmarı), Dökümhane ve Cüruf (Slag) Üretim Zinciri
- [ ] Doğal mağaranın kaynak harcanarak **Maden (Mine)** binasına dönüştürülmesi.
- [ ] Maden Binası Seviye Sistemi (Level 1..6+): Seviye arttıkça alt seviye kaynakların (örn. Bazalt, Kireç) üretimi devam ederken yeni açılan cevherlerin (örn. Demir ve evrene özgü cevherler) ilk başta düşük çıkma oranıyla üretim havuzuna eklenmesi.
- [ ] Dökümhane (Smeltery) düğüm mantığı: Ham cevherin işlenip **Arıtılmış Metal** ve yan ürün olarak **Cüruf (Slag)** üretmesi.
- [ ] Darboğaz mekaniği: Cüruf atık sahasına tahliye edilmezse dökümhanenin kilitlenmesi; ileri ocak araştırmasıyla cürufun tekrar eritilmesi.

## Faz 6: Lojistik Evrimi (Manuel Taşıma -> Döküm Kanalları -> Raylı Vagonlar)
- [ ] **Kademe 1 (Manuel Lojistik):** Taşıyıcı Yugg'ların Grid üzerinde çarpışma motoru olmadan sırtlarında materyal taşıması.
- [ ] **Kademe 2 (Döküm Kanalları):** Sıvı/eriyik veya dökme materyallerin yönlü ızgara kanallarından akışı.
- [ ] **Kademe 3 (Raylı Vagon & Lokomotif Sistemi):** Yönlü rayların inşası ve yüzlerce taşıyıcı Yugg yerine sadece **3-5 Lokomotifçi Yugg** tarafından işletilen yüksek kapasiteli vagonların hat üzerinde hareketi.

## Faz 7: Dağ Tarımı (Mantar Ekosistemi) ve Mağara Faunası (Böcek & Kertenkele)
- [ ] Dağ/engebe ve nemli mağara mantar çiftlikleri (Besin, Tıbbi Merhem, Mantar Likörü ve Makineler için Biyo-Yakıt üretimi).
- [ ] Mağara ve taşlık arazi faunası: Taş kabuklu böcek sürüleri ve fantastik kertenkelelerin avlanması (et/protein) veya evcilleştirilerek ağır yük taşımacılığında binek/yük hayvanı olarak kullanılması.

## Faz 8: LibGDX Görselleştirme, Makro/Mikro UI ve Mouse Hover Denetçisi
- [ ] Mikro Görünüm: Izgara kareleri, yönlü raylar/kanallar, Yugg sırtındaki ve vagonlardaki yüklerin görsel temsili + Mouse üzerine gelindiğinde (Hover) taşınan materyal ve miktarın gösterilmesi.
- [ ] Makro Görünüm: Uzaklaşıldığında ısı, lojistik yoğunluğu, tehlike bölgeleri ve verim haritaları + ekran kenarlarında sabit, şatafatsız veri panelleri (stoklar, ölüm/doğum, ilahi kota yüzdesi).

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
- [x] Pixel Art doku işleme (`dirt`, `stone`, `cave`) ve canlı 2D Görsel Harita Önizleyicisi (`MapPreviewApp` + `run_preview.bat`):
  - `WASD` kamera kontrolü, `Mouse Wheel` ile Makro (Song of Syx) ve Mikro (Mindustry) zoom geçişi.
  - `Mouse Hover` kare denetçisi (Dünya/Chunk koordinatı, zemin, yüzey kaynağı ve mağara/maden durumu).
  - `Sol Tık` ile doğal mağarayı "Maden Binası"na imar etme ve yüzey madeni kazma etkileşimi.

## Faz 3: Merkezi Sunu Sunağı (Central Altar) ve İlahi İstek (Lord) Sistemi
- [ ] Harita merkezine `(0, 0)` devasa Sunu Sunağının yerleştirilmesi.
- [ ] Kadim Lord'un aşamalı İlahi İstek (Divine Demand) veri yapısı: Hammadde/Lüks mal kotaları (örn. 500 Bazalt Blok, 200 Parlayan Mantar Özütü, 1000L Mantar Likörü) ve Yugg kurban talepleri.
- [ ] İstek tamamlandığında teknoloji/mucize kilidi açan Ödül ve Eskalasyon (zorluk artışı) döngüsü.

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

# Yugg Lord

**Yugg Lord**, oyuncunun uykusundan yeni uyanmış kadim tanrıları (**"Lord"**) yönettiği; dağlarda ve engebeli arazide yaşayan gri tenli, cüce yapılı ve fanatik bir sadakatle çalışan **Yugg** ırkını idare ettiği **2D Pixel Mikro-Lojistik (Mindustry)** ve **Makro-Koloni (Song of Syx)** simülasyonudur.

> **Teknolojik Tavan:** En fazla Orta Çağ / Endüstri-öncesi ilkel mekanik düzey (İlkel maden aletleri, döküm kanalları, taş ocakları, biyo-yakıtlı/mekanik raylı vagonlar ve lokomotifçi Yugg'lar).

---

## Temel Oynanış Döngüsü (Core Loop)
1. **Tek Chunk Başlangıç ve Kara Bulutlar:** Oyun başlarken tüm harita açılmaz; yalnızca `64x64` (`0..63`) boyutundaki başlangıç Chunk'ı (`Chunk(0, 0)`) açıktır. Bu başlangıç Chunk'ının tam ortasında `(32, 32)` **Merkezi Altın Sunu Sunağı** ve kural gereği **sadece 1 adet doğal Mağara** bulunur. Açılmamış diğer tüm Chunk'ların üzerinde **Kara Bulutlar** vardır.
2. **İlahi İstek (Divine Demand):** Kadim Lord; kurban, hammadde veya işlenmiş lüks mallar talep eder *(Not: Şu anki istek miktarları test amaçlıdır, daimi değildir)*. Zaman kısıtlaması yoktur ancak kota tamamlanmadan yeni teknolojiler ve kara bulutlu komşu Chunk'lar açılamaz.
3. **Üretim, Depolama ve Çıkarma:** Yugg'lar ilkel aletlerle yüzeyden (Mermer, Bakır, Bazalt) ve katmanlı mağaralardan maden çıkarır; üretilen hammaddeler ve eşyalar **Depolama Binalarına (Storage)** veya diğer üretim zincirlerine taşınır.
4. **Lojistik Evrimi:** Başlangıçta her cevheri sırtında taşıyan yüzlerce Yugg, teknolojiler açıldıkça yerini **döküm kanallarına** ve sadece **3-5 lokomotifçi Yugg** tarafından işletilen **raylı vagon hatlarına** bırakır. Madenden çıkan ham cevher dökümhaneye gider; çıkan **cüruf (slag)** atık sahasına yığılır (ilerideki ocak gelişimleriyle tekrar eritilebilir), arıtılmış metal ise Depolara veya atölyelere akar.
5. **İlahi Sunu (Depodan -> Sunağa):** Lord'un aktif isteğine göre materyaller **Depolama Binasından -> Merkezi Sunu Sunağına** taşınır ve Lord'a sunulur.
6. **Ödül, Eskalasyon ve Yeni Chunk Açılımı:** Sunu tamamlandığında yeni inşa teknolojileri/mucizeler açılır ve mevcut açık bölgeye komşu kapalı Chunk'lardan **rastgele 1 tanesinin üzerindeki Kara Bulut kalkarak** o Chunk o sırada (**1 ila 3 doğal mağara** ile) oluşturulur.

---

## Temel Mekanik Sütunlar
- **A. Yugg Biyolojisi ve Psikolojisi (1.000+ Nüfus):**
  - Duygusal eksen: **Korku**, **İtaat** ve **İş Tatmini**.
  - Fiziksel ihtiyaçlar: Barınma, besin (mantar, böcek proteini, dağ tarımı), dinlenme.
  - Ruhsal ihtiyaçlar: Heykeller, tapınaklar ve ritüellerle beslenen **İtaat Barı**. İtaat düşerse verim çakılır, panik başlar, Yugg'lar birbirine saldırır, delirir veya koloniyi terk eder.
  - İş Gücü Hiyerarşisi: Yönetim sekmesinden veya doğrudan binalara/üretim bantlarına kapasite dahilinde Yugg atama.
- **B. Katmanlı Mağara Jeolojisi ve Yapısal Tehlikeler:**
  - Her Chunk'ta **1 ila 3 adet Mağara** bulunur. Derinlik ve geliştirmelere göre **Bazalt, Kükürt, Manyetik Cevher, Fosil Yatakları ve Parlayan Kristaller** çıkarılır.
  - Dinamik Felaketler: **Zehirli gaz sızıntıları, magma cepleri ve yer altı akiferleri (su patlamaları)**.
- **C. Tarım ve Mağara Faunası:**
  - Dağ/engebe koşullarına uygun çeşitli **Mantar** türleri (besin, tıbbi merhem, mantar likörü ve makineler için biyo-yakıt).
  - **Taş kabuklu böcek sürüleri ve fantastik kertenkeleler:** Avlanarak et kaynağı olur veya evcilleştirilerek ağır yük taşımacılığında binek/yük hayvanı olarak kullanılır.
- **D. Makro & Mikro Perspektif (UI/UX):**
  - **Makro (Song of Syx):** Tek tuşla uzaklaşarak binlerce Yugg'u, genel ısıyı, lojistik yoğunluğunu, tehlike bölgelerini ve üretim verimini şematik simgelerle izleme; kenarlarda sade, veri odaklı bilgi panelleri.
  - **Mikro (Mindustry):** Yakınlaşıldığında her ızgara karesini, yönlü ray/vagon hatlarını, Yugg'ların sırtında veya vagonlarda taşınan tekil/çoğul eşyaları görme ve fare (mouse hover) ile ne taşındığını inceleme.

---

## Teknik Prensipler ve Görsel Ölçek Standartları
- **Dil & Çerçeve:** Java 21 + LibGDX (Saf kod, sıfırdan inşa)
- **Veri Odaklı Mimari (DOD / ECS):** Binlerce Yugg, vagon ve lojistik eşyası için sıfır nesne yükü (`byte[]`, `short[]`, `int[]` SoA dizileri).
- **Ayrık Zaman Döngüsü:** Oyun içi zaman/simülasyon mantığı (`20 TPS` - duraklatılabilir ve hızlandırılabilir) ve Ekran Çizimi (`60+ FPS`) birbirinden bağımsızdır.
- **Sıfır Fizik Motoru:** Tüm hareketler, vagon rayları ve lojistik akışı Grid/Chunk indeksleri üzerinden mantıksal olarak hesaplanır.
- **Pixel Art Ölçek Hiyerarşisi:**
  - `128x128 px` (Görsel) / `1x1 Kare` (Mantıksal Etkileşim & Y-Sorting): Merkezi Altın Sunu Sunağı (`altar_golden_128.png`) görsel olarak `4x4` kare boyutundadır ancak haritada **sadece tek bir zemin karesi** kaplar; Y-Sorting (Custom Pivot) ile Yugg'lar heykelin arkasından yürüyebilir ve ön merdiven karesinden sunağın üstüne çıkıyormuş gibi etkileşime girer.
  - `48x48 px` (Harita Çizim Boyutu) / `1x1 Kare` (Etkileşim): Doğal Mağaralar / Maden Binaları (`cave_transparent.png`) ve **3 Seviyeli Depo Binaları** (`storage_lvl1.png` — Sundurmalı & Vinçli Depo, `storage_lvl2.png` — Taş Kemerli & Demir Kuşaklı Kiler Depo, `storage_lvl3.png` — Zırhlı & Rıhtımlı Gelişmiş Depo; `64x64 px` doku çözünürlüğü, haritada `1x1` kare üzerinde `48x48 px` merkezli çizilir).
  - `32x32 px`: Harita zemin kareleri (`dirt_32.png`, `stone_32.png`) ve standart binalar.
  - `24x24 px`: Yüzey hammaddeleri (`copper_24.png`, `marble_24.png`, `basalt_24.png`, `mushroom_24.png`) — `32x32` zemin karesinin merkezine `+4 px` kenar boşluğuyla çizilir.
  - `16x16 px` (Harita Dünya Boyutu): Yugg'lar (doku çözünürlüğü `24x24 px` 4 kare yürüme animasyonu - `yugg_walk_24x24.png`, harita üzerinde `16x16 px` alanda çizilir), mağara faunası (böcekler/kertenkeleler), küçük bitkiler ve raylı vagonlar.
  - `8x8` / `10x10 px`: Yugg sırtında veya vagonlarda taşınan cevherler ve durum ikonları.

## Hızlı Çalıştırma Betikleri
- **`run_tests.bat`**: Tüm birim testlerini (Faz 1 Grid/Chunk ve Faz 2 20 TPS Simülasyon Saati) derler ve konsolda çalıştırır.
- **`run_preview.bat`**: Görsel Harita ve Chunk Önizleyicisini (`MapPreviewApp`) açar (Üstte her zaman görünür `Yugg Nüfusu` göstergesi, `F11` ile teknik bilgi/hover pencerelerini açıp kapatma, `WASD`/`Shift` kamera, `Mouse Wheel` Mikro/Makro zoom, `Sol Tık` mağarayı Maden binasına imar etme, `U` komşu Chunk açma, `Boşluk` oyun içi zamanı duraklatma).

Detaylı dökümanlar:
- [ARCHITECTURE.md](./ARCHITECTURE.md) — Veri yapıları, bellek düzeni ve teknik mimari kararlar.
- [ROADMAP.md](./ROADMAP.md) — GDD'ye göre güncellenmiş mikro-faz geliştirme planı.

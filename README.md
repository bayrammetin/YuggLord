# Yugg Lord

**Yugg Lord**, oyuncunun uykusundan yeni uyanmış kadim tanrıları (**"Lord"**) yönettiği; dağlarda ve engebeli arazide yaşayan gri tenli, cüce yapılı ve fanatik bir sadakatle çalışan **Yugg** ırkını idare ettiği **2D Pixel Mikro-Lojistik (Mindustry)** ve **Makro-Koloni (Song of Syx)** simülasyonudur.

> **Teknolojik Tavan:** En fazla Orta Çağ / Endüstri-öncesi ilkel mekanik düzey (İlkel maden aletleri, döküm kanalları, taş ocakları, biyo-yakıtlı/mekanik raylı vagonlar ve lokomotifçi Yugg'lar).

---

## Temel Oynanış Döngüsü (Core Loop)
1. **İlahi İstek (Divine Demand):** Kadim Lord; kurban, hammadde veya işlenmiş lüks mallar talep eder *(örn. "500 bazalt blok, 200 parlayan mantar özütü veya 50 Yugg kurbanı")*. Zaman kısıtlaması yoktur ancak kota tamamlanmadan yeni teknolojiler ve ilahi lütuflar açılamaz.
2. **Üretim ve Çıkarma:** Yugg'lar ilkel aletlerle yüzeyden (Mermer, Bakır, Bazalt) ve katmanlı mağaralardan (Kükürt, Manyetik Cevher, Fosil, Parlayan Kristal) maden çıkarır; nemli mağaralarda ve dağ tepelerinde mantar yetiştirir, su kaynaklarını yönlendirir.
3. **Lojistik Evrimi:** Başlangıçta her cevheri sırtında taşıyan yüzlerce Yugg, teknolojiler açıldıkça yerini **döküm kanallarına** ve sadece **3-5 lokomotifçi Yugg** tarafından işletilen **raylı vagon hatlarına** bırakır. Madenden çıkan ham cevher dökümhaneye gider; çıkan **cüruf (slag)** atık sahasına yığılır (ilerideki ocak gelişimleriyle tekrar eritilebilir), arıtılmış metal ise Sunak veya atölyelere akar.
4. **İlahi Sunu (Sunu Sunağı):** Haritanın tam merkezindeki devasa **Sunu Sunağına** kaynaklar akar ve Lord'a sunulur.
5. **Ödül ve Eskalasyon:** Sunu tamamlandığında yeni inşa teknolojileri, mucizeler, nüfus patlaması veya kutsanmış heykeller açılır; bir sonraki döngüde Lord daha karmaşık üretim zincirleri ve yüksek kotalar talep eder.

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
  - `32x32 px`: Harita zemin kareleri (`dirt`, `stone`), yüzey maden yatakları ve binalar (Mağara/Maden ise vurgulama amaçlı `48x48 px` merkezli).
  - `16x16 px`: Yugg'lar, mağara faunası (böcekler/kertenkeleler), mantarlar/küçük bitkiler ve raylı vagonlar.
  - `8x8 px`: Yugg sırtında veya vagonlarda taşınan cevherler ve durum ikonları.

## Hızlı Çalıştırma Betikleri
- **`run_tests.bat`**: Tüm birim testlerini (Faz 1 Grid/Chunk ve Faz 2 20 TPS Simülasyon Saati) derler ve konsolda çalıştırır.
- **`run_preview.bat`**: Görsel Harita ve Chunk Önizleyicisini (`MapPreviewApp`) açar (`WASD` kamera, `Mouse Wheel` Mikro/Makro zoom, `Mouse Hover` kare denetçisi, `Sol Tık` mağarayı Maden binasına imar etme, `Boşluk` oyun içi zamanı duraklatma).

Detaylı dökümanlar:
- [ARCHITECTURE.md](./ARCHITECTURE.md) — Veri yapıları, bellek düzeni ve teknik mimari kararlar.
- [ROADMAP.md](./ROADMAP.md) — GDD'ye göre güncellenmiş mikro-faz geliştirme planı.

# Yugg Lord — Geliştirme Yol Haritası (ROADMAP.md)

Bu yol haritası, **Yugg Lord** projesini mevcut çalışan prototip/demo (v0.1) aşamasından **gerçek bir koloni simülasyonu ve karanlık fantezi oyununa** dönüştürmek üzere yeniden kurgulanmıştır.

Her aşama küçük, test edilebilir alt-adımlara bölünmüştür. İlerleyen süreçte ihtiyaç veya geri bildirim doğrultusunda ara fazlar eklenebilir; her alt-adım birim testleriyle doğrulanıp commit edilerek ilerlenir.

[Oynama ve derleme rehberi](README.md) · [Teknik mimari](ARCHITECTURE.md) · [Görsel ve ses kaynakları](assets/ART.md)

---

## Mevcut Temel: v0.1 Çalışan Demo İskeleti [TAMAMLANDI]

İlk sürümde oyunun teknik omurgası kuruldu ve `run_tests.bat ci` ile **289 kontrol** doğrulandı:
- [x] **Dünya & Zaman:** `64×64` SoA `Chunk` grid yapısı, 20 TPS sabit simülasyon döngüsü (`SimulationClock` / `SimulationEngine`), 1×/2×/5× hız ve duraklatma.
- [x] **LibGDX Masaüstü İstemcisi:** Tekil doku atlası (`Art`), 3/4 kaya-toprak geçişleri, makro katmanlar, sürüklenebilir paneller, ses altyapısı ve yerel kayıt (`GameSave`).
- [x] **Temel Koloni & Sunu Döngüsü:** Merkezi Altın Sunak, 6 seviyeli tünelli Maden (`MineManager`), 3 Lord seçimi (Korhan, Taşata, Morya) ve 7 sunuluk temel döngü (Aşama 10'da dokuza çıktı; sonuncudan sonra sunu paneli kapanır).

> **Neden Yeniden Planlandı?** v0.1 sürümünde Faz 3.4–8 mekanikleri hızlıca soyutlanarak eklendiği için birçok sistem fiziksel simülasyon yerine uzaktan "sihirli sayaçlarla" çalışıyor, tek depoya kilitli kalıyor, üretim zinciri derin cevherleri işlemiyor ve oyunda kaybetme riski ile görsel/işitsel oyun hissiyatı (game feel) eksik kalıyor. Aşağıdaki aşamalar bu eksikleri kökten gidermek üzere tasarlanmıştır.

---

## Aşama 1: Temel Hataların Giderilmesi ve Gerçek Fiziksel Simülasyon
*Amaç: Kodda tespit edilen kestirmeleri ve "sihirli" arka plan hesaplarını kaldırıp her aksiyonu haritada gözle görünür, fiziksel bir Yugg eylemine dönüştürmek.*

- [x] **1.1 — Çoklu Depo, Depo Yükseltme Bedeli ve Bina Yıkma:**
  - `StorageManager` ve tüm sistemlerdeki sabit tek depo (`slot 0`, `(35, 32)`) kilidinin kaldırılması; oyuncunun yeni **Depo** binaları inşa edebilmesi ve işçilerin/hatların en yakın uygun depoyu kullanması.
  - Bedelsiz çalışan Depo yükseltmesine (Seviye 1 → 2 → 3) gerçek kaynak maliyetleri eklenmesi.
  - Yanlış veya eski binaları kaldırabilmek için **Bina Yıkma (`demolish`)** ve kısmi kaynak iadesi mekaniğinin eklenmesi.
- [x] **1.2 — Fiziksel İnşa ve "Sihirli" Mekaniklerin Kaldırılması:**
  - **İnşa Süreci:** Yeni kurulan binaların anında belirmek yerine önce şantiye/iskele olarak yerleşmesi; Yugg'ların Depodan malzeme taşıyıp binayı fiziksel olarak inşa etmesi.
  - **Fiziksel Cüruf Lojistiği:** `Sites.drain()` içindeki uzaktan sihirli cüruf silme kodunun kaldırılması; Dökümhanede biriken cürufun Yugg'lar tarafından sırtlanıp **Atık Sahasına** fiziksel olarak taşınması (taşınmazsa dökümhanenin gerçekten tıkanması).
  - **Gerçek İhtiyaç Döngüsü:** Acıkan Yugg'un yemek (mantar/et) için Depoya/Aşevine yürümesi; yorulan Yugg'un olduğu yerde donmak yerine **Konut** binasına gidip dinlenmesi; korkan Yugg'un **Tapınak** ziyaret ederek veya merhem alarak sakinleşmesi.
  - **Fiziksel Avcılık & Evcilleştirme:** Hayvana tıklayınca uzaktan anında et ışınlanması yerine, atanan **Avcı/Bakıcı Yugg**'ların haritada hayvanın yanına yürüyüp avlaması (eti Depoya taşıması) veya besleyip evcilleştirmesi.
- [x] **1.3 — Engel Sakınmalı Yol Bulma (Pathfinding) ve Fiziksel Binekler:**
  - Kuş uçuşu düz çizgi yürüyüşünün (`moveTowardsTarget`) yerine binaların, kayaların, sunağın ve engellerin etrafından dolaşan ızgara tabanlı (A* / akış alanı) yol bulma sistemi.
  - Evcilleştirilen taş böceği ve kaya kertenkelelerinin görünmez bir sayaç (`mounts++`) yerine gerçek binek/yük hayvanı olarak atanıp yönetilebilmesi.

---

## Aşama 2: Derin Üretim Zinciri ve Oyuncu Kontrollü Lojistik
*Amaç: Derin madenlerden çıkan tüm cevherlere anlamlı bir işleme amacı kazandırmak ve lojistik ağ tasarımını oyuncunun eline vermek.*

- [x] **2.1 — Yakıtlı Dökümhane ve Derin Cevher İşleme Zinciri:**
  - Dökümhanenin eritme işlemleri için **Kömür** (veya Biyoyakıt) tüketmesi; yakıt yoksa üretimin durması.
  - Derin cevherlerin ham bırakılmayıp işlenmesi: **Bronz** (`Bakır + Kalay`), **Çelik** (`Demir + Kömür`), **Kadim Alaşım** (`Bramit / Ramtin`) gibi çok girdili üretim reçeteleri ve ilgili atölye/fırın seviyeleri.
  - Mevcut yapıların kendi giriş/çıkış tampon stoklarına (input/output buffer) sahip olması.
- [x] **2.2 — Oyuncu Çizimli Döküm Kanalları ve Gerçek Raylı Vagon Sistemi:**
  - `Routes.java`'daki tek tıkla otomatik BFS çiziminin yerine oyuncunun haritada kare kare **Döküm Kanalı** ve **Ray Hattı** döşeyebilmesi (Maden → Depo → Dökümhane → Depo arası esnek bağlantılar).
  - Vagonların hedefe varınca başa ışınlanması (`position = 0`) hatasının giderilmesi; vagonların ray üzerinde yük boşaltıp **fiziksel olarak geri dönmesi**, lokomotifçi Yugg ve yakıt tüketiminin hat üzerinde canlı takip edilmesi.

---

## Aşama 3: Kadim Lord Kimliği, Gerilim ve Stratejik İlerleme
*Amaç: "Kaybedilemeyen 4 dakikalık demo" yapısından çıkıp risk-ödül dengesi, gerilim ve tekrar oynanabilirlik sunan bir ana oyun döngüsü kurmak.*

- [x] **3.1 — Sunu Süresi, Lord Öfkesi ve Kaybetme Riski (Fail State):**
  - Her İlahi Sunu için **süre / sabır göstergesi** eklenmesi. Kota zamanında dolmazsa Lord'un öfkesinin artması (korku dalgası, maden sarsıntıları, üretim cezaları veya zorunlu kurban talebi).
  - İtaat tamamen çöktüğünde veya Lord sabrı tükendiğinde koloni dağılması ve gerçek bir **Yenilgi (Game Over)** ekranı (mevcut `yuggCount > 3` ölümsüzlük korumasının kaldırılması).
- [x] **3.2 — Korhan, Taşata ve Morya'nın Özgül Mekanikleri:**
  - 3 Lord'un yalnızca istedikleri malzeme listesiyle değil, oynanış tarzıyla ayrışması:
    - **Korhan (Savaş Lordu):** Ağır metal/alaşım odaklı; dökümhane hızı ve maden verimi yüksek ama cüruf ve kaza riski ağır.
    - **Taşata (Anıt Lordu):** Mimari, mermer/bazalt blok ve büyük anıt yapıları odaklı; yüksek itaat/barınma kapasitesi ama devasa yapı kotası.
    - **Morya (Ritüel Lordu):** Mantar ekosistemi, iksirler ve kanlı kurban odaklı; kurbanla geçici mucizeler/hızlandırmalar açabilen ama korku yönetimi kritik bir oynanış.
  - Sunu geçişlerinde ve kritik anlarda Lord'un kısa atmosferik mesaj/olay kartları.
- [x] **3.3 — Seçimli Lütuf / Teknoloji Sistemi ve Oyun Temposu:**
  - Her sunu tamamlandığında tek bir sabit ödül yerine **2–3 Lütuf/Teknoloji kartından birini seçme** imkânı (farklı stratejik oyun stilleri).
  - 6 sunuluk ana oyunun 3–4 dakika yerine tatmin edici bir **20–40 dakikalık** yükselen gerilim eğrisine dengelenmesi.
- [x] **3.4 — v0.8.1 sunu dengesi ve sabır uyarısı.** Üç Lord’un yedi sunusu ölçüldü, Korhan’ın üçüncü sunusundaki kömür kotası ayarlandı ve son 30 saniyeye görsel uyarı ile tek seferlik ses eklendi. [Ölçüm sonuçları](docs/oynanis-dengesi.md)

---

## Aşama 4: Atmosfer, Görsel Cila ve Ses Tasarımı (Game Feel / Juice)
*Amaç: Statik harita hissini kırıp karanlık fantezi atmosferini her tıklamada ve her üretimde hissettirmek.*

- [x] **4.1 — Parçacık Efektleri ve Yüzen Bildirimler:**
  - Dökümhane bacalarından duman ve kıvılcım, taş/maden kazarken toz parçacıkları, sunak sunularında altın parıltısı, kurban ve maden kazalarında kırmızı/duman uyarı efektleri.
  - Kaynak teslimatlarında, harcamalarda ve üretim tamamlandığında kare üzerinde kısa süreli yüzen `+10 Bakır`, `-15 Bazalt` bildirimleri ve kritik anlarda hafif kamera tepkisi.
- [x] **4.2 — Yaşayan Dünya Görselliği:**
  - Açılmamış Chunk'ların üzerindeki Kara Bulutların statik boşluk yerine **hareketli karanlık sis/bulut katmanı** olarak çizilmesi ve Chunk açılırken dağılma animasyonu.
  - Ocak, dökümhane, tapınak ve altın sunak çevresinde sıcak/mistik ışık auraları ve çalışan binalarda canlı animasyon durumları.
- [x] **4.3 — Ortam Sesi ve Zenginleştirilmiş Ses Efektleri:**
  - Kısılabilir karanlık fantezi ortam sesi (dağ rüzgârı / derin uğultu).
  - Kazma, inşa, dökümhane, raylı vagon, maden tehlikesi, isyan/panik ve sunu tamamlanma ses efektleri.

---

## Aşama 5: Keşif, Yaşayan Harita ve Arayüz Ergonomisi
*Amaç: Yeni bölge açmayı gerçek bir keşif ödülüne dönüştürmek ve büyük kolonilerin yönetimini rahatlatmak.*

- [x] **5.1 — Yeni Bölgelerde Keşif Unsurları:**
  - Açılan yeni Chunk'larda yalnızca standart zemin ve mağara yerine: **Kadim Harabeler** (incelendiğinde tek seferlik nadir cevher/bilgi veren), **Zengin ama Tehlikeli Damarlar** ve bölgeyi koruyan/etkileyen **Mağara Faunası yuvaları**.
- [x] **5.2 — Arayüz Cilası, Ekonomi Görünürlüğü ve Teknik Sağlamlaştırma:**
  - Ekran köşesinde tıklanabilir **Küçük Harita (Minimap)** ve son önemli gelişmeleri gösteren daraltılabilir **Olay Günlüğü (Event Log)**.
  - Depo/Ekonomi panelinde kaynakların dakikalık üretim-tüketim akışı (`+18/dk`, `-12/dk`) ile darboğazların net görünmesi.
  - Düşük çözünürlük / farklı ekran ölçeklerinde panel yerleşim doğrulaması, kalabalık kolonide FPS/TPS performans ölçümü ve kayıt dosyası (`GameSave`) sürüm uyumluluğu.

---

## Aşama 6: Yayına Hazırlık
*Amaç: İlerlemeyi kaybettirmeyen, iki dilde oynanabilen ve yayımlanabilecek bir sürüme ulaşmak.*

- [x] **6.1 — Kayıp Yaşatmayan Oyun:**
  - Yıkım ve şantiye iptalindeki eksik iadelerin düzeltilmesi.
  - Üç kayıt yuvası, ayrı otomatik kayıt, kaydedilmemiş ilerleme sorusu ve bozuk kayda dayanıklı yuva ekranı.
  - İlk işlenmiş ürünün sunağa teslimine kadar süren atlanabilir başlangıç rehberi ve ikinci sunuda tıklanabilir ipuçları.
- [x] **6.2 — Canlı Çalışma ve Binalar:**
  - Mesleğe özel çalışma kareleri; ses, toz ve kıvılcımın vuruş karesine bağlanması.
  - Binalarda hareketli ateş, çark ve duman; üç aşamalı inşaat görünümü.
- [x] **6.3 — Kalıcı Ayarlar:** Ses, tam ekran, ızgara, yazı boyutu, renk körlüğü paleti ve tuş atama.
- [x] **6.4 — İngilizce:** Metinlerin `assets/lang` dosyalarına taşınması ve eksik çeviriyi yakalayan `LangTest`.
- [x] **6.5 — Belgelerin Güncellenmesi:**
  - Aşama 2.2'de eklenen kanal, ray ve vagon sistemi sonradan oyundan kaldırıldı. `ARCHITECTURE.md`, `README.md` (4. adım) ve `assets/ART.md` içindeki eski anlatımın temizlenmesi.
  - README'deki sunu ödülleri ile test sayısının güncel oyuna göre düzeltilmesi.
- [x] **6.5b — Hata Düzeltmeleri:**
  - Depolar doluyken yıkım, tarif değişimi ve harabe ödülünde malzeme kaybının önlenmesi.
  - Kan Mucizesi'nin sabrı durdurmak yerine yarı hıza indirmesi.
  - Her yeni oyunda farklı ve adil başlangıçlı harita.
  - Windows kayıtlarının oyun klasöründen bağımsız olması ve önceki koloninin otomatik kaydının korunması.
- [x] **6.6 — Gömülü Yazı Tipi:**
  - Metinlerde Fira Sans, başlıklarda PT Serif; ikisi de SIL OFL lisanslı ve lisans dosyalarıyla `assets/fonts` altında. Oyun artık sistem yazı tiplerini kullanmaz.
  - `FontsTest`, oyunda geçebilen bütün harflerin yazı tiplerinde bulunduğunu denetler.
- [x] **6.7 — Tanıtım** [30 saniyelik oynanış videosu](docs/tanitim/yugg-lord.mp4), [altı ekran görüntüsü ve iki dilde itch.io metni](docs/tanitim/itch-io.md) hazır. Sayfanın yayımlanması ayrı onay ister.
- [x] **6.8 — Yayın Öncesi Denemeler**
  - `java tools/RunTests.java` Windows ve macOS’ta bağımlılıkları hazırlar ve bütün test sınıflarını çalıştırır. Yayın iş akışı her dağıtım paketinde çalıştırıcıyı, gömülü yazı tiplerini ve lisansları, yerel kütüphaneleri ve kayıt yüklemeyi denetler.
  - [GitHub Actions denemesinde](https://github.com/bayrammetin/YuggLord/actions/runs/53143833872) `c4cfbf7` sürümü Windows x64, macOS Intel ve macOS Apple Silicon ortamlarında 25 test sınıfını ve paket denetimlerini geçti. Yeni bir sürüm yayımlanmadı.
  - Paketlenmiş Windows uygulaması ayrı bir GitHub Windows sanal masaüstünde Mesa ile çalıştı. Menü, kayıt yükleme, Türkçe tam ekran ve İngilizce pencere denendi. Üç görüntü `Windows-desktop` çıktısında. Fiziksel bir ekran kartında sürücü testi yapılmadı.
  - Aynı çalıştırmanın iki disk imajı Apple Silicon Mac'te açıldı. Intel paketi Rosetta ile çalıştırıldı. İki pakette de menü, kayıt yükleme ve Türkçe tam ekrandan İngilizce pencereye geçiş doğrulandı. [Tekrarlama adımları](README.md#test-ve-paketleme)

---

## Aşama 7: Atölyeler ve Gelişmiş Üretim (v0.6)
*Amaç: Külçeden sonra da süren bir üretim zinciri kurmak ve lojistiğin denetimini oyuncuya vermek.*

- [x] **7.1 — Depo Özelleştirme:** Depo başına ürün filtresi, hazır seçimler, yer kalmayan ürün uyarısı ve yanlış depodaki stokun taşınması.
- [x] **7.2 — Yük Hayvanı:** Kaya kertenkelesi binicisiz yük taşır (maden → depo, depo → depo). Taş böceği binek olarak kalır.
- [x] **7.3 — Atölye:** Beş yeni ürün ve mantar özütü tarifi; stok hedefi, yapı önceliği ve üretim zinciri ekranı.
- [x] **7.4 — Ürünlerin Yeri:** Alet, koşum, çelik kiriş, tapınak yükseltmesi, sakinleştirici özüt ve yeni sunu kotaları.
- [x] **7.5 — Denge ve Belgeler:** Üç lordla baştan sona otomatik oynanış, eski kayıt denemesi, İngilizce metinler ve belgeler.

- [x] **7.6 — Güncelleme Uyarısı (v0.6.1):** Yeni sürüm çıkınca ana menüde indirme sayfasını açan düğme. Yeni sürüm yayımlarken önce `UpdateCheck.VERSION` artırılır; etiket uyuşmazsa derleme durur.

---

## Aşama 8: Tarım ve Hayvancılık (v0.7)
*Amaç: Yiyeceği ve yük hayvanını koloninin kendi yetiştirdiği bir düzene çevirmek.*

- [x] **8.1 — Bahçeler ve Dokuma:** Mantar bağının yerine istenen boyda bahçe, bahçıvan, üç mantar türü, dokuma tezgâhı, lif, posa ve kumaş. Eski bağlar 3 × 3 bahçeye dönüşür.
- [x] **8.2 — Ahırlar:** 4 × 4 ahır, posa ve mantarla besleme, üreme, eşikte kesim, et ve kitin; kumaşla konut ve ahır yükseltmesi.
- [x] **8.3 — Kervan:** Kervancı işçisi kertenkeleyi iple götürür, en çok malzemesi olan izinli yerden başlar.
- [x] **8.4 — İri Av:** Evcilleşmeyen kaya boğası ve mağara ayısı, post, av takımı.
- [x] **8.5 — Belgeler ve Sürüm:** Oyun içi rehber, belgeler ve sürüm notu.

---

## Aşama 9: Ordu ve Zorluklar (v0.8)
*Amaç: Koloniye savunması gereken bir tehdit ve oyuncunun seçtiği bir zorluk vermek.*

- [x] **9.1 — Zorluk ve Nüfus:** Barışçıl, Normal ve Zor modları; doğum nüfusa ve besin çeşidine, göç itaate bağlı.
- [x] **9.2 — Ordu:** Silahhane, zırhhane, kışla; muhafız ve cidacı; sürükleyerek seçme ve sağ tıkla emir.
- [x] **9.3 — Canavarlar:** Antalagon, Bazalit Golem ve Dentra-mûn; sunağın canı, yıkılan yapıların harabeleri, saldırı zamanlaması.
- [x] **9.4 — Savunma:** Hat çizilerek kurulan alçak bazalt sur ve cidacı kulesi.
- [x] **9.5–9.6 — Çizimler:** Canavar ve asker sayfaları, askeri yapılar, donanım simgeleri.
- [x] **9.7 — Belgeler:** Oyun içi rehber ve belgeler.
- [x] **9.8 — Geliştirici Modu ve Deneme Sürümü:** Denemeyi hızlandıran geliştirici paneli; `v0.8-test` etiketiyle deneme sürümü.
- [x] **9.10–9.18 — v0.8.1:** Vuruş tepkisi, yeni Dentra-mûn ve golem, kırbaç savurması, yedi farklı bölge biçimi, yedi sunuluk son.
- [x] **9.19 — Dünya kodları.** Klasik ve rastgele harita seçimi, duraklatma menüsünden kopyalanabilen kod, aynı haritada ayrı koloni kayıtları. `2`, `-1` ve `0` kodlarıyla üç Lord da otomatik testte yedi sunuyu tamamladı.
- [x] **9.20 — İlk oyun rehberi.** İlk sunuya uygun toplayıcı, eksik inşa malzemesi ve doğru işçi satırı gösteriliyor. Üç Lord, üç zorluk ve dört haritada yalnızca rehberi izleyen 36 otomatik deneme ilk işlenmiş ürünün teslimine ulaştı. [Deneme sonuçları](docs/oynanis-dengesi.md#ilk-işlenmiş-ürünün-teslimi)
- [x] **9.21 — v0.8.2:** Asker emirleri (savunma, saldırı, sabit kal), çizgi dizilişi ve yarıya inen yüzey kaynakları.
- [ ] **9.20a — Yeni oyuncu gözlemi.** [Gözlem formu](docs/oyuncu-gozlemi.html) hazır. Oyunu ilk kez açan üç kişi birer farklı Lord ile oynasın. İlk teslimata kadar geçen süreyi, nerede takıldıklarını ve ikinci sunuda sıradaki eksik koşulu yardımsız söyleyip söyleyemediklerini kaydet.

---

## Aşama 10: Lordların Kimliği (v0.9)
*Amaç: Yeni kaynak eklemeden lordları birbirinden ayırmak ve oyunun sonunu uzatmak.*

- [x] **10.1 — Dokuz Sunu:** Son dört sunu her lordda farklı; tarım, av, atölye ve ordu ürünlerini ister. Yedi sunuyu bitirmiş kayıt sekizinciden sürer.
- [x] **10.2 — Lord Bonusları:** Her sunu Korhan'da askerleri, Taşata'da yapıları, Morya'da yiyeceği güçlendirir. Kan Mucizesi kaldırıldı.
- [x] **10.3 — Ansiklopedi:** E tuşuyla açılır; altı bölüm, sayılar oyunun tablolarından gelir.
- [x] **10.4 — Askeri Yapıların Ayrımı:** Zırhhane bakır kubbeli yuvarlak bir taş yapı oldu; silahhane açık ocaklı, arduvaz çatılı kaldı.
- [x] **10.5 — Büyük Yapılar ve Kapılar:** Yapılar, depolar ve madenler 4 × 4, ahırlar 8 × 8 kare. R tuşu yerleştirirken döndürür; her yapının boş tutulan bir kapı önü var. Yeni ön, yan ve arka çizimler.

---

## Aşama 11: Yollar, Eğlence ve Ticaret (v0.9)
*Amaç: Taşımayı oyuncunun tasarladığı bir düzene çevirmek ve koloniye üretim dışında bir hayat vermek.*

- [x] **11.1 — Patikalar:** Kapıların önünden geçen, çizilerek döşenen yol. Yugglar ve kervanlar üstünde %50 hızlı yürür, işine giderken patikayı seçer, bittiği yerde kısa yoldan ayrılır. Askerler etkilenmez.
- [x] **11.2 — Raylar ve Vagonlar:** Yalnızca madenden başlayan, yalnızca cevher taşıyan ray. Her vagonu bir vagoncu sürer; vagon sayısı ürün karşılığında dörde çıkar. [Patika ve ray ölçümü](docs/oynanis-dengesi.md#patika-mı-ray-mı)
- [x] **11.3 — Eğlence ve Ticaret:** Likörle neşe veren şenlik evi, bütün koloniye şölen; gezgin tüccarın takas önerdiği pazar.
- [x] **11.4 — Ansiklopedi ve Belgeler:** Yeni içeriğin maddeleri, belgeler ve ansiklopedi kuralı.
- [x] **11.5 — v0.9.1:** Hazır deneme kolonisi, cidacı kulesinin menzil dairesi ve sürüm notu.

## Aşama 12 — Oynanış dengesi ve güvenilirlik

- [x] **12.1 — Başlangıç bölgesi** Mermer dahil dört yakın kaynak denetleniyor. Rehber testleri menüyle aynı dünya kodu kontrolünden geçiyor.
- [x] **12.2 — Kampanya** Dört dünya kodunda üç lord da dokuz sunuyu koloni kaçışı olmadan bitirdi.
- [x] **12.3 — Ordu ve kuşatma** Klasik haritada donanım üreten ve asker eğiten üç koloni dokuz sunuyu bitirdi, toplam 13 saldırıyı püskürttü.
- [x] **12.4 — Ölçüm** [Dokuz sunu boyunca açlık, nüfus, itaat ve üretim](docs/oynanis-dengesi.md#dokuz-sunuluk-kampanya) karşılaştırıldı.
- [x] **12.5 — Rehber** Yapı alanı, yönü ve kapı önü kuralı Türkçe ve İngilizce rehberde, yerleştirme sırasında ve ansiklopedide gösteriliyor.

### Sonraki sürüm için düşünülenler
- **Üsse baskın yapan yeni canlılar:** Rakip koloni yerine düşünülüyor; kapsamı henüz kararlaştırılmadı.

---

## Çalışma ve Doğrulama Kuralı

1. Her alt-adım (`1.1`, `1.2`, vb.) başlamadan önce kapsamı netleştirilir; gerekirse ara fazlar (`1.1b`, `2.1b` gibi) eklenir.
2. Her alt-adım sonunda mevcut ve yeni birim testleri (`run_tests.bat ci`) çalıştırılır, görsel/oynanış değişikliği varsa `run_preview.bat` ile doğrulanır, temiz bir commit ile kaydedilir ve gönderilir (push).
3. **Eklenen veya değişen her özellik aynı commit içinde oyun içi ansiklopediye de işlenir** (`Codex.java` ve iki dildeki `codex.` metinleri). Ansiklopedide yeri olmayan özellik bitmiş sayılmaz. Nasıl ekleneceği: [ARCHITECTURE.md](ARCHITECTURE.md#ansiklopedi-kuralı).

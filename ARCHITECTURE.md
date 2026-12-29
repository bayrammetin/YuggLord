# Yugg Lord teknik mimarisi

Oyun Java 21 ile yazılmıştır. [MapPreviewApp](src/main/java/com/yugglord/preview/MapPreviewApp.java) LibGDX ve LWJGL3 masaüstü uygulamasını başlatır. [Game](src/main/java/com/yugglord/world/Game.java) koloninin durumunu tutar. Simülasyon kodu grafik penceresi olmadan da çalışır.

## Zaman ve güncelleme sırası

[SimulationClock](src/main/java/com/yugglord/core/SimulationClock.java) gerçek kare süresini 50 milisaniyelik adımlara dönüştürür. Normal hız saniyede 20 adımdır. Bir karede en fazla beş adım işlenir. Uzun takılmalarda kalan birikim atılır. Duraklatma simülasyonu durdurur, kamera ve paneller çalışmaya devam eder.

[SimulationEngine](src/main/java/com/yugglord/core/SimulationEngine.java) her adımda kayıtlı sistemi çağırır. `Game.tick()` işlemleri şu sırayla yürütür.

1. Oyun zamanını artırır. Her 20 adımda ihtiyaç göstergelerini, doğumu ve göçü değerlendirir.
2. Maden kesintilerini günceller. Koloninin ortalama itaatine göre maden üretimi her adımda, iki adımda bir veya dört adımda bir ilerler.
3. Bahçeleri, mağara hayvanlarını ve sürüleri, ardından kışlayı, işçileri ve askerleri, son olarak canavarları, havadaki cidaları ve gezgin tüccarı günceller. Vagonlar ayrı bir adım değildir; onları süren vagoncunun güncellemesinde ilerler.
4. Kota dolmuşsa sunağın dönem sayaçlarını sıfırlar. Bir komşu bölge açar, hayvanları yerleştirir ve yeni kotayı hesaplar.

## Harita ve bellek düzeni

[WorldGrid](src/main/java/com/yugglord/world/WorldGrid.java), açık bölgeleri `long` anahtarlı, açık adreslemeli bir tabloda tutar. Anahtar `((long) chunkX << 32) | (chunkY & 0xFFFFFFFFL)` ifadesiyle oluşturulur. İlk bölge `(0, 0)`, sunak `(32, 32)` ve merkez depo `(35, 32)` konumundadır. Başlangıçta bir mağara vardır. Sonraki bölgeler dört ana yöndeki kapalı komşular arasından seçilir ve bir ila üç mağarayla oluşturulur. Yeryüzünü [Terrain](src/main/java/com/yugglord/world/Terrain.java) belirler: açılan her bölge çayır, yayla, sırtlar, krater, adacıklar, ırmak vadisi veya kaya damarlarından birini alır; yedisi de kullanılmadan hiçbiri yinelenmez ve kenarlar ortak bir alana yumuşar.

[Chunk](src/main/java/com/yugglord/world/Chunk.java) başına 64 × 64 kare bulunur. Dünya koordinatının `>> 6` işlemi bölgeyi, `& 63` işlemi yerel koordinatı verir. Dizi indeksi `(localY << 6) | localX` ile hesaplanır. Bu yöntem negatif dünya koordinatlarında da geçerlidir.

| Dizi | İçerik |
|---|---|
| `byte[] terrainTypes` | Zemin türü |
| `byte[] surfaceResourceTypes`, `short[] surfaceResourceAmounts` | Kaynağın türü ve kalan miktarı |
| `byte[] occupancyFlags` | Mağara, bina, depo ve sunak gibi kare bayrakları |
| `int[] buildingEntities` | Yapı kimliği. Boş kare için `-1` kullanılır. |

İşçi, tünel, stok ve yapı verileri özellik başına ayrı ilkel dizilerde saklanır. Her Yugg için ayrı bir Java nesnesi oluşturulmaz. Yeni bölge açmak gibi işlemler gerektiğinde ek bellek ayırır.

## Koloni ve üretim

[YuggColonyManager](src/main/java/com/yugglord/world/YuggColonyManager.java) en fazla 2.048 Yugg için konum, rol, hedef, sıkıştırılmış A* yol noktaları, bahçe, yük, maden ataması ve ihtiyaçları saklar. [Pathfinder](src/main/java/com/yugglord/world/Pathfinder.java) sıfır bellek tahsisiyle (ikili min-heap ve stamp tabanlı açık adresleme) 8-yönlü, köşe kesmeyen A* yol bulma çalıştırır; Yugg'lar ve evcil hayvanlar binaların, mağaraların, sunak anıtının ve yüzey kayalarının etrafından dolaşır. Bir Yugg ayrıldığında görev, hayvan ve tünel bağlantıları güncellenir, son etkin satır boşalan konuma taşınır. Bu yüzden dizi indeksi kalıcı kimlik olarak kullanılamaz.

- **Beslenme ve dinlenme.** Açlık 60’a ulaşınca Yugg fiziksel olarak yemek bulunan en yakın depoya yürür (önce et, yoksa mantar tüketir). Enerji 12’nin altına düşünce Yugg olduğu yerde donmak yerine en yakın tamamlanmış Konut binasına (yoksa sunak kampına) yürüyüp uyur. Konut başına 12 yatak eklenir ve konutta uyku enerjiyi hızla yeniler.
- **İtaat ve sakinleşme.** Açlık, enerji ve barınma tatmini etkiler. Korku 45’e ulaştığında Yugg en yakın depodan merhem almaya veya tamamlanmış bir Tapınağa gidip dua etmeye yürür. İtaat 40’ın altında panik, 25’in altında kavga, 10’un altında kriz başlar.
- **Fauna ve avcılık.** [Fauna](src/main/java/com/yugglord/world/Fauna.java) vahşi canlıları, evcil sürüleri ve yük hayvanlarını izler. Av veya evcilleştirme emri verildiğinde (veya Avcı/Bakıcı Yugg atandığında) Yugg hayvanın yanına yürür; avlanan 12 eti sırtında taşır, evcilleştirme için depodan 6 mantar alır.
- **İri hayvanlar.** Her bölgede bir kaya boğası (45 et, 8 post) ve bir mağara ayısı (35 et, 6 post) bulunur (`beast`). Yerleri bölge koordinatından hesaplanır ve gezinmeleri `g.rng` kullanmaz, böylece öteki rastgele olaylar değişmez. Av takımsız 160 adım sürer, avcıya 35 korku ekler ve 40 enerji götürür; depodan alınıp elde taşınan bir av takımı süreyi 60 adıma indirir ve harcanır. Takım yoksa avcı yalnızca emirle gider. Leş (`carcassMeat`, `carcassHide`) yerinde kalır, parça parça taşınır; yeni hayvan leş bittikten 7.200 adım sonra gelir.
- **Yapı tabanı ve kapı.** [Plot](src/main/java/com/yugglord/world/Plot.java) yapıların kare tabanını hesaplar: yapılar, depolar ve madenler 4 × 4, ahırlar 8 × 8, surlar tek kare. `x, y` kapı karesidir; taban, kapının baktığı yönün (`dir`) tersine uzanır. Yugglar yapıya yalnızca kapının önündeki kareden girer. Bu kare boş tutulur (`Plot.keptClear`); yol ve ray ileride buraya bağlanacak. Maden mağaranın üstüne oturur, hep güneye bakar ve döndürülmez. Altında kalan damar gömülür, maden yıkılınca geri gelir (`Chunk.isSurfaceBuried`). Eski kayıttaki tek karelik yapılar açılışta, yer varsa ve kimsenin yolu kapanmıyorsa büyür (`growOld`); yoksa küçük kalıp çalışmayı sürdürür.
- **Ahır ve sürü.** Ahır 8 × 8 kare kaplar. Arka çit bir üst sıraya taştığı için o sırada da kaynak olamaz (`Sites.backClear`). Hayvanlar çitin iç halkasında gezer. Bir öğün yem 600 adım yeter; aç hayvan büyümez ve yavrulamaz. Yavru 2.400 adımda yetişkin olur, tok bir çift 3.600 adımda yavrular. Posa 1, mantar 2 yem eder; bakıcı önce posayı kullanır. Böcek sürüsü eşiğe varınca bakıcı iki damızlık kalana kadar keser, hayvan başına 10 et ve 4 kitin çıkar.
- **Kervan.** `YuggColonyManager.drive` kervancının adımlarını yürütür: ahırdaki en yakın boş kertenkeleyi alır, iple götürür (`leader`, `roped`), kaynaktan yükler, boşaltır ve iş kalmayınca ahıra döner. `chooseSource`, izin verilen maden ve depolar arasından diğer kervancıların payı düşülünce en çok malzemesi kalanı seçer. Kervancı acıkır veya görevden alınırsa yüklü hayvan yükünü en yakın depoya kendisi bırakır.
- **Bahçe.** [Gardens](src/main/java/com/yugglord/world/Gardens.java) en fazla 32 bahçeyi, her birinin 2–8 karelik kenarlarını ve kare başına ekim durumunu tutar. Üzerinde kaya duran kare, kaya toplanana kadar ekilmez. `resize` bahçeyi genişletip daraltır, kalan yatakların ekinini korur. Çevresindeki çit yalnızca çizimdir, yürüyüşü engellemez. Bahçıvan eker, olgunu toplar ve yükü dolunca depoya götürür.

[StorageManager](src/main/java/com/yugglord/world/StorageManager.java) en fazla 64 depo binasının ürün miktarını düz bir dizide saklar. Oyuncu başlangıçtaki `(35, 32)` deposuna ek olarak haritada yeni depolar inşa edebilir (`15` mermer ve `15` bazalt). Seviyelere göre depo başına kapasite 500, 1.500 ve 5.000 birimdir; yükseltmeler sırasıyla `20` ve `40` mermer/bazalt harcar. İşçiler, üretim binaları ve maden taşıyıcıları en yakın uygun depoyu kullanır. Her deponun `closedItems` bit maskesi hangi ürünleri kabul etmediğini tutar; yük bırakacak yer aranırken filtre gözetilir, uygun yer yoksa ürün kaybolmasın diye herhangi bir depo kullanılır. Filtreye uymayan stoku maden taşıyıcıları boş zamanlarında doğru depoya götürür. Deponun üçüncü seviyesi ayrıca 3 çelik kiriş ister. `Game.stockLimit` toplam koloni kapasitesine göre ürün başına hedef stok belirler. Yapılar, madenler ve (son kalan depo hariç) depolar yıkıldığında harcanan kaynağın %50'si iade edilir; yıkılan deponun stoku kalan depolara aktarılır.

[Sites](src/main/java/com/yugglord/world/Sites.java) konum, tarif, şantiye ilerlemesi, duraklatma durumu ve cüruf miktarını tutar. Yeni kurulan yapılar, madenler ve ek depolar önce şantiye olarak yerleşir; Yugg'lar depolardan mermer ve bazalt taşıyıp inşa çalışmasını bitirene kadar yapı etkinleşmez. Üretim işçileri tamamlanmış uygun yapılardan önceliği yüksek olanı seçer, eşit öncelikte sırayla dolaşır. `Sites.target` stok hedefidir: ürün o sayıya ulaşınca yapı durur; yeni Atölye 20 hedefiyle başlar. `Sites.chainState` bir ürünün üretilememe nedenini verir; Zincir ekranı bunu kullanır. İşçi depodan girdiyi alır, yapıda tarifin süresi kadar çalışır ve çıktıyı depoya taşırlar.

| Yapı | Girdi | Yakıt | Çıktı | Süre (adım) |
|---|---|---:|---|---:|
| Dökümhane S1 | 4 bakır | 1 | 2 saf bakır | 65 |
| Dökümhane S1 | 2 bakır, 2 kalay | 1 | 2 bronz | 105 |
| Dökümhane S2 | 2 demir, 2 kömür | 1 | 2 çelik | 140 |
| Dökümhane S3 | 2 bramit, 2 ramtin | 2 | 2 kadim alaşım | 185 |
| Taş atölyesi | 4 bazalt | – | 2 bazalt blok | 65 |
| İmbik | 4 mantar | – | Seçime göre 2 likör, merhem veya biyoyakıt | 65 (merhem 100) |
| Atölye | 2 saf bakır, 1 bazalt blok | – | 2 alet takımı | 85 |
| Atölye | 2 bronz, 1 saf bakır | – | 1 koşum | 110 |
| Atölye | 2 çelik, 1 bazalt blok | – | 1 çelik kiriş | 110 |
| Atölye | 3 bazalt blok, 2 mermer | – | 1 oyma anıt taşı | 85 |
| Atölye | 2 likör, 1 merhem | – | 1 mantar özütü | 85 |
| Atölye | 1 kadim alaşım, 1 mantar özütü | – | 1 rünlü çekirdek | 160 |
| Atölye | 2 kitin, 1 post | – | 1 av takımı | 85 |
| Dokuma tezgâhı | 4 lif mantarı | – | 3 lif, 4 posa | 70 |
| Dokuma tezgâhı | 4 lif | – | 2 kumaş | 90 |
| Silahhane | 2 saf bakır, 2 bazalt | – | 1 savaş baltası | 90 |
| Silahhane | 1 saf bakır, 1 bazalt | – | 2 cida | 90 |
| Zırhhane | 3 lif, 1 saf bakır | – | 1 örgü zırh | 90 |
| Zırhhane | 4 saf bakır, 1 lif | – | 1 levha zırh | 120 |

Yakıt olarak kömür veya biyoyakıt kullanılır; ikisi de yoksa dökümhane durur. Dökümhanenin S2 yükseltmesi 25, S3 yükseltmesi 50 mermer ve aynı miktarda bazalt harcar. Her eritme 1 cüruf bırakır. Konut yükseltmesi 8 kumaş, sonra 12 kumaş ve 4 post ister; her kat 6 yatak (Taşata'da 9) ekler. Ahır yükseltmesi 20 mermer, 20 bazalt ve 4 kumaş; sonra 35 mermer, 35 bazalt, 6 kumaş ve 8 kitin ister.

Atölye ürünlerinin kullanımı:

- **Alet takımı** toplayıcı ve madencide 2.400 adımlık ömür verir. Toplama süresini yarıya indirir, yükü 5 artırır, madenciyi %50 hızlandırır.
- **Koşum** kaya kertenkelesinin yükünü 15 artırır.
- **Çelik kiriş** maden S5 (2), maden S6 (4) ve depo S3 (3) yükseltmesinde harcanır.
- **Oyma anıt taşı** tapınağı S2 (4) ve S3'e (8) çıkarır; her kat itaati ve anıt kotası puanını artırır.
- **Av takımı** iri hayvan avında harcanır.
- **Mantar özütü** korkmuş Yugg'ı sakinleştirir; yalnızca sunudan artan özüt kullanılır.

Tablo temel değerleri gösterir. Lord seçimi ve lütuflar bunları değiştirir:

- **Korhan:** Dökümhane daha hızlı çalışır (44, 72, 96 ve 125 adım), her eritme 2 cüruf bırakır.
- **Taşata:** Taş atölyesi 3 blok verir.
- **Morya:** İmbik 3 ürün verir ve daha hızlı çalışır (48 adım, merhem 80). Bahçelerin verimi %50 artar.
- **Lütuflar:** Çift Hasat lütfu bahçe verimini ve av etini artırır. Diğer lütuflar [Blessings](src/main/java/com/yugglord/world/Blessings.java) içindedir.

Dört birim cüruf birikince dökümhane tıkanır ve durur; Yüksek Fırınlar lütfu bu sınırı altıya çıkarır. Biriken cüruf uzaktan silinmez; Yugg'lar tarafından dökümhaneden sırtlanıp tamamlanmış bir Atık Sahasına fiziksel olarak taşınır.

## Maden ve taşıma

[MineManager](src/main/java/com/yugglord/world/MineManager.java) en fazla 64 madenin tünellerini ve rezervlerini yönetir. Tünel ataması anında kaydedilir. İşçi maden girişine ulaştığında `STATE_INSIDE_MINE_WORKING` durumuna geçer ve çizimden çıkar. Üretim için içeride çalışan gerekir. Her 40 işçi adımı bir birim cevher üretir.

| Seviye | Yeni cevher | En çok tünel | Tünel başına işçi |
|---|---|---:|---:|
| 1 | Bakır, bazalt, mermer | 1 | 5 |
| 2 | Kömür | 4 | 10 |
| 3 | Kalay | 5 | 15 |
| 4 | Demir | 6 | 20 |
| 5 | Bramit | 7 | 25 |
| 6 | Ramtin | 8 | 30 |

İkinci seviyeden itibaren çalışan madenlerde gaz sızıntısı, magma cebi veya su baskını üretimi geçici olarak durdurabilir. Merhem gaz kesintisini sekiz saniyeden bir saniyeye indirir.

Cevheri depoya maden taşıyıcıları götürür. Taşıyıcı, rezervinde taşınacak cevher bulunan en yakın madene yürür, yükünü alır ve uygun depoya bırakır.

| Taşıma | Temel yük sınırı | Yürüyüş hızı |
|---|---:|---|
| Yaya Yugg | 10 | Normal |
| Kervancı ve kertenkelesi | 25, koşumla 40 | Normal |
| Vagon | 90 | Normalin üçte ikisi, yalnızca rayda |

Hızlı Hayvanlar lütfu hayvan yükünü 10 birim, hızını %35 artırır. Güçlü Taşıyıcılar lütfu bütün yük sınırlarını %60, yürüyüş hızını %15 artırır.

`Game.nextOre` depodaki miktarı yetersiz olan sunu cevherlerine öncelik verir; sonra depoda 30'un altına düşen cevher, sonra madende en çok biriken gelir. Çevresi binayla kapanan Yugg `escapeEnclosure` ile en yakın açık kareye çıkar.

### Patika ve ray

[Roads](src/main/java/com/yugglord/world/Roads.java) çizilen yolları tutar. Karenin durumu `Chunk.roads` içinde dört bittir: kurulu patika ve ray, sırada bekleyen patika ve ray. Yol yapıya bağlanmaz, `Plot` ile boş tutulan kapı önü karesinden geçer; üstüne yapı veya bahçe kurulamaz. Bedel çizerken ödenir, kareyi boştaki bir Yugg döşer (`BUILD_ROAD`).

[Pathfinder](src/main/java/com/yugglord/world/Pathfinder.java) patika karesini daha ucuz sayar. `Roads.mayHelp` yolu kısaltabilecek bir patika bulamazsa arama patikasız sürer; patikası olmayan kolonide yürüyüş değişmez. Hız çarpanı işçilere, kervancıya ve yük hayvanına uygulanır. Asker patikasız arama ve kendi hızıyla yürür.

[Wagons](src/main/java/com/yugglord/world/Wagons.java) her madenin en çok dört vagonunu yönetir. Vagon madenin önünde yüklenir (`ore`), önce önünden geçtiği atölyelerin girdi tamponunu, kalanla depoyu doldurur (`destination`). Ray ağı `Roads.railVersion` değişince yeniden kurulur, hedef her karede genişlik öncelikli aramayla bulunur. Vagoncu bir ihtiyacı için ayrılırsa vagon yüküyle yerinde bekler ve başka bir vagoncu devralabilir.

## Eğlence ve ticaret

[Tavern](src/main/java/com/yugglord/world/Tavern.java) şenlik evinin kurallarını taşır. Karnı tok Yugg sunudan artan bir likörü içip 300 saniye neşeli kalır: itaati 10 artar, %10 hızlı yürür. Neşesizliğin cezası yoktur, bu yüzden şenlik evi kurmayan kolonide denge değişmez.

[Trade](src/main/java/com/yugglord/world/Trade.java) pazara uğrayan tüccarı yürütür. Ürünlerin değeri `VALUE` tablosundadır; tüccar verdiği değerin %140'ını ister. Sunuda eksik ürünler daha sık gelir, değerli ürünler sunu ilerledikçe açılır.

## Ordu ve kuşatma

[Growth](src/main/java/com/yugglord/world/Growth.java) doğum ve göçü saniyede bir biriktirir; hızlar dakikada yüzde bir Yugg birimindedir. Zorluk `Game.difficulty` alanındadır: Barışçılda süre işlemez, Zorda kota yüzde 150'dir.

[Army](src/main/java/com/yugglord/world/Army.java) askerlerin verisini `YuggColonyManager` ile aynı sırada tutar. Asker `JOB_SOLDIER` işindeki bir Yugg'dır; eğitimi, yürüyüşü ve dövüşü `YuggColonyManager.train`, `soldier` ve `fight` yürütür. Oyuncunun seçimi kayda girmez. Emir yoksa asker 7–8 kare içinde gördüğü canavara saldırır, sonra görev yerine döner.

[Siege](src/main/java/com/yugglord/world/Siege.java) canavarları, cida ve kayaları, sunağın canını (1.600), yapı hasarını ve harabeleri tutar. Canavar yol aramaz; sunağa düz yürür. Önce menzilindeki askere, sonra kuleye, sonra yolunu kapatan yapıya vurur. Yapılara üç kat hasar verir. Her saldırıda canavarın canı yüzde 12 artar. Son depo ve madenler yıkılmaz: depo yağmalanır, maden bir dakika durur.

| Canavar | Can | Hasar | Vuruş aralığı (adım) | Hız (kare/adım) | Menzil |
|---|---:|---:|---:|---:|---:|
| Antalagon | 2.300 | 24 | 32 | 0,095 | 2,1 |
| Bazalit Golem | 3.300 | 17 | 50 | 0,055 | 7 |
| Dentra-mûn | 1.300 | 20 | 32 | 0,075 | 2,9 |
| Dentra filizi | 420 | 11 | 26 | 0,085 | 1,7 |

Muhafızın canı 140, hasarı 14; cidacının canı 80, hasarı 11'dir. `Phase9Test.balance` beş muhafız ve beş cidacıyla altı ayrı haritada dövüşür; ordu en az beşini kazanmalıdır.

Sur `FLAG_HAS_BUILDING` yerine `FLAG_RESERVED` kullanır, bu yüzden Yugglar üstünden geçer. Kule bir cidayla beş atış yapar; menzili tabanının ortasından 9 karedir. `Sites.LIMIT` 512'dir; surlar en çok 352 yer tutar.

## Sunu ve kayıt

[DivineDemand](src/main/java/com/yugglord/world/DivineDemand.java) Lord seçimine ve [CentralAltar](src/main/java/com/yugglord/world/CentralAltar.java) üzerindeki tamamlanan dönem sayısına göre kotaları belirler. Sunak taşıyıcıları yeni yük alırken yoldaki miktarı düşer. Teslim anında kota yeniden kontrol edilir. Artan yük depoya döner.

| Sunu | Korhan | Taşata | Morya |
|---:|---|---|---|
| 1 | 40 bakır | 40 mermer | 40 mantar |
| 2 | 40 saf bakır, 55 bazalt | 54 bazalt blok, 70 mermer, 3 yapı | 110 likör, 120 mantar, 1 kurban |
| 3 | 65 kömür, 75 saf bakır | 80 kömür, 105 bazalt blok, 125 mermer, 5 yapı | 175 kömür, 220 likör, 70 merhem, 2 kurban |
| 4 | 72 bronz, 85 kalay, 120 bazalt | 105 kalay, 135 bazalt blok, 8 anıt taşı, 185 mermer, 7 yapı | 240 kalay, 340 likör, 270 bazalt, 2 kurban |
| 5 | 70 çelik, 6 çelik kiriş, 120 demir, 160 bazalt | 135 bramit, 180 bazalt blok, 12 anıt taşı, 250 mermer, 10 yapı | 310 bramit, 420 likör, 12 özüt, 125 merhem, 3 kurban |
| 6 | 45 kadim alaşım, 12 savaş baltası, 20 cida, 140 ramtin | 165 ramtin, 240 bazalt blok, 24 kumaş, 13 yapı | 300 ramtin, 60 sakin mantar, 16 özüt, 3 kurban |
| 7 | 12 levha zırh, 12 örgü zırh, 5 rünlü çekirdek, 210 bazalt | 320 mermer, 8 çelik kiriş, 20 alet takımı, 16 yapı | 90 et, 480 likör, 60 biyoyakıt, 4 kurban |
| 8 | 10 koşum, 14 çelik kiriş, 16 post, 90 bronz | 300 bazalt blok, 20 anıt taşı, 24 kitin, 19 yapı | 36 kumaş, 14 post, 160 merhem, 4 kurban |
| 9 | 80 kadim alaşım, 10 rünlü çekirdek, 20 savaş baltası, 20 levha zırh | 400 mermer, 30 anıt taşı, 14 çelik kiriş, 40 kumaş, 23 yapı | 600 likör, 28 özüt, 100 sakin mantar, 140 et, 5 kurban |

Tamamlanan her sunu lord bonusunu artırır (`DivineDemand.soldierBonus`, `sturdyBonus`, `craftBonus`, `foodBonus`): Korhan'da askerin canı ve hasarı %5, Taşata'da yapıların dayanıklılığı %10 ve üretim hızı %3, Morya'da mantar, et ve likör %8. Yiyecekte küsurat `Game.moreFood` içinde birikir. Bonus sunu sayısından hesaplandığı için kayda ayrıca yazılmaz.

[Codex](src/main/java/com/yugglord/world/Codex.java) ansiklopedinin maddelerini bu tablolardan üretir; elle yazılan yalnızca `codex.` metinleridir. Ekranı [CodexScreen](src/main/java/com/yugglord/preview/CodexScreen.java) çizer. Yeni ürün, yapı veya canavar eklenince `CodexTest` eksik maddeyi yakalar.

### Ansiklopedi kuralı

Oyuna eklenen veya kuralı değişen her özellik, aynı commit içinde ansiklopediye de işlenir:

1. Yeni yapı, ürün, asker veya canavar kendi tablosuna girince maddesi kendiliğinden oluşur; açıklaması `Codex` içindeki `SITE_TEXT`, `ITEM_TEXT` gibi listelere eklenir.
2. Tabloya girmeyen özellik (patika, ray, şölen, ticaret gibi) `Codex.basics` içinde kendi maddesini alır. Sayılar elle yazılmaz, oyunun sabitlerinden okunur.
3. Metinler `tr.properties` ve `en.properties` dosyalarına `codex.` önekiyle birlikte girer.
4. `CodexTest` boş veya eksik maddeyi, `LangTest` eksik çeviriyi yakalar.

Yapı kotasında tamamlanmış her yapı bir, her tapınak iki sayılır, tapınağın her ek katı iki puan daha verir. Lord öfkelenirse ek kurban isteyebilir.

[GameSave](src/main/java/com/yugglord/world/GameSave.java) önce geçici bir dosya yazar. Dosya sistemi destekliyorsa kaydı atomik olarak değiştirir. Okuma sırasında sınıf, nesne sayısı, dizi uzunluğu, derinlik ve boyut sınırları uygulanır. Dünya, rastgele sayı üreteci, hareket hâlindeki yükler ve işçiler kayda dahildir. Kamera, menü ve hız ayarı uygulama katmanında kalır.

[SaveSlots](src/main/java/com/yugglord/world/SaveSlots.java) üç elle kayıt yuvasını, otomatik kaydı ve bir önceki koloninin otomatik kaydını tutar. Yeni kolonileri aynı dünya kodunu kullansalar da `Game.colonyId` ayırt eder. Kimlik alanı bulunmayan iki eski kaydı karşılaştırırken mevcut tohum, Lord ve süre denetimi kullanılır. Windows paketinde kayıtlar `%APPDATA%\YuggLord\saves` klasöründedir. Oyun açılırken `YuggLord.exe` yanındaki eski `saves` klasöründen eksik dosyalar kopyalanır.

`Game.random(lord)` yeni oyun için rastgele bir tohum arar. `Game.withWorldCode()` belirtilen tohumu kullanır. Her ikisi de `WorldGrid.hasFairStart()` ile başlangıç kaynaklarını ve sunağın çevresindeki kayalık oranını denetler. Klasik harita ve `new Game(lord)` sabit `421337` tohumunu kullanır.

Yıkım, tarif değişimi ve harabe ödülü depolara tamamen sığmıyorsa işlem yapılmaz ve oyuncuya gereken yer söylenir. Ayin Coşkusu lütfu sürerken sabır yarı hızda azalır.

## Görüntü ve ses

[Art](src/main/java/com/yugglord/preview/Art.java) Türkçe karakterleri ve tüm karanlık fantezi piksel sanat dokularını açılışta 2.048 × 4.096 piksellik bir atlasa, yapıları 4.096 × 4.096 piksellik ikinci bir atlasa yerleştirir:
- **Yapılar ve birimler:** Merkez altın sunak (`128 × 128`), 6 seviyeli maden, 3 seviyeli depo, 3 seviyeli ahır ve 14 yapı (`232 × 304` hücre, `192 × 192` taban; madenler dışında ön, yan ve arka görünüm), iri hayvanlar (`96 × 96`), 2'şer karelik taş böceği / kaya kertenkelesi animasyonları (`64 × 64`), 4 karelik Yugg yürüyüş şeridi (`24 × 24`) ve 30 cevher/ürün simgesi.
- **Çoklu zemin, 3/4 kaya geçişleri ve yaşayan zemin:** Harita mantığında `TERRAIN_DIRT` (`Toprak`) ve `TERRAIN_STONE` (`Kayalık`) tekil kalırken, [Playfield](src/main/java/com/yugglord/preview/Playfield.java) ek bellek kullanmadan deterministik koordinat karmasıyla **3 dikişsiz toprak** ve **3 dikişsiz kayalık** varyasyonu seçer. Kayalıkların toprakla buluştuğu sınırlarda 16'lı bitmask (`2` varyasyon + `4` iç köşe, `stone_edges.png`) ile köşeler yuvarlatılır, güney kenarlarına hafif `3/4` kaya yamacı ve gölge düşürülür. Boş arazi karelerine kuru dağ otları ve yosun kümeleri (`ground_foliage.png`) serpiştirilir; kareye bina kurulduğunda bu detaylar otomatik gizlenir.

Sunak tek bir karede etkileşim alır, çizimi dört kare genişliğindedir. Yugg’lar dikey konumlarına göre sunağın arkasında veya önünde çizilir. Isı katmanı Yugg ve ocak yoğunluğunu, lojistik katmanı yük taşıyan işçileri, tehlike katmanı krizleri ve faunayı gösterir. Verim katmanı çalışanların itaatini ve etkin üretim noktalarını görselleştirir. [Görsel ve ses rehberi](assets/ART.md) tüm doku gruplarını ve ses üretim komutunu açıklar.

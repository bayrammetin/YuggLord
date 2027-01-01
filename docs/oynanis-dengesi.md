# Oynanış dengesi ve sabır uyarısı

## İlk işlenmiş ürünün teslimi

`GuideTest` üç Lord’u Barışçıl, Normal ve Zor modlarında `421337` (Klasik), `2`, `-3` ve `0` dünya kodlarıyla denedi. **36 oyunun tamamında** ilk işlenmiş ürün sabır tükenmeden sunağa ulaştı. İlk teslime kadar koloniden ayrılan Yugg olmadı.

Test yalnızca rehberin gösterdiği işçiyi atar, önerilen yapıyı ilk uygun 4 × 4 alana yerleştirir ve ilk lütuf kartını seçer. Süreler yeni oyunun başlangıcından itibaren 20 simülasyon adımını bir saniye sayar. Oyuncunun okuma ve karar verme süresi ölçüme girmez.

| Klasik harita | İlk işlenmiş ürün | Barışçıl | Normal | Zor |
|---|---|---:|---:|---:|
| Korhan | Saf bakır | 38,95 sn | 38,95 sn | 41,90 sn |
| Taşata | Bazalt blok | 33,30 sn | 33,30 sn | 35,45 sn |
| Morya | Mantar likörü | 39,50 sn | 39,50 sn | 41,55 sn |

Morya’nın Zor modunda ilk sunu 60 mantar ister. Depoda başlangıçta 50 mantar vardır. Başka bir toplayıcı seçilirse son yük teslim edildikten sonra rehber Mantar satırını gösterir. İkinci sunuda imbik ve sunak aynı stoktan mantar alır. İmbiğe yeterli malzeme ulaşmazsa ve boş işçi varsa beş oyun saniyesi sonra ikinci bir mantar toplayıcısı önerilir.

### Denemeyi tekrarlama

macOS’ta proje kökünden aşağıdaki komutlar her denemede ilk sununun, üretim işçisi atamasının ve ilk teslimin kaçıncı adımda gerçekleştiğini yazdırır.

```sh
mkdir -p build/guide-classes
javac -encoding UTF-8 --release 21 -d build/guide-classes \
  src/main/java/com/yugglord/world/*.java src/main/java/com/yugglord/core/*.java \
  src/test/java/com/yugglord/world/GuideTest.java
java -cp build/guide-classes com.yugglord.world.GuideTest --guide-report
```

### Yeni oyuncuyla gözlem

**Henüz gözlem yok.** [Çevrimdışı gözlem formunu](oyuncu-gozlemi.html) indirip tarayıcıda aç. Her Lord için süreyi ve yanıtı kaydedip notları Markdown olarak indirebilirsin. Aşağıdaki tabloyu elle de doldurabilirsin.

Süreyi yeni oyun haritası açıldığında başlat. Duraklamaları, okuma süresini ve karar vermeyi dahil et. İlk işlenmiş ürünün sunağa teslimiyle rehber kapanınca süreyi durdur. Teslim gerçekleşmezse son adımı ve bırakma süresini yaz.

Oyunu ilk kez açan üç kişiye Klasik haritada Normal zorlukta birer farklı Lord ver. Dışarıdan yönlendirme yapmadan ilk işlenmiş ürün sunağa ulaşana kadar izle. Ardından “İkinci sunuyu tamamlamak için şimdi ne eksik?” diye sor. Yanıtı o anki sunu paneliyle karşılaştır. Görüşmeden önce oyuncuya ürünün adını veya eksik koşulu söyleme. Kişisel bilgi kaydetme.

İlk teslimi ve ikinci sunu için verilen yanıtı ayrı değerlendir. Oyun içi rehber serbest. Bir oyuncu dışarıdan yardım aldıysa hangi adımda aldığını not et. Erken ayrılan bir oyuncunun gözlemini de kaydet. Yalnızca iki adımı da yardımsız geçen oyuncular başarı ölçütünü karşılar.

| Lord | Sonuç | Süre (dk:sn) | Yardımsız teslim etti mi? | Takıldığı adım ve ipucu | Yanıt ve eksik koşul | Eksiği yardımsız bildi mi? |
|---|---|---|---|---|---|---|
| Korhan | | | | | | |
| Taşata | | | | | | |
| Morya | | | | | | |

## Dokuz sunuluk kampanya

Normal zorlukta dört dünya kodunun her birinde üç Lord da dokuz sunuyu bitirdi. Her koloni on bölgeye ulaştı, sekiz lütuf seçti ve hiç işçi kaçmadı. Tablodaki süreler 1× oyun hızında dakika ve saniye cinsinden, en yakın saniyeye yuvarlandı.

| Ordu kurmadan | Korhan | Taşata | Morya |
|---|---:|---:|---:|
| Klasik | 41:47 | 36:52 | 29:30 |
| `0` | 48:34 | 31:28 | 29:59 |
| `-3` | 41:14 | 27:02 | 34:37 |
| `2` | 39:28 | 30:13 | 31:45 |

`2` kodunda eski bot son boş işçiyi de madene gönderdiği için Korhan'ın hiç yiyecek bahçesi açılmamıştı. Koloni 44.719 adımda altıncı sunudan sonra dağıldı. Bot artık stok kişi başına üç öğünün altına düşünce ekime öncelik veriyor. Korhan'ın madenleri büyürken tapınak da kuruyor. Oyunun hasat miktarı ve sunu kotaları bu deneme için değiştirilmedi.

Klasik kod `421337`. Dünya kodu kontrolü sunağın her yönünde 16 kare içinde bakır, mermer, bazalt ve yabani mantarın her birinden en az altı kare arar. `-1` yeterli bazalt, `10` yeterli mermer içermediği için reddedilir. Bu kontrol başlangıcı değerlendirir. Dört örneğin sonucu başka haritalarda aynı sonucu garanti etmez.

### Klasik haritada ekonomi ve ordu

Ordu kurulmayan koşuda üçüncü sunudan sonra Normal modun sabır sayacı orduyu bekliyor. Ordu koşusunda bot lif, saf bakır, silah ve zırh üretiyor. Kışlada eğitim verip 20 askeri hedefliyor. Korhan ve Morya üçüncü, Taşata beşinci sunudan sonra askerî üretime başlıyor. On asker hazır olunca ilk saldırının 90 saniyelik geri sayımı başlıyor. Bot askerleri sunağa topluyor ve saldırı sırasında hedef gösteriyor. Hazır asker, bedava malzeme veya elle başlatılmış saldırı yok.

| Sunu süresi | Korhan | Taşata | Morya | Korhan · ordu | Taşata · ordu | Morya · ordu |
|---|---:|---:|---:|---:|---:|---:|
| 1 | 0:05 | 0:05 | 0:05 | 0:05 | 0:05 | 0:05 |
| 2 | 1:53 | 2:21 | 2:39 | 1:53 | 2:21 | 2:39 |
| 3 | 2:16 | 2:28 | 3:48 | 2:16 | 2:28 | 3:48 |
| 4 | 3:40 | 3:50 | 3:28 | 3:49 | 4:08 | 12:37 |
| 5 | 7:59 | 4:45 | 3:30 | 13:54 | 4:46 | 5:51 |
| 6 | 4:09 | 4:22 | 3:00 | 7:33 | 16:15 | 6:45 |
| 7 | 8:18 | 8:07 | 1:11 | 1:40 | 3:18 | 1:19 |
| 8 | 5:27 | 8:36 | 5:08 | 3:44 | 8:18 | 3:42 |
| 9 | 8:00 | 2:18 | 6:40 | 4:56 | 1:56 | 3:42 |
| **Toplam** | 41:47 | 36:52 | 29:30 | 39:50 | 43:35 | 40:27 |

Toplamlar yuvarlanmadan önceki adımlardan hesaplandı. Korhan 4/4, Taşata 4/4 ve Morya 5/5 saldırıyı püskürttü. Savaş sonunda her kolonide 20 hazır asker vardı. Bu üç koşuda asker kaybı olmadı. Taşata'nın son savaşı dokuzuncu sunudan sonra 376 adım (18,8 saniye) daha sürdü. Bu süre tabloda yok. Ordu koşusunda işçi dağılımı, üretim önceliği ve lütuf seçenekleri de değişebildiğinden süre farkı tek başına savaşın maliyetini göstermez.

### Açlık ve üretim

Başlangıçtan son sunuya kadar her 20 adımda bir ölçüm alındı. Yemek, depolardaki yabani mantar ve et toplamı. Açlık sütununda en az bir Yugg'un açlığı korkuyu artıran 70 eşiğini aştığı örneklerin tüm örneklere oranı var. Tepe, aynı anda bu eşiği aşan en yüksek Yugg sayısı.

| Koşu | Son nüfus | En az yemek | Boş stok örneği | Açlık | Tepe | En düşük itaat |
|---|---:|---:|---:|---:|---:|---:|
| Korhan · ekonomi | 194 | 50 | 0 | 605/2508 | 15 | 70 |
| Taşata · ekonomi | 234 | 50 | 0 | 762/2213 | 10 | 89 |
| Morya · ekonomi | 158 | 0 | 42 | 537/1770 | 15 | 82 |
| Korhan · ordu | 182 | 50 | 0 | 820/2391 | 34 | 70 |
| Taşata · ordu | 186 | 50 | 0 | 617/2615 | 18 | 89 |
| Morya · ordu | 158 | 0 | 42 | 722/2428 | 38 | 82 |

Morya'nın ikinci sunusunda iki koşuda da 42 örnekte yiyecek kalmadı. O sunu boyunca açlığı 70'i aşan Yugg olmadı. Sonraki sunularda depoda yemek varken de açlık görüldü. Morya'nın her kampanyadaki 24 kurbanı asker kaybından ve koloniden kaçıştan ayrı sayıldı.

Üretim ölçümü, yalnızca sunu kotasını karşılamaya yetmeyen işlenmiş ürünleri izliyor. Ordu koşusunda Korhan'ın beşinci sunusunda çelik kiriş için 707 örnekte malzeme eksikti. Taşata'da kumaş için altıncı sunuda 312 örnekte uygun üretim hattı yoktu. Sunu tamamlanmadan hemen önce yalnızca 25 adım (1,25 saniye) sabır kalmıştı. Henüz kurulmamış bir atölye ve başka bir tarife ayarlanmış tezgâh aynı beklemeye yol açabilir. Ürün beklemeleri çakışabildiği için bunlar toplanarak kampanya süresi hesaplanamaz.

### Ölçümleri tekrarlama

`java tools/RunTests.java` hem 12 ekonomi koşusunu hem de üç ordu koşusunu çalıştırır. Ayrıntılı ölçümler için macOS'ta aşağıdaki komutları kullan.

```sh
mkdir -p build/balance-classes
javac -encoding UTF-8 --release 21 -d build/balance-classes \
  src/main/java/com/yugglord/world/*.java src/main/java/com/yugglord/core/*.java \
  src/test/java/com/yugglord/world/CampaignTest.java
java -cp build/balance-classes com.yugglord.world.CampaignTest --world-codes 421337 0 -3 2
java -cp build/balance-classes com.yugglord.world.CampaignTest --balance-report
java -cp build/balance-classes com.yugglord.world.CampaignTest --siege-report
```

## Büyük koloni

Apple M4’te 250 Yugg, yedi bölge, üç maden ve 12 yapıyla ölçüm yapıldı. LibGDX çizimi 1280 × 760 pencerede (2560 × 1520 Retina arka tamponu) saniyede 60 kareye sınırlandı. 5× hızda 240 ısınma karesinden sonra 480 kare ölçüldü. Örnek sırasında lütuf ekranının ölçümü kesmemesi için botun tamamlayamayacağı bir kota eklendi.

| Ölçüm | Sonuç |
|---|---:|
| Kare hızı | 60,00 FPS |
| Simülasyon hızı | 100,00 adım/sn |
| Kare aralığı, 95. yüzdelik | 16,68 ms |
| `render()` süresi, 95. yüzdelik | 3,36 ms |
| Son telemetri penceresinde ortalama simülasyon adımı | 0,089 ms |
| Penceresiz testte 400 adım ortalaması | 0,091 ms |

Ölçülen koloni 60 FPS ve 100 adım/sn hedefini karşıladı.

## Patika mı, ray mı

`RoadTest` bir işçinin 24 karelik yolda, madende hep cevher varken 5 dakikada taşıdığı bakırı ölçer.

| Taşıma | Taşınan bakır | Yol bedeli (25 kare) | Ek bedel |
|---|---:|---|---|
| Yaya, yolsuz | 240 | Yok | Yok |
| Yaya, patikada | 330 | 25 bazalt | Yok |
| Kervancı, patikada | 680 | 25 bazalt | Kertenkele, ahır ve yem |
| Vagoncu | 980 | 25 bazalt blok, 25 saf bakır | İlk vagon 8 saf bakır, 4 bazalt blok |

Patika baştan açıktır ve herkese yarar. Ray işçi başına patikanın üç katını taşır ama yalnızca cevhere yarar ve pahalıdır: uzak ve bol çalışan madende kazandırır, yakın madende bedelini geç çıkarır. Koşumlu kertenkele ayrıca ölçülmedi.

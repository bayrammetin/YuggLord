# Oynanış dengesi ve sabır uyarısı

## İlk işlenmiş ürünün teslimi

`GuideTest` üç Lord’u Barışçıl, Normal ve Zor modlarında `421337` (Klasik), `2`, `-1` ve `0` dünya kodlarıyla denedi. **36 oyunun tamamında** ilk işlenmiş ürün sabır tükenmeden sunağa ulaştı. İlk teslime kadar koloniden ayrılan Yugg olmadı.

Test yalnızca rehberin gösterdiği işçiyi atar, önerilen yapıyı ilk uygun kareye yerleştirir ve ilk lütuf kartını seçer. Süreler yeni oyunun başlangıcından itibaren 20 simülasyon adımını bir saniye sayar. Oyuncunun okuma ve karar verme süresi ölçüme girmez.

| Klasik harita | İlk işlenmiş ürün | Barışçıl | Normal | Zor |
|---|---|---:|---:|---:|
| Korhan | Saf bakır | 31,35 sn | 31,35 sn | 34,65 sn |
| Taşata | Bazalt blok | 26,90 sn | 26,90 sn | 36,70 sn |
| Morya | Mantar likörü | 27,70 sn | 27,70 sn | 46,35 sn |

Morya’nın Zor modunda ilk sunu 60 mantar ister. Depoda başlangıçta 50 mantar vardır. Başka bir toplayıcı seçilirse son yük teslim edildikten sonra rehber Mantar satırını gösterir. İkinci sunuda imbik ve sunak aynı stoktan mantar alır. İmbiğe yeterli malzeme ulaşmazsa ve boş işçi varsa beş oyun saniyesi sonra ikinci bir mantar toplayıcısı önerilir. Klasik haritadaki karşılaştırmada tek toplayıcıyla ilk teslim 102,05 saniye sürdü ve bir Yugg ayrıldı. Öneri izlenince ilk teslim 46,35 saniye sürdü.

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

Oyunu ilk kez açan üç kişiye Klasik haritada Normal zorlukta birer farklı Lord ver. Dışarıdan yönlendirme yapmadan ilk işlenmiş ürün sunağa ulaşana kadar izle. Ardından “İkinci sunuyu tamamlamak için şimdi ne eksik?” diye sor. Yanıtı o anki oyun durumuyla karşılaştır.

| Lord | İlk teslime kadar geçen gerçek süre | Takıldığı adım ve gördüğü ipucu | Sıradaki eksiği yardımsız söyledi mi? |
|---|---|---|---|
| Korhan | | | |
| Taşata | | | |
| Morya | | | |

## Yedi sunuluk ölçüm

`CampaignTest` üç Lord’u Normal zorlukta, `421337` tohumuyla oynattı. Bot, kaynakları oyun içindeki işçilerle topladı ve Lord’a göre önceliklendirdiği lütuf kartlarını seçti. Süreler 1× hızda oyun zamanını gösterir. Bot ordu kurmadığı için üçüncü sunudan sonra Normal modun ordu bekleme durumu devredeydi. Bu turda insan oyuncu ve kuşatma süreleri ölçülmedi.

| Sunu | Korhan | Taşata | Morya |
|---|---|---|---|
| 1 | 0:05 · Derin Matkaplar | 0:05 · Hızlı Taşçılık | 0:05 · Çift Hasat |
| 2 | 1:42 · Yüksek Fırınlar | 1:15 · Derin Matkaplar | 2:28 · Yüksek Fırınlar |
| 3 | 2:05 · Arıtılmış İzabe | 1:34 · Arıtılmış İzabe | 3:29 · Arıtılmış İzabe |
| 4 | 3:43 · Çelik Tahkimat | 4:26 · Yüksek Fırınlar | 4:50 · Ayin Coşkusu |
| 5 | 2:17 · Derin Mahzenler | 3:05 · Kadim Sabır | 3:06 · Kadim Sabır |
| 6 | 3:30 · Güçlü Taşıyıcılar | 1:52 · Kutsal İlahi | 5:05 · Derin Matkaplar |
| 7 | 1:17 | 1:30 | 3:08 |
| **Toplam** | **14:42** | **13:51** | **22:13** |

Her oyun saniyesinde, sunu için gereken ve depodaki stokun karşılamadığı işlenmiş ürünlerin üretim durumu örneklendi. Korhan’ın üçüncü sunusunda dökümhane, sunağın da istediği kömüre yakıt olarak ihtiyaç duyuyor. Kömür kotası 80’den 65’e inince saf bakırda yakıt eksikliği görülen örnek sayısı 71’den 64’e, sunu süresi 2.639’dan 2.508 adıma indi. Korhan’ın sonraki lütuf seçenekleri farklılaştı ve toplam süre 47 adım uzadı. Taşata ve Morya’nın sonuçları aynı kaldı.

Taşata’da dördüncü ve beşinci sunulardaki oyma anıt taşı, Morya’da altıncı sunudaki mantar özütü beklemeleri çoğunlukla eksik veya başka tarife ayarlı atölyelerden kaynaklandı. Bu örnekler botun yapı ve tarif kararlarını da yansıttığı için ilgili kotalar korundu.

Bağımlılıkları hazırlamak için `java tools/RunTests.java` çalıştırdıktan sonra ayrıntılı dengeleri macOS’ta şu komutlarla yeniden ölçebilirsin.

```sh
mkdir -p build/balance-classes
javac -encoding UTF-8 --release 21 -d build/balance-classes \
  src/main/java/com/yugglord/world/*.java src/main/java/com/yugglord/core/*.java \
  src/test/java/com/yugglord/world/CampaignTest.java
java -cp build/balance-classes com.yugglord.world.CampaignTest --balance-report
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

# Yugg Lord

**Yugg Lord** is a dark fantasy colony and logistics game in 2D pixel art, set in a mountain world. You serve one of three ancient Lords, start with twelve Yuggs and feed the golden altar with what your colony produces.

- **Build a supply chain:** gather, smelt, cut stone, brew and craft advanced goods, then keep it all moving between mines, depots and workshops.
- **Lay paths and rails:** paths speed up every Yugg and are cheap; rails are costly and carry only ore, but each wagon hauls a huge load.
- **Feast and barter:** pour liquor in the feast hall to keep Yuggs merry, and trade goods with the travelling merchant at your market.
- **Dig deeper:** push a six-level mine down to the deepest seam to find Ramtin.
- **Farm, ranch and hunt:** grow three kinds of mushrooms, raise stone beetles and rock lizards, and hunt the beasts that cannot be tamed.
- **Raise an army:** forge axes and javelins, train guards and throwers, and select them with a drag box. Three beasts march on your altar: Antalagon the wingless dragon, the Basalite Golem and the two-headed Dentra-mûn.
- **Pick a difficulty:** Peaceful has no timers and no attacks, Normal teaches combat step by step, Hard sends a beast whenever an offering is late.
- **Look it up:** an in-game encyclopedia lists every recipe, tribute, building and beast.
- **Earn your ascension:** each of the nine tributes opens a new region and grants a boon. Every new game has a different map.

**Download:** [Windows (x64)](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-Windows-x64.zip) · [macOS (Apple Silicon)](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-macOS-arm64.dmg) · [macOS (Intel)](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-macOS-x64.dmg)

The game is playable in English and Turkish, and you do not need to install Java. The builds are unsigned, so Windows or macOS may warn you on first launch. Built with Java and LibGDX.

[Watch 30 seconds of gameplay](docs/tanitim/yugg-lord.mp4) · [Screenshots](docs/tanitim/itch-io.md#ekran-görüntüleri)

*The rest of this page is in Turkish.*

---

## Türkçe

Yugg Lord, dağlık bir dünyada geçen karanlık fantezi temalı 2D izometrik/üstten piksel sanatlı bir koloni ve lojistik oyunudur. On iki Yugg ile başlarsın; yosunlu ve kuru otlu vadi topraklarından kademeli dağ kayalıklarına uzanan haritada ilk sunuyu depodaki malzemelerle tamamlayabilirsin. Altıncı sunu içinse 6 kademeli madeni en derin seviyeye indirip Ramtin çıkarman gerekir.

![Yugg Lord ana menüsü: dağlık vadi, raylar, dökümhaneler ve altın sunak](docs/menu.png)

## İndirme ve Kurulum (Windows & macOS)

Oyunu oynamak veya test etmek için **Java, JDK, Maven veya terminal gerekmez.**

### Windows (x64)

1. En güncel Windows paketini indir:
   [**YuggLord-Windows-x64.zip indir (GitHub Releases)**](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-Windows-x64.zip)
   *(Tüm sürümler için [Releases](https://github.com/bayrammetin/YuggLord/releases) sayfasına bakabilirsin.)*
2. İndirdiğin `.zip` dosyasının tamamını çıkar. Arşivden çıkan `YuggLord` klasöründe `YuggLord.exe`, `app` ve `runtime` yan yana durur.
3. Çıkardığın klasördeki `YuggLord.exe` dosyasına çift tıklayarak oyunu başlat.
   - Uygulama dijital imzalı olmadığı için Windows SmartScreen *"Bilinmeyen yayıncı"* uyarısı gösterirse **Ek bilgi → Yine de çalıştır** seçeneğini kullan.

### macOS (Apple Silicon & Intel)

1. Mac işlemcine uygun paketi indir:
   - **Apple Silicon (M serisi):** [**YuggLord-macOS-arm64.dmg indir (GitHub Releases)**](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-macOS-arm64.dmg)
   - **Intel Mac:** [**YuggLord-macOS-x64.dmg indir (GitHub Releases)**](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-macOS-x64.dmg)
2. İndirdiğin `.dmg` dosyasını aç ve `YuggLord.app` uygulamasını **Applications (Uygulamalar)** klasörüne sürükle.
3. `YuggLord.app` dosyasına çift tıklayarak oyunu başlat.
   - Uygulama Apple Developer sertifikasıyla imzalanmadığı için ilk açılışta *"doğrulanamadı"* uyarısı çıkarsa **Sistem Ayarları → Gizlilik ve Güvenlik → Yine de Aç** seçeneğini kullan.
   - Alternatif olarak Terminal'de şu komutu çalıştırıp uygulamayı yeniden açabilirsin:
     ```bash
     xattr -cr /Applications/YuggLord.app
     ```

Oyun hilal aylı gece gökyüzünden karanlık dağ sırtları, altın sunak ve dökümhaneler üzerinden inen 16-bit açılış sinematiğiyle başlar ve canlı ana menüye (**Yeni Oyun**, **Devam Et**, **Ayarlar**) yerleşir. İniş sırasında **Space**, **Enter**, **Esc** veya sol tık ile doğrudan ana menüye geçebilirsin.

> **Not:** Oyun kayıtları (`saves` klasörü) Windows paketinde `%APPDATA%\YuggLord\saves`, macOS paketinde ise `~/Library/Application Support/YuggLord/saves` konumunda otomatik olarak oluşturulur. Yeni sürüm kayıtları kendiliğinden bulur. v0.5.4 ve öncesinde kayıtlar Windows'ta `YuggLord.exe` yanındaydı: eski `saves` klasörünü yeni `YuggLord.exe` yanına koyup oyunu aç; oyun onları yeni yere kopyalar.

## Kaynak Koddan Çalıştırma (Geliştiriciler)

Geliştirme yapmak veya kaynak koddan derlemek için **JDK 21** ve **Maven** kurulu olmalıdır. Proje klasöründe:

```powershell
# Windows (PowerShell)
.\run_preview.bat
```

```bash
# macOS (Terminal)
./run_preview_macos.sh
```

İlk çalıştırmada Maven, LibGDX 1.13.1 ve masaüstü bağımlılıklarını indirir.

**Hazır deneme kolonisi:** `test_senaryo.bat`, üçüncü sunusu bitmiş ve o ana kadar açılan her yapısı kurulmuş bir koloniyi doğrudan açar. Lordu `test_senaryo.bat 2` gibi seçersin: 1 Korhan, 2 Taşata, 3 Morya. macOS'ta karşılığı `./run_preview_macos.sh --scenario 2` komutudur. Bu koloninin kayıtları ayrı durur (`saves/senaryo`).

## İlk sunudan yükselişe

Yeni oyun ekranında harita varsayılan olarak **Rastgele** seçilir. Sabit başlangıç için **Klasik** düğmesine bas veya **Dünya kodu** alanına başka bir koloniden aldığın kodu gir. `Esc` ile duraklatma menüsünü açıp oynadığın haritanın kodunu kopyalayabilirsin. Aynı kod ilk bölgenin zeminini, yüzey kaynaklarını ve mağarasını yeniden oluşturur.

Bir Lord ve bir zorluk seç. **Tab** ile İşçiler panelini aç. Korhan için **Bakır**, Taşata için **Mermer**, Morya için **Mantar** satırındaki `+` düğmesine bas. Ardından **Sunak taşıyıcısı** satırında `+` düğmesine bas. Toplayıcı kaynağı depoya, taşıyıcı da depodan sunağa götürür. Sağdaki panelde kotayı, sabır sayacını ve bir sonraki ödülü izleyebilirsin.

Başlangıç rehberi, Lord’un istediği ilk işlenmiş ürün sunağa ulaşana kadar sürer. Kaynak eksikse rehberin düğmesi ilgili menüyü açar ve gereken satırı vurgular. İşçiyi sen atarsın. İkinci sunuda bir engel devam ederse ipucu sunu panelinde görünür. **Atla** rehberi ve otomatik ipuçlarını kapatır.

Sunuya son 30 oyun saniyesi kaldığında sayaç belirginleşir ve tek bir uyarı sesi çalar. Süre ordu kurulurken veya kuşatmada durduğunda nedenini sayaçta görebilirsin.

![Üç kadim Lord: Korhan, Taşata ve Morya](docs/lordlar.png)

| Lord | İlk sunu | İkinci sunu | Gereken yapı |
|---|---|---|---|
| Korhan | 40 bakır | 40 saf bakır, 55 bazalt | Dökümhane |
| Taşata | 40 mermer | 54 bazalt blok, 70 mermer, 3 anıt puanı | Taş atölyesi |
| Morya | 40 mantar | 110 mantar likörü, 120 mantar, 1 kurban | İmbik |

Her sunu, lordun kalıcı bonusunu büyütür. Son dört sunu her lordda farklıdır ve tarım, av, atölye ve ordu ürünlerini de ister.

| Lord | Her sununun bonusu | Son sunularda istedikleri |
|---|---|---|
| Korhan | Askerlerin canı ve hasarı +%5 | Silah, zırh, koşum, post, alaşım |
| Taşata | Yapılar +%10 sağlam, üretim +%3 hızlı | Anıt taşı, çelik kiriş, kumaş, kitin, 23 yapıya kadar |
| Morya | Mantar, et ve likör +%8 | Et, likör, sakin mantar, kumaş, post, kurban |

Bütün sunuları, tarifleri, yapıları, hayvanları ve canavarları oyunun içinde **Ansiklopedi**'den (**E**) okuyabilirsin.

1. **Yiyecek ve yapı malzemesi topla.** Mantar, mermer, bazalt ve bakır toplayıcıları ata. Acil ihtiyaç için yüzey kaynağına tıklayarak en fazla beş birim toplayabilirsin.
2. **İlk sunudan sonra üretime başla.** **B** ile atölyeyi seç. Boş bir 4×4 alan bul, **R** ile döndür ve kapının önündeki kareyi açık bırak. Üretim işçisi ata. Dökümhanede dört birim cüruf birikirse atık sahası kur. Morya’nın istediği kurban için boşta bir Yugg ayırıp sunu panelindeki düğmeyi kullan.
3. **Madeni geliştir.** **C** ile ilk mağaraya git. 15 mermer ve 15 bazalt harcayarak maden kur. Tüneldeki cevheri seç, tünele madenci ata ve İşçiler panelinden bir maden taşıyıcısı görevlendir.
4. **Taşımayı hızlandır.** Cevheri maden taşıyıcıları ve kervancılar depoya götürür. Kervancı ahırdan bir kaya kertenkelesi alır, iple peşinden götürür ve yükü ona taşıtır. Önce en çok malzemenin biriktiği yerden başlar; maden ve depo panellerindeki **Kervan** düğmesiyle nerelere uğrayacağını seçersin. Hayvan yetmezse kervancı elde taşır. **Güçlü Taşıyıcılar** ve **Hızlı Hayvanlar** lütufları taşıma kapasitesini ve hızını artırır. Madene yakın ikinci bir depo yolu kısaltır.
   **Patika mı, ray mı?** İkisini de inşa menüsünün **Yol, eğlence, ticaret** sekmesinden, fareyi basılı tutup çizerek döşersin. Yol yapıya girmez, kapısının önünden geçer.

   | | Patika | Ray ve vagon |
   |---|---|---|
   | Açılışı | Baştan | İkinci sunudan sonra |
   | Kare bedeli | 1 bazalt | 1 bazalt blok, 1 saf bakır |
   | Ne kazandırır | Asker dışında herkes %50 hızlı yürür | Vagon 90 birim cevher taşır ama yavaştır |
   | Neyi taşır | Her şeyi | Yalnızca madenden çıkan cevheri |
   | Gereken işçi | Yok | Her vagona bir vagoncu |

   Ray madenin önünden başlar. Madene tıklayıp ürün karşılığında en çok dört vagon yaparsın ve vagoncu atarsın. Vagon önünden geçtiği atölyelere cevheri doğrudan bırakır.
5. **Bahçe aç.** İnşa menüsünden **Mantar bahçesi** seçip haritada istediğin boyda bir alan çiz (2 × 2 ile 8 × 8 arası). Bahçıvan ata: eker, hasat eder ve depoya taşır. Bahçeye tıklayıp çitinin kenarından veya köşesinden sürükleyerek sonradan genişletip daraltabilirsin; dışarıda kalan yatakların ekini gider.

   | Mantar | Ne işe yarar |
   |---|---|
   | Mantar | Yiyecek; imbikte likör, merhem ve biyoyakıt olur |
   | Lif mantarı | Dokuma tezgâhında life, lif de kumaşa dönüşür. Artan posa hayvan yemidir |
   | Sakin mantar | Korkmuş Yugg'ı sakinleştirir |

   Kumaş, konutu ve ahırı yükseltir. Konutlar yatak sayısını, tapınaklar itaati artırır.
6. **Hayvan yetiştir.** Mağara hayvanlarını 6 mantarla evcilleştir ve 8 × 8 karelik bir ahır kur (altında, arkasında ve kapısının önünde kaynak olmamalı); her ahır tek türe ayrılır. Bakıcı yem taşır: bir mantar iki posanın yerini tutar, ama posa bedavaya çıkar. Tok hayvanlar büyür ve ürer. Taş böceği sürüsü seçtiğin sayıya ulaşınca kesilir, iki damızlık kalır; et ve kitin verir. Kertenkele ahırı kervancılara yük hayvanı yetiştirir. Ahır büyüdükçe 6, 12 ve 18 hayvan alır.
7. **İri av.** Kaya boğası ve mağara ayısı evcilleşmez, yalnızca avlanır; çok et ve post verir. Avı birkaç seferde taşınır. Atölyede kitin ve posttan yapılan av takımı avı kısaltır ve avcıyı korur.
8. **Atölye kur.** Külçe, blok ve iksirlerden gelişmiş ürün yapar:

   | Ürün | Ne işe yarar |
   |---|---|
   | Alet takımı | Toplayıcı ve madenciler depodan kendiliğinden alır, daha hızlı çalışır; zamanla eskir |
   | Koşum | Kaya kertenkelesinin yükünü 15 birim artırır |
   | Çelik kiriş | Madenin 5. ve 6. seviyesi ile deponun son seviyesi için gerekir; Korhan sunuda da ister |
   | Oyma anıt taşı | Tapınağı yükseltir; Taşata sunuda da ister |
   | Mantar özütü | Korkmuş Yugg'ı bir kerede sakinleştirir; Morya sunuda da ister |
   | Rünlü çekirdek | Korhan'ın yedinci ve son sunusu |
   | Av takımı | Kaya boğası ve mağara ayısı avında harcanır |

   İmbiğe tıklayarak ürettiği ürünü değiştirebilirsin.

9. **Depoları ve üretimi ayarla.** **I** ile depo panelini aç. **Filtre** sekmesinde her deponun hangi ürünleri kabul edeceğini seçersin. **Zincir** sekmesi bir ürünün hangi adımda tıkandığını gösterir. Üretim yapısına tıklayınca stok hedefi ve öncelik verebilirsin; stok hedefe ulaşınca yapı durur.

10. **Ordu kur.** İlk sunudan sonra inşa menüsünün **Askeri** sekmesi açılır. Silahhane savaş baltası ve cida, zırhhane örgü ve levha zırh yapar. Kışlada sıraya aldığın Yugg donanımını depodan alır ve eğitimi bitince asker olur.

    | Asker | Donanım | Özelliği |
    |---|---|---|
    | Muhafız | Savaş baltası, levha zırh | Yakından vurur, dayanıklıdır |
    | Cidacı | Cida, örgü zırh | Uzaktan cida atar, zayıftır |

11. **Sunağı koru.** Canavar sunağa düz bir çizgide yürür, önüne çıkan yapıyı yıkıp harabeye çevirir. Sunak yıkılırsa koloni kaybeder. Bazalt suru ilk sunudan sonra fareyle hat çizerek kurarsın; Yugglar üstünden aşar, canavar yıkmak zorunda kalır. Cidacı kulesi ikinci sunudan sonra açılır ve depodaki cidayı kullanır. Kuleyi yerleştirirken veya kuleye tıklayınca beyaz daire menzilini (9 kare) gösterir.

    | Canavar | Nasıl dövüşür |
    |---|---|
    | Antalagon | Kanatsız ejderha. En hızlı ve en sert vuran odur |
    | Bazalit Golem | Yavaş ve çok dayanıklı. Uzaktan kaya fırlatır, yıkıldıktan 3 saniye sonra çevresini sarsar |
    | Dentra-mûn | İki başlı, odun maskeli iri dev. Sarmaşık kırbacıyla çevresindeki askerlere vurup onları savurur, yıkılınca iki küçük deve bölünür |

12. **Eğlence ve ticaret.** İkisi de ikinci sunudan sonra açılır. Şenlik evine gelen Yugg sunudan artan bir likör içer, beş dakika neşeli kalır: daha itaatkâr olur ve hızlı yürür. Eve tıklayıp bütün koloniye şölen verebilirsin. Pazar kurunca belirli aralıkla bir tüccar gelir ve üç takas önerir; sunuda eksik olan ürünü daha sık getirir.

### Zorluk

| Mod | Sunu | Canavar |
|---|---|---|
| Barışçıl | Süresizdir | Gelmez |
| Normal | Sürelidir. Üçüncü sunudan sonra 10 askerin olana dek süre durur | Ordu hazır olunca ilki, sonra her sunudan sonra bir tane gelir; 90 saniye önce haber verilir |
| Zor | Kotalar yarısı kadar fazladır | İlk sunudan sonra, süresi dolan her sunuda gelir; 30 saniye kala uyarılırsın |

Canavar haritadayken sununun süresi, doğum ve göç durur. Onu yenince yatak varsa üç göçmen birden gelir.

### Nüfus

- **Göç:** İtaat 70 ve üstündeyken dakikada bir Yugg gelir; 80'in üstünde bu daha sık olur.
- **Doğum:** Besin yetiyorsa dakikada her 20 Yugg için bir doğum olur ve doğumlar dakikaya yayılır. Et ve likör de varsa bu 15 Yugg'a kadar iner. Kıtlıkta doğum azalır, bollukta artar.

Her sunu komşu bir bölgeyi açar ve **Lütuf / Teknoloji Kartı** kazandırır (ilk sunudan sonra işleme ve 1 lütuf kartı, sonraki sunularda 3 karttan 1 lütuf seçimi). Dokuzuncu sunu sonuncusudur: yükselişe ulaşırsın, sunu paneli kapanır, Lord yeni bir şey istemez ve canavar göndermez. Aynı dünyada oynamayı sürdürebilirsin.

## Kontroller ve kayıt

| Tuş | İşlev |
|---|---|
| WASD veya yön tuşları, sol Shift | Kamerayı hareket ettir, hızlandır |
| Fare tekerleği, M | Yakınlaştır veya uzaklaştır, makro görünüme geç |
| Tab, B, I, P | İşçiler, inşa, depo, evcil hayvan yönetimi |
| C, N, Home | İlk mağara, son açılan bölgenin ilk mağarası, sunak |
| H, G, L | Harita katmanını değiştir, ızgarayı aç/kapat, olay günlüğünü aç/kapat |
| Boşluk, üst çubuk | Duraklat veya sürdür, 1× / 2× / 5× hız seç |
| E, F1, F11, V | Ansiklopedi, rehber, teknik bilgi, ses |
| R (yapı yerleştirirken) | Yapıyı döndür; altın kare kapının önünü gösterir ve boş kalır |
| Sol tuşla sürükle, R | Alandaki askerleri seç, bütün orduyu seç (Shift seçime ekler) |
| Sağ tık (asker seçiliyken) | Askerleri yürüt; canavara tıklarsan saldırt |
| Sağ tık, Esc | Yerleştirmeyi iptal et veya paneli kapat. Panel kapalıyken Esc menüyü açar. |
| F5 | Oynanan yuvaya kaydet (yeni oyunda yuva sorar) |

Oyun açılırken GitHub'daki son sürümü sorar; daha yenisi varsa ana menüde **Yeni sürüm** düğmesi çıkar ve indirme sayfasını açar. Bu istek oyuncu veya kayıtlar hakkında bilgi göndermez, internet yoksa oyun aynen çalışır.

Üç kayıt yuvası ve ayrı bir otomatik kayıt vardır. Yeni bir koloni otomatik kaydedilince önceki koloninin otomatik kaydı silinmez, yükleme ekranında ayrı bir satırda durur. Oyun 3 dakikada bir ve her sunudan sonra kendiliğinden kaydeder; kaydedilmemiş ilerleme varken pencere kapatılırsa, ana menüye dönülürse ya da yeni oyun başlatılırsa önce sorar. Esc duraklatma menüsünü açar; kaydetme ve yükleme ekranları oradadır, ana menüde ise **Devam Et** düğmesi kayıtları listeler. Dosyalar `saves` klasöründedir: `colony.dat` (1. yuva), `colony-2.dat`, `colony-3.dat`, `autosave.dat` ve `autosave-prev.dat`. Klasör kaynak sürümde proje kökünde, Windows paketinde `%APPDATA%\YuggLord\` altında, macOS paketinde `~/Library/Application Support/YuggLord/` altındadır.

**Ayarlar** hem ana menüde hem duraklatma menüsündedir: ses, tam ekran, ızgara, arayüz ve yazı boyutu, renk körlüğü paleti, dil (Türkçe, İngilizce) ve tuş atama. İlk açılışta dil bilgisayarın diline göre seçilir. Seçimler `saves/settings.properties` dosyasında kalır. Yukarıdaki tablo varsayılan tuşları gösterir; Esc, F11, yön tuşları ve sol Shift sabittir.

**Geliştirici modu** ayarların en altındadır. Açılınca haritanın üstünde **Geliştirici** düğmesi çıkar: süreyi 15× hızlandırır veya 5 dakikaya kadar atlar, depoyu doldurur, inşaatları ve sunuyu bitirir, asker ekler, canavar çağırır. Denemeler için konmuştur, oyunun dengesini bozar.

Metinler `assets/lang/tr.properties` ve `assets/lang/en.properties` dosyalarındadır. Eksik çeviriyi, kullanılmayan anahtarı ve koda yazılmış metni `LangTest` yakalar.

## Test ve paketleme

| Komut | Sonuç |
|---|---|
| `java tools/RunTests.java` | Windows ve macOS’ta Maven ile bağımlılıkları hazırlar, tüm kaynakları derler ve 25 test sınıfını grafik penceresi açmadan çalıştırır. Windows’ta `.\run_tests.bat ci` aynı komutu kullanır. |
| `.\run_preview.bat --war-check` | Zorluk seçimi, ordu, canavar ve sur ekranlarını üretir (`build/view100.png` – `build/view109.png`). |
| `.\run_preview.bat --light-check` | Aynı koloninin şafak, öğle, gün batımı ve gece görüntülerini üretir (`build/view301.png` – `build/view304.png`). |
| `.\run_preview.bat --life-check` | Sallanan ot ve karga sürüsü için saniyede 10 karelik 6 saniyelik film üretir (`build/view401.png` – `build/view460.png`). |
| `.\run_preview.bat --work-check` | Çalışan dökümhane ve madenin ateş, duman ve tozu için 6 saniyelik film üretir (`build/view501.png` – `build/view560.png`). |
| `.\run_preview.bat --road-check` | Patika, ray, vagon, şenlik evi ve pazar ekranlarını üretir (`build/view200.png` – `build/view213.png`). |
| `.\run_preview.bat --check` | LibGDX ile 21 oyun içi görüntü üretir (`build/view0.png` – `build/view20.png`). |
| `.\run_preview.bat --intro-check` | Açılış sinematiği ve ana menüden dört kare üretir (`build/intro0.png` – `build/intro3.png`). |
| `.\package_windows.ps1` | JDK 21 içindeki `jpackage` ile `build/windows/YuggLord/YuggLord.exe` ve çalışma dosyalarını üretir. |
| `./package_macos.sh` | macOS üzerinde `jpackage`, `codesign` ve `hdiutil` ile `YuggLord.app` ve `YuggLord-macOS-<arch>.dmg` üretir (`--arch arm64` veya `--arch x64`). |

Paketleme betiği mevcut oyun klasörünün üzerine yazmaz. Yeni bir çıktı için Windows'ta `.\package_windows.ps1 -Destination build\yeni`, macOS'ta `./package_macos.sh --dest build/yeni` kullan.

Yayın iş akışı, Windows x64, macOS Intel ve macOS Apple Silicon paketlerinin kendi çalıştırıcılarını proje klasörü dışında açar. Paketteki Java ortamı, GLFW, fontlar, lisanslar ve kayıt yükleme bu aşamada kontrol edilir. GitHub Actions’ta **Release** iş akışını çalıştırırken `release_tag` alanını boş bırakırsan yalnızca paket üretir ve denetler.

Windows uygulamasının grafik denemesi için **Release** iş akışında `main` dalını seç, `release_tag` alanını boş bırak ve `windows_desktop` seçeneğini aç. Ayrı bir Windows makinesi aynı ZIP'i indirir ve geçici bir Mesa kurulumu ile ana menüyü, Türkçe tam ekranı ve İngilizce pencereyi denetler. Mesa oyun paketine eklenmez. Üç görüntü `Windows-desktop` çıktısında saklanır.

Gerçek bir masaüstü oturumunda ayrıca ana menüyü ve tam ekran geçişini denemek için arşivi `tools/check_package.py` betiğine ver. Örneğin Apple Silicon’da `python3 tools/check_package.py build/macos/YuggLord-macOS-arm64.dmg --arch arm64 --graphics` çalıştır. Windows’ta oluşturulan ZIP için `python tools/check_package.py build/YuggLord-Windows-x64.zip --arch x64 --graphics` kullan. Deneme kayıtları geçici klasörde oluşturulur. Üç görüntüyü saklamak için komuta `--screenshots build/desktop` ekle.

[Proje mimarisi](ARCHITECTURE.md) · [Fazlar ve test kapsamı](ROADMAP.md) · [Görseller ve sesler](assets/ART.md)

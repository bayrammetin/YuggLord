# Yugg Lord

Yugg Lord, dağlık bir dünyada geçen karanlık fantezi temalı 2D izometrik/üstten piksel sanatlı bir koloni ve lojistik oyunudur. On iki Yugg ile başlarsın; yosunlu ve kuru otlu vadi topraklarından kademeli dağ kayalıklarına uzanan haritada ilk sunuyu depodaki malzemelerle tamamlayabilirsin. Altıncı sunu içinse 6 kademeli madeni en derin seviyeye indirip Ramtin çıkarman gerekir.

![Taşata'nın ilk sunusu, işçi atamaları ve merkezdeki altın sunak](docs/koloni.png)

## İndirme ve Kurulum (Windows & macOS)

Oyunu oynamak veya test etmek için **Java, JDK, Maven veya terminal gerekmez.**

### Windows (x64)

1. En güncel Windows paketini indir:
   [**YuggLord-Windows-x64.zip indir (GitHub Releases)**](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-Windows-x64.zip)
   *(Tüm sürümler için [Releases](https://github.com/bayrammetin/YuggLord/releases) sayfasına bakabilirsin.)*
2. İndirdiğin `.zip` dosyasını **tüm içeriğiyle birlikte** masaüstü gibi yazma izni olan bir klasöre çıkar.
   *(Zip içinden doğrudan çalıştırma; `app` ve `runtime` klasörleri `YuggLord.exe` dosyasının yanında kalmalı.)*
3. `YuggLord.exe` dosyasına çift tıklayarak oyunu başlat.
   - Uygulama dijital imzalı olmadığı için Windows SmartScreen *"Bilinmeyen yayıncı"* uyarısı gösterirse **Ek bilgi → Yine de çalıştır** seçeneğini kullan.

### macOS (Apple Silicon & Intel)

1. Mac işlemcine uygun paketi indir:
   - **Apple Silicon (M1 / M2 / M3 / M4):** [**YuggLord-macOS-arm64.dmg indir (GitHub Releases)**](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-macOS-arm64.dmg)
   - **Intel Mac:** [**YuggLord-macOS-x64.dmg indir (GitHub Releases)**](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-macOS-x64.dmg)
2. İndirdiğin `.dmg` dosyasını aç ve `YuggLord.app` uygulamasını **Applications (Uygulamalar)** klasörüne sürükle.
3. `YuggLord.app` dosyasına çift tıklayarak oyunu başlat.
   - Uygulama Apple Developer sertifikasıyla imzalanmadığı için ilk açılışta *"doğrulanamadı"* uyarısı çıkarsa **Sistem Ayarları → Gizlilik ve Güvenlik → Yine de Aç** seçeneğini kullan.
   - Alternatif olarak Terminal'de şu komutu çalıştırıp uygulamayı yeniden açabilirsin:
     ```bash
     xattr -cr /Applications/YuggLord.app
     ```

Oyun hilal aylı gece gökyüzünden karanlık dağ sırtları, altın sunak ve dökümhaneler üzerinden inen 16-bit açılış sinematiğiyle başlar ve canlı ana menüye (**Yeni Oyun**, **Devam Et**, **Ayarlar**) yerleşir. İniş sırasında **Space**, **Enter**, **Esc** veya sol tık ile doğrudan ana menüye geçebilirsin.

> **Not:** Oyun kayıtları (`saves` klasörü) Windows paketinde `YuggLord.exe` dosyasının bulunduğu yerde, macOS paketinde ise `~/Library/Application Support/YuggLord/saves` konumunda otomatik olarak oluşturulur.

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

## İlk sunudan yükselişe

Bir Lord seç. **Tab** ile İşçiler panelini açıp **Sunak taşıyıcısı** satırında `+` düğmesine bas. Taşıyıcı, mevcut kotanın eksik malzemesini depodan alır. Sağdaki sunu panelinde teslim edilen miktarı ve sıradaki ödülü izleyebilirsin.

| Lord | İlk sunu | İkinci sunu | Gereken yapı |
|---|---|---|---|
| Korhan | 40 bakır | 40 saf bakır ve 55 bazalt | Dökümhane |
| Taşata | 40 mermer | 54 bazalt blok, 70 mermer ve 3 anıt puanı | Taş atölyesi |
| Morya | 40 mantar | 110 mantar likörü, 120 mantar ve 1 kurban | İmbik |

1. **Yiyecek ve yapı malzemesi topla.** Mantar, mermer, bazalt ve bakır toplayıcıları ata. Acil ihtiyaç için yüzey kaynağına tıklayarak en fazla beş birim toplayabilirsin.
2. **İlk sunudan sonra üretime başla.** Açılan lütuf kartlarından birini seç. **B** ile atölyeyi seçip boş bir kareye yerleştir. İnşaat bitince üretim işçisi ata. Dökümhane için kömür veya biyoyakıt sağla. Cüruf üretimi durdurursa atık sahası kur. Taşata için her tamamlanan yapı bir anıt puanı, tapınak iki puan verir. Morya için boşta ve yük taşımayan bir Yugg ayırıp sunu panelindeki kurban düğmesini kullan.
3. **Madeni geliştir.** **C** ile ilk mağaraya git. 15 mermer ve 15 bazalt harcayarak maden kur. Tüneldeki cevheri seç, tünele madenci ata ve İşçiler panelinden bir maden taşıyıcısı görevlendir.
4. **Taşımayı düzenle.** Yugg’lar ürünleri yürüyerek veya bineklerle taşır. Ek depoları üretime ve madenlere yakın kur. Yıkım veya şantiye iptalinde iade ve iç stok kalan depolara sığmıyorsa oyun, açman gereken ek alanı gösterir.
5. **Koloniyi besle.** Mantar bağını kayalığa veya mağara yakınına kur. Mağara çevresindeki hayvanlara tıklayıp avlanabilir ya da onları yük taşımak için evcilleştirebilirsin. Konutlar yatak sayısını, tapınaklar itaati artırır.

Başlangıç rehberi, seçtiğin Lord’un ilk işlenmiş ürünü sunağa ulaşana kadar sürer. İkinci sunuda bir engel sürerse sunu paneli ilgili menüyü açan bir ipucu gösterir. **Atla** seçeneği rehberi ve otomatik ipuçlarını kapatır. Genel yardım **F1** ile açılır.

Her sunu komşu bir bölgeyi açar. İlk sunu işleme ve tarımı açar. İlk beş sununun her birinden sonra sunulan üç lütuftan birini seçebilirsin. Hasat ve taşıma kapasitesi gibi bonuslar seçtiğin lütuflara bağlıdır. Altıncı sunuda yükselişe ulaştıktan sonra aynı dünyada oynamayı sürdürebilirsin.

## Kontroller ve kayıt

| Tuş | İşlev |
|---|---|
| WASD veya yön tuşları, sol Shift | Kamerayı hareket ettir, hızlandır |
| Fare tekerleği, M | Yakınlaştır veya uzaklaştır, makro görünüme geç |
| Tab, B, I, P | İşçiler, inşa, depo, evcil binek yönetimi |
| C, N, Home | İlk mağara, son açılan bölgenin ilk mağarası, sunak |
| H, G | Harita katmanını değiştir, ızgarayı aç veya kapat |
| Boşluk, üst çubuk | Duraklat veya sürdür, 1× / 2× / 5× hız seç |
| F1, F11, V | Yardım, teknik bilgi, ses |
| Sağ tık, Esc | Yerleştirmeyi iptal et veya paneli kapat. Panel kapalıyken Esc menüyü açar. |
| F5 | Oynanan yuvaya kaydet (yeni oyunda yuva sorar) |

Üç kayıt yuvası ve ayrı bir otomatik kayıt vardır. Oyun 3 dakikada bir ve her sunudan sonra kendiliğinden kaydeder; kaydedilmemiş ilerleme varken pencere kapatılırsa, ana menüye dönülürse ya da yeni oyun başlatılırsa önce sorar. Esc duraklatma menüsünü açar; kaydetme ve yükleme ekranları oradadır, ana menüde ise **Devam Et** düğmesi kayıtları listeler. Dosyalar `saves` klasöründedir: `colony.dat` (1. yuva), `colony-2.dat`, `colony-3.dat` ve `autosave.dat`. Klasör kaynak sürümde proje kökünde, Windows paketinde `YuggLord.exe` yanında, macOS paketinde `~/Library/Application Support/YuggLord/` altındadır.

**Ayarlar** hem ana menüde hem duraklatma menüsündedir: ses, tam ekran, ızgara, arayüz ve yazı boyutu, renk körlüğü paleti, dil (Türkçe, İngilizce) ve tuş atama. İlk açılışta dil bilgisayarın diline göre seçilir. Seçimler `saves/settings.properties` dosyasında kalır. Yukarıdaki tablo varsayılan tuşları gösterir; Esc, F11, yön tuşları ve sol Shift sabittir.

Metinler `assets/lang/tr.properties` ve `assets/lang/en.properties` dosyalarındadır. Eksik çeviriyi, kullanılmayan anahtarı ve koda yazılmış metni `LangTest` yakalar.

## Test ve paketleme

| PowerShell komutu | Sonuç |
|---|---|
| `.\run_tests.bat ci` | Dokuz simülasyon ve kayıt test grubunu çalıştırır. LibGDX bağımlılıkları hazırsa ekran sınıflarını da derler ve animasyon, yapı grafiği, ayarlar ve çeviri olmak üzere dört ek test grubunu çalıştırır. |
| `.\run_preview.bat --check` | LibGDX ile altı oyun içi görüntü üretir (`build/view0.png` – `build/view5.png`). |
| `.\run_preview.bat --intro-check` | Açılış sinematiği ve ana menüden dört kare üretir (`build/intro0.png` – `build/intro3.png`). |
| `.\package_windows.ps1` | JDK 21 içindeki `jpackage` ile `build/windows/YuggLord/YuggLord.exe` ve çalışma dosyalarını üretir. |
| `./package_macos.sh` | macOS üzerinde `jpackage`, `codesign` ve `hdiutil` ile `YuggLord.app` ve `YuggLord-macOS-<arch>.dmg` üretir (`--arch arm64` veya `--arch x64`). |

Paketleme betiği mevcut oyun klasörünün üzerine yazmaz. Yeni bir çıktı için Windows'ta `.\package_windows.ps1 -Destination build\yeni`, macOS'ta `./package_macos.sh --dest build/yeni` kullan.

[Proje mimarisi](ARCHITECTURE.md) · [Fazlar ve test kapsamı](ROADMAP.md) · [Görseller ve sesler](assets/ART.md)

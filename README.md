# Yugg Lord

Yugg Lord, dağlık bir dünyada geçen karanlık fantezi temalı 2D izometrik/üstten piksel sanatlı bir koloni ve lojistik oyunudur. On iki Yugg ile başlarsın; yosunlu ve kuru otlu vadi topraklarından kademeli dağ kayalıklarına uzanan haritada ilk sunuyu depodaki malzemelerle tamamlayabilirsin. Altıncı sunu içinse 6 kademeli madeni en derin seviyeye indirip Ramtin çıkarman gerekir.

![Taşata'nın ilk sunusu, işçi atamaları ve merkezdeki altın sunak](docs/koloni.png)

## İndirme ve Kurulum (Windows — Önerilen)

Oyunu oynamak veya test etmek için **Java, JDK, Maven veya terminal gerekmez.**

1. En güncel Windows paketini indir:
   [**YuggLord-Windows-x64.zip indir (GitHub Releases)**](https://github.com/bayrammetin/YuggLord/releases/latest/download/YuggLord-Windows-x64.zip)
   *(Tüm sürümler için [Releases](https://github.com/bayrammetin/YuggLord/releases) sayfasına bakabilirsin.)*
2. İndirdiğin `.zip` dosyasını **tüm içeriğiyle birlikte** masaüstü gibi yazma izni olan bir klasöre çıkar.
   *(Zip içinden doğrudan çalıştırma; `app` ve `runtime` klasörleri `YuggLord.exe` dosyasının yanında kalmalı.)*
3. `YuggLord.exe` dosyasına çift tıklayarak oyunu başlat.
   - Uygulama dijital imzalı olmadığı için Windows SmartScreen *"Bilinmeyen yayıncı"* uyarısı gösterirse **Ek bilgi → Yine de çalıştır** seçeneğini kullan.

Oyun hilal aylı gece gökyüzünden karanlık dağ sırtları, altın sunak ve dökümhaneler üzerinden inen 16-bit açılış sinematiğiyle başlar ve canlı ana menüye (**Yeni Oyun**, **Devam Et**, **Ayarlar**) yerleşir. İniş sırasında **Space**, **Enter**, **Esc** veya sol tık ile doğrudan ana menüye geçebilirsin.

> **Not:** Oyun kayıtları (`saves/colony.dat`), `YuggLord.exe` dosyasının bulunduğu klasörde otomatik olarak oluşturulur.

## Kaynak Koddan Çalıştırma (Geliştiriciler)

Geliştirme yapmak veya kaynak koddan derlemek için **JDK 21** ve **Maven** kurulu olmalıdır. Proje klasöründe PowerShell ile:

```powershell
.\run_preview.bat
```

İlk çalıştırmada Maven, LibGDX 1.13.1 ve masaüstü bağımlılıklarını indirir.

## İlk sunudan yükselişe

Bir Lord seç. **Tab** ile İşçiler panelini açıp **Sunak taşıyıcısı** satırında `+` düğmesine bas. Taşıyıcı eksik malzemeyi depodan alır. Sağdaki panelde kotayı ve bir sonraki ödülü izleyebilirsin.

| Lord | İlk sunu | İkinci sunu | Gereken yapı |
|---|---|---|---|
| Korhan | 20 bakır | 6 saf bakır | Dökümhane |
| Taşata | 20 mermer | 6 bazalt blok | Taş atölyesi |
| Morya | 20 mantar | 6 mantar likörü ve 1 Yugg | İmbik |

1. **Yiyecek ve yapı malzemesi topla.** Mantar, mermer, bazalt ve bakır toplayıcıları ata. Acil ihtiyaç için yüzey kaynağına tıklayarak en fazla beş birim toplayabilirsin.
2. **İlk sunudan sonra üretime başla.** **B** ile yapıyı seçip boş bir kareye yerleştir. Üretim işçisi ata. Dökümhanede dört birim cüruf birikirse atık sahası kur. Morya’nın istediği kurban için boşta bir Yugg ayırıp sunu panelindeki düğmeyi kullan.
3. **Madeni geliştir.** **C** ile ilk mağaraya git. 15 mermer ve 15 bazalt harcayarak maden kur. Tüneldeki cevheri seç, tünele madenci ata ve İşçiler panelinden bir maden taşıyıcısı görevlendir.
4. **Taşımayı hızlandır.** İkinci sunu maden panelindeki kanalı, üçüncü sunu ray yükseltmesini açar. Oyun depoya giden yolu otomatik bulur. Her raylı hat üç lokomotifçi, her sefer bir biyoyakıt gerektirir. İmbiğe tıklayarak ürettiği ürünü değiştirebilirsin.
5. **Koloniyi besle.** Mantar bağını kayalığa veya mağara yakınına kur. Mağara çevresindeki hayvanlara tıklayıp avlanabilir ya da onları yük taşımak için evcilleştirebilirsin. Konutlar yatak sayısını, tapınaklar itaati artırır.

Her sunu komşu bir bölgeyi açar. Dördüncü sunu çift hasat, beşinci sunu iki kat taşıma kapasitesi sağlar. Altıncı sunuda yükselişe ulaştıktan sonra aynı dünyada oynamayı sürdürebilirsin.

## Kontroller ve kayıt

| Tuş | İşlev |
|---|---|
| WASD veya yön tuşları, sol Shift | Kamerayı hareket ettir, hızlandır |
| Fare tekerleği, M | Yakınlaştır veya uzaklaştır, makro görünüme geç |
| Tab, B, I, P | İşçiler, inşa, depo, evcil binek yönetimi |
| C, N, Home | İlk mağara, son açılan bölgenin ilk mağarası, sunak |
| H, G | Harita katmanını değiştir, ızgarayı aç veya kapat |
| Boşluk, üst çubuk | Duraklat veya sürdür, 1× / 2× / 5× hız seç |
| F1, F11, V | Rehber, teknik bilgi, ses |
| Sağ tık, Esc | Yerleştirmeyi iptal et veya paneli kapat. Panel kapalıyken Esc menüyü açar. |
| F5 | Tek kayıt yuvasını güncelle |

**Kapatmadan veya başka bir Lord seçmeden önce F5 ile kaydet.** Ana menüde **Kaydı yükle** düğmesini kullan. Kayıt dosyası `saves/colony.dat` kaynak sürümde proje kökünde, Windows paketinde `YuggLord.exe` yanında oluşturulur.

## Test ve paketleme

| PowerShell komutu | Sonuç |
|---|---|
| `.\run_tests.bat ci` | Grafik penceresi açmadan altı test grubunu çalıştırır. LibGDX bağımlılıkları indirilmişse ekran sınıflarını da derler. JDK 21 yeterlidir. |
| `.\run_preview.bat --check` | LibGDX ile altı oyun içi görüntü üretir (`build/view0.png` – `build/view5.png`). |
| `.\run_preview.bat --intro-check` | Açılış sinematiği ve ana menüden dört kare üretir (`build/intro0.png` – `build/intro3.png`). |
| `.\package_windows.ps1` | JDK 21 içindeki `jpackage` ile `build/windows/YuggLord/YuggLord.exe` ve çalışma dosyalarını üretir. |

Paketleme betiği mevcut oyun klasörünün üzerine yazmaz. Yeni bir çıktı için `.\package_windows.ps1 -Destination build\yeni` kullan.

[Proje mimarisi](ARCHITECTURE.md) · [Fazlar ve test kapsamı](ROADMAP.md) · [Görseller ve sesler](assets/ART.md)

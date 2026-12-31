# Görseller ve sesler

Oyun çalışmaya hazır PNG ve WAV dosyalarını depodan okur. Kaynak kodu derlerken bunları yeniden üretmek gerekmez.

## Kadim Lordlar

![Soldan sağa Korhan, Taşata ve Morya](textures/lords.png)

[Art.java](../src/main/java/com/yugglord/preview/Art.java), `lords.png` görselini yatayda üç eşit parçaya ayırır. Soldan sağa sıralama [DivineDemand.java](../src/main/java/com/yugglord/world/DivineDemand.java) içindeki Lord sırasıyla aynıdır. Görsel hem seçim ekranında hem sunu panelinde kullanılır.

<details>
<summary>Üretimde kullanılan Yugg Lordu tasarım yönlendirmesi</summary>

> Dark-fantasy 16-bit / 32-bit pixel art character bust portraits (three 1:1 square panels stitched side-by-side at 1920 × 640, no borders or text). True Yugg species anatomy matching `yugg_walk_24x24.png` and `altar_golden_128.png`: beardless craggy ash/slate-grey stone skin, heavy furrowed overhanging brow ridge, broad bulbous nose, pointed troglodyte ears, heavy jaw with subtle lower fangs/tusks, massive hunched subterranean shoulders, glowing divine eyes. Left (Korhan, Savaş Lordu): blackened-iron and hammered-copper horned war-crown, ember-cracked plate pauldrons, crimson war-mantle, molten copper smelter cavern. Middle (Taşata, Anıt Lordu): stepped golden ziggurat crown inset with turquoise, carved basalt-and-gold megalithic armor, sunlit mountain monument sanctuary. Right (Morya, Ritüel Lordu): rune-trimmed indigo shamanic hood overgrown with bioluminescent violet-cyan cave mushrooms, cyan ritual cheek runes, octagonal mushroom talisman, clawed Yugg hand holding a glowing cyan mushroom-liquor flask.

</details>

## Yapı, Zemin, Cevher, Ürün, Fauna ve Ses Dosyaları

Tüm dokular oyunun karanlık fantezi izometrik/3-4 piksel sanat temasına uygun şeffaf veya dikişsiz PNG dosyaları olarak `assets/textures/` altında yer alır (üretimde kullanılan ham referans sayfaları `*_raw.jpg` olarak saklanır ve paketleme sırasında dışarıda bırakılır):

| Grup | Dosyalar (`assets/textures/`) | Çözünürlük ve Notlar |
|---|---|---|
| **Zemin & Geçişler** | `ground_dirt.png`, `ground_rock.png`, `stone_edges.png`, `ground_foliage.png` | `384 × 384` dikişsiz toprak ve kaya (`8 × 8` kare); `512 × 320` (`64 × 64` hücreli) 16 kenar biçimi × 2 varyasyon ve 4 iç köşe; `252 × 36` (`7 × 36 × 36`) kuru dağ otu, yosun ve çakıl şeridi. İlk üçünü `java tools/Ground.java`, Codex ile üretilen `ground_*_raw.png` kaynaklarından hazırlar. Eski `dirt_32*.png` ve `stone_32*.png` oyunda kullanılmaz |
| **Merkez Sunak, Mağara & Depolar** | `altar_golden_128.png`, `cave_transparent.png`, `storage_lvl1..3.png` | `128 × 128` altın sunak, `48 × 48` doğal mağara; depo her seviyede üç görünüm (aşağıdaki yapı hücresi) |
| **6 Seviyeli Madenler** | `mine_lvl1.png` .. `mine_lvl6.png` | Tek görünüm (ön), aşağıdaki yapı hücresi |
| **Koloni, Üretim & Askeri Yapılar (12)** | `house.png`, `temple.png`, `smelter.png`, `mason.png`, `dump.png`, `still.png`, `workshop.png`, `weaver.png`, `smithy.png`, `armory.png`, `barracks.png`, `tower.png` | `696 × 304`: yan yana üç `232 × 304` hücre (ön, kapısı sağda yan, arka). `192 × 192` taban her hücrede sol alt köşesiyle `(14, 298)` noktasına oturur. Batıya bakan yapı yan görünümün aynalanmışıdır |
| **Ahır & Bahçe** | `barn_lvl1..3.png`, `crops.png` | Ahır yukarıdaki yapı hücresini kullanır, çitin ortasında durur; `144 × 144`, üç mantar türünün üç büyüme evresi (`48 × 48` hücre). Çit, ağıl zemini ve tarla toprağı [Art.java](../src/main/java/com/yugglord/preview/Art.java) içinde çizilir |
| **İri hayvanlar** | `bull.png`, `bear.png` | `384 × 192`, `96 × 96` hücre, ayak tabanı 92. satırda. Üst satır yan yürüyüş (4), alt satır ön (2) ve arka (2) |
| **Birimler & Fauna** | `yugg_sheet.png`, `fauna_sheet.png` | `256 × 256`, `64 × 64` hücre, ayak tabanı 61. satırda. Yugg satırları: yan, ön, arka yürüyüş ve kazma. Fauna satırları: kertenkele yan, böcek yan, kertenkele ön/arka (2 + 2), böcek ön/arka (2 + 2). Yan kareler sağa bakar, sola bakan birim oyunda aynalanır |
| **Meslek pozları** | `yugg_jobs.png` | `256 × 256`, `64 × 64` hücre. Satırlar: çekiç (inşaatçı), eğilip toplama (mantarcı), mızrak (avcı), tokmak ve maşa (üretim işçisi). Kareler: geriye alma, kaldırma, vuruş, toparlanma |
| **Eski birim kareleri** | `yugg_walk_24x24.png`, `yugg_walk_16x16.png`, `beetle0..1.png`, `lizard0..1.png` | Artık oyunda çizilmez; tasarım referansı olarak durur |
| **Cevher, Malzeme & İksirler (30)** | `marble_24`, `copper_24`, `basalt_24`, `mushroom_24`, `coal_24`, `tin_24`, `iron_24`, `slag_24`, `bramit_24`, `ramtin_24`, `ingot_24`, `block_24`, `extract_24`, `liquor_24`, `salve_24`, `fuel_24`, `meat_24`, `tools_24`, `harness_24`, `beam_24`, `monument_24`, `runecore_24`, `fibershroom_24`, `calmshroom_24`, `fiber_24`, `pulp_24`, `cloth_24`, `chitin_24`, `hide_24`, `huntgear_24` | Yüzey kaynakları (`24 × 24`), derin cevherler, külçe/blok, imbik iksirleri ve et (`40 × 40`) |
| **Açılış Sinematiği & Ana Menü** | `intro_sky.png`, `intro_ridge.png`, `intro_valley.png`, `intro_ledge.png`, `intro_sprites.png`, `logo_yugg_lord.png` | `1000 × 562` nearest-neighbor 16-bit hilal aylı gökyüzü, karanlık dağ sırtları geçişi, vadi sahnesi, ön plan kaya katmanı, vagon/fauna/obsidyen buton atlası (`512 × 256`) ve taş-bronz başlık (`378 × 220`) |

## Yazı tipleri

`assets/fonts/` altındaki iki yazı tipi [Fonts.java](../src/main/java/com/yugglord/preview/Fonts.java) ile yüklenir; ikisi de SIL Open Font License 1.1 ile dağıtılır ve [Google Fonts deposundan](https://github.com/google/fonts) alınmıştır.

| Dosya | Kullanıldığı yer | Lisans |
|---|---|---|
| `FiraSans-Bold.ttf` | Arayüz metinleri; PT Serif'te bulunmayan `→` işareti | `FiraSans-OFL.txt` |
| `PT_Serif-Web-Bold.ttf` | Başlıklar | `PT_Serif-OFL.txt` |

Metinlere ASCII dışında yeni bir harf eklenecekse `Fonts.EXTRA_GLYPHS` de güncellenmelidir; eksiği `LangTest` ve `FontsTest` yakalar.

## Ses üreticileri

Proje kökünden JDK 21 ile çalıştırılabilen ses üreticileri:

| Komut | Ürettiği dosyalar |
|---|---|
| `java tools/Chimes.java` | [Sesler](sound) içinde düğme için `tap.wav`, inşaat için `stone.wav`, sunu için `offering.wav` ve yükseliş için `ascent.wav` |
| `java tools/IntroMusic.java` | Açılış inişi ve ana menü döngüsü için senkronize uzak vurmalı davul (`intro_drums.wav`) ve tam gövdeli ritmik-melodik vurmalı (`intro_melody.wav`) katmanları |

Birim kareleri Gemini ile üretilen `yugg_sheet_raw.jpg` ve `yugg_jobs_raw.jpg` (yeşil zemin) ile `fauna_sheet_raw.jpg` (macenta zemin) sayfalarından `java tools/SpriteSheet.java` ile kesilir. Yön, adım ve yumuşatma [UnitAnimator.java](../src/main/java/com/yugglord/preview/UnitAnimator.java) içindedir.

Bütün yapı, depo, ahır ve maden çizimleri ChatGPT ile üretilen `buildings_1..8_raw.jpg` (macenta zemin) sayfalarından `java tools/KeyedSprites.java` ile kesilir; eski izometrik yapı sayfaları (`sites_part*`, `workshop`, `weaver`, `barn`, `war_buildings`, `armory`, `storage_lvl*`, `mine_lvl*` `_raw`) yalnızca referans olarak durur. Atölye ürün simgeleri Gemini ile üretilen `workshop_goods_raw.jpg` görselinden `java tools/KeyedSprites.java` ile kesilir. Tarım ürünleri (`goods_farm_raw.jpg`), Gemini ve Codex ile üretilen ekin, boğa ve ayı sayfaları da (`crops_raw`, `bull_raw`, `bear_raw`) aynı araçla kesilir. Canavarlar da (`antalagon_raw`, `golem_raw`, `dentra_raw`, `sapling_raw`) Gemini ile üretildi: 4 × 2 kare, üstte yürüyüş, altta saldırı, hepsi sağa bakar. Halat, sarmaşık kırbaç, fırlatılan cida ve tasma `ropes_raw` sayfasından `ropes.png` dosyasına kesilir; oyun halatı ve kırbacı dilim dilim döşeyip kıvırır ([Playfield.java](../src/main/java/com/yugglord/preview/Playfield.java) `drawCord`). Dentra-mûn'un saldırı kareleri değişirse kırbacın tutulduğu yer (`WHIP_HAND`) de güncellenmelidir.

Askerlerin yan yürüyüşü ve saldırısı Gemini sayfalarından (`soldier_guard_raw`, `soldier_cida_raw`), önden ve arkadan yürüyüşleri (`soldier_guard_turn_raw`, `soldier_cida_turn_raw`), ve donanım simgeleri (`war_goods_raw`) Codex sayfalarından yine `java tools/KeyedSprites.java` ile kesilir.

Alev, testere ve üç inşaat aşaması ayrı dosya değildir; [BuildingArt.java](../src/main/java/com/yugglord/preview/BuildingArt.java) bunları açılışta yapı görsellerinden üretir. Bir yapı görseli değişirse aynı dosyadaki alev ve baca konumları da güncellenmelidir; `BuildingArtTest` uyuşmazlığı yakalar.

*(Not: Eski geçici geometrik doku üreticisi [PixelArt.java](../tools/PixelArt.java) arşiv amaçlı durmaktadır; çalıştırılırsa el çizimi tematik PNG dokuların üzerine yazacağı için çalıştırılmamalıdır.)*

Patika, ray ve vagon dosyadan gelmez; [Art.java](../src/main/java/com/yugglord/preview/Art.java) içindeki `makePath`, `makeRail` ve `makeWagon` açılışta çizer. Komşu karelere göre 16 biçim üretilir. `tavern.png` ve `market.png` sekizinci yapı sayfasından kesilir.

## Işık ve gölge

Güneş gölgeleri, gün döngüsü ve lambalar dosyadan gelmez; her karede çizilir.

- [Daylight.java](../src/main/java/com/yugglord/preview/Daylight.java) günün saatine göre havanın rengini, gölgenin boyunu ve koyuluğunu verir. Bir gün `9600` adım, yani 1× hızda 8 dakikadır. Yalnızca görüntüdür; simülasyonu etkilemez.
- Yapı görsellerinin ışığı soldan geldiği için gölgeler hep sağ alta düşer. Yeni görseller de sol üstten aydınlatılmalıdır.
- [Playfield.java](../src/main/java/com/yugglord/preview/Playfield.java) `renderSunShadows` gölgeleri ayrı bir katmanda birleştirir; üst üste binen gölgeler koyulaşmaz. `renderLight` havanın rengini, bulut gölgelerini ve lambaları sahneyle çarpar. Harita katmanları (`H`) ışıktan etkilenmez.
- `run_preview.bat --light-check` aynı koloniyi şafak, öğle, gün batımı ve gecede çizer (`build/view301.png` – `build/view304.png`).

## Haritadaki hareket

Hareketler azdır ve yalnızca görüntüdür; göz önce Yugg'lara ve düşmana gitmelidir.

- **Kuru ot:** `ground_foliage.png` içindeki ilk üç görsel. `Playfield.wind` esintiyi haritadan soldan sağa dalga gibi geçirir; otun tabanı yerinde kalır, tepesi eğilir. Yosun ve taşlar sallanmaz.
- **Kargalar:** Görseli `Art.makeCrow` kodla çizer. [Crows.java](../src/main/java/com/yugglord/preview/Crows.java) 40–90 saniyede bir 2–5 kuşluk tek sürü geçirir. Gece ve haritada canavar varken yeni sürü gelmez. Gölgeleri güneş gölgeleriyle aynı katmana çizilir.
- `run_preview.bat --life-check` altı saniyelik film karelerini üretir (`build/view401.png` – `build/view460.png`).

## Dökümhane ateşi, duman ve toz

- **Ateş:** `BuildingArt.hearth`, `smelter.png` içindeki çizilmiş ateşi, közü ve akan metali dalgalandırır; üstüne ayrı alev binmez. Görsel değişirse `HEARTH` alanı ve ocak ağzı (`inArch`) da güncellenmelidir.
- **Baca dumanı ve maden tozu:** `BuildingArt.puff` iki ayrı bulut çizer. Duman gri ve topaktır, çalışan dökümhanenin bacasından yükselir. Toz kum rengi, yayvan ve tanelidir, yalnızca içinde işçi olan madenin ağzından çıkar.
- `run_preview.bat --work-check` altı saniyelik film karelerini üretir (`build/view501.png` – `build/view560.png`).

## Oyunda kontrol

`run_preview.bat --check` ile ekranları oluştur. [README](../README.md) içindeki Lord seçimi görseli bu komutun ürettiği `view0.png` karesidir; ana menü görseli `--intro-check` ile yenilenebilir. Yeni bir doku eklediğinde [Art.java](../src/main/java/com/yugglord/preview/Art.java) içindeki yükleme sırasını ve [Windows paketine](../package_windows.ps1) hangi dosyaların girdiğini kontrol et. Paketleme betiği adında `raw` veya `screenshot` geçen PNG dosyalarını dışarıda bırakır.

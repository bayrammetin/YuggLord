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
| **Zemin & Geçişler** | `dirt_32.png`, `dirt_32_2.png`, `dirt_32_3.png`, `stone_32.png`, `stone_32_2.png`, `stone_32_3.png`, `stone_edges.png`, `ground_foliage.png` | `48 × 48` dikişsiz 3 toprak ve 3 kayalık varyasyonu; `512 × 320` (`64 × 64` hücreli) 16-bitmask × 2 varyasyon 3/4 kaya yamacı + gölge geçiş sayfası; `252 × 36` (`7 × 36 × 36`) kuru dağ otu, yosun ve çakıl şeridi |
| **Merkez Sunak, Mağara & Depolar** | `altar_golden_128.png`, `cave_transparent.png`, `storage_lvl1..3.png` | `128 × 128` altın sunak, `48 × 48` doğal mağara, `64 × 64` 3 seviyeli izometrik depo |
| **6 Seviyeli Madenler** | `mine_lvl1.png` .. `mine_lvl6.png` | `128 × 128` yüksek çözünürlüklü doku; haritada S1–S2, S3–S4 ve S5–S6 kademeli büyüyerek çizilir |
| **Koloni & İşleme Yapıları (8)** | `house.png`, `temple.png`, `smelter.png`, `mason.png`, `dump.png`, `still.png`, `workshop.png`, `weaver.png` | `80 × 80` izometrik konut, tapınak, dökümhane, taş atölyesi, atık sahası, imbik, atölye ve dokuma tezgâhı |
| **Ahır & Bahçe** | `barn.png`, `crops.png` | `432 × 144`, üç seviyeli ahır (`144 × 144` hücre); `144 × 144`, üç mantar türünün üç büyüme evresi (`48 × 48` hücre). Çit, ağıl zemini ve tarla toprağı [Art.java](../src/main/java/com/yugglord/preview/Art.java) içinde çizilir |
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

Atölye yapısı ve ürün simgeleri Gemini ile üretilen `workshop_raw.jpg` ve `workshop_goods_raw.jpg` (macenta zemin) görsellerinden `java tools/KeyedSprites.java` ile kesilir. Tarım ürünleri (`goods_farm_raw.jpg`), Gemini ve Codex ile üretilen ekin, dokuma tezgâhı, ahır, boğa ve ayı sayfaları da (`crops_raw`, `weaver_raw`, `barn_raw`, `bull_raw`, `bear_raw`) aynı araçla kesilir. Canavarlar da (`antalagon_raw`, `golem_raw`, `dentra_raw`, `sapling_raw`) Gemini ile üretildi: 4 × 2 kare, üstte yürüyüş, altta saldırı, hepsi sağa bakar. Halat, sarmaşık kırbaç, fırlatılan cida ve tasma `ropes_raw` sayfasından `ropes.png` dosyasına kesilir; oyun halatı ve kırbacı dilim dilim döşeyip kıvırır ([Playfield.java](../src/main/java/com/yugglord/preview/Playfield.java) `drawCord`). Dentra-mûn'un saldırı kareleri değişirse kırbacın tutulduğu yer (`WHIP_HAND`) de güncellenmelidir.

Askerlerin yan yürüyüşü ve saldırısı Gemini sayfalarından (`soldier_guard_raw`, `soldier_cida_raw`), önden ve arkadan yürüyüşleri (`soldier_guard_turn_raw`, `soldier_cida_turn_raw`), askeri yapılar (`war_buildings_raw`), silahhaneden uzaktan da ayrılsın diye yeniden çizilen kubbeli zırhhane (`armory_raw`, Gemini; taban avlusu sonradan daraltıldı) ve donanım simgeleri (`war_goods_raw`) Codex sayfalarından yine `java tools/KeyedSprites.java` ile kesilir.

Alev, testere ve üç inşaat aşaması ayrı dosya değildir; [BuildingArt.java](../src/main/java/com/yugglord/preview/BuildingArt.java) bunları açılışta yapı görsellerinden üretir. Bir yapı görseli değişirse aynı dosyadaki alev ve baca konumları da güncellenmelidir; `BuildingArtTest` uyuşmazlığı yakalar.

*(Not: Eski geçici geometrik doku üreticisi [PixelArt.java](../tools/PixelArt.java) arşiv amaçlı durmaktadır; çalıştırılırsa el çizimi tematik PNG dokuların üzerine yazacağı için çalıştırılmamalıdır.)*

## Oyunda kontrol

`run_preview.bat --check` ile ekranları oluştur. [README](../README.md) içindeki Lord seçimi görseli bu komutun ürettiği `view0.png` karesidir; ana menü görseli `--intro-check` ile yenilenebilir. Yeni bir doku eklediğinde [Art.java](../src/main/java/com/yugglord/preview/Art.java) içindeki yükleme sırasını ve [Windows paketine](../package_windows.ps1) hangi dosyaların girdiğini kontrol et. Paketleme betiği adında `raw` veya `screenshot` geçen PNG dosyalarını dışarıda bırakır.

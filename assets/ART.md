# Görseller ve sesler

Oyun çalışmaya hazır PNG ve WAV dosyalarını depodan okur. Kaynak kodu derlerken bunları yeniden üretmek gerekmez.

## Kadim Lordlar

![Soldan sağa Korhan, Taşata ve Morya](textures/lords.png)

[Art.java](../src/main/java/com/yugglord/preview/Art.java), `lords.png` görselini yatayda üç eşit parçaya ayırır. Soldan sağa sıralama [DivineDemand.java](../src/main/java/com/yugglord/world/DivineDemand.java) içindeki Lord sırasıyla aynıdır. Görsel hem seçim ekranında hem sunu panelinde kullanılır.

<details>
<summary>Yerleşik ImageGen aracında kullanılan özgün istem</summary>

> Use case: stylized-concept. Asset type: one single ultra-wide game character selection triptych, exact aspect ratio 3:1 landscape. THREE equal square panels meeting edge to edge with no border, no typography, no letters, no symbols. Original retro dark fantasy pixel art, dramatic expertly hand-pixeled 16-bit RPG character bust portraits, chunky clusters, limited palette, black outlines, high contrast, glowing eyes and vivid atmospheric rim lighting. Centers of faces at 1/6, 3/6, 5/6 of canvas. Three formidable ancient short mountain dwarf deities of Yugg Lord, facing the viewer in the same close-up bust scale. Left third: embers, deep red orange volcanic forge, thick black beard and blazing eyes through slit in a rugged black iron horned helmet with brass trim, heavy plate pauldrons, god of war. Middle third: rich golden sunlit mountain temple, grey stone skin, massive braided white beard, tall angular stepped golden masonry crown inset with turquoise, stern architect god of monuments. Right third: purple mushroom cavern, violet and luminous cyan, mysterious indigo hooded shaman goddess with glowing cyan eyes under a crown of violet bioluminescent mushrooms, alchemical flask, god of rituals. Backs are dark and moody, portraits fill panels. Do not draw UI, captions, or frames.

</details>

## Yapı, Zemin, Cevher, Ürün, Fauna ve Ses Dosyaları

Tüm dokular oyunun karanlık fantezi izometrik/3-4 piksel sanat temasına uygun şeffaf veya dikişsiz PNG dosyaları olarak `assets/textures/` altında yer alır (üretimde kullanılan ham referans sayfaları `*_raw.jpg` olarak saklanır ve paketleme sırasında dışarıda bırakılır):

| Grup | Dosyalar (`assets/textures/`) | Çözünürlük ve Notlar |
|---|---|---|
| **Zemin & Geçişler** | `dirt_32.png`, `dirt_32_2.png`, `dirt_32_3.png`, `stone_32.png`, `stone_32_2.png`, `stone_32_3.png`, `stone_edges.png`, `ground_foliage.png` | `48 × 48` dikişsiz 3 toprak ve 3 kayalık varyasyonu; `512 × 320` (`64 × 64` hücreli) 16-bitmask × 2 varyasyon 3/4 kaya yamacı + gölge geçiş sayfası; `252 × 36` (`7 × 36 × 36`) kuru dağ otu, yosun ve çakıl şeridi |
| **Merkez Sunak, Mağara & Depolar** | `altar_golden_128.png`, `cave_transparent.png`, `storage_lvl1..3.png` | `128 × 128` altın sunak, `48 × 48` doğal mağara, `64 × 64` 3 seviyeli izometrik depo |
| **6 Seviyeli Madenler** | `mine_lvl1.png` .. `mine_lvl6.png` | `128 × 128` yüksek çözünürlüklü doku; haritada S1–S2, S3–S4 ve S5–S6 kademeli büyüyerek çizilir |
| **Koloni & İşleme Yapıları (7)** | `house.png`, `temple.png`, `smelter.png`, `mason.png`, `dump.png`, `farm.png`, `still.png` | `80 × 80` izometrik konut, tapınak, dökümhane, taş atölyesi, atık sahası, mantar bağı ve imbik |
| **Birimler, Fauna & Vagon** | `yugg_walk_24x24.png`, `beetle0..1.png`, `lizard0..1.png`, `wagon.png` | `96 × 24` (4 kare) Yugg yürüyüş şeridi; `64 × 64` 2'şer kare taş böceği ve kaya kertenkelesi; `64 × 64` raylı maden vagonu |
| **Cevher, Malzeme & İksirler (17)** | `marble_24`, `copper_24`, `basalt_24`, `mushroom_24`, `coal_24`, `tin_24`, `iron_24`, `slag_24`, `bramit_24`, `ramtin_24`, `ingot_24`, `block_24`, `extract_24`, `liquor_24`, `salve_24`, `fuel_24`, `meat_24` | Yüzey kaynakları (`24 × 24`), derin cevherler, külçe/blok, imbik iksirleri ve et (`40 × 40`) |

Proje kökünden JDK 21 ile çalıştırılabilen ses üreticisi:

| Komut | Ürettiği dosyalar |
|---|---|
| `java tools/Chimes.java` | [Sesler](sound) içinde düğme için `tap.wav`, inşaat için `stone.wav`, sunu için `offering.wav` ve yükseliş için `ascent.wav` |

*(Not: Eski geçici geometrik doku üreticisi [PixelArt.java](../tools/PixelArt.java) arşiv amaçlı durmaktadır; çalıştırılırsa el çizimi tematik PNG dokuların üzerine yazacağı için çalıştırılmamalıdır.)*

## Oyunda kontrol

`run_preview.bat --check` ile ekranları oluştur. [README](../README.md) içindeki koloni görseli, İşçiler panelinin açık olduğu `view1.png` karesidir. Yeni bir doku eklediğinde [Art.java](../src/main/java/com/yugglord/preview/Art.java) içindeki yükleme sırasını ve [Windows paketine](../package_windows.ps1) hangi dosyaların girdiğini kontrol et. Paketleme betiği adında `raw` veya `screenshot` geçen PNG dosyalarını dışarıda bırakır.

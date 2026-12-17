# Görseller ve sesler

Oyun çalışmaya hazır PNG ve WAV dosyalarını depodan okur. Kaynak kodu derlerken bunları yeniden üretmek gerekmez.

## Kadim Lordlar

![Soldan sağa Korhan, Taşata ve Morya](textures/lords.png)

[Art.java](../src/main/java/com/yugglord/preview/Art.java), `lords.png` görselini yatayda üç eşit parçaya ayırır. Soldan sağa sıralama [DivineDemand.java](../src/main/java/com/yugglord/world/DivineDemand.java) içindeki Lord sırasıyla aynıdır. Görsel hem seçim ekranında hem sunu panelinde kullanılır.

<details>
<summary>Yerleşik ImageGen aracında kullanılan özgün istem</summary>

> Use case: stylized-concept. Asset type: one single ultra-wide game character selection triptych, exact aspect ratio 3:1 landscape. THREE equal square panels meeting edge to edge with no border, no typography, no letters, no symbols. Original retro dark fantasy pixel art, dramatic expertly hand-pixeled 16-bit RPG character bust portraits, chunky clusters, limited palette, black outlines, high contrast, glowing eyes and vivid atmospheric rim lighting. Centers of faces at 1/6, 3/6, 5/6 of canvas. Three formidable ancient short mountain dwarf deities of Yugg Lord, facing the viewer in the same close-up bust scale. Left third: embers, deep red orange volcanic forge, thick black beard and blazing eyes through slit in a rugged black iron horned helmet with brass trim, heavy plate pauldrons, god of war. Middle third: rich golden sunlit mountain temple, grey stone skin, massive braided white beard, tall angular stepped golden masonry crown inset with turquoise, stern architect god of monuments. Right third: purple mushroom cavern, violet and luminous cyan, mysterious indigo hooded shaman goddess with glowing cyan eyes under a crown of violet bioluminescent mushrooms, alchemical flask, god of rituals. Backs are dark and moody, portraits fill panels. Do not draw UI, captions, or frames.

</details>

## Küçük çizimler ve ses efektleri

Proje kökünden JDK 21 ile çalıştırılan bu komutlar, ilgili üreticinin oluşturduğu dosyaların üzerine yazar.

| Komut | Ürettiği dosyalar |
|---|---|
| `java tools/PixelArt.java` | [Dokular](textures) içinde yedi yapı, cevher ve ürün simgeleri, iki karelik böcek ve kertenkele çizimleri ve vagon |
| `java tools/Chimes.java` | [Sesler](sound) içinde düğme için `tap.wav`, inşaat için `stone.wav`, sunu için `offering.wav` ve yükseliş için `ascent.wav` |

[PixelArt.java](../tools/PixelArt.java) küçük çizimleri piksel koordinatlarından oluşturur. [Chimes.java](../tools/Chimes.java) sesleri 44,1 kHz, 16 bit, tek kanal olarak üretir. Lord portreleri, eski maden ve depo çizimleri, zeminler, sunak ve Yugg yürüyüş şeridi ayrı kaynaklardır.

## Oyunda kontrol

`run_preview.bat --check` ile ekranları oluştur. [README](../README.md) içindeki koloni görseli, İşçiler panelinin açık olduğu `view1.png` karesidir. Yeni bir doku eklediğinde [Art.java](../src/main/java/com/yugglord/preview/Art.java) içindeki yükleme sırasını ve [Windows paketine](../package_windows.ps1) hangi dosyaların girdiğini kontrol et. Paketleme betiği adında `raw` veya `screenshot` geçen PNG dosyalarını dışarıda bırakır.

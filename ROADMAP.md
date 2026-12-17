# Yugg Lord geliştirme yol haritası

Faz 1–3.3 temel simülasyonu kurdu. Faz 3.4–8, üç Lordun da altı sunuyu tamamlayabildiği ilk oynanabilir sürümü oluşturuyor. Aşağıdaki durumlar bu sürümün kapsamını gösterir. Kotalar, maliyetler ve üretim süreleri denge testleriyle değişebilir.

[Oynama ve derleme rehberi](README.md) · [Teknik mimari](ARCHITECTURE.md) · [Görsel ve ses kaynakları](assets/ART.md)

## Uygulanan fazlar

| Faz | Oyunda karşılığı | İlgili sınıflar |
|---|---|---|
| 1 · Dünya | 64 × 64 karelik bölgeler, 3'er varyasyonlu dikişsiz toprak/kayalık zemin, 3/4 kaya-toprak yamaç geçişleri, yosun/kuru ot detayları, yüzey kaynakları ve doğal mağaralar | `Chunk`, `WorldGrid`, `Playfield` |
| 2 · Zaman | Saniyede 20 simülasyon adımı, duraklatma, 1× / 2× / 5× hız ve bağımsız çizim döngüsü | `SimulationClock`, `SimulationEngine` |
| 3.1 · Sunak | Tek açık bölge, bir mağara ve merkezde altın sunak. Her sunu bir komşu bölge açar. | `CentralAltar`, `WorldGrid` |
| 3.2 · Depo ve işçiler | 500, 1.500 ve 5.000 birimlik 3 seviyeli izometrik depo. İşçiler ve depo ayrı panellerde yönetilir. | `StorageManager`, `YuggColonyManager` |
| 3.3 · Madenler | Altı seviye (kademeli büyüyen Seviye 1–6 maden tasarımları), sekiz cevher, en fazla sekiz tünel, işçi atamaları ve maden rezervi | `MineManager` |
| 3.4 · İşleme | Karanlık fantezi temalı 7 koloni/üretim yapısı, saf bakır ve bazalt blok üretimi, cüruf birikmesi ve atık sahası | `Sites`, `YuggColonyManager` |
| 4 · İlahi istekler | Korhan, Taşata ve Morya için ayrı kotalar, otomatik sunu taşıma, kurban, lütuflar ve yükseliş | `DivineDemand`, `Game` |
| 5 · Koloni | Açlık, enerji, korku, tatmin ve itaat. Yatak kapasitesi, göç, doğum, panik, kavga, kriz ve ayrılma | `YuggColonyManager`, `Game` |
| 6 · Lojistik | Elle taşıma, otomatik güzergâhlı cevher kanalları ve biyoyakıt tüketen izometrik raylı vagonlar | `Routes` |
| 7 · Tarım ve fauna | Mantar bağı, imbik iksirleri (merhem, likör, biyoyakıt), 2'şer kare animasyonlu taş böceği ve kaya kertenkelesi. Avcılık ve evcilleştirme | `Sites`, `Fauna` |
| 8 · Masaüstü arayüzü | LibGDX 2048×2048 tekil doku atlası, yakın görünümde yük denetimi, makro harita katmanları, sürüklenebilir paneller ve Türkçe rehber | `MapPreviewApp`, `Art`, `Playfield` |

Sürüm ayrıca tek yuvalı yerel kayıt, ses efektleri, Windows paketleme betiği ve derin madenlerde geçici üretim kesintileri içerir.

## Sunu sırası

Tablodaki kotalar [DivineDemand.java](src/main/java/com/yugglord/world/DivineDemand.java) üzerinden hesaplanır. Her Lordun ikinci sunuda verdiği ürün, sonraki sunularda da istenir.

| Sunu | Ana malzeme | Ek ürün ve yapı malzemesi | Morya için ek kurban | Ödül |
|---|---|---|---|---|
| 1 | 20 bakır, mermer veya mantar | — | — | İşleme ve tarım |
| 2 | 6 saf bakır, bazalt blok veya mantar likörü | — | 1 | Döküm kanalları |
| 3 | 8 kömür | 8 ürün | 1 | Raylı vagonlar |
| 4 | 10 kalay | 12 ürün ve 30 yapı malzemesi | 2 | Çift hasat |
| 5 | Korhan için 12 demir, diğerleri için 12 Bramit | 16 ürün ve 40 yapı malzemesi | 2 | Güçlü taşıyıcılar |
| 6 | 14 Ramtin | 20 ürün ve 50 yapı malzemesi | 2 | Yükseliş ve serbest oyun |

Taşata yapı malzemesi olarak mermer, Korhan ve Morya bazalt ister. Altıncı sunu tamamlandığında yedi bölge açıktır. Serbest oyunda artan kotalar ve bölge açılımları devam eder.

## Doğrulama

`run_tests.bat ci` ile altı test grubunda **289 kontrol** geçti. Sayı, döngü içinde tekrarlanan kontrolleri de içerir.

| Test grubu | Kontrol | Kapsam |
|---|---:|---|
| `Phase1GridTest` | 42 | Dünya ve kare işlemleri |
| `Phase2TickTest` | 8 | Simülasyon saati |
| `Phase3AltarStep1Test` | 26 | Sunak ve bölge açılışı |
| `Phase3StorageAndWorkerTest` | 24 | Depo ve işçi görevleri |
| `Phase3MineAndTunnelTest` | 50 | Maden seviyesi, tüneller ve taşıma |
| [CampaignTest](src/test/java/com/yugglord/world/CampaignTest.java) | 139 | Üç Lordla altı sunu, üretim, taşıma, kayıt, maden kesintisi ve nüfus |

Üç ana ilerleme senaryosu normal başlangıç kaynaklarıyla oynanır. Ayrı mekanik testleri belirli durumları doğrudan kurar. Nüfus testi 1.200 Yugg ile başlar ve açlık sonrası görev sayaçlarını denetler. Grafik performansı ayrı ölçülmelidir.

`run_preview.bat --check` Lord seçimi, işçiler, inşa, maden, lojistik ve rehber ekranlarını sırasıyla kaydeder. Görüntüler elle incelenir.

## Sonraki doğrulama işleri

- [ ] Uzun serbest oyunlarda depo doluluğunu, biyoyakıt tüketimini ve artan kurban kotalarını ölçmek.
- [ ] Düşük çözünürlüklerde ve farklı ekran ölçeklerinde panel ve açılır menü yerleşimini denemek.
- [ ] Kalabalık kolonilerde simülasyon süresi ve çizim hızını ayrı ölçmek.
- [ ] Kayıt biçimi değiştiğinde eski kayıtlar için uyumluluk senaryoları eklemek.

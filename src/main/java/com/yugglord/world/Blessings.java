package com.yugglord.world;

/**
 * Aşama 3.3: Seçimli Lütuf / Teknoloji Kartları (Zero-GC sabit veri tabloları).
 * Her sunu tamamlandığında 3 stratejik yoldan (Sanayi, Lojistik, Koloni & Ritüel)
 * 3 kart sunulur; oyuncu birini seçer.
 */
public final class Blessings {
    private Blessings() {}

    public static final int PATH_INDUSTRY = 0;
    public static final int PATH_LOGISTICS = 1;
    public static final int PATH_COLONY = 2;
    public static final String[] PATH_NAMES = {"SANAYİ", "LOJİSTİK", "KOLONİ & RİTÜEL"};

    public static final byte DEEP_DRILLS = 0;
    public static final byte BLAST_FURNACE = 1;
    public static final byte CLEAN_SMELTING = 2;
    public static final byte SEISMIC_SUPPORTS = 3;
    public static final byte STRONG_HAULERS = 4;
    public static final byte PREFAB_MASONRY = 5;
    public static final byte SWIFT_MOUNTS = 6;
    public static final byte DEEP_VAULTS = 7;
    public static final byte BOUNTIFUL_SPORES = 8;
    public static final byte SANCTUARY_HYMN = 9;
    public static final byte LORD_FAVOR = 10;
    public static final byte BLOOD_FRENZY = 11;

    public static final int COUNT = 12;
    public static final int MAX_CHOSEN = 8;
    public static final int CHOICES_PER_CYCLE = 3;

    public static final int[] PATH = {
        PATH_INDUSTRY, PATH_INDUSTRY, PATH_INDUSTRY, PATH_INDUSTRY,
        PATH_LOGISTICS, PATH_LOGISTICS, PATH_LOGISTICS, PATH_LOGISTICS,
        PATH_COLONY, PATH_COLONY, PATH_COLONY, PATH_COLONY
    };

    public static final int[] MIN_CYCLE = {
        1, 1, 1, 2,
        1, 1, 2, 1,
        1, 1, 1, 1
    };

    public static final String[] NAME = {
        "Derin Matkaplar",
        "Yüksek Fırınlar",
        "Arıtılmış İzabe",
        "Çelik Tahkimat",
        "Güçlü Taşıyıcılar",
        "Hızlı Taşçılık",
        "Hızlı Binekler",
        "Derin Mahzenler",
        "Çift Hasat",
        "Kutsal İlahi",
        "Kadim Sabır",
        "Ayin Coşkusu"
    };

    public static final String[] SHORT_EFFECT = {
        "+%35 maden hızı",
        "-%30 üretim süresi • 6 cüruf",
        "+1 atölye çıktısı • yarı cüruf",
        "-%50 kaza • -%25 maden bedeli",
        "+%60 taşıma • +%15 hız",
        "2× inşa hızı • -%20 bina bedeli",
        "+%35 binek hızı • +10 binek yükü",
        "+%40 depo alanı • -%25 yükseltme",
        "2× mantar bağı • +6 av eti",
        "+%50 tapınak • +6 konut yatağı",
        "+%25 sunu süresi • -20 ek öfke",
        "+%50 göç/doğum • güçlü mucize"
    };

    public static final String[] DESC1 = {
        "Tüm maden tünelleri %35 daha hızlı cevher çıkarır.",
        "Atölye ve dökümhane işleme süresi %30 kısalır.",
        "Dökümhane, taş atölyesi ve imbik +1 ek ürün verir.",
        "Maden kazası sıklığı ve durma süresi yarıya iner.",
        "Tüm Yugg'ların taşıma kapasitesi %60 artar.",
        "Şantiyeler 2× daha hızlı tamamlanır.",
        "Evcil taş böceği ve kaya kertenkeleleri %35 daha hızlı yürür.",
        "Tüm depoların kapasitesi %40 genişler.",
        "Mantar bağları her hasatta 2× mantar verir.",
        "Tapınakların korku bastırma ve itaat etkisi %50 artar.",
        "Aktif ve sonraki sunuların sabır süresi %25 uzar.",
        "Göç ve doğum sıklığı %50 hızlanır."
    };

    public static final String[] DESC2 = {
        "Derin cevher ve alaşım akışını hızlandırır.",
        "Dökümhane tıkanma sınırı 4 → 6 cürufa çıkar.",
        "Dökümhane cüruf üretimi yarıya düşer.",
        "Maden yükseltme ve tünel açma bedeli %25 azalır.",
        "Yürüyüş hızı %15 artar; lojistik akışı hızlanır.",
        "Bina, depo ve maden inşa malzemesi %20 azalır.",
        "Her bineğin yük taşıma kapasitesi +10 artar; lojistik hızlanır.",
        "Depo seviye yükseltme bedeli %25 düşer.",
        "Avlanan hayvanlardan 12 yerine 18 et elde edilir.",
        "Her Konut +6 ek yatak sağlar; açlık korkusu azalır.",
        "Sunu ve kurbanlar Lord öfkesini çok daha hızlı dindirir.",
        "Morya'da 45 sn / +8 korku; diğer Lordlarda 20 sn coşku."
    };

    public static boolean isValid(byte id) {
        return id >= 0 && id < COUNT;
    }

    public static String pathName(byte id) {
        return isValid(id) ? PATH_NAMES[PATH[id]] : "";
    }
}

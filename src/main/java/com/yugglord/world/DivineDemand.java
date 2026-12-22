package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/** Quotas use the altar's cycle counters. Excess cargo goes back into storage. */
public final class DivineDemand implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int ASCENSION = 6;
    public static final int MAX_WRATH = 100;
    public static final int WRATH_INTERVAL_TICKS = 200; // 20 TPS'de 10 saniye
    public static final int WRATH_PER_STRIKE = 20;
    public static final int LORD_KORHAN = 0, LORD_TASATA = 1, LORD_MORYA = 2;
    public static final String[] NAMES = {"Korhan", "Taşata", "Morya"};
    public static final String[] TITLES = {"Savaş Lordu", "Anıt Lordu", "Ritüel Lordu"};
    public static final String[] TRAITS = {
        "Döküm & maden hızlı • 2× cüruf ve ağır kaza",
        "+İtaat ve barınma • Devasa blok ve yapı kotası",
        "Mantar & iksir • Kan Mucizesi • Kritik korku"
    };
    public static final String[] SHORT_TRAITS = {
        "Hızlı döküm/maden • 2× cüruf/kaza",
        "+Barınma/itaat • Büyük yapı kotası",
        "Kan Mucizesi • Kritik korku"
    };
    public static final String[] GIFTS = {"", "İşleme ve tarım", "Döküm kanalları",
            "Raylı vagonlar", "Çift hasat", "Güçlü taşıyıcılar", "Yükseliş"};
    private static final byte[][] GOODS = {
        {RESOURCE_COPPER, ITEM_REFINED_COPPER, RESOURCE_COAL, RESOURCE_TIN, RESOURCE_IRON, RESOURCE_RAMTIN},
        {RESOURCE_MARBLE, ITEM_BASALT_BLOCK, RESOURCE_COAL, RESOURCE_TIN, RESOURCE_BRAMIT, RESOURCE_RAMTIN},
        {RESOURCE_WILD_MUSHROOM, ITEM_MUSHROOM_LIQUOR, RESOURCE_COAL, RESOURCE_TIN, RESOURCE_BRAMIT, RESOURCE_RAMTIN}
    };
    private static final byte[] SPECIALTY = {ITEM_REFINED_COPPER, ITEM_BASALT_BLOCK, ITEM_MUSHROOM_LIQUOR};
    public final int lord;
    private final CentralAltar altar;
    public int[] quota = new int[MAX_ITEM_TYPES];
    public int sacrifices;
    public int maxPatienceTicks;
    public int patienceTicks;
    public int wrath;
    public int wrathCooldownTicks;
    public int wrathStrikes;
    public int forcedSacrifices;
    public int structureQuota;
    public int builtStructures;

    public static String introTitle(int lord) {
        return switch (lord) {
            case LORD_KORHAN -> "Korhan'ın Demir Yemini";
            case LORD_TASATA -> "Taşata'nın Taş Mührü";
            case LORD_MORYA -> "Morya'nın Kan Fısıltısı";
            default -> "Kadim Sunu";
        };
    }

    public static String introBody(int lord) {
        return switch (lord) {
            case LORD_KORHAN -> "Ocaklarımı harla, derin damarları deş; kül ve cüruf cesurların bedelidir.";
            case LORD_TASATA -> "Göğe yükselen bloklar düzenin temelidir; her sunu daha büyük bir anıt ister.";
            case LORD_MORYA -> "Sporlar büyürken korku da uyanır; bir damla kan çarkları hızla döndürür.";
            default -> "Sunak bekliyor.";
        };
    }

    public static String introEffect(int lord) {
        return TRAITS[Math.max(0, Math.min(2, lord))];
    }

    public static String cycleTitle(int lord, int completedLevel) {
        if (completedLevel >= ASCENSION) {
            return switch (lord) {
                case LORD_KORHAN -> "Çelikten Yükseliş";
                case LORD_TASATA -> "Ebedi Anıt";
                case LORD_MORYA -> "Kızıl Ayin Tamam";
                default -> "Yükseliş";
            };
        }
        return switch (lord) {
            case LORD_KORHAN -> switch (completedLevel) {
                case 1 -> "İlk Kıvılcım";
                case 2 -> "Akan Cevher";
                case 3 -> "Demir Raylar";
                case 4 -> "Derin Fırınlar";
                default -> "Savaş Hazırlığı";
            };
            case LORD_TASATA -> switch (completedLevel) {
                case 1 -> "İlk Kaide";
                case 2 -> "Bazalt Sütunlar";
                case 3 -> "Taş Kemerler";
                case 4 -> "Kutsal Salon";
                default -> "Büyük Doruk";
            };
            case LORD_MORYA -> switch (completedLevel) {
                case 1 -> "İlk Damla";
                case 2 -> "Mor Sporlar";
                case 3 -> "Kızıl İmbik";
                case 4 -> "Korku Aynası";
                default -> "Son Ritüel";
            };
            default -> "Sunu Tamamlandı";
        };
    }

    public static String cycleBody(int lord, int completedLevel) {
        if (completedLevel >= ASCENSION) {
            return switch (lord) {
                case LORD_KORHAN -> "Yedi bölge çekiç seslerinle yankılanıyor; artık demirin efendisisin.";
                case LORD_TASATA -> "Taşların zamana meydan okudu; dağın anıtı tamamlandı.";
                case LORD_MORYA -> "Karanlık kökler tahtını sardı; korku ve lütuf senin emrinde.";
                default -> "Altı sunu tamamlandı.";
            };
        }
        return switch (lord) {
            case LORD_KORHAN -> switch (completedLevel) {
                case 1 -> "Güzel. Şimdi dökümhaneleri ateşle ve cürufa boyun eğme.";
                case 2 -> "Bakır sıcak, tüneller derin. Kanalları aç ve daha hızlı kaz.";
                case 3 -> "Vagonlar demirle dolsun; ocaklar durursa öfkem uyanır.";
                case 4 -> "Dağın kalbi titriyor. Daha ağır alaşım, daha büyük ganimet.";
                default -> "Son savaş öncesi son dövüm. Çekici bırakma!";
            };
            case LORD_TASATA -> switch (completedLevel) {
                case 1 -> "Temel sağlam. Şimdi bana yeni bloklar ve yükselen yapılar sun.";
                case 2 -> "Her duvar itaati büyütür; anıt kotasını eksiksiz doldur.";
                case 3 -> "Raylar mermer taşısın, tapınaklar gölgeye düzen getirsin.";
                case 4 -> "Kubbeler tamamlanmadan dağ uyanmaz; daha fazla taş kes.";
                default -> "Son kaide seni bekliyor. Kusursuzluğu taşa kazı.";
            };
            case LORD_MORYA -> switch (completedLevel) {
                case 1 -> "İlk kan kabul edildi. Bağları büyüt, iksirleri kaynat.";
                case 2 -> "Sporların kokusu işçileri titretiyor; ritüeli sürdür.";
                case 3 -> "Korku yükseldiğinde bir kurbanla mucize çağırabilirsin.";
                case 4 -> "Derinlerdeki uğultu kan istiyor; zayıflar panikleyecek.";
                default -> "Perde inceliyor. Son sunuyla karanlığı taçlandır.";
            };
            default -> "Yeni bölge açıldı.";
        };
    }

    public static String impatienceQuote(int lord) {
        return switch (lord) {
            case LORD_KORHAN -> "Ocaklar soğuyor! Otuz saniye içinde demir gelmezse öfkemi tadarsınız!";
            case LORD_TASATA -> "Süre daralıyor. Anıtım yarım kalamaz; taşları ve yapıları tamamlayın.";
            case LORD_MORYA -> "Sunağın tası kurudu... Otuz saniyeniz var, yoksa korkuyu ben uyandırırım.";
            default -> "Sunu için 30 saniye kaldı.";
        };
    }

    public static String wrathQuote(int lord) {
        return switch (lord) {
            case LORD_KORHAN -> "Yeter! Dağı sarsacağım, korkaklar madenlerin dibinde ezilecek!";
            case LORD_TASATA -> "Düzensizliğe tahammülüm yok! Temellerinizi öfkemle çatlatırım.";
            case LORD_MORYA -> "Karanlık fısıltılarım zihinlerinizi yirtsın; bana itaat ve kan borçlusunuz!";
            default -> "Lord öfkeleniyor!";
        };
    }

    public static String accidentQuote(int lord) {
        return switch (lord) {
            case LORD_KORHAN -> "Kızgın damar patladı! Madencileri dışarı çıkar, cürufa rağmen kazmaya devam!";
            case LORD_TASATA -> "Derin galeride taş çöktü. Destek sütunlarını güçlendir.";
            case LORD_MORYA -> "Zehirli spor bulutu ve sarsıntı tünelleri bastı.";
            default -> "Madende tehlike çıktı.";
        };
    }

    public static String miracleQuote() {
        return "Kan döküldü, sporlar parladı! Zaman yavaşlıyor, eller hızlanıyor — korku bedeldir.";
    }

    public static int patienceDurationForLevel(int level) {
        return 3600 + Math.min(Math.max(0, level), 5) * 1200;
    }

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (quota == null) {
            quota = new int[MAX_ITEM_TYPES];
        } else if (quota.length != MAX_ITEM_TYPES) {
            quota = java.util.Arrays.copyOf(quota, MAX_ITEM_TYPES);
        }
        if (maxPatienceTicks <= 0) {
            maxPatienceTicks = patienceDurationForLevel(level());
            patienceTicks = maxPatienceTicks;
        }
        wrath = Math.max(0, Math.min(MAX_WRATH, wrath));
        if (patienceTicks < 0) patienceTicks = 0;
        if (wrathCooldownTicks < 0) wrathCooldownTicks = 0;
        if (wrathStrikes < 0) wrathStrikes = 0;
        if (forcedSacrifices < 0) forcedSacrifices = 0;
        structureQuota = Math.max(0, structureQuota);
        builtStructures = Math.max(0, builtStructures);
    }

    public DivineDemand(int lord, CentralAltar altar) {
        this.lord = lord;
        this.altar = altar;
        refresh();
    }

    public int level() { return altar.getCompletedDemandCycles(); }

    public void refresh() {
        int n = level();
        java.util.Arrays.fill(quota, 0);
        if (lord == LORD_TASATA && n >= 1) {
            quota[GOODS[lord][Math.min(n, ASCENSION - 1)]] = 6 + 3 * n;
            quota[ITEM_BASALT_BLOCK] = 6 * n;
            if (n >= 2) quota[RESOURCE_MARBLE] = 12 * n;
            structureQuota = 1 + n;
        } else {
            quota[GOODS[lord][Math.min(n, ASCENSION - 1)]] = n == 0 ? 20 : 4 + 2 * n;
            if (n >= 2) quota[SPECIALTY[lord]] = 4 * n;
            if (n >= 3) quota[lord == 1 ? RESOURCE_MARBLE : RESOURCE_BASALT] = 10 * n;
            structureQuota = 0;
        }
        sacrifices = lord == LORD_MORYA && n >= 1 ? 1 + n / 3 : 0;
        forcedSacrifices = 0;
        wrathStrikes = 0;
        wrathCooldownTicks = 0;
        maxPatienceTicks = patienceDurationForLevel(n);
        patienceTicks = maxPatienceTicks;
    }

    public void onCycleCompleted() {
        wrath = Math.max(0, wrath - 35);
        refresh();
    }

    public boolean isOverdue() { return patienceTicks <= 0; }

    public boolean isWrathActive() { return wrath > 0; }

    public int patiencePercent() {
        if (maxPatienceTicks <= 0) return 100;
        return (int) ((100L * Math.max(0, patienceTicks)) / maxPatienceTicks);
    }

    public int patienceSecondsLeft() {
        return (Math.max(0, patienceTicks) + 19) / 20;
    }

    public int remaining(byte item) {
        return Math.max(0, quota[item] - altar.getCurrentOfferedAmount(item));
    }

    public int sacrificesLeft() { return Math.max(0, sacrifices - altar.getCurrentCycleSacrifices()); }

    public int structuresRemaining() { return Math.max(0, structureQuota - builtStructures); }

    public int percent() {
        int total = sacrifices + structureQuota * 4, left = sacrificesLeft() + structuresRemaining() * 4;
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
            total += quota[k];
            left += remaining(k);
        }
        return total == 0 ? 100 : 100 * (total - left) / total;
    }
}

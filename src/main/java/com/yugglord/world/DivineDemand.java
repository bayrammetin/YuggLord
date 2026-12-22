package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/** Quotas use the altar's cycle counters. Excess cargo goes back into storage. */
public final class DivineDemand implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int ASCENSION = 6;
    public static final int MAX_WRATH = 100;
    public static final int WRATH_INTERVAL_TICKS = 300; // 20 TPS'de 15 saniye (75 sn acil kurtarma penceresi)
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
    public static final String[] BASE_UNLOCKS = {"", "İşleme ve tarım", "Döküm kanalları",
            "Raylı vagonlar", "", "", "Yükseliş"};

    public static String nextRewardLabel(int completedLevel) {
        return switch (completedLevel) {
            case 0 -> "İşleme + 1 Lütuf Kartı";
            case 1 -> "Döküm Kanalları + 1 Lütuf";
            case 2 -> "Raylı Vagon + 1 Lütuf";
            case 3, 4 -> "3 Karttan 1 Lütuf Seçimi";
            case 5 -> "Büyük Yükseliş (Zafer)";
            default -> "Yeni bölge";
        };
    }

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
    public int blessingMask;
    public byte[] chosenBlessings = new byte[Blessings.MAX_CHOSEN];
    public int chosenBlessingCount;
    public byte[] pendingChoices = new byte[Blessings.CHOICES_PER_CYCLE];
    public int pendingChoiceCount;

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
        return switch (Math.max(0, Math.min(level, 5))) {
            case 0 -> 3600;   // 3:00
            case 1 -> 6000;   // 5:00
            case 2 -> 7800;   // 6:30
            case 3 -> 9000;   // 7:30
            case 4 -> 10800;  // 9:00
            default -> 13200; // 11:00 (toplam: 42:00 dk)
        };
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
        if (chosenBlessings == null) {
            chosenBlessings = new byte[Blessings.MAX_CHOSEN];
            chosenBlessingCount = 0;
        } else if (chosenBlessings.length != Blessings.MAX_CHOSEN) {
            chosenBlessings = java.util.Arrays.copyOf(chosenBlessings, Blessings.MAX_CHOSEN);
        }
        if (pendingChoices == null) {
            pendingChoices = new byte[Blessings.CHOICES_PER_CYCLE];
            pendingChoiceCount = 0;
        } else if (pendingChoices.length != Blessings.CHOICES_PER_CYCLE) {
            pendingChoices = java.util.Arrays.copyOf(pendingChoices, Blessings.CHOICES_PER_CYCLE);
        }
        chosenBlessingCount = Math.max(0, Math.min(chosenBlessings.length, chosenBlessingCount));
        pendingChoiceCount = Math.max(0, Math.min(pendingChoices.length, pendingChoiceCount));
        int rebuiltMask = 0;
        for (int i = 0; i < chosenBlessingCount; i++) {
            byte id = chosenBlessings[i];
            if (Blessings.isValid(id)) rebuiltMask |= (1 << id);
        }
        blessingMask = rebuiltMask;
    }

    public boolean hasBlessing(byte id) {
        return Blessings.isValid(id) && (blessingMask & (1 << id)) != 0;
    }

    public boolean hasPendingBlessingChoice() {
        return pendingChoiceCount > 0;
    }

    public int getPendingChoiceCount() {
        return pendingChoiceCount;
    }

    public byte getPendingChoice(int index) {
        return (index >= 0 && index < pendingChoiceCount) ? pendingChoices[index] : -1;
    }

    public int getChosenBlessingCount() {
        return chosenBlessingCount;
    }

    public byte getChosenBlessing(int index) {
        return (index >= 0 && index < chosenBlessingCount) ? chosenBlessings[index] : -1;
    }

    public void offerBlessingChoices(java.util.Random rng, int completedLevel) {
        if (completedLevel < 1 || completedLevel >= ASCENSION) {
            pendingChoiceCount = 0;
            return;
        }
        int pickedCount = 0;
        int pickedMask = 0;
        byte[] pool = new byte[Blessings.COUNT];

        // Her stratejik yoldan (Sanayi, Lojistik, Koloni & Ritüel) 1'er kart seç
        for (int path = 0; path < Blessings.CHOICES_PER_CYCLE && pickedCount < Blessings.CHOICES_PER_CYCLE; path++) {
            int poolLen = 0;
            for (byte id = 0; id < Blessings.COUNT; id++) {
                if (Blessings.PATH[id] == path
                        && !hasBlessing(id)
                        && (pickedMask & (1 << id)) == 0
                        && Blessings.MIN_CYCLE[id] <= completedLevel) {
                    pool[poolLen++] = id;
                }
            }
            if (poolLen > 0) {
                byte chosen = pool[rng.nextInt(poolLen)];
                pendingChoices[pickedCount++] = chosen;
                pickedMask |= (1 << chosen);
            }
        }

        // Bir yol tükendiyse kalan slotları diğer uygun kartlardan tamamla
        while (pickedCount < Blessings.CHOICES_PER_CYCLE) {
            int poolLen = 0;
            for (byte id = 0; id < Blessings.COUNT; id++) {
                if (!hasBlessing(id)
                        && (pickedMask & (1 << id)) == 0
                        && Blessings.MIN_CYCLE[id] <= completedLevel) {
                    pool[poolLen++] = id;
                }
            }
            if (poolLen == 0) break;
            byte chosen = pool[rng.nextInt(poolLen)];
            pendingChoices[pickedCount++] = chosen;
            pickedMask |= (1 << chosen);
        }
        pendingChoiceCount = pickedCount;
    }

    public boolean chooseBlessing(byte id) {
        if (pendingChoiceCount <= 0 || !Blessings.isValid(id) || hasBlessing(id)) {
            return false;
        }
        boolean offered = false;
        for (int i = 0; i < pendingChoiceCount; i++) {
            if (pendingChoices[i] == id) {
                offered = true;
                break;
            }
        }
        if (!offered || chosenBlessingCount >= chosenBlessings.length) {
            return false;
        }
        blessingMask |= (1 << id);
        chosenBlessings[chosenBlessingCount++] = id;
        pendingChoiceCount = 0;
        return true;
    }

    public DivineDemand(int lord, CentralAltar altar) {
        this.lord = lord;
        this.altar = altar;
        refresh();
    }

    public int level() { return altar.getCompletedDemandCycles(); }

    public void refresh() {
        int n = Math.min(Math.max(0, level()), ASCENSION - 1);
        java.util.Arrays.fill(quota, 0);
        structureQuota = 0;
        sacrifices = 0;
        if (lord == LORD_KORHAN) {
            switch (n) {
                case 0 -> quota[RESOURCE_COPPER] = 40;
                case 1 -> {
                    quota[ITEM_REFINED_COPPER] = 40;
                    quota[RESOURCE_BASALT] = 55;
                }
                case 2 -> {
                    quota[RESOURCE_COAL] = 80;
                    quota[ITEM_REFINED_COPPER] = 75;
                }
                case 3 -> {
                    quota[ITEM_BRONZE] = 72;
                    quota[RESOURCE_TIN] = 85;
                    quota[RESOURCE_BASALT] = 120;
                }
                case 4 -> {
                    quota[ITEM_STEEL] = 84;
                    quota[RESOURCE_IRON] = 120;
                    quota[RESOURCE_BASALT] = 160;
                }
                default -> {
                    quota[ITEM_ANCIENT_ALLOY] = 76;
                    quota[RESOURCE_RAMTIN] = 140;
                    quota[RESOURCE_BASALT] = 210;
                }
            }
        } else if (lord == LORD_TASATA) {
            switch (n) {
                case 0 -> quota[RESOURCE_MARBLE] = 40;
                case 1 -> {
                    quota[ITEM_BASALT_BLOCK] = 54;
                    quota[RESOURCE_MARBLE] = 70;
                    structureQuota = 3;
                }
                case 2 -> {
                    quota[RESOURCE_COAL] = 80;
                    quota[ITEM_BASALT_BLOCK] = 105;
                    quota[RESOURCE_MARBLE] = 125;
                    structureQuota = 5;
                }
                case 3 -> {
                    quota[RESOURCE_TIN] = 105;
                    quota[ITEM_BASALT_BLOCK] = 165;
                    quota[RESOURCE_MARBLE] = 185;
                    structureQuota = 7;
                }
                case 4 -> {
                    quota[RESOURCE_BRAMIT] = 135;
                    quota[ITEM_BASALT_BLOCK] = 225;
                    quota[RESOURCE_MARBLE] = 250;
                    structureQuota = 10;
                }
                default -> {
                    quota[RESOURCE_RAMTIN] = 165;
                    quota[ITEM_BASALT_BLOCK] = 300;
                    quota[RESOURCE_MARBLE] = 320;
                    structureQuota = 14;
                }
            }
        } else {
            switch (n) {
                case 0 -> quota[RESOURCE_WILD_MUSHROOM] = 40;
                case 1 -> {
                    quota[ITEM_MUSHROOM_LIQUOR] = 110;
                    quota[RESOURCE_WILD_MUSHROOM] = 120;
                    sacrifices = 1;
                }
                case 2 -> {
                    quota[RESOURCE_COAL] = 175;
                    quota[ITEM_MUSHROOM_LIQUOR] = 220;
                    quota[ITEM_SALVE] = 70;
                    sacrifices = 2;
                }
                case 3 -> {
                    quota[RESOURCE_TIN] = 240;
                    quota[ITEM_MUSHROOM_LIQUOR] = 340;
                    quota[RESOURCE_BASALT] = 270;
                    sacrifices = 2;
                }
                case 4 -> {
                    quota[RESOURCE_BRAMIT] = 310;
                    quota[ITEM_MUSHROOM_LIQUOR] = 460;
                    quota[ITEM_SALVE] = 125;
                    sacrifices = 3;
                }
                default -> {
                    quota[RESOURCE_RAMTIN] = 380;
                    quota[ITEM_MUSHROOM_LIQUOR] = 620;
                    quota[RESOURCE_BASALT] = 420;
                    sacrifices = 4;
                }
            }
        }
        forcedSacrifices = 0;
        wrathStrikes = 0;
        wrathCooldownTicks = 0;
        int basePatience = patienceDurationForLevel(n);
        maxPatienceTicks = hasBlessing(Blessings.LORD_FAVOR) ? (basePatience * 125 / 100) : basePatience;
        patienceTicks = maxPatienceTicks;
    }

    public void onCycleCompleted() {
        wrath = Math.max(0, wrath - (hasBlessing(Blessings.LORD_FAVOR) ? 55 : 35));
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

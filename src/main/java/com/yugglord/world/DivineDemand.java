package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import com.yugglord.core.Lang;
import static com.yugglord.world.TileConstants.*;

/** Quotas use the altar's cycle counters. Excess cargo goes back into storage. */
public final class DivineDemand implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int ASCENSION = 9;
    public static final int MAX_WRATH = 100;
    public static final int WRATH_INTERVAL_TICKS = 300; // 20 TPS'de 15 saniye (75 sn acil kurtarma penceresi)
    public static final int WRATH_PER_STRIKE = 20;
    public static final int LORD_KORHAN = 0, LORD_TASATA = 1, LORD_MORYA = 2;
    public static final String[] NAMES = Lang.list("lord.korhan", "lord.tasata", "lord.morya");
    /** İyelik biçimi; ek her adda farklıdır. */
    public static final String[] GENITIVE = Lang.list("lord.korhanIn", "lord.tasataNin", "lord.moryaNin");
    public static final String[] TITLES = Lang.list("lord.savasLordu", "lord.anitLordu", "lord.rituelLordu");
    public static final String[] TRAITS = Lang.list(
        "lord.dokumMadenHizli2",
        "lord.itaatVeBarinmaDevasa",
        "lord.mantarIksirBolluk"
    );
    public static final String[] SHORT_TRAITS = Lang.list(
        "lord.hizliDokumMaden2",
        "lord.barinmaItaatBuyukYapi",
        "lord.bolHasatKritikKorku"
    );
    /** Tamamlanan her sununun kalıcı lord bonusu, yüzde olarak. */
    public static final int SOLDIER_BONUS = 5, STURDY_BONUS = 10, CRAFT_BONUS = 3, FOOD_BONUS = 8;
    public static final String[] BONUSES = Lang.list("lord.herSunuAsker", "lord.herSunuYapi", "lord.herSunuYiyecek");
    public static final String[] GIFTS = Lang.list("", "lord.islemeVeTarim", "lord.genisLojistik",
            "lord.derinOcaklar", "lord.ciftHasat", "lord.gucluTasiyicilar", "", "", "", "lord.yukselis");
    public static final String[] BASE_UNLOCKS = Lang.list("", "lord.islemeVeTarim", "",
            "", "", "", "", "", "", "lord.yukselis");

    public static String nextRewardLabel(int completedLevel) {
        return switch (completedLevel) {
            case 0 -> t("lord.isleme1LutufKarti");
            case 1, 2, 3, 4, 5, 6, 7 -> t("lord.3Karttan1Lutuf");
            case 8 -> t("lord.buyukYukselisZafer");
            default -> t("lord.yeniBolge");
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
    /** Zor modda ürün kotası büyür; eski kayıtlarda 0, yani olağan. */
    private final int quotaPercent;
    public int[] quota = new int[MAX_ITEM_TYPES];
    public int sacrifices;
    public int maxPatienceTicks;
    public int patienceTicks;
    boolean patienceWarningIssued;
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
            case LORD_KORHAN -> t("lord.korhanInDemirYemini");
            case LORD_TASATA -> t("lord.tasataNinTasMuhru");
            case LORD_MORYA -> t("lord.moryaNinKanFisiltisi");
            default -> t("lord.kadimSunu");
        };
    }

    public static String introBody(int lord) {
        return switch (lord) {
            case LORD_KORHAN -> t("lord.ocaklarimiHarlaDerinDamarlari");
            case LORD_TASATA -> t("lord.gogeYukselenBloklarDuzenin");
            case LORD_MORYA -> t("lord.sporlarBuyurkenKorkuDa");
            default -> t("lord.sunakBekliyor");
        };
    }

    public static String introEffect(int lord) {
        return TRAITS[Math.max(0, Math.min(2, lord))];
    }

    public static String cycleTitle(int lord, int completedLevel) {
        if (completedLevel >= ASCENSION) {
            return switch (lord) {
                case LORD_KORHAN -> t("lord.celiktenYukselis");
                case LORD_TASATA -> t("lord.ebediAnit");
                case LORD_MORYA -> t("lord.kizilAyinTamam");
                default -> t("lord.yukselis");
            };
        }
        return switch (lord) {
            case LORD_KORHAN -> switch (completedLevel) {
                case 1 -> t("lord.ilkKivilcim");
                case 2 -> t("lord.akanCevher");
                case 3 -> t("lord.demirOcaklar");
                case 4 -> t("lord.derinFirinlar");
                case 5 -> t("lord.runluOrs");
                case 6 -> t("lord.bilenmisBaltalar");
                case 7 -> t("lord.zirhliSaflar");
                default -> t("lord.savasHazirligi");
            };
            case LORD_TASATA -> switch (completedLevel) {
                case 1 -> t("lord.ilkKaide");
                case 2 -> t("lord.bazaltSutunlar");
                case 3 -> t("lord.tasKemerler");
                case 4 -> t("lord.kutsalSalon");
                case 5 -> t("lord.yukselenKubbe");
                case 6 -> t("lord.dokunmusSancaklar");
                case 7 -> t("lord.celikIskelet");
                default -> t("lord.buyukDoruk");
            };
            case LORD_MORYA -> switch (completedLevel) {
                case 1 -> t("lord.ilkDamla");
                case 2 -> t("lord.morSporlar");
                case 3 -> t("lord.kizilImbik");
                case 4 -> t("lord.korkuAynasi");
                case 5 -> t("lord.derinFisilti");
                case 6 -> t("lord.uyuyanBahce");
                case 7 -> t("lord.etSofrasi");
                default -> t("lord.sonRituel");
            };
            default -> t("lord.sunuTamamlandi");
        };
    }

    public static String cycleBody(int lord, int completedLevel) {
        if (completedLevel >= ASCENSION) {
            return switch (lord) {
                case LORD_KORHAN -> t("lord.onBolgeCekicSeslerinle");
                case LORD_TASATA -> t("lord.taslarinZamanaMeydanOkudu");
                case LORD_MORYA -> t("lord.karanlikKoklerTahtiniSardi");
                default -> t("lord.dokuzSunuTamamlandi");
            };
        }
        return switch (lord) {
            case LORD_KORHAN -> switch (completedLevel) {
                case 1 -> t("lord.guzelSimdiDokumhaneleriAtesle");
                case 2 -> t("lord.bakirSicakTunellerDerin");
                case 3 -> t("lord.depolarDemirleDolsunOcaklar");
                case 4 -> t("lord.daginKalbiTitriyorDaha");
                case 5 -> t("lord.runlerKizardi");
                case 6 -> t("lord.baltalarBilendi");
                case 7 -> t("lord.saflarKuruldu");
                default -> t("lord.sonSavasOncesiSon");
            };
            case LORD_TASATA -> switch (completedLevel) {
                case 1 -> t("lord.temelSaglamSimdiBana");
                case 2 -> t("lord.herDuvarItaatiBuyutur");
                case 3 -> t("lord.tasiyicilarMermeriYetistirsinTapinaklar");
                case 4 -> t("lord.kubbelerTamamlanmadanDagUyanmaz");
                case 5 -> t("lord.kubbeGogeDegdi");
                case 6 -> t("lord.sancaklarAsildi");
                case 7 -> t("lord.iskeletDikildi");
                default -> t("lord.sonKaideSeniBekliyor");
            };
            case LORD_MORYA -> switch (completedLevel) {
                case 1 -> t("lord.ilkKanKabulEdildi");
                case 2 -> t("lord.sporlarinKokusuIscileriTitretiyor");
                case 3 -> t("lord.korkuYukseldigindeBirKurbanla");
                case 4 -> t("lord.derinlerdekiUgultuKanIstiyor");
                case 5 -> t("lord.derinlerAdini");
                case 6 -> t("lord.bahceUyudu");
                case 7 -> t("lord.sofraDoydu");
                default -> t("lord.perdeInceliyorSonSunuyla");
            };
            default -> t("lord.yeniBolgeAcildi");
        };
    }

    public static String impatienceQuote(int lord) {
        return switch (lord) {
            case LORD_KORHAN -> t("lord.ocaklarSoguyorOtuzSaniye");
            case LORD_TASATA -> t("lord.sureDaraliyorAnitimYarim");
            case LORD_MORYA -> t("lord.sunaginTasiKuruduOtuz");
            default -> t("lord.sunuIcin30Saniye");
        };
    }

    public static String wrathQuote(int lord) {
        return switch (lord) {
            case LORD_KORHAN -> t("lord.yeterDagiSarsacagimKorkaklar");
            case LORD_TASATA -> t("lord.duzensizligeTahammulumYokTemellerinizi");
            case LORD_MORYA -> t("lord.karanlikFisiltilarimZihinleriniziYirtsin");
            default -> t("lord.lordOfkeleniyor");
        };
    }

    public static String accidentQuote(int lord) {
        return switch (lord) {
            case LORD_KORHAN -> t("lord.kizginDamarPatladiMadencileri");
            case LORD_TASATA -> t("lord.derinGalerideTasCoktu");
            case LORD_MORYA -> t("lord.zehirliSporBulutuVe");
            default -> t("lord.madendeTehlikeCikti");
        };
    }

    public static int patienceDurationForLevel(int level) {
        return switch (Math.max(0, Math.min(level, 8))) {
            case 0 -> 3600;   // 3:00
            case 1 -> 6000;   // 5:00
            case 2 -> 7800;   // 6:30
            case 3 -> 9000;   // 7:30
            case 4 -> 10800;  // 9:00
            case 5 -> 13200;  // 11:00
            case 6 -> 15600;  // 13:00
            case 7 -> 17400;  // 14:30
            default -> 19200; // 16:00 (toplam: 85:30 dk)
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
        // Sunular sınırsızken alınmış kayıtlar; yedi sunuluk oyunu bitirmiş koloni de sekizinciden sürer
        if (finished() || isEmpty()) refresh();
    }

    /** Hiçbir şey istenmiyor. */
    private boolean isEmpty() {
        for (int q : quota) if (q > 0) return false;
        return sacrifices + structureQuota == 0;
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
        this(lord, altar, 100);
    }

    public DivineDemand(int lord, CentralAltar altar, int quotaPercent) {
        this.quotaPercent = quotaPercent;
        this.lord = lord;
        this.altar = altar;
        refresh();
    }

    public int level() { return altar.getCompletedDemandCycles(); }

    private int bonus(int owner, int perOffering) { return lord == owner ? perOffering * level() : 0; }

    /** Korhan: askerlerin canı ve hasarı. */
    public int soldierBonus() { return bonus(LORD_KORHAN, SOLDIER_BONUS); }
    /** Taşata: yapıların dayanıklılığı ve üretim hızı. */
    public int sturdyBonus() { return bonus(LORD_TASATA, STURDY_BONUS); }
    public int craftBonus() { return bonus(LORD_TASATA, CRAFT_BONUS); }
    /** Morya: mantar, et ve likör. */
    public int foodBonus() { return bonus(LORD_MORYA, FOOD_BONUS); }

    /** Şimdiye dek birikmiş lord bonusunun metni. */
    public String bonusLabel() {
        return switch (lord) {
            case LORD_KORHAN -> t("lord.askerGuclu", soldierBonus());
            case LORD_TASATA -> t("lord.yapiSaglam", sturdyBonus(), craftBonus());
            default -> t("lord.yiyecekBol", foodBonus());
        };
    }

    /** Son sunu da verildi: Lord artık bir şey istemez, sunu paneli kapanır. */
    public boolean finished() { return level() >= ASCENSION; }

    public void refresh() {
        int n = Math.min(Math.max(0, level()), ASCENSION - 1);
        java.util.Arrays.fill(quota, 0);
        structureQuota = 0;
        sacrifices = 0;
        patienceWarningIssued = false;
        if (finished()) {
            forcedSacrifices = wrathStrikes = wrathCooldownTicks = wrath = 0;
            pendingChoiceCount = 0;
            return;
        }
        if (lord == LORD_KORHAN) {
            switch (n) {
                case 0 -> quota[RESOURCE_COPPER] = 40;
                case 1 -> {
                    quota[ITEM_REFINED_COPPER] = 40;
                    quota[RESOURCE_BASALT] = 55;
                }
                case 2 -> {
                    quota[RESOURCE_COAL] = 65;
                    quota[ITEM_REFINED_COPPER] = 75;
                }
                case 3 -> {
                    quota[ITEM_BRONZE] = 72;
                    quota[RESOURCE_TIN] = 85;
                    quota[RESOURCE_BASALT] = 120;
                }
                case 4 -> {
                    quota[ITEM_STEEL] = 70;
                    quota[ITEM_STEEL_BEAM] = 6;
                    quota[RESOURCE_IRON] = 120;
                    quota[RESOURCE_BASALT] = 160;
                }
                case 5 -> {
                    quota[ITEM_ANCIENT_ALLOY] = 45;
                    quota[ITEM_WAR_AXE] = 12;
                    quota[ITEM_CIDA] = 20;
                    quota[RESOURCE_RAMTIN] = 140;
                }
                case 6 -> {
                    quota[ITEM_PLATE_ARMOR] = 12;
                    quota[ITEM_WOVEN_ARMOR] = 12;
                    quota[ITEM_RUNE_CORE] = 5;
                    quota[RESOURCE_BASALT] = 210;
                }
                case 7 -> {
                    quota[ITEM_HARNESS] = 10;
                    quota[ITEM_STEEL_BEAM] = 14;
                    quota[ITEM_HIDE] = 16;
                    quota[ITEM_BRONZE] = 90;
                }
                default -> {
                    quota[ITEM_ANCIENT_ALLOY] = 80;
                    quota[ITEM_RUNE_CORE] = 10;
                    quota[ITEM_WAR_AXE] = 20;
                    quota[ITEM_PLATE_ARMOR] = 20;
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
                    quota[ITEM_BASALT_BLOCK] = 135;
                    quota[ITEM_MONUMENT_STONE] = 8;
                    quota[RESOURCE_MARBLE] = 185;
                    structureQuota = 7;
                }
                case 4 -> {
                    quota[RESOURCE_BRAMIT] = 135;
                    quota[ITEM_BASALT_BLOCK] = 180;
                    quota[ITEM_MONUMENT_STONE] = 12;
                    quota[RESOURCE_MARBLE] = 250;
                    structureQuota = 10;
                }
                case 5 -> {
                    quota[RESOURCE_RAMTIN] = 165;
                    quota[ITEM_BASALT_BLOCK] = 240;
                    quota[ITEM_CLOTH] = 24;
                    structureQuota = 13;
                }
                case 6 -> {
                    quota[RESOURCE_MARBLE] = 320;
                    quota[ITEM_STEEL_BEAM] = 8;
                    quota[ITEM_TOOLS] = 20;
                    structureQuota = 16;
                }
                case 7 -> {
                    quota[ITEM_BASALT_BLOCK] = 300;
                    quota[ITEM_MONUMENT_STONE] = 20;
                    quota[ITEM_CHITIN] = 24;
                    structureQuota = 19;
                }
                default -> {
                    quota[RESOURCE_MARBLE] = 400;
                    quota[ITEM_MONUMENT_STONE] = 30;
                    quota[ITEM_STEEL_BEAM] = 14;
                    quota[ITEM_CLOTH] = 40;
                    structureQuota = 23;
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
                    quota[ITEM_MUSHROOM_LIQUOR] = 420;
                    quota[ITEM_GLOWING_MUSHROOM_EXTRACT] = 12;
                    quota[ITEM_SALVE] = 125;
                    sacrifices = 3;
                }
                case 5 -> {
                    quota[RESOURCE_RAMTIN] = 300;
                    quota[ITEM_CALM_MUSHROOM] = 60;
                    quota[ITEM_GLOWING_MUSHROOM_EXTRACT] = 16;
                    sacrifices = 3;
                }
                case 6 -> {
                    quota[ITEM_MEAT] = 90;
                    quota[ITEM_MUSHROOM_LIQUOR] = 480;
                    quota[ITEM_FUEL] = 60;
                    sacrifices = 4;
                }
                case 7 -> {
                    quota[ITEM_CLOTH] = 36;
                    quota[ITEM_HIDE] = 14;
                    quota[ITEM_SALVE] = 160;
                    sacrifices = 4;
                }
                default -> {
                    quota[ITEM_MUSHROOM_LIQUOR] = 600;
                    quota[ITEM_GLOWING_MUSHROOM_EXTRACT] = 28;
                    quota[ITEM_CALM_MUSHROOM] = 100;
                    quota[ITEM_MEAT] = 140;
                    sacrifices = 5;
                }
            }
        }
        if (quotaPercent > 100) for (int k = 0; k < quota.length; k++) quota[k] = (quota[k] * quotaPercent + 99) / 100;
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

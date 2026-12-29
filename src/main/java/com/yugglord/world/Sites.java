package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import com.yugglord.core.Lang;
import static com.yugglord.world.TileConstants.*;

public final class Sites implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    /** FARM v0.6'nın mantar bağıdır; artık kurulamaz, yerini Gardens aldı. Numarası eski kayıtlar için durur. */
    public static final int HOME = 0, SHRINE = 1, FOUNDRY = 2, CUTTER = 3, DUMP = 4, FARM = 5, STILL = 6, WORKSHOP = 7, WEAVER = 8, BARN = 9,
            SMITHY = 10, ARMORY = 11, BARRACKS = 12, WALL = 13, TOWER = 14, TAVERN = 15, MARKET = 16;
    public static final int BARN_HERD = 6;
    public static final String[] NAMES = Lang.list("site.konut", "site.tapinak", "site.dokumhane", "site.tasAtolyesi", "site.atikSahasi", "site.mantarBagi", "site.imbik", "site.atolye", "site.dokumaTezgahi", "site.ahir",
            "site.silahhane", "site.zirhhane", "site.kisla", "site.sur", "site.kule", "site.senlikEvi", "site.pazar");
    public static final int[] COST = {8, 12, 15, 12, 6, 10, 12, 16, 12, 20, 16, 16, 20, 3, 18, 16, 18};
    public static final String[] INFO = Lang.list("site.12Yatak", "site.itaatiArtirir", "site.cevherYakitKulceAlasim",
            "site.bazaltiIsler", "site.curufuBosaltir", "", "site.mantariIsler", "site.alasimdanGelismisUrun", "site.liftenKumas", "site.ahirBilgi",
            "site.silahhaneBilgi", "site.zirhhaneBilgi", "site.kislaBilgi", "site.surBilgi", "site.kuleBilgi", "site.senlikBilgi", "site.pazarBilgi");
    public static final byte[] POTIONS = {ITEM_MUSHROOM_LIQUOR, ITEM_SALVE, ITEM_FUEL};
    public static final byte[] FOUNDRY_RECIPES = {ITEM_REFINED_COPPER, ITEM_BRONZE, ITEM_STEEL, ITEM_ANCIENT_ALLOY};
    public static final byte[] WORKSHOP_RECIPES = {ITEM_TOOLS, ITEM_HARNESS, ITEM_STEEL_BEAM, ITEM_MONUMENT_STONE,
            ITEM_GLOWING_MUSHROOM_EXTRACT, ITEM_RUNE_CORE, ITEM_HUNT_GEAR};
    public static final byte[] WEAVER_RECIPES = {ITEM_FIBER, ITEM_CLOTH};
    public static final byte[] SMITHY_RECIPES = {ITEM_WAR_AXE, ITEM_CIDA}, ARMORY_RECIPES = {ITEM_WOVEN_ARMOR, ITEM_PLATE_ARMOR};
    /** Dört lif mantarından lif çıkınca kalan posa; hayvan yemi olur. */
    public static final int PULP_PER_CRAFT = 4;
    static final int PULP_LOAD = 8, PULP_CAP = 40;
    /** Bir yapıda üretilebilen bütün ürünler, zincir ekranındaki sırayla. */
    public static final byte[] CRAFTED = {ITEM_REFINED_COPPER, ITEM_BRONZE, ITEM_STEEL, ITEM_ANCIENT_ALLOY, ITEM_BASALT_BLOCK,
            ITEM_MUSHROOM_LIQUOR, ITEM_SALVE, ITEM_FUEL, ITEM_TOOLS, ITEM_HARNESS, ITEM_STEEL_BEAM, ITEM_MONUMENT_STONE,
            ITEM_GLOWING_MUSHROOM_EXTRACT, ITEM_RUNE_CORE, ITEM_FIBER, ITEM_CLOTH, ITEM_HUNT_GEAR,
            ITEM_WAR_AXE, ITEM_CIDA, ITEM_WOVEN_ARMOR, ITEM_PLATE_ARMOR};
    /** Üretimin neden durduğu; metni STATE_NAMES içinde aynı sıradadır. */
    public static final byte RUNNING = 0, NO_BUILDING = 1, PAUSED = 2, SLAG_FULL = 3, NO_FUEL = 4, NO_INPUT = 5,
            TARGET_MET = 6, NO_SPACE = 7, NO_WORKER = 8;
    public static final String[] STATE_NAMES = Lang.list("site.uretiliyor", "site.yapisiYok", "site.durduruldu", "site.curufDolu",
            "site.yakitYok", "site.malzemeEksik", "site.hedefTamam", "site.depodaYerYok", "site.isciYok");
    /** Atölye pahalı ürün yapar; oyuncu hedef vermediyse stoku bu sayıda durur, ham madde boşa gitmez. */
    public static final int TARGET_MAX = 990, WORKSHOP_TARGET = 20, MILITARY_TARGET = 10;
    public static final byte FOUNDRY_MAX_LEVEL = 3;
    public static final int INPUT_BUFFER_CAP = 16, FUEL_BUFFER_CAP = 12, OUTPUT_BUFFER_CAP = 12;
    public static final int SLAG_LIMIT = 4;
    public static final int BUILD_WORK_TICKS = 16, WALL_WORK_TICKS = 5;
    /** Kuleye bir kerede çıkan cidanın atış sayısı. */
    public static final int SHOTS_PER_CIDA = 5;
    /** Surlar yapı sınırını doldurup koloniyi kilitlemesin diye ayrılan yer. */
    private static final int WALL_MARGIN = 160;
    public static final int LIMIT = 512;
    public int size, waste;
    public int smeltCount;
    public int[] x = new int[LIMIT], y = new int[LIMIT], type = new int[LIMIT], slag = new int[LIMIT];
    public boolean[] paused = new boolean[LIMIT], built = new boolean[LIMIT];
    /** x, y kapı karesidir; taban side × side karedir ve kapı dir yönüne bakar (Plot). Eski kayıttaki küçük yapıda side 1, ahırda 4 olabilir. */
    public byte[] side = new byte[LIMIT], dir = new byte[LIMIT];
    public short[] marbleNeed = new short[LIMIT], basaltNeed = new short[LIMIT], workNeed = new short[LIMIT];
    public byte[] product = new byte[LIMIT];
    public byte[] level = new byte[LIMIT];
    public short[] inA = new short[LIMIT], inB = new short[LIMIT], fuelBuf = new short[LIMIT], outBuf = new short[LIMIT];
    public boolean[] noFuel = new boolean[LIMIT];
    /** Şantiye açılırken geçerli olan birim bedel; sonradan seçilen lütuf iadeyi değiştirmesin diye saklanır (0: eski kayıt). */
    private short[] paidCost = new short[LIMIT];
    /** Yakıt tamponundaki biyoyakıt payı; kalanı kömürdür. */
    private short[] bioFuel = new short[LIMIT];
    /** Koloni stoku bu sayıya ulaşınca yapı durur (0: olağan stok sınırı). */
    private short[] target = new short[LIMIT];
    /** 1 öncelikli, 0 olağan, -1 son sıra. */
    private byte[] priority = new byte[LIMIT];
    /** Dokuma tezgâhında birikip depoya taşınmayı bekleyen posa. */
    short[] pulp = new short[LIMIT];
    /** Ahır: doğum sayacı ve sürü eşiğe varınca başlayan kesim. Yem inA'da, et outBuf'ta, kitin inB'de durur. */
    short[] breed = new short[LIMIT];
    boolean[] culling = new boolean[LIMIT];
    public int[] count = new int[NAMES.length];

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        // Eski kayıtta bazı diziler yok veya daha kısa
        x = x == null ? new int[LIMIT] : java.util.Arrays.copyOf(x, LIMIT);
        y = y == null ? new int[LIMIT] : java.util.Arrays.copyOf(y, LIMIT);
        type = type == null ? new int[LIMIT] : java.util.Arrays.copyOf(type, LIMIT);
        slag = slag == null ? new int[LIMIT] : java.util.Arrays.copyOf(slag, LIMIT);
        paused = paused == null ? new boolean[LIMIT] : java.util.Arrays.copyOf(paused, LIMIT);
        built = built == null ? new boolean[LIMIT] : java.util.Arrays.copyOf(built, LIMIT);
        noFuel = noFuel == null ? new boolean[LIMIT] : java.util.Arrays.copyOf(noFuel, LIMIT);
        culling = culling == null ? new boolean[LIMIT] : java.util.Arrays.copyOf(culling, LIMIT);
        marbleNeed = marbleNeed == null ? new short[LIMIT] : java.util.Arrays.copyOf(marbleNeed, LIMIT);
        basaltNeed = basaltNeed == null ? new short[LIMIT] : java.util.Arrays.copyOf(basaltNeed, LIMIT);
        workNeed = workNeed == null ? new short[LIMIT] : java.util.Arrays.copyOf(workNeed, LIMIT);
        inA = inA == null ? new short[LIMIT] : java.util.Arrays.copyOf(inA, LIMIT);
        inB = inB == null ? new short[LIMIT] : java.util.Arrays.copyOf(inB, LIMIT);
        fuelBuf = fuelBuf == null ? new short[LIMIT] : java.util.Arrays.copyOf(fuelBuf, LIMIT);
        outBuf = outBuf == null ? new short[LIMIT] : java.util.Arrays.copyOf(outBuf, LIMIT);
        paidCost = paidCost == null ? new short[LIMIT] : java.util.Arrays.copyOf(paidCost, LIMIT);
        bioFuel = bioFuel == null ? new short[LIMIT] : java.util.Arrays.copyOf(bioFuel, LIMIT);
        target = target == null ? new short[LIMIT] : java.util.Arrays.copyOf(target, LIMIT);
        pulp = pulp == null ? new short[LIMIT] : java.util.Arrays.copyOf(pulp, LIMIT);
        breed = breed == null ? new short[LIMIT] : java.util.Arrays.copyOf(breed, LIMIT);
        product = product == null ? new byte[LIMIT] : java.util.Arrays.copyOf(product, LIMIT);
        level = level == null ? new byte[LIMIT] : java.util.Arrays.copyOf(level, LIMIT);
        priority = priority == null ? new byte[LIMIT] : java.util.Arrays.copyOf(priority, LIMIT);
        dir = dir == null ? new byte[LIMIT] : java.util.Arrays.copyOf(dir, LIMIT);
        if (side == null) { // v0.8 kaydı: yapılar tek kare, ahır 4 × 4
            side = new byte[LIMIT];
            for (int i = 0; i < size; i++) side[i] = (byte) (type[i] == BARN ? 4 : 1);
        } else side = java.util.Arrays.copyOf(side, LIMIT);
        if (count.length != NAMES.length) count = java.util.Arrays.copyOf(count, NAMES.length); // Eski kayıtta yeni yapılar yok
        for (int i = 0; i < size; i++) {
            if (level[i] <= 0) level[i] = 1;
        }
    }

    public int at(int wx, int wy) {
        for (int i = 0; i < size; i++) if (covers(i, wx, wy)) return i;
        return -1;
    }

    public boolean covers(int i, int wx, int wy) {
        return Plot.covers(x[i], y[i], side[i], dir[i], wx, wy);
    }

    /** Kapının önü açık kalmalıdır; işçiler ve hayvanlar buradan girip çıkar. */
    public boolean isFront(int wx, int wy) {
        for (int i = 0; i < size; i++) if (side[i] > 1 && frontX(i) == wx && frontY(i) == wy) return true;
        return false;
    }

    public int frontX(int i) { return x[i] + Plot.dx(dir[i]); }
    public int frontY(int i) { return y[i] + Plot.dy(dir[i]); }
    public int left(int i) { return Plot.left(x[i], side[i], dir[i]); }
    public int top(int i) { return Plot.top(y[i], side[i], dir[i]); }
    public float centerX(int i) { return left(i) + side[i] * .5f; }
    public float centerY(int i) { return top(i) + side[i] * .5f; }

    public static int herdCapacity(byte level) { return BARN_HERD * Math.max(1, level); }
    public static int feedCapacity(byte level) { return 20 * Math.max(1, level); }
    public int getFeed(int i) { return inA[i]; }
    public boolean isCulling(int i) { return culling[i]; }
    /** Et veren ahır taş böceği, ürünsüz ahır kaya kertenkelesi besler. */
    public byte barnSpecies(int i) { return product[i] == ITEM_MEAT ? Fauna.SPECIES_BEETLE : Fauna.SPECIES_LIZARD; }

    /** Boş ahırın hayvan türünü değiştirir. */
    public boolean setBarnSpecies(Game g, int i, byte species) {
        if (i < 0 || i >= size || type[i] != BARN || g.fauna.herd(i) > 0 || outBuf[i] + inB[i] > 0) return false;
        product[i] = species == Fauna.SPECIES_BEETLE ? ITEM_MEAT : RESOURCE_NONE;
        target[i] = (short) (species == Fauna.SPECIES_BEETLE ? herdCapacity(level[i]) : 0);
        return true;
    }

    /** Sürü bu sayıya varınca kesim başlar; 0 kesimi kapatır. */
    public void setCullAt(int i, int herd) {
        if (i < 0 || i >= size || type[i] != BARN) return;
        target[i] = (short) (herd < Fauna.KEEP + 1 ? 0 : Math.min(herdCapacity(level[i]), herd));
        if (target[i] == 0) culling[i] = false;
    }

    /** Yapının kurulurken ödenen mermer (ve aynı miktarda bazalt) bedeli. */
    public int paidCost(Game g, int i) { return blueprintCost(g, i); }

    /** Surun bedelinde mermer yoktur. */
    private int marbleCost(Game g, int i) { return type[i] == WALL ? 0 : blueprintCost(g, i); }

    private int blueprintCost(Game g, int i) {
        if (paidCost[i] > 0) return paidCost[i];
        return Math.max(g.siteBuildCost(type[i]), Math.max(marbleNeed[i], basaltNeed[i]));
    }

    /** Tamamlanmış yapı yıkıldığında geri verilecek mermer (ve aynı miktarda bazalt). */
    public int demolishRefund(Game g, int i) {
        return paidCost(g, i) / 2;
    }

    void addFuel(int i, byte item, int amount) {
        fuelBuf[i] += (short) amount;
        if (item == ITEM_FUEL) bioFuel[i] += (short) amount;
    }

    /** Önce biyoyakıtı yakar; kömür çelik üretimine de lazım olduğu için tamponda kalır. */
    void burnFuel(int i, int amount) {
        fuelBuf[i] -= (short) amount;
        bioFuel[i] = (short) Math.max(0, bioFuel[i] - amount);
    }

    public int buildProgressPercent(Game g, int i) {
        if (i < 0 || i >= size) return 0;
        if (built[i]) return 100;
        int total = paidCost(g, i) + marbleCost(g, i) + (type[i] == WALL ? WALL_WORK_TICKS : BUILD_WORK_TICKS);
        int left = marbleNeed[i] + basaltNeed[i] + workNeed[i];
        return Math.max(0, Math.min(99, 100 * (total - left) / Math.max(1, total)));
    }

    public int findNearestBuiltOfType(int targetType, int fromWx, int fromWy) {
        int best = -1;
        int bestDistSq = Integer.MAX_VALUE;
        for (int i = 0; i < size; i++) {
            if (!built[i] || paused[i] || type[i] != targetType) continue;
            int dx = x[i] - fromWx, dy = y[i] - fromWy;
            int d2 = dx * dx + dy * dy;
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                best = i;
            }
        }
        return best;
    }

    public static boolean works(int t) { return t == FOUNDRY || t == CUTTER || t == STILL || t == WORKSHOP || t == WEAVER || isMilitary(t); }

    /** Asker donanımı yapan atölyeler. */
    public static boolean isMilitary(int t) { return t == SMITHY || t == ARMORY; }

    private static int defaultTarget(int t) { return t == WORKSHOP ? WORKSHOP_TARGET : isMilitary(t) ? MILITARY_TARGET : 0; }

    public static byte input(int t) {
        return inputA(t, t == FOUNDRY ? ITEM_REFINED_COPPER : RESOURCE_NONE);
    }

    public static byte inputA(int t, byte prod) {
        return switch (t) {
            case FOUNDRY -> switch (prod) {
                case ITEM_BRONZE -> RESOURCE_COPPER;
                case ITEM_STEEL -> RESOURCE_IRON;
                case ITEM_ANCIENT_ALLOY -> RESOURCE_BRAMIT;
                default -> RESOURCE_COPPER;
            };
            case CUTTER -> RESOURCE_BASALT;
            case STILL -> RESOURCE_WILD_MUSHROOM;
            case WEAVER -> prod == ITEM_CLOTH ? ITEM_FIBER : ITEM_FIBER_MUSHROOM;
            case BARN -> ITEM_PULP;
            case SMITHY -> ITEM_REFINED_COPPER;
            case ARMORY -> prod == ITEM_WOVEN_ARMOR ? ITEM_FIBER : ITEM_REFINED_COPPER;
            case WORKSHOP -> switch (prod) {
                case ITEM_HARNESS -> ITEM_BRONZE;
                case ITEM_HUNT_GEAR -> ITEM_CHITIN;
                case ITEM_STEEL_BEAM -> ITEM_STEEL;
                case ITEM_MONUMENT_STONE -> ITEM_BASALT_BLOCK;
                case ITEM_GLOWING_MUSHROOM_EXTRACT -> ITEM_MUSHROOM_LIQUOR;
                case ITEM_RUNE_CORE -> ITEM_ANCIENT_ALLOY;
                default -> ITEM_REFINED_COPPER;
            };
            default -> RESOURCE_NONE;
        };
    }

    public static int inputACount(int t, byte prod) {
        return switch (t) {
            case FOUNDRY -> prod == ITEM_REFINED_COPPER ? 4 : 2;
            case CUTTER, STILL, WEAVER -> 4;
            case SMITHY -> prod == ITEM_CIDA ? 1 : 2;
            case ARMORY -> prod == ITEM_WOVEN_ARMOR ? 3 : 4;
            case WORKSHOP -> prod == ITEM_MONUMENT_STONE ? 3 : prod == ITEM_RUNE_CORE ? 1 : 2;
            default -> 0;
        };
    }

    public static byte inputB(int t, byte prod) {
        if (t == WORKSHOP) {
            return switch (prod) {
                case ITEM_HARNESS -> ITEM_REFINED_COPPER;
                case ITEM_HUNT_GEAR -> ITEM_HIDE;
                case ITEM_MONUMENT_STONE -> RESOURCE_MARBLE;
                case ITEM_GLOWING_MUSHROOM_EXTRACT -> ITEM_SALVE;
                case ITEM_RUNE_CORE -> ITEM_GLOWING_MUSHROOM_EXTRACT;
                default -> ITEM_BASALT_BLOCK;
            };
        }
        if (t == BARN) return ITEM_CHITIN;
        if (t == SMITHY) return RESOURCE_BASALT;
        if (t == ARMORY) return prod == ITEM_WOVEN_ARMOR ? ITEM_REFINED_COPPER : ITEM_FIBER;
        if (t != FOUNDRY) return RESOURCE_NONE;
        return switch (prod) {
            case ITEM_BRONZE -> RESOURCE_TIN;
            case ITEM_STEEL -> RESOURCE_COAL;
            case ITEM_ANCIENT_ALLOY -> RESOURCE_RAMTIN;
            default -> RESOURCE_NONE;
        };
    }

    public static int inputBCount(int t, byte prod) {
        if (t == WORKSHOP) return prod == ITEM_MONUMENT_STONE ? 2 : 1;
        if (t == ARMORY || prod == ITEM_CIDA) return 1;
        return inputB(t, prod) == RESOURCE_NONE ? 0 : 2;
    }

    public static int fuelCost(int t, byte prod) {
        if (t != FOUNDRY) return 0;
        return prod == ITEM_ANCIENT_ALLOY ? 2 : 1;
    }

    public static int slagPerSmelt(int lord) {
        return lord == DivineDemand.LORD_KORHAN ? 2 : 1;
    }

    public static int slagLimit(Game g) {
        return g != null && g.demand.hasBlessing(Blessings.BLAST_FURNACE) ? 6 : SLAG_LIMIT;
    }

    int nextSmeltSlag(Game g) {
        if (g == null) return 1;
        if (g.demand.hasBlessing(Blessings.CLEAN_SMELTING)) {
            if (g.demand.lord == DivineDemand.LORD_KORHAN) return 1;
            return (++smeltCount % 2 == 0) ? 1 : 0;
        }
        return slagPerSmelt(g.demand.lord);
    }

    public static int outputCount(int t, byte prod, Game g) {
        int base = outputCount(t, prod, g == null ? 0 : g.demand.level(), g == null ? -1 : g.demand.lord);
        if (g != null && g.demand.hasBlessing(Blessings.CLEAN_SMELTING)
                && (t == FOUNDRY || t == CUTTER || t == STILL)) {
            base += 1;
        }
        return base;
    }

    public static int outputCount(int t, byte prod, int demandLevel) {
        return outputCount(t, prod, demandLevel, -1);
    }

    public static int outputCount(int t, byte prod, int demandLevel, int lord) {
        if (t == CUTTER && lord == DivineDemand.LORD_TASATA) return 3;
        if (t == STILL && lord == DivineDemand.LORD_MORYA) return 3;
        if (t == WORKSHOP) return prod == ITEM_TOOLS ? 2 : 1;
        if (t == WEAVER) return prod == ITEM_FIBER ? 3 : 2;
        if (isMilitary(t)) return prod == ITEM_CIDA ? 2 : 1;
        return works(t) ? 2 : 0;
    }

    /** Tapınak yükseltmesinin istediği oyma anıt taşı. */
    public static int upgradeStoneCost(byte currentLevel) {
        return currentLevel * 4;
    }

    /** Tamamlanmış tapınakların ilk kattan sonraki katları. */
    public int shrineUpgrades() {
        int total = 0;
        for (int i = 0; i < size; i++) if (built[i] && type[i] == SHRINE) total += level[i] - 1;
        return total;
    }

    public int monumentScore() {
        int total = count[SHRINE] + 2 * shrineUpgrades(); // Tapınaklar 2 anıt puanı sayılır
        for (int c : count) total += c;
        total -= count[WALL]; // Sur anıt sayılmaz
        return total;
    }

    public static int requiredLevel(int t, byte prod) {
        if (t != FOUNDRY) return 1;
        return switch (prod) {
            case ITEM_STEEL -> 2;
            case ITEM_ANCIENT_ALLOY -> 3;
            default -> 1;
        };
    }

    public static String recipeSummary(Game g, int type, byte product) {
        if (!works(type)) return INFO[type];
        String output = outputCount(type, product, g) + " " + getResourceDisplayName(product);
        if (type == WEAVER) return t(product == ITEM_FIBER ? "site.lifTarifi" : "site.kumasTarifi");

        String inputs = inputACount(type, product) + " " + getResourceDisplayName(inputA(type, product));
        int secondInput = inputBCount(type, product);
        if (secondInput > 0) inputs += " + " + secondInput + " " + getResourceDisplayName(inputB(type, product));
        int fuel = fuelCost(type, product);
        if (fuel > 0) inputs += " + " + t("site.yakitMiktari", fuel);
        return inputs + " → " + output;
    }

    /** Ürünün yapıldığı yapı türü; ham maddelerde -1. */
    public static int producerOf(byte item) {
        return switch (item) {
            case ITEM_REFINED_COPPER, ITEM_BRONZE, ITEM_STEEL, ITEM_ANCIENT_ALLOY -> FOUNDRY;
            case ITEM_BASALT_BLOCK -> CUTTER;
            case ITEM_MUSHROOM_LIQUOR, ITEM_SALVE, ITEM_FUEL -> STILL;
            case ITEM_TOOLS, ITEM_HARNESS, ITEM_STEEL_BEAM, ITEM_MONUMENT_STONE, ITEM_GLOWING_MUSHROOM_EXTRACT, ITEM_RUNE_CORE, ITEM_HUNT_GEAR -> WORKSHOP;
            case ITEM_FIBER, ITEM_CLOTH -> WEAVER;
            case ITEM_WAR_AXE, ITEM_CIDA -> SMITHY;
            case ITEM_WOVEN_ARMOR, ITEM_PLATE_ARMOR -> ARMORY;
            default -> -1;
        };
    }

    public int getTarget(int i) { return target[i]; }

    public void setTarget(int i, int amount) {
        if (i >= 0 && i < size) target[i] = (short) Math.max(0, Math.min(TARGET_MAX, amount));
    }

    public byte getPriority(int i) { return priority[i]; }

    public void cyclePriority(int i) {
        if (i >= 0 && i < size) priority[i] = (byte) (priority[i] == 1 ? -1 : priority[i] + 1);
    }

    /** Yapının yeni üretime başlamasını engelleyen şey; işçi sayısına bakmaz. */
    public byte blocker(Game g, int b) {
        int t = type[b];
        byte prod = product[b];
        if (paused[b]) return PAUSED;
        if (slag[b] >= slagLimit(g)) return SLAG_FULL;
        int limit = target[b] > 0 ? target[b] : g.stockLimit(prod);
        if (g.store.getTotalStoredAcrossAll(prod) + outBuf[b] >= limit) return TARGET_MET;
        byte resA = inputA(t, prod), resB = inputB(t, prod);
        int missingA = Math.max(0, inputACount(t, prod) - inA[b]), missingB = Math.max(0, inputBCount(t, prod) - inB[b]);
        int missingFuel = Math.max(0, fuelCost(t, prod) - fuelBuf[b]);
        if (missingFuel > 0) {
            int coal = g.store.getTotalStoredAcrossAll(RESOURCE_COAL);
            if (resB == RESOURCE_COAL) coal = Math.max(0, coal - missingB);
            if (coal + g.store.getTotalStoredAcrossAll(ITEM_FUEL) < missingFuel) return NO_FUEL;
        }
        if (missingA > 0 && !g.store.hasEnoughAcrossAll(resA, missingA)) return NO_INPUT;
        if (missingB > 0 && !g.store.hasEnoughAcrossAll(resB, missingB)) return NO_INPUT;
        return g.store.getRemainingSpaceFor(prod) < 1 ? NO_SPACE : RUNNING;
    }

    /** Ürünü yapan yapıların en iyi durumu: biri çalışıyorsa zincir akıyordur. */
    public byte chainState(Game g, byte item) {
        byte state = NO_BUILDING;
        for (int i = 0; i < size; i++) {
            if (!built[i] || product[i] != item || !works(type[i])) continue;
            byte block = blocker(g, i);
            if (block == RUNNING) return g.people.getJobCount(JOB_CRAFTER) > 0 ? RUNNING : NO_WORKER;
            if (state == NO_BUILDING || block == TARGET_MET) state = block;
        }
        return state;
    }

    public static int upgradeMarbleCost(byte currentLevel) {
        return currentLevel == 1 ? 25 : 50;
    }

    public static int upgradeBasaltCost(byte currentLevel) {
        return currentLevel == 1 ? 25 : 50;
    }

    /** Yükseltmenin bedeli: ürün, adet, ürün, adet... Yükseltilemeyen yapıda boştur. */
    public static int[] upgradeItems(int t, byte cur) {
        if (cur >= FOUNDRY_MAX_LEVEL) return new int[0];
        return switch (t) {
            case FOUNDRY -> new int[]{RESOURCE_MARBLE, upgradeMarbleCost(cur), RESOURCE_BASALT, upgradeBasaltCost(cur)};
            case SHRINE -> new int[]{ITEM_MONUMENT_STONE, upgradeStoneCost(cur)};
            case HOME -> cur == 1 ? new int[]{ITEM_CLOTH, 8} : new int[]{ITEM_CLOTH, 12, ITEM_HIDE, 4};
            case BARN -> cur == 1 ? new int[]{RESOURCE_MARBLE, 20, RESOURCE_BASALT, 20, ITEM_CLOTH, 4}
                    : new int[]{RESOURCE_MARBLE, 35, RESOURCE_BASALT, 35, ITEM_CLOTH, 6, ITEM_CHITIN, 8};
            default -> new int[0];
        };
    }

    /** Konutların ilk kattan sonraki katları; her biri ek yatak verir. */
    public int homeUpgrades() {
        int total = 0;
        for (int i = 0; i < size; i++) if (built[i] && type[i] == HOME) total += level[i] - 1;
        return total;
    }

    public boolean upgrade(Game g, int siteIdx) {
        if (siteIdx < 0 || siteIdx >= size || !built[siteIdx]) return false;
        byte cur = level[siteIdx];
        if (cur >= FOUNDRY_MAX_LEVEL) return false;
        int[] cost = upgradeItems(type[siteIdx], cur);
        if (cost.length == 0) return false;
        for (int k = 0; k < cost.length; k += 2) if (!g.store.hasEnoughAcrossAll((byte) cost[k], cost[k + 1])) return false;
        for (int k = 0; k < cost.length; k += 2) {
            g.store.withdrawAcrossAll((byte) cost[k], cost[k + 1]);
            g.emit(WorldEvents.EVT_SPEND, x[siteIdx] + 0.5f, y[siteIdx] + 0.5f, (byte) cost[k], cost[k + 1], 0);
        }
        level[siteIdx] = (byte) (cur + 1);
        if (type[siteIdx] == BARN && target[siteIdx] == herdCapacity(cur)) target[siteIdx] = (short) herdCapacity(level[siteIdx]);
        return true;
    }

    /** Tarif değişince depoya dönecek tampon miktarı. */
    public int productSpaceNeeded(int siteIdx) {
        return inA[siteIdx] + inB[siteIdx] + outBuf[siteIdx];
    }

    /** Yıkımda depoya dönecek toplam miktar: iade ve bütün tamponlar. */
    public int demolishSpaceNeeded(Game g, int siteIdx) {
        int refund = built[siteIdx] ? (type[siteIdx] == WALL ? 1 : 2) * demolishRefund(g, siteIdx)
                : Math.max(0, marbleCost(g, siteIdx) - marbleNeed[siteIdx]) + Math.max(0, paidCost(g, siteIdx) - basaltNeed[siteIdx]);
        return refund + productSpaceNeeded(siteIdx) + fuelBuf[siteIdx] + pulp[siteIdx];
    }

    public boolean setProduct(Game g, int siteIdx, byte newProd) {
        if (siteIdx < 0 || siteIdx >= size) return false;
        int t = type[siteIdx];
        if (t == FOUNDRY) {
            boolean allowed = false;
            for (byte r : FOUNDRY_RECIPES) if (r == newProd) { allowed = true; break; }
            if (!allowed || level[siteIdx] < requiredLevel(t, newProd)) return false;
        } else if (t == STILL) {
            boolean allowed = false;
            for (byte r : POTIONS) if (r == newProd) { allowed = true; break; }
            if (!allowed) return false;
        } else if (t == WORKSHOP) {
            if (producerOf(newProd) != WORKSHOP) return false;
        } else if (t == WEAVER || isMilitary(t)) {
            if (producerOf(newProd) != t) return false;
        } else {
            return false;
        }
        byte oldProd = product[siteIdx];
        if (oldProd == newProd) return true;
        if (g.store.getTotalRemainingSpaceAcrossAll() < productSpaceNeeded(siteIdx)) return false;
        int wx = x[siteIdx], wy = y[siteIdx];
        byte oldA = inputA(t, oldProd);
        byte oldB = inputB(t, oldProd);
        if (inA[siteIdx] > 0 && oldA != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldA, inA[siteIdx]);
        if (inB[siteIdx] > 0 && oldB != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldB, inB[siteIdx]);
        if (outBuf[siteIdx] > 0 && oldProd != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldProd, outBuf[siteIdx]);
        inA[siteIdx] = 0;
        inB[siteIdx] = 0;
        outBuf[siteIdx] = 0;
        product[siteIdx] = newProd;
        target[siteIdx] = (short) defaultTarget(t);
        noFuel[siteIdx] = false;
        return true;
    }

    void refreshFuelFlags(Game g) {
        boolean anyFuel = g.store.hasAnyFuelAcrossAll();
        for (int i = 0; i < size; i++) {
            if (built[i] && type[i] == FOUNDRY) {
                noFuel[i] = !paused[i] && fuelBuf[i] < fuelCost(FOUNDRY, product[i]) && !anyFuel;
            } else {
                noFuel[i] = false;
            }
        }
    }

    public static boolean fertile(WorldGrid w, int x, int y) {
        if (w.getTerrainAt(x, y) == TERRAIN_STONE) return true;
        for (int j = -3; j <= 3; j++)
            for (int i = -3; i <= 3; i++)
                if (w.hasFlagAt(x+i, y+j, FLAG_CAVE_ENTRANCE)) return true;
        return false;
    }

    /** Yapının açıldığı sunu sayısı. */
    public static int requiredCycle(int t) { return t < FOUNDRY ? 0 : t >= TOWER ? 2 : 1; }

    /** Surla kapatılacak kareler: iki uç arasında köşeleri de kapalı bir çizgi, x ve y sırayla. */
    public static int[] wallLine(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0), n = Math.min(WALL_LINE, dx + dy + 1), x = x0, y = y0;
        int[] line = new int[2 * n];
        for (int k = 0, ix = 0, iy = 0; k < n; k++) {
            line[2 * k] = x;
            line[2 * k + 1] = y;
            if ((1 + 2 * ix) * dy < (1 + 2 * iy) * dx) {
                x += Integer.signum(x1 - x0);
                ix++;
            } else {
                y += Integer.signum(y1 - y0);
                iy++;
            }
        }
        return line;
    }
    public static final int WALL_LINE = 40;

    /** Çizgideki uygun karelere sur kurar; kurulan sayıyı döner. */
    public int buildWall(Game g, int x0, int y0, int x1, int y1) {
        int made = 0;
        int[] line = wallLine(x0, y0, x1, y1);
        for (int k = 0; k < line.length; k += 2) if (build(g, WALL, line[k], line[k + 1])) made++;
        return made;
    }

    public boolean isWall(int wx, int wy) {
        int i = at(wx, wy);
        return i >= 0 && type[i] == WALL;
    }

    public boolean valid(Game g, int t, int wx, int wy) { return valid(g, t, wx, wy, Plot.SOUTH); }

    /** Kapısı wx, wy karesinde olup dir yönüne bakan yapı kurulabilir mi? */
    public boolean valid(Game g, int t, int wx, int wy, int dir) {
        return t >= 0 && t < NAMES.length && t != FARM && size < (t == WALL ? LIMIT - WALL_MARGIN : LIMIT) && g.demand.level() >= requiredCycle(t)
            && (t == WALL ? Plot.open(g, wx, wy) : Plot.fits(g, wx, wy, sideOf(t), dir) && (t != BARN || backClear(g, wx, wy, dir)));
    }

    /** Yapının kenarı: ahır 8, sur 1, ötekiler 4 kare. */
    public static int sideOf(int t) { return t == BARN ? Plot.BARN_SIDE : t == WALL || t == FARM ? 1 : Plot.SIDE; }

    /** Ahırın arka çiti bir üst sıraya taşar; o sıradaki kaynak görünmez olurdu. */
    private static boolean backClear(Game g, int wx, int wy, int dir) {
        int left = Plot.left(wx, Plot.BARN_SIDE, dir), top = Plot.top(wy, Plot.BARN_SIDE, dir);
        for (int i = 0; i < Plot.BARN_SIDE; i++) if (g.world.getSurfaceResourceTypeAt(left + i, top - 1) != RESOURCE_NONE) return false;
        return true;
    }

    /** Yapının kapladığı alandaki bu kareye kurulmasına engel var mı? Önizleme engelleri tek tek gösterir. */
    public boolean blocked(Game g, int wx, int wy) { return !Plot.open(g, wx, wy); }

    /**
     * Haritaya yapıyı önce şantiye/iskele (built = false) olarak yerleştirir.
     * Malzemeler uzaktan silinmez; Yugg'lar depodan mermer ve bazalt taşıyarak fiziksel olarak inşa eder.
     */
    public boolean build(Game g, int t, int wx, int wy) { return build(g, t, wx, wy, Plot.SOUTH); }

    public boolean build(Game g, int t, int wx, int wy, int facing) {
        int cost = valid(g, t, wx, wy, facing) ? g.siteBuildCost(t) : -1;
        int marble = t == WALL ? 0 : cost;
        if (cost < 0 || !g.canAffordBlueprint(marble, cost)) return false;
        type[size] = t;
        x[size] = wx;
        y[size] = wy;
        side[size] = (byte) sideOf(t);
        dir[size] = (byte) (t == WALL ? 0 : facing);
        mark(g, size, 3000 + size);
        settle(g, size);
        breed[size] = 0;
        culling[size] = false;
        slag[size] = 0;
        paused[size] = false;
        built[size] = false;
        marbleNeed[size] = (short) marble;
        basaltNeed[size] = (short) cost;
        paidCost[size] = (short) cost;
        bioFuel[size] = 0;
        target[size] = (short) (t == BARN ? BARN_HERD : defaultTarget(t));
        priority[size] = 0;
        workNeed[size] = (short) (t == WALL ? WALL_WORK_TICKS : BUILD_WORK_TICKS);
        product[size] = switch (t) {
            case FOUNDRY -> ITEM_REFINED_COPPER;
            case CUTTER -> ITEM_BASALT_BLOCK;
            case STILL -> ITEM_MUSHROOM_LIQUOR;
            case WORKSHOP -> ITEM_TOOLS;
            case WEAVER -> ITEM_FIBER;
            case BARN -> ITEM_MEAT;
            case SMITHY -> ITEM_WAR_AXE;
            case ARMORY -> ITEM_PLATE_ARMOR;
            default -> RESOURCE_NONE;
        };
        level[size] = 1;
        inA[size] = 0;
        inB[size] = 0;
        fuelBuf[size] = 0;
        outBuf[size] = 0;
        noFuel[size] = false;
        pulp[size] = 0;
        size++;
        return true;
    }

    /** Yapının kapladığı karelere kendi numarasını yazar. */
    private void mark(Game g, int i, int entity) {
        if (type[i] != WALL) {
            Plot.mark(g.world, x[i], y[i], side[i], dir[i], entity, (byte) 0);
            return;
        }
        // Alçak surun üstünden Yugglar geçer; yalnızca yeni yapıya kapalıdır
        Chunk c = g.world.getChunk(x[i] >> 6, y[i] >> 6);
        if (c == null) return;
        if (entity == NO_ENTITY) c.removeFlag(x[i] & 63, y[i] & 63, FLAG_RESERVED);
        else c.addFlag(x[i] & 63, y[i] & 63, FLAG_RESERVED);
    }

    /** Yapının yerindeki harabeleri kaldırır, orada duran hayvanları kapının önüne çıkarır. */
    private void settle(Game g, int i) {
        for (int wy = top(i); wy < top(i) + side[i]; wy++) for (int wx = left(i); wx < left(i) + side[i]; wx++) g.siege.clearRubble(wx, wy);
        if (type[i] == WALL) return;
        g.fauna.clearFootprint(this, i);
        g.army.clearPosts(g, left(i), top(i), side[i], frontX(i), frontY(i));
    }

    /** Eski kayıttaki küçük yapıları çevresi boşsa yeni boyuna büyütür; kapı kareleri değişmez. Büyüyen yapı sayısını döner. */
    int growOld(Game g) {
        int grown = 0;
        for (int i = 0; i < size; i++) {
            int full = sideOf(type[i]);
            if (side[i] >= full) continue;
            mark(g, i, NO_ENTITY);
            byte small = side[i];
            side[i] = 1; // Kendi kapı önü kendine engel sayılmasın
            int facing = Plot.growDirection(g, x[i], y[i], full);
            side[i] = facing < 0 ? small : (byte) full;
            if (facing >= 0) dir[i] = (byte) facing;
            mark(g, i, 3000 + i);
            if (facing < 0) continue;
            settle(g, i);
            grown++;
        }
        return grown;
    }

    void completeBuild(int idx) {
        if (idx < 0 || idx >= size || built[idx]) return;
        built[idx] = true;
        marbleNeed[idx] = 0;
        basaltNeed[idx] = 0;
        workNeed[idx] = 0;
        count[type[idx]]++;
    }

    /**
     * Belirtilen indeksteki yapıyı veya şantiyeyi yıkar.
     * Tamamlanmış yapılarda maliyetin %50'sini, henüz şantiye aşamasındaysa şantiyeye teslim edilmiş malzemelerin %100'ünü iade eder.
     * Dönen malzeme depolara sığmıyorsa hiçbir şey yapmadan false döner.
     */
    public boolean demolish(Game g, int siteIdx) {
        if (siteIdx < 0 || siteIdx >= size) return false;
        if (g.store.getTotalRemainingSpaceAcrossAll() < demolishSpaceNeeded(g, siteIdx)) return false;
        raze(g, siteIdx, false);
        return true;
    }

    /** Canavar yıktı: ne bedelden ne tampondan bir şey geri döner. */
    void collapse(Game g, int siteIdx) {
        raze(g, siteIdx, true);
    }

    public int pulpAt(int i){ return pulp[i]; }

    /** Eski kayıttaki mantar bağlarını kaldırıp yerlerine bahçe açar; açılan bahçe sayısını döner. */
    int replaceFarms(Game g) {
        int made = 0;
        for (int i = size - 1; i >= 0; i--) {
            if (type[i] != FARM) continue;
            int wx = x[i], wy = y[i];
            raze(g, i, false);
            if (g.gardens.replaceFarm(g, wx, wy) >= 0) made++;
        }
        return made;
    }

    private void raze(Game g, int siteIdx, boolean lost) {
        int wx = x[siteIdx], wy = y[siteIdx], t = type[siteIdx];
        boolean wasBuilt = built[siteIdx];
        int cost = paidCost(g, siteIdx);
        int refundMarble = t == WALL ? 0 : wasBuilt ? demolishRefund(g, siteIdx) : Math.max(0, cost - marbleNeed[siteIdx]);
        int refundBasalt = wasBuilt ? demolishRefund(g, siteIdx) : Math.max(0, cost - basaltNeed[siteIdx]);
        byte oldProd = product[siteIdx];
        byte oldA = inputA(t, oldProd);
        byte oldB = inputB(t, oldProd);
        int bufA = inA[siteIdx];
        int bufB = inB[siteIdx];
        int bufBio = Math.min(bioFuel[siteIdx], fuelBuf[siteIdx]);
        int bufCoal = fuelBuf[siteIdx] - bufBio;
        int bufOut = outBuf[siteIdx], bufPulp = pulp[siteIdx];

        mark(g, siteIdx, NO_ENTITY);
        if (wasBuilt) count[t]--;
        int last = --size;
        if (siteIdx < last) {
            x[siteIdx] = x[last];
            y[siteIdx] = y[last];
            type[siteIdx] = type[last];
            side[siteIdx] = side[last];
            dir[siteIdx] = dir[last];
            slag[siteIdx] = slag[last];
            paused[siteIdx] = paused[last];
            built[siteIdx] = built[last];
            marbleNeed[siteIdx] = marbleNeed[last];
            basaltNeed[siteIdx] = basaltNeed[last];
            workNeed[siteIdx] = workNeed[last];
            product[siteIdx] = product[last];
            level[siteIdx] = level[last];
            inA[siteIdx] = inA[last];
            inB[siteIdx] = inB[last];
            fuelBuf[siteIdx] = fuelBuf[last];
            outBuf[siteIdx] = outBuf[last];
            noFuel[siteIdx] = noFuel[last];
            paidCost[siteIdx] = paidCost[last];
            bioFuel[siteIdx] = bioFuel[last];
            target[siteIdx] = target[last];
            priority[siteIdx] = priority[last];
            pulp[siteIdx] = pulp[last];
            breed[siteIdx] = breed[last];
            culling[siteIdx] = culling[last];
            mark(g, siteIdx, 3000 + siteIdx);
        }
        slag[last] = 0;
        paused[last] = false;
        built[last] = false;
        marbleNeed[last] = 0;
        basaltNeed[last] = 0;
        workNeed[last] = 0;
        product[last] = RESOURCE_NONE;
        level[last] = 0;
        inA[last] = 0;
        inB[last] = 0;
        fuelBuf[last] = 0;
        outBuf[last] = 0;
        noFuel[last] = false;
        paidCost[last] = 0;
        bioFuel[last] = 0;
        target[last] = 0;
        priority[last] = 0;
        pulp[last] = 0;
        breed[last] = 0;
        culling[last] = false;

        if (lost) refundMarble = refundBasalt = bufA = bufB = bufCoal = bufBio = bufOut = bufPulp = 0;
        if (bufA > 0 && oldA != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldA, bufA);
        if (bufB > 0 && oldB != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldB, bufB);
        if (bufCoal > 0) g.store.depositNearest(wx, wy, RESOURCE_COAL, bufCoal);
        if (bufBio > 0) g.store.depositNearest(wx, wy, ITEM_FUEL, bufBio);
        if (bufOut > 0 && oldProd != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldProd, bufOut);
        if (bufPulp > 0) g.store.depositNearest(wx, wy, ITEM_PULP, bufPulp);
        if (refundMarble > 0) {
            g.store.depositNearest(wx, wy, RESOURCE_MARBLE, refundMarble);
            g.emit(WorldEvents.EVT_DELIVERY, wx + 0.5f, wy + 0.5f, RESOURCE_MARBLE, refundMarble, 0);
        }
        if (refundBasalt > 0) {
            g.store.depositNearest(wx, wy, RESOURCE_BASALT, refundBasalt);
            g.emit(WorldEvents.EVT_DELIVERY, wx + 0.5f, wy + 0.5f, RESOURCE_BASALT, refundBasalt, 0);
        }
        g.people.onSiteDemolished(siteIdx, last);
        g.fauna.onSiteDemolished(siteIdx, last);
    }
}

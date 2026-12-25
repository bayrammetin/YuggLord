package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import com.yugglord.core.Lang;
import static com.yugglord.world.TileConstants.*;

public final class Sites implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int HOME = 0, SHRINE = 1, FOUNDRY = 2, CUTTER = 3, DUMP = 4, FARM = 5, STILL = 6;
    public static final String[] NAMES = Lang.list("site.konut", "site.tapinak", "site.dokumhane", "site.tasAtolyesi", "site.atikSahasi", "site.mantarBagi", "site.imbik");
    public static final int[] COST = {8, 12, 15, 12, 6, 10, 12};
    public static final String[] INFO = Lang.list("site.12Yatak", "site.itaatiArtirir", "site.cevherYakitKulceAlasim",
            "site.bazaltiIsler", "site.curufuBosaltir", "site.kayalikVeyaMagaraYakini", "site.mantariIsler");
    public static final byte[] POTIONS = {ITEM_MUSHROOM_LIQUOR, ITEM_SALVE, ITEM_FUEL};
    public static final byte[] FOUNDRY_RECIPES = {ITEM_REFINED_COPPER, ITEM_BRONZE, ITEM_STEEL, ITEM_ANCIENT_ALLOY};
    public static final byte FOUNDRY_MAX_LEVEL = 3;
    public static final int INPUT_BUFFER_CAP = 16, FUEL_BUFFER_CAP = 12, OUTPUT_BUFFER_CAP = 12;
    public static final int SLAG_LIMIT = 4;
    public static final int BUILD_WORK_TICKS = 16;
    public static final int LIMIT = 256;
    public int size, waste;
    public int smeltCount;
    public final int[] x = new int[LIMIT], y = new int[LIMIT], type = new int[LIMIT], slag = new int[LIMIT];
    public final boolean[] paused = new boolean[LIMIT], built = new boolean[LIMIT];
    public final short[] marbleNeed = new short[LIMIT], basaltNeed = new short[LIMIT], workNeed = new short[LIMIT];
    public final byte[] product = new byte[LIMIT];
    public byte[] level = new byte[LIMIT];
    public short[] inA = new short[LIMIT], inB = new short[LIMIT], fuelBuf = new short[LIMIT], outBuf = new short[LIMIT];
    public boolean[] noFuel = new boolean[LIMIT];
    /** Şantiye açılırken geçerli olan birim bedel; sonradan seçilen lütuf iadeyi değiştirmesin diye saklanır (0: eski kayıt). */
    private short[] paidCost = new short[LIMIT];
    /** Yakıt tamponundaki biyoyakıt payı; kalanı kömürdür. */
    private short[] bioFuel = new short[LIMIT];
    public final int[] count = new int[NAMES.length];

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (level == null || level.length != LIMIT) level = new byte[LIMIT];
        if (inA == null || inA.length != LIMIT) inA = new short[LIMIT];
        if (inB == null || inB.length != LIMIT) inB = new short[LIMIT];
        if (fuelBuf == null || fuelBuf.length != LIMIT) fuelBuf = new short[LIMIT];
        if (outBuf == null || outBuf.length != LIMIT) outBuf = new short[LIMIT];
        if (noFuel == null || noFuel.length != LIMIT) noFuel = new boolean[LIMIT];
        if (paidCost == null || paidCost.length != LIMIT) paidCost = new short[LIMIT];
        if (bioFuel == null || bioFuel.length != LIMIT) bioFuel = new short[LIMIT];
        for (int i = 0; i < size; i++) {
            if (level[i] <= 0) level[i] = 1;
        }
    }

    public int at(int wx, int wy) {
        for (int i = 0; i < size; i++) if (x[i] == wx && y[i] == wy) return i;
        return -1;
    }

    /** Yapının kurulurken ödenen mermer (ve aynı miktarda bazalt) bedeli. */
    public int paidCost(Game g, int i) {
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
        int total = paidCost(g, i) * 2 + BUILD_WORK_TICKS;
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

    public static boolean works(int t) { return t == FOUNDRY || t == CUTTER || t == STILL || t == FARM; }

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
            default -> RESOURCE_NONE;
        };
    }

    public static int inputACount(int t, byte prod) {
        return switch (t) {
            case FOUNDRY -> prod == ITEM_REFINED_COPPER ? 4 : 2;
            case CUTTER, STILL -> 4;
            default -> 0;
        };
    }

    public static byte inputB(int t, byte prod) {
        if (t != FOUNDRY) return RESOURCE_NONE;
        return switch (prod) {
            case ITEM_BRONZE -> RESOURCE_TIN;
            case ITEM_STEEL -> RESOURCE_COAL;
            case ITEM_ANCIENT_ALLOY -> RESOURCE_RAMTIN;
            default -> RESOURCE_NONE;
        };
    }

    public static int inputBCount(int t, byte prod) {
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
        if (t == FARM) {
            int base = (g != null && g.demand.hasBlessing(Blessings.BOUNTIFUL_SPORES)) ? 12 : 6;
            return (g != null && g.demand.lord == DivineDemand.LORD_MORYA) ? (base * 3 / 2) : base;
        }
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
        if (t == FARM) {
            int base = demandLevel >= 4 ? 12 : 6;
            return lord == DivineDemand.LORD_MORYA ? (base * 3 / 2) : base;
        }
        if (t == CUTTER && lord == DivineDemand.LORD_TASATA) return 3;
        if (t == STILL && lord == DivineDemand.LORD_MORYA) return 3;
        return works(t) ? 2 : 0;
    }

    public int monumentScore() {
        int total = count[SHRINE]; // Tapınaklar 2 anıt puanı sayılır
        for (int c : count) total += c;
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
        if (type == FARM) return t("site.hasatMiktari", output);

        String inputs = inputACount(type, product) + " " + getResourceDisplayName(inputA(type, product));
        int secondInput = inputBCount(type, product);
        if (secondInput > 0) inputs += " + " + secondInput + " " + getResourceDisplayName(inputB(type, product));
        int fuel = fuelCost(type, product);
        if (fuel > 0) inputs += " + " + t("site.yakitMiktari", fuel);
        return inputs + " → " + output;
    }

    public static int upgradeMarbleCost(byte currentLevel) {
        return currentLevel == 1 ? 25 : 50;
    }

    public static int upgradeBasaltCost(byte currentLevel) {
        return currentLevel == 1 ? 25 : 50;
    }

    public boolean upgrade(Game g, int siteIdx) {
        if (siteIdx < 0 || siteIdx >= size || !built[siteIdx] || type[siteIdx] != FOUNDRY) return false;
        byte cur = level[siteIdx];
        if (cur >= FOUNDRY_MAX_LEVEL) return false;
        int marbleCost = upgradeMarbleCost(cur);
        int basaltCost = upgradeBasaltCost(cur);
        if (!g.store.consumeResourcesAcrossAll(RESOURCE_MARBLE, marbleCost, RESOURCE_BASALT, basaltCost)) {
            return false;
        }
        level[siteIdx] = (byte) (cur + 1);
        g.emit(WorldEvents.EVT_SPEND, x[siteIdx] + 0.5f, y[siteIdx] + 0.5f, RESOURCE_MARBLE, marbleCost, 0);
        g.emit(WorldEvents.EVT_SPEND, x[siteIdx] + 0.5f, y[siteIdx] + 0.5f, RESOURCE_BASALT, basaltCost, 0);
        return true;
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
        } else {
            return false;
        }
        byte oldProd = product[siteIdx];
        if (oldProd == newProd) return true;
        int wx = x[siteIdx], wy = y[siteIdx];
        byte oldA = inputA(t, oldProd);
        byte oldB = inputB(t, oldProd);
        int returned = (oldA == RESOURCE_NONE ? 0 : inA[siteIdx])
                + (oldB == RESOURCE_NONE ? 0 : inB[siteIdx])
                + (oldProd == RESOURCE_NONE ? 0 : outBuf[siteIdx]);
        if (!g.canStoreReturnedItems(returned, g.store.getTotalRemainingSpaceAcrossAll(), wx, wy)) return false;
        if (inA[siteIdx] > 0 && oldA != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldA, inA[siteIdx]);
        if (inB[siteIdx] > 0 && oldB != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldB, inB[siteIdx]);
        if (outBuf[siteIdx] > 0 && oldProd != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldProd, outBuf[siteIdx]);
        inA[siteIdx] = 0;
        inB[siteIdx] = 0;
        outBuf[siteIdx] = 0;
        product[siteIdx] = newProd;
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

    public boolean valid(Game g, int t, int wx, int wy) {
        return t >= 0 && t < NAMES.length && size < LIMIT && (t < FOUNDRY || g.demand.level() >= 1)
            && !(Math.abs(wx-32) <= 1 && wy >= 29 && wy <= 32)
            && g.world.getTerrainAt(wx, wy) != TERRAIN_VOID
            && !g.world.hasFlagAt(wx, wy, FLAG_HAS_BUILDING) && !g.world.hasFlagAt(wx, wy, FLAG_CAVE_ENTRANCE)
            && !g.world.hasFlagAt(wx, wy, FLAG_ANCIENT_RUIN) && !g.world.hasFlagAt(wx, wy, FLAG_FAUNA_LAIR)
            && !g.fauna.isBuildingBlockedByLair(wx, wy)
            && g.world.getSurfaceResourceTypeAt(wx, wy) == RESOURCE_NONE
            && (t != FARM || fertile(g.world, wx, wy));
    }

    /**
     * Haritaya yapıyı önce şantiye/iskele (built = false) olarak yerleştirir.
     * Malzemeler uzaktan silinmez; Yugg'lar depodan mermer ve bazalt taşıyarak fiziksel olarak inşa eder.
     */
    public boolean build(Game g, int t, int wx, int wy) {
        int cost = valid(g, t, wx, wy) ? g.siteBuildCost(t) : -1;
        if (cost < 0 || !g.canAffordBlueprint(cost, cost)) return false;
        g.world.getChunk(wx >> 6, wy >> 6).setBuildingEntity(wx & 63, wy & 63, 3000 + size);
        type[size] = t;
        x[size] = wx;
        y[size] = wy;
        slag[size] = 0;
        paused[size] = false;
        built[size] = false;
        marbleNeed[size] = (short) cost;
        basaltNeed[size] = (short) cost;
        paidCost[size] = (short) cost;
        bioFuel[size] = 0;
        workNeed[size] = BUILD_WORK_TICKS;
        product[size] = switch (t) {
            case FOUNDRY -> ITEM_REFINED_COPPER;
            case CUTTER -> ITEM_BASALT_BLOCK;
            case FARM -> RESOURCE_WILD_MUSHROOM;
            case STILL -> ITEM_MUSHROOM_LIQUOR;
            default -> RESOURCE_NONE;
        };
        level[size] = 1;
        inA[size] = 0;
        inB[size] = 0;
        fuelBuf[size] = 0;
        outBuf[size] = 0;
        noFuel[size] = false;
        size++;
        return true;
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
     */
    public boolean demolish(Game g, int siteIdx) {
        if (siteIdx < 0 || siteIdx >= size) return false;
        int wx = x[siteIdx], wy = y[siteIdx], t = type[siteIdx];
        boolean wasBuilt = built[siteIdx];
        int cost = paidCost(g, siteIdx);
        int refundMarble = wasBuilt ? demolishRefund(g, siteIdx) : Math.max(0, cost - marbleNeed[siteIdx]);
        int refundBasalt = wasBuilt ? demolishRefund(g, siteIdx) : Math.max(0, cost - basaltNeed[siteIdx]);
        byte oldProd = product[siteIdx];
        byte oldA = inputA(t, oldProd);
        byte oldB = inputB(t, oldProd);
        int bufA = inA[siteIdx];
        int bufB = inB[siteIdx];
        int bufBio = Math.min(bioFuel[siteIdx], fuelBuf[siteIdx]);
        int bufCoal = fuelBuf[siteIdx] - bufBio;
        int bufOut = outBuf[siteIdx];
        int returned = refundMarble + refundBasalt + bufCoal + bufBio;
        if (oldA != RESOURCE_NONE) returned += bufA;
        if (oldB != RESOURCE_NONE) returned += bufB;
        if (oldProd != RESOURCE_NONE) returned += bufOut;
        if (!g.canStoreReturnedItems(returned, g.store.getTotalRemainingSpaceAcrossAll(), wx, wy)) return false;

        Chunk c = g.world.getChunk(wx >> 6, wy >> 6);
        if (c != null) c.setBuildingEntity(wx & 63, wy & 63, NO_ENTITY);
        if (wasBuilt) count[t]--;
        int last = --size;
        if (siteIdx < last) {
            x[siteIdx] = x[last];
            y[siteIdx] = y[last];
            type[siteIdx] = type[last];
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
            Chunk moved = g.world.getChunk(x[siteIdx] >> 6, y[siteIdx] >> 6);
            if (moved != null) moved.setBuildingEntity(x[siteIdx] & 63, y[siteIdx] & 63, 3000 + siteIdx);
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

        if (bufA > 0 && oldA != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldA, bufA);
        if (bufB > 0 && oldB != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldB, bufB);
        if (bufCoal > 0) g.store.depositNearest(wx, wy, RESOURCE_COAL, bufCoal);
        if (bufBio > 0) g.store.depositNearest(wx, wy, ITEM_FUEL, bufBio);
        if (bufOut > 0 && oldProd != RESOURCE_NONE) g.store.depositNearest(wx, wy, oldProd, bufOut);
        if (refundMarble > 0) {
            g.store.depositNearest(wx, wy, RESOURCE_MARBLE, refundMarble);
            g.emit(WorldEvents.EVT_DELIVERY, wx + 0.5f, wy + 0.5f, RESOURCE_MARBLE, refundMarble, 0);
        }
        if (refundBasalt > 0) {
            g.store.depositNearest(wx, wy, RESOURCE_BASALT, refundBasalt);
            g.emit(WorldEvents.EVT_DELIVERY, wx + 0.5f, wy + 0.5f, RESOURCE_BASALT, refundBasalt, 0);
        }
        g.people.onSiteDemolished(siteIdx, last);
        return true;
    }
}

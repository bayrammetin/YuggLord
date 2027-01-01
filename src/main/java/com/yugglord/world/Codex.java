package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import static com.yugglord.world.TileConstants.*;

import com.yugglord.core.Lang;
import java.util.ArrayList;
import java.util.List;

/**
 * Ansiklopedinin içeriği. Sayılar, tarifler ve sunular elle yazılmaz; oyunun kendi tablolarından okunur,
 * böylece denge değişince ansiklopedi de değişir. Çizimi preview.CodexScreen yapar.
 */
public final class Codex {
    private Codex() {}

    public static final int BASICS = 0, LORDS = 1, SITES = 2, GOODS = 3, ANIMALS = 4, WAR = 5;
    public static final String[] CATEGORIES = Lang.list("codex.temeller", "codex.lordlar", "codex.yapilar", "codex.urunler", "codex.hayvanlar", "codex.savas");

    /** Simgenin hangi görsel dizisinden alınacağı. */
    public enum Art { ALTAR, YUGG, LORD, ITEM, SITE, STORE, MINE, ANIMAL, SOLDIER, BEAST, CROP, PATH, RAIL }
    public record Icon(Art art, int index) {}
    /** item RESOURCE_NONE değilse satırın başında ürünün simgesi durur. */
    public record Line(boolean header, String text, byte item) {}
    public record Entry(String title, Icon icon, List<Line> lines) {}

    private static final class Page {
        final List<Line> lines = new ArrayList<>();
        Page head(String s) { lines.add(new Line(true, s, RESOURCE_NONE)); return this; }
        Page text(String s) { if (!s.isEmpty()) lines.add(new Line(false, s, RESOURCE_NONE)); return this; }
        Page item(byte item, String s) { lines.add(new Line(false, s, item)); return this; }
    }

    public static List<Entry> entries(Game g, int category) {
        List<Entry> out = new ArrayList<>();
        switch (category) {
            case BASICS -> basics(g, out);
            case LORDS -> lords(g, out);
            case SITES -> sites(g, out);
            case GOODS -> goods(g, out);
            case ANIMALS -> animals(g, out);
            default -> war(g, out);
        }
        return out;
    }

    private static void add(List<Entry> out, String title, Art art, int index, Page page) {
        out.add(new Entry(title, new Icon(art, index), page.lines));
    }

    // --- Temeller ---

    private static void basics(Game g, List<Entry> out) {
        add(out, t("codex.amac"), Art.ALTAR, 0, new Page().text(t("codex.amacMetin", DivineDemand.ASCENSION)).text(t("codex.amacMetin2"))
                .head(t("menu.dunyaKodu")).text(t("codex.dunyaKoduMetin", WorldGrid.FAIR_START_RADIUS, WorldGrid.FAIR_START_MIN))
                .head(t("codex.kaybetme")).text(t("codex.kaybetmeMetin", Game.OBEDIENCE_COLLAPSE_THRESHOLD, Game.OBEDIENCE_COLLAPSE_TICKS / 20)));
        add(out, t("codex.sunu"), Art.ALTAR, 0, new Page().text(t("codex.sunuMetin")).text(t("codex.sunuMetin2"))
                .head(t("codex.sabir")).text(t("codex.sabirMetin", DivineDemand.WRATH_INTERVAL_TICKS / 20, DivineDemand.WRATH_PER_STRIKE, DivineDemand.MAX_WRATH)));
        add(out, t("codex.yugglar"), Art.YUGG, 0, new Page().text(t("codex.yugglarMetin")).text(t("codex.ihtiyaclar"))
                .head(t("codex.itaat")).text(t("codex.itaatMetin"))
                .head(t("codex.nufus")).text(t("codex.gocMetin", Growth.MIGRATION_OBEDIENCE, Growth.EAGER_OBEDIENCE)).text(t("codex.dogumMetin", Growth.BIRTH_OBEDIENCE)));
        add(out, t("codex.uretim"), Art.SITE, Sites.FOUNDRY, new Page()
                .head(t("codex.yerlestirme")).text(t("codex.yerlestirmeMetin", Plot.SIDE, Plot.BARN_SIDE))
                .text(t("codex.kapiOnu")).head(t("codex.uretim")).text(t("codex.uretimMetin")).text(t("codex.uretimMetin2")).text(t("codex.uretimMetin3")));
        add(out, t("codex.tasima"), Art.STORE, 1, new Page().text(t("codex.tasimaMetin")).text(t("codex.tasimaMetin2")).text(t("codex.tasimaMetin3")));
        add(out, t("map.patika"), Art.PATH, 0, new Page().text(t("codex.patikaMetin", Math.round((Roads.PATH_SPEED - 1) * 100))).text(t("codex.patikaMetin2")).text(t("codex.patikaMetin3"))
                .head(t("codex.kurulus")).text(t("codex.bastanAcik")).item(RESOURCE_BASALT, t("codex.kareBasina", amount(RESOURCE_BASALT, Roads.cost(Roads.PATH)[1]))).text(t("codex.yolSokme")));
        Page rail = new Page().text(t("codex.rayMetin")).text(t("codex.rayMetin2")).text(t("codex.rayMetin3", Wagons.LOAD)).text(t("codex.rayMetin4"))
                .head(t("codex.kurulus")).text(t("codex.sunudanSonra", Roads.RAIL_CYCLE));
        int[] tile = Roads.cost(Roads.RAIL);
        for (int k = 0; k < tile.length; k += 2) rail.item((byte) tile[k], t("codex.kareBasina", amount((byte) tile[k], tile[k + 1])));
        rail.text(t("codex.yolSokme"));
        for (int n = 0; n < Wagons.PER_MINE; n++) {
            rail.head(t("codex.vagon", n + 1));
            int[] price = Wagons.costOf(n);
            for (int k = 0; k < price.length; k += 2) rail.item((byte) price[k], amount((byte) price[k], price[k + 1]));
        }
        add(out, t("codex.rayVagon"), Art.RAIL, 0, rail.head(t("codex.patikaMiRayMi")).text(t("codex.patikaMiMetin")).text(t("codex.rayMiMetin")));
        add(out, t("codex.eglence"), Art.SITE, Sites.TAVERN, new Page().text(t("codex.eglenceMetin", Tavern.JOY_SECONDS / 60)).text(t("codex.eglenceMetin2", Tavern.OBEDIENCE, Tavern.SPEED_PERCENT)).text(t("codex.eglenceMetin3"))
                .head(t("codex.solen")).item(RESOURCE_WILD_MUSHROOM, amount(RESOURCE_WILD_MUSHROOM, Tavern.FESTIVAL_FOOD)).item(ITEM_MUSHROOM_LIQUOR, amount(ITEM_MUSHROOM_LIQUOR, Tavern.FESTIVAL_LIQUOR)).text(t("codex.solenMetin", Tavern.FESTIVAL_REST_TICKS / 1200)));
        add(out, t("codex.ticaret"), Art.SITE, Sites.MARKET, new Page().text(t("codex.ticaretMetin", Trade.AWAY_TICKS / 20, Trade.STAY_TICKS / 20)).text(t("codex.ticaretMetin2", Trade.OFFERS)).text(t("codex.ticaretMetin3")));
        Page cards = new Page().text(t("codex.lutufMetin"));
        for (byte id = 0; id < Blessings.COUNT; id++) cards.head(Blessings.NAME[id]).text(Blessings.DESC1[id]).text(Blessings.DESC2[id]);
        add(out, t("codex.lutuflar"), Art.ALTAR, 0, cards);
        add(out, t("codex.kesif"), Art.MINE, 1, new Page().text(t("codex.kesifMetin"))
                .head(t("codex.harabe")).text(t("codex.harabeMetin"))
                .head(t("codex.damar")).text(t("codex.damarMetin"))
                .head(t("codex.yuva")).text(t("codex.yuvaMetin", Fauna.LAIR_PACIFY_MUSHROOM_COST, Fauna.LAIR_CLEAR_MEAT_REWARD)));
        add(out, t("codex.zorluk"), Art.ALTAR, 0, new Page()
                .head(Game.DIFFICULTIES[Game.PEACEFUL]).text(t("codex.bariscilMetin"))
                .head(Game.DIFFICULTIES[Game.NORMAL]).text(t("codex.normalMetin", Siege.ARMY_CYCLE, Army.READY_SIZE, Siege.NORMAL_WARNING / 20))
                .head(Game.DIFFICULTIES[Game.HARD]).text(t("codex.zorMetin", Game.HARD_QUOTA_PERCENT - 100)));
    }

    // --- Lordlar ---

    private static final String[] LORD_TEXT = Lang.list("codex.korhanMetin", "codex.tasataMetin", "codex.moryaMetin");

    /** Lordun n. sunusu (0'dan başlar); oyuncunun zorluğundaki miktarlarla. */
    public static DivineDemand offering(int lord, int n, byte difficulty) {
        CentralAltar altar = new CentralAltar();
        for (int k = 0; k < n; k++) altar.completeCurrentCycle();
        return new DivineDemand(lord, altar, difficulty == Game.HARD ? Game.HARD_QUOTA_PERCENT : 100);
    }

    private static void lords(Game g, List<Entry> out) {
        for (int lord = 0; lord < DivineDemand.NAMES.length; lord++) {
            Page p = new Page().text(DivineDemand.TITLES[lord] + " • " + DivineDemand.SHORT_TRAITS[lord]).text(LORD_TEXT[lord])
                    .head(t("codex.lordBonusu")).text(DivineDemand.BONUSES[lord] + ".");
            if (g.demand.lord == lord) p.text(t("codex.simdikiBonus", g.demand.bonusLabel()));
            for (int n = 0; n < DivineDemand.ASCENSION; n++) {
                DivineDemand d = offering(lord, n, g.difficulty);
                p.head(t("codex.sunuNo", n + 1));
                for (byte k = 1; k <= LAST_ITEM; k++) if (d.quota[k] > 0) p.item(k, d.quota[k] + " " + getResourceDisplayName(k));
                if (d.structureQuota > 0) p.text(t("codex.yapiSarti", d.structureQuota));
                if (d.sacrifices > 0) p.text(t("codex.kurbanSarti", d.sacrifices));
            }
            add(out, DivineDemand.NAMES[lord], Art.LORD, lord, p);
        }
    }

    // --- Yapılar ---

    /** Sites türleriyle aynı sırada; mantar bağı artık kurulmaz. */
    private static final String[] SITE_TEXT = Lang.list("codex.konutMetin", "codex.tapinakMetin", "codex.dokumhaneMetin", "codex.tasAtolyesiMetin",
            "codex.atikMetin", "", "codex.imbikMetin", "codex.atolyeMetin", "codex.dokumaMetin", "codex.ahirMetin",
            "codex.silahhaneMetin", "codex.zirhhaneMetin", "codex.kislaMetin", "codex.surMetin", "codex.kuleMetin", "codex.senlikEviMetin", "codex.pazarMetin");

    private static String amount(byte item, int n) { return n + " " + getResourceDisplayName(item); }

    /** "2 Demir + 2 Kömür + 1 yakıt → 2 Çelik" */
    static String recipe(Game g, byte item) {
        int t = Sites.producerOf(item);
        StringBuilder s = new StringBuilder(amount(Sites.inputA(t, item), Sites.inputACount(t, item)));
        if (Sites.inputBCount(t, item) > 0) s.append(" + ").append(amount(Sites.inputB(t, item), Sites.inputBCount(t, item)));
        if (Sites.fuelCost(t, item) > 0) s.append(" + ").append(t("codex.yakit", Sites.fuelCost(t, item)));
        s.append(" → ").append(amount(item, Sites.outputCount(t, item, g)));
        if (item == ITEM_FIBER) s.append(" + ").append(amount(ITEM_PULP, Sites.PULP_PER_CRAFT));
        return s.toString();
    }

    private static void sites(Game g, List<Entry> out) {
        for (int s = 0; s < Sites.NAMES.length; s++) {
            if (s == Sites.FARM) continue;
            Page p = new Page().text(SITE_TEXT[s]).head(t("codex.kurulus"));
            int cost = g.siteBuildCost(s), cycle = Sites.requiredCycle(s);
            p.text(s == Sites.WALL ? t("codex.surBedeli", cost) : t("codex.bedel", cost));
            p.text(cycle == 0 ? t("codex.bastanAcik") : t("codex.sunudanSonra", cycle));
            boolean titled = false;
            for (byte item : Sites.CRAFTED) if (Sites.producerOf(item) == s) {
                if (!titled) p.head(t("codex.tarifler"));
                titled = true;
                int level = Sites.requiredLevel(s, item);
                p.item(item, recipe(g, item) + (level > 1 ? "  (" + t("codex.seviye", level) + ")" : ""));
            }
            for (byte level = 1; level < Sites.FOUNDRY_MAX_LEVEL; level++) {
                int[] price = Sites.upgradeItems(s, level);
                if (price.length == 0) break;
                p.head(t("codex.yukseltme", level + 1));
                for (int k = 0; k < price.length; k += 2) p.item((byte) price[k], amount((byte) price[k], price[k + 1]));
            }
            add(out, Sites.NAMES[s], Art.SITE, s, p);
        }
        Page garden = new Page().text(t("codex.bahceMetin", Gardens.MIN_SIDE, Gardens.MAX_SIDE)).head(t("codex.tarifler"));
        for (int k = 0; k < Gardens.CROPS.length; k++) {
            byte crop = Gardens.CROPS[k];
            garden.item(crop, t("codex.ekin", getResourceDisplayName(crop), Gardens.yieldOf(crop, g), Gardens.growTicks(crop) / 20));
        }
        add(out, t("codex.bahce"), Art.CROP, 0, garden);
        add(out, t("codex.depo"), Art.STORE, 1, new Page().text(t("codex.depoMetin")).head(t("codex.kurulus")).text(t("codex.bedel", g.storageBuildCost()))
                .text(t("codex.depoKapasite", STORAGE_CAPACITY_LVL1, STORAGE_CAPACITY_LVL2, STORAGE_CAPACITY_LVL3)));
        Page mine = new Page().text(t("codex.madenMetin")).text(t("codex.madenKiris")).head(t("codex.kurulus")).text(t("codex.bedel", g.mineBuildCost())).head(t("codex.cevherler"));
        for (byte k = 1; k <= LAST_ITEM; k++) if (oreLevel(k) > 0) mine.item(k, getResourceDisplayName(k) + "  (" + t("codex.seviye", oreLevel(k)) + ")");
        add(out, t("codex.maden"), Art.MINE, 1, mine);
    }

    // --- Ürünler ---

    /** Cevherin çıktığı ilk maden seviyesi; cevher değilse 0. */
    static int oreLevel(byte item) {
        for (byte level = MINE_MIN_LEVEL; level <= MINE_MAX_LEVEL; level++) if (MineManager.isResourceUnlockedAtLevel(level, item)) return level;
        return 0;
    }

    /** Tariflerden anlaşılmayan kullanım; ürün numarasıyla aynı sırada. */
    private static final String[] ITEM_TEXT = Lang.list("", "codex.yapiTasi", "", "codex.yapiTasi", "codex.mantarMetin", "", "", "codex.ozutMetin", "codex.likorMetin", "codex.curufMetin",
            "codex.komurMetin", "", "", "", "", "codex.merhemMetin", "codex.biyoyakitMetin", "codex.etMetin", "", "", "", "codex.aletMetin", "codex.kosumMetin", "codex.kirisMetin",
            "", "", "", "codex.sakinMetin", "", "codex.posaMetin", "", "", "", "codex.avTakimiMetin", "", "codex.cidaMetin", "", "");

    private static void goods(Game g, List<Entry> out) {
        DivineDemand[][] offerings = new DivineDemand[DivineDemand.NAMES.length][DivineDemand.ASCENSION];
        for (int lord = 0; lord < offerings.length; lord++) for (int n = 0; n < DivineDemand.ASCENSION; n++) offerings[lord][n] = offering(lord, n, g.difficulty);
        for (byte item = 1; item <= LAST_ITEM; item++) {
            Page p = new Page().text(ITEM_TEXT[item]).head(t("codex.nasilEldeEdilir"));
            source(g, p, item);
            Page uses = new Page();
            uses(uses, item);
            for (int lord = 0; lord < offerings.length; lord++) {
                StringBuilder turns = new StringBuilder();
                for (int n = 0; n < DivineDemand.ASCENSION; n++) if (offerings[lord][n].quota[item] > 0) turns.append(turns.isEmpty() ? "" : ", ").append(n + 1);
                if (!turns.isEmpty()) uses.text("• " + t("codex.sunudaIster", DivineDemand.NAMES[lord], turns));
            }
            if (!uses.lines.isEmpty()) {
                p.head(t("codex.neredeKullanilir"));
                p.lines.addAll(uses.lines);
            }
            add(out, getResourceDisplayName(item), Art.ITEM, item, p);
        }
    }

    private static void source(Game g, Page p, byte item) {
        int producer = Sites.producerOf(item);
        if (producer >= 0) p.text(t("codex.yapida", Sites.NAMES[producer])).text(recipe(g, item));
        if (item <= RESOURCE_WILD_MUSHROOM) p.text(t("codex.yuzeyden"));
        if (oreLevel(item) > 0) p.text(t("codex.madenden", oreLevel(item)));
        if (Gardens.isCrop(item)) p.text(t("codex.bahceden"));
        switch (item) {
            case ITEM_SLAG -> p.text(t("codex.curufKaynak"));
            case ITEM_PULP -> p.text(t("codex.posaKaynak"));
            case ITEM_MEAT -> p.text(t("codex.etKaynak", Fauna.SLAUGHTER_MEAT));
            case ITEM_CHITIN -> p.text(t("codex.kitinKaynak", Fauna.SLAUGHTER_CHITIN));
            case ITEM_HIDE -> p.text(t("codex.postKaynak"));
            default -> { }
        }
        if (Trade.isTraded(item)) p.text(t("codex.pazardan"));
    }

    private static void uses(Page p, byte item) {
        for (byte made : Sites.CRAFTED) {
            int s = Sites.producerOf(made);
            if (Sites.inputA(s, made) == item || Sites.inputBCount(s, made) > 0 && Sites.inputB(s, made) == item)
                p.item(made, getResourceDisplayName(made) + " (" + Sites.NAMES[s] + ")");
        }
        for (int s = 0; s < Sites.NAMES.length; s++) {
            boolean wanted = false;
            for (byte level = 1; level < Sites.FOUNDRY_MAX_LEVEL; level++) {
                int[] price = Sites.upgradeItems(s, level);
                for (int k = 0; k < price.length; k += 2) wanted |= price[k] == item;
            }
            if (wanted) p.text("• " + t("codex.yapiYukseltmesi", Sites.NAMES[s]));
        }
        for (int k = Army.GUARD; k <= Army.THROWER; k++) if (Army.WEAPON[k] == item || Army.ARMOR[k] == item) p.text("• " + t("codex.askerDonanimi", Army.NAMES[k]));
    }

    // --- Hayvanlar ---

    private static void animals(Game g, List<Entry> out) {
        add(out, Fauna.speciesName(Fauna.SPECIES_BEETLE), Art.ANIMAL, Fauna.SPECIES_BEETLE, new Page().text(t("codex.bocekMetin")).head(t("codex.evcillestirme")).text(t("codex.evcilMetin"))
                .head(t("codex.kesim")).text(t("codex.kesimMetin", Fauna.SLAUGHTER_MEAT, Fauna.SLAUGHTER_CHITIN, Fauna.KEEP)));
        add(out, Fauna.speciesName(Fauna.SPECIES_LIZARD), Art.ANIMAL, Fauna.SPECIES_LIZARD, new Page().text(t("codex.kertenkeleMetin", Fauna.LIZARD_LOAD, Fauna.HARNESS_LOAD))
                .head(t("codex.evcillestirme")).text(t("codex.evcilMetin")));
        for (byte s = Fauna.SPECIES_BULL; s <= Fauna.SPECIES_BEAR; s++) {
            int meat = s == Fauna.SPECIES_BULL ? Fauna.BULL_MEAT : Fauna.BEAR_MEAT, hide = s == Fauna.SPECIES_BULL ? Fauna.BULL_HIDE : Fauna.BEAR_HIDE;
            add(out, Fauna.speciesName(s), Art.ANIMAL, s, new Page().text(t("codex.iriAvMetin")).item(ITEM_MEAT, amount(ITEM_MEAT, meat)).item(ITEM_HIDE, amount(ITEM_HIDE, hide))
                    .text(t("codex.iriAvDonus", Fauna.BEAST_RESPAWN / 1200)));
        }
    }

    // --- Savaş ---

    private static final String[] SOLDIER_TEXT = Lang.list("", "codex.muhafizMetin", "codex.cidaciMetin");
    private static final String[] BEAST_TEXT = Lang.list("codex.antalagonMetin", "codex.golemMetin", "codex.dentraMetin", "codex.filizMetin");

    private static void war(Game g, List<Entry> out) {
        add(out, t("codex.savasNasil"), Art.SITE, Sites.BARRACKS, new Page().text(t("codex.savasMetin")).text(t("codex.savasMetin2")).text(t("codex.savasMetin3"))
                .head(t("codex.sunakCani")).text(t("codex.sunakCaniMetin", Siege.ALTAR_HP)));
        for (int k = Army.GUARD; k <= Army.THROWER; k++)
            add(out, Army.NAMES[k], Art.SOLDIER, k - 1, new Page().text(SOLDIER_TEXT[k]).head(t("codex.donanim"))
                    .item(Army.WEAPON[k], getResourceDisplayName(Army.WEAPON[k])).item(Army.ARMOR[k], getResourceDisplayName(Army.ARMOR[k]))
                    .head(t("codex.ozellikler")).text(t("codex.canHasar", Army.maxHp(g, k), Army.damage(g, k)))
                    .text(t("codex.egitim", Army.TRAINING_TICKS[k] / 20)));
        for (int k = 0; k < Siege.NAMES.length; k++)
            add(out, Siege.NAMES[k], Art.BEAST, k, new Page().text(BEAST_TEXT[k]).head(t("codex.ozellikler")).text(t("codex.canHasar", Siege.MAX_HP[k], Siege.DAMAGE[k]))
                    .text(t("codex.canavarBuyur")));
    }
}

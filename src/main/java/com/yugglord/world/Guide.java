package com.yugglord.world;

import com.yugglord.core.Lang;
import static com.yugglord.core.Lang.t;
import static com.yugglord.world.TileConstants.*;

/** Başlangıç adımları ve ikinci sunudaki üretim engelleri. */
public final class Guide {
    public static final byte ASSIGN_WORKER = 0, ASSIGN_HAULER = 1, FIRST_OFFERING = 2, PICK_BLESSING = 3, FIRST_PRODUCTION = 4, DONE = 5;
    public static final int HINT_DELAY_TICKS = 100;

    public static final String[] TITLES = Lang.list(
        "guide.isciAta", "guide.sunagaTasiyiciVer", "guide.ilkSunuyuBitir", "guide.birLutufSec", "guide.ilkUrunuTeslimEt"
    );

    public enum Issue {
        WORKSHOP, BUILD_MATERIALS, CRAFTER, HAULER, STORAGE, INPUT, SLAG, FUEL, RESUME, RECIPE, MONUMENT, SACRIFICE, FREE_WORKER
    }

    /** Hedef, soruna göre yapı türü, ürün veya meslek. Yapı paneli açılacaksa harita konumu kullanılır. */
    public record Hint(Issue issue, int target, int x, int y) {
        private Hint(Issue issue, int target) {
            this(issue, target, 0, 0);
        }

        private Hint(Issue issue) {
            this(issue, 0);
        }

        public String text() {
            return switch (issue) {
                case WORKSHOP -> t("guide.atolyeyiKur", Sites.NAMES[target]);
                case BUILD_MATERIALS -> t("guide.mermerVeyaBazaltYetmiyor");
                case CRAFTER -> t("guide.uretimIscisiAta");
                case HAULER -> t("guide.tasiyiciAta");
                case STORAGE -> t("guide.depoDolu");
                case INPUT -> t("guide.girdiEksik", getResourceDisplayName((byte) target));
                case SLAG -> t("guide.curufUretimiDurdurdu");
                case FUEL -> t("guide.yakitEksik");
                case RESUME -> t("guide.atolyeyiBaslat");
                case RECIPE -> t("guide.urunuSec", getResourceDisplayName((byte) target));
                case MONUMENT -> t("guide.anitPuaniEksik");
                case SACRIFICE -> t("guide.kurbanGerekli");
                case FREE_WORKER -> t("guide.birIscininGoreviniKaldir");
            };
        }
    }

    /** Engel bir süre aynı kalınca görünür. Duraklatma ve yükleme bekleme süresini ilerletmez. */
    public static final class Hints {
        private Hint pending;
        private long since;

        public Hint update(Game g) {
            Hint next = contextualHint(g);
            if (!java.util.Objects.equals(next, pending)) {
                pending = next;
                since = g.time;
            }
            return pending != null && g.time - since >= HINT_DELAY_TICKS ? pending : null;
        }

        public void reset() {
            pending = null;
            since = 0;
        }
    }

    private Guide() {}

    public static boolean active(Game g) {
        return g.guideStep < DONE;
    }

    public static String text(Game g, String workersKey, Hint hint) {
        return switch (g.guideStep) {
            case ASSIGN_WORKER -> t("guide.alttakiIscilerDugmesineBas", workersKey);
            case ASSIGN_HAULER -> t("guide.iscilerPanelindeSunakTasiyicisi");
            case FIRST_OFFERING -> needsFirstHauler(g) ? t("guide.tasiyiciAta") : t("guide.tasiyiciSagdakiPaneldeYazan");
            case PICK_BLESSING -> t("guide.ucKarttanBiriniSec");
            case FIRST_PRODUCTION -> hint != null ? hint.text() : productionProgress(g);
            default -> "";
        };
    }

    public static boolean needsFirstHauler(Game g) {
        return (g.guideStep == ASSIGN_HAULER || g.guideStep == FIRST_OFFERING)
                && g.people.getJobCount(JOB_HAUL_TO_ALTAR) == 0;
    }

    public static int recommendedSite(int lord) {
        return switch (lord) {
            case DivineDemand.LORD_KORHAN -> Sites.FOUNDRY;
            case DivineDemand.LORD_TASATA -> Sites.CUTTER;
            default -> Sites.STILL;
        };
    }

    public static byte requiredProduct(int lord) {
        return switch (lord) {
            case DivineDemand.LORD_KORHAN -> ITEM_REFINED_COPPER;
            case DivineDemand.LORD_TASATA -> ITEM_BASALT_BLOCK;
            default -> ITEM_MUSHROOM_LIQUOR;
        };
    }

    public static void skip(Game g) {
        g.guideStep = DONE;
        g.guideHintsEnabled = false;
    }

    static void restore(Game g) {
        if (g.guideStep < 0 || g.guideStep > DONE) {
            skip(g);
        } else if (!g.guideHintsEnabled && active(g)) {
            // Rehber kaydedilmeden önce açılmış ve ilerlemiş bir kolonide öğreticiyi başlatma.
            if (g.guideStep == ASSIGN_WORKER && g.demand.level() > 0) skip(g);
            else g.guideHintsEnabled = true;
        }
        advance(g);
    }

    public static boolean advance(Game g) {
        byte before = g.guideStep;
        while (g.guideStep < DONE && done(g, g.guideStep)) g.guideStep++;
        return g.guideStep != before;
    }

    private static boolean done(Game g, byte step) {
        return switch (step) {
            case ASSIGN_WORKER -> g.people.getJobCount(JOB_IDLE) < g.people.getYuggCount() || g.demand.level() > 0;
            case ASSIGN_HAULER -> g.people.getJobCount(JOB_HAUL_TO_ALTAR) > 0 || g.demand.level() > 0;
            case FIRST_OFFERING -> g.demand.level() > 0;
            case PICK_BLESSING -> !g.demand.hasPendingBlessingChoice();
            default -> g.demand.level() >= 2 || g.world.getCentralAltar().getCurrentOfferedAmount(requiredProduct(g.demand.lord)) > 0;
        };
    }

    private static String productionProgress(Game g) {
        int type = recommendedSite(g.demand.lord);
        if (g.sites.count[type] == 0) {
            for (int i = 0; i < g.sites.size; i++) {
                if (g.sites.type[i] == type && !g.sites.built[i]) {
                    return t("guide.santiyeIlerlemesi", Sites.NAMES[type], g.sites.buildProgressPercent(g, i));
                }
            }
        }
        return t("guide.uretimVeTeslimatSuruyor", getResourceDisplayName(requiredProduct(g.demand.lord)));
    }

    public static Hint openingHint(Game g) {
        return g.guideStep == FIRST_PRODUCTION && g.demand.level() == 1 ? productionHint(g) : null;
    }

    public static Hint contextualHint(Game g) {
        if (g.gameOver || active(g) || !g.guideHintsEnabled || g.demand.level() != 1
                || g.demand.hasPendingBlessingChoice()) return null;
        byte product = requiredProduct(g.demand.lord);
        if (g.demand.remaining(product) > 0) return productionHint(g);

        if (g.demand.structuresRemaining() > 0) {
            for (int i = 0; i < g.sites.size; i++) {
                if (!g.sites.built[i]) return constructionHint(g, i);
            }
            return buildHint(g, Sites.SHRINE, Issue.MONUMENT);
        }
        if (g.demand.sacrificesLeft() > 0) {
            return new Hint(g.people.sacrificeCandidate() < 0 ? Issue.FREE_WORKER : Issue.SACRIFICE);
        }

        for (byte item = 1; item < MAX_ITEM_TYPES; item++) {
            if (g.demand.remaining(item) == 0 || inTransitToAltar(g, item)) continue;
            if (g.store.getTotalStoredAcrossAll(item) > 0) return haulerHint(g);
            if (!incomingMaterial(g, item)) return new Hint(Issue.INPUT, item);
        }
        return null;
    }

    private static Hint productionHint(Game g) {
        int type = recommendedSite(g.demand.lord);
        byte product = requiredProduct(g.demand.lord);
        boolean storageFull = g.store.getRemainingSpaceFor(product) == 0;
        if (inTransitToAltar(g, product)) return null;
        if (g.store.getTotalStoredAcrossAll(product) > 0) return haulerHint(g);
        if (g.people.carryingToStorage(product)) return storageFull ? new Hint(Issue.STORAGE) : null;

        Sites sites = g.sites;
        Hint activeBlock = null, inactiveBlock = null;
        int blueprint = -1;
        boolean slagBlocked = false;
        int slagLimit = Sites.slagLimit(g);
        for (int i = 0; i < sites.size; i++) {
            if (sites.type[i] != type) continue;
            if (!sites.built[i]) {
                blueprint = i;
                continue;
            }
            if (sites.product[i] != product || sites.paused[i]) {
                if (inactiveBlock == null) {
                    Issue issue = sites.product[i] != product ? Issue.RECIPE : Issue.RESUME;
                    inactiveBlock = new Hint(issue, product, sites.x[i], sites.y[i]);
                }
                continue;
            }
            if (sites.slag[i] >= slagLimit) {
                slagBlocked = true;
                continue;
            }

            Hint block = workshopHint(g, i, type, product, storageFull);
            if (block == null) return null;
            if (activeBlock == null || block.issue() == Issue.CRAFTER) activeBlock = block;
        }
        if (activeBlock != null) return activeBlock;
        if (inactiveBlock != null) return inactiveBlock;
        if (slagBlocked) {
            if (sites.count[Sites.DUMP] > 0) {
                return g.people.getJobCount(JOB_CRAFTER) == 0 && g.people.getJobCount(JOB_IDLE) == 0
                        ? new Hint(Issue.FREE_WORKER) : null;
            }
            for (int i = 0; i < sites.size; i++) {
                if (sites.type[i] == Sites.DUMP) return constructionHint(g, i);
            }
            return buildHint(g, Sites.DUMP, Issue.SLAG);
        }
        return blueprint >= 0 ? constructionHint(g, blueprint) : buildHint(g, type, Issue.WORKSHOP);
    }

    private static Hint workshopHint(Game g, int site, int type, byte product, boolean storageFull) {
        if (g.people.getJobCount(JOB_CRAFTER) == 0) return workerHint(g, Issue.CRAFTER, JOB_CRAFTER);
        if (g.sites.outBuf[site] > 0) return storageFull ? new Hint(Issue.STORAGE) : null;
        byte input = Sites.inputA(type, product);
        int availableInput = g.sites.inA[site] + g.store.getTotalStoredAcrossAll(input) + g.people.cargoForWorkshop(site, input);
        if (availableInput < Sites.inputACount(type, product) && !incomingMaterial(g, input)) {
            return new Hint(Issue.INPUT, input);
        }
        int fuel = g.sites.fuelBuf[site] + g.people.cargoForWorkshop(site, RESOURCE_COAL) + g.people.cargoForWorkshop(site, ITEM_FUEL);
        if (fuel < Sites.fuelCost(type, product) && !g.store.hasAnyFuelAcrossAll()
                && !g.people.carryingToStorage(RESOURCE_COAL) && !g.people.carryingToStorage(ITEM_FUEL)) {
            return new Hint(Issue.FUEL, 0, g.sites.x[site], g.sites.y[site]);
        }
        return null;
    }

    private static Hint constructionHint(Game g, int site) {
        if (missingConstructionMaterial(g, RESOURCE_MARBLE, g.sites.marbleNeed[site])
                || missingConstructionMaterial(g, RESOURCE_BASALT, g.sites.basaltNeed[site])) {
            return new Hint(Issue.BUILD_MATERIALS);
        }
        if (g.people.getJobCount(JOB_IDLE) == 0 && g.people.getJobCount(JOB_CRAFTER) == 0
                && g.people.getJobCount(JOB_HUNTER) == 0) return new Hint(Issue.FREE_WORKER);
        return null;
    }

    private static boolean missingConstructionMaterial(Game g, byte item, int need) {
        return need > g.store.getTotalStoredAcrossAll(item) + g.people.carriedForBlueprints(item)
                && !incomingMaterial(g, item);
    }

    private static boolean incomingMaterial(Game g, byte item) {
        if (g.people.carryingToStorage(item) || g.people.gathering(item)) return true;
        for (int i = 0; i < g.gardens.size; i++) {
            if (g.gardens.crop[i] == item && g.people.getFarmerCount(i) > 0) return true;
        }
        return false;
    }

    private static Hint buildHint(Game g, int type, Issue issue) {
        int cost = g.siteBuildCost(type);
        return g.canAffordBlueprint(cost, cost) ? new Hint(issue, type) : new Hint(Issue.BUILD_MATERIALS);
    }

    private static Hint haulerHint(Game g) {
        return g.people.getJobCount(JOB_HAUL_TO_ALTAR) == 0 ? workerHint(g, Issue.HAULER, JOB_HAUL_TO_ALTAR) : null;
    }

    private static Hint workerHint(Game g, Issue issue, byte role) {
        return g.people.getJobCount(JOB_IDLE) == 0 ? new Hint(Issue.FREE_WORKER) : new Hint(issue, role);
    }

    private static boolean inTransitToAltar(Game g, byte product) {
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            if (g.people.getJobRole(i) == JOB_HAUL_TO_ALTAR && g.people.getCarriedItemType(i) == product
                    && g.people.getCarriedItemAmount(i) > 0) return true;
        }
        return false;
    }
}

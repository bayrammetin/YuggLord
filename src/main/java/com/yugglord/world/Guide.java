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
        WORKSHOP, BUILD_MATERIALS, CRAFTER, HAULER, STORAGE, INPUT, SECOND_GATHERER, SLAG, FUEL, RESUME, RECIPE,
        MONUMENT, SACRIFICE, FREE_WORKER
    }

    /** Hedef, soruna göre yapı türü, ürün veya meslek. Yapı paneli açılacaksa harita konumu kullanılır. */
    public record Hint(Issue issue, int target, int x, int y) {
        private Hint(Issue issue, int target) {
            this(issue, target, 0, 0);
        }

        private Hint(Issue issue) {
            this(issue, 0);
        }

        /** İşçiler panelindeki tek + hedefi. Kaynak ve meslek numaraları farklıdır. */
        public byte workerRole() {
            return switch (issue) {
                case INPUT, SECOND_GATHERER, BUILD_MATERIALS -> YuggColonyManager.gathererFor((byte) target);
                case CRAFTER, HAULER -> (byte) target;
                default -> JOB_IDLE;
            };
        }

        public String text() {
            return switch (issue) {
                case WORKSHOP -> t("guide.atolyeyiKur", Sites.NAMES[target], Plot.SIDE);
                case BUILD_MATERIALS -> t("guide.insaatEksigi", getResourceDisplayName((byte) target));
                case CRAFTER -> t("guide.uretimIscisiAta");
                case HAULER -> t("guide.tasiyiciAta");
                case STORAGE -> t("guide.depoDolu");
                case INPUT -> t("guide.girdiEksik", getResourceDisplayName((byte) target));
                case SECOND_GATHERER -> t("guide.ikinciToplayici");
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

    /** Zorunlu adımlar hemen, ek işçi ve ikinci sunu önerileri engel sürerse görünür. */
    public static final class Hints {
        private Hint pending;
        private long since;

        public Hint update(Game g) {
            boolean opening = active(g);
            Hint next = opening ? openingHint(g) : contextualHint(g);
            if (!java.util.Objects.equals(next, pending)) {
                pending = next;
                since = g.time;
            }
            if (opening && next != null && next.issue() != Issue.SECOND_GATHERER) return next;
            return g.time - since >= HINT_DELAY_TICKS ? pending : null;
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
        if (hint != null && g.guideStep != ASSIGN_WORKER) return hint.text();
        return switch (g.guideStep) {
            case ASSIGN_WORKER -> t("guide.ilkKaynak", workersKey, getResourceDisplayName(firstResource(g)));
            case ASSIGN_HAULER -> t("guide.tasiyiciAta");
            case FIRST_OFFERING -> {
                byte item = firstResource(g);
                if (needsFirstHauler(g)) yield t("guide.tasiyiciAta");
                if (waitingForStock(g, item)) yield t("guide.kaynakBekleniyor", getResourceDisplayName(item));
                yield t("guide.tasiyiciSagdakiPaneldeYazan");
            }
            case PICK_BLESSING -> t("guide.ucKarttanBiriniSec");
            case FIRST_PRODUCTION -> productionProgress(g);
            default -> "";
        };
    }

    private static boolean needsFirstHauler(Game g) {
        return (g.guideStep == ASSIGN_HAULER || g.guideStep == FIRST_OFFERING)
                && g.people.getJobCount(JOB_HAUL_TO_ALTAR) == 0;
    }

    private static byte firstResource(Game g) {
        for (byte item = 1; item < MAX_ITEM_TYPES; item++) {
            if (g.demand.quota[item] > 0) return item;
        }
        return RESOURCE_NONE;
    }

    private static boolean waitingForStock(Game g, byte item) {
        return g.demand.remaining(item) > 0 && g.store.getTotalStoredAcrossAll(item) == 0 && !inTransitToAltar(g, item);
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
            int cost = g.siteBuildCost(type);
            byte missing = g.missingBlueprintMaterial(cost, cost);
            if (missing != RESOURCE_NONE) return t("guide.insaatBekleniyor", getResourceDisplayName(missing));
        }
        return t("guide.uretimVeTeslimatSuruyor", getResourceDisplayName(requiredProduct(g.demand.lord)));
    }

    public static Hint openingHint(Game g) {
        if (g.gameOver) return null;
        if (g.demand.level() == 0) {
            if (g.guideStep == ASSIGN_WORKER) return new Hint(Issue.INPUT, firstResource(g));
            if (needsFirstHauler(g)) return haulerHint(g);
            if (g.guideStep == FIRST_OFFERING) {
                byte item = firstResource(g);
                if (waitingForStock(g, item)) return gatherHint(g, Issue.INPUT, item);
            }
        }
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
            return gatherHint(g, Issue.INPUT, item);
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
        int needed = Sites.inputACount(type, product) - g.sites.inA[site] - g.people.cargoForWorkshop(site, input);
        int stored = g.store.getTotalStoredAcrossAll(input);
        // Morya'nın ikinci sunusunda taşıyıcı ve imbik aynı mantar stokunu kullanır.
        if (g.guideStep == FIRST_PRODUCTION && input == RESOURCE_WILD_MUSHROOM && needed > 0
                && g.people.getJobCount(JOB_GATHER_MUSHROOM) == 1 && g.people.getJobCount(JOB_IDLE) > 0
                && g.people.unclaimed(g.demand, input) > stored && g.store.getRemainingSpaceFor(input) > 0
                && !gardenProduces(g, input)) return new Hint(Issue.SECOND_GATHERER, input);
        if (stored < needed) return gatherHint(g, Issue.INPUT, input);
        int fuel = g.sites.fuelBuf[site] + g.people.cargoForWorkshop(site, RESOURCE_COAL) + g.people.cargoForWorkshop(site, ITEM_FUEL);
        if (fuel < Sites.fuelCost(type, product) && !g.store.hasAnyFuelAcrossAll()
                && !g.people.carryingToStorage(RESOURCE_COAL) && !g.people.carryingToStorage(ITEM_FUEL)) {
            return new Hint(Issue.FUEL, 0, g.sites.x[site], g.sites.y[site]);
        }
        return null;
    }

    private static Hint constructionHint(Game g, int site) {
        if (missingConstructionMaterial(g, RESOURCE_MARBLE, g.sites.marbleNeed[site]))
            return gatherHint(g, Issue.BUILD_MATERIALS, RESOURCE_MARBLE);
        if (missingConstructionMaterial(g, RESOURCE_BASALT, g.sites.basaltNeed[site]))
            return gatherHint(g, Issue.BUILD_MATERIALS, RESOURCE_BASALT);
        if (g.people.getJobCount(JOB_IDLE) == 0 && g.people.getJobCount(JOB_CRAFTER) == 0
                && g.people.getJobCount(JOB_HUNTER) == 0) return new Hint(Issue.FREE_WORKER);
        return null;
    }

    private static boolean missingConstructionMaterial(Game g, byte item, int need) {
        return need > g.store.getTotalStoredAcrossAll(item) + g.people.carriedForBlueprints(item);
    }

    private static Hint gatherHint(Game g, Issue issue, byte item) {
        if (g.store.getRemainingSpaceFor(item) == 0) return new Hint(Issue.STORAGE);
        byte role = YuggColonyManager.gathererFor(item);
        // Görev atanır atanmaz öneriyi kaldır, ilk yürüyüşü veya teslimatı bekleme.
        if (role == JOB_IDLE || g.people.getJobCount(role) > 0 || g.people.carryingToStorage(item) || gardenProduces(g, item)) return null;
        return g.people.getJobCount(JOB_IDLE) == 0 ? new Hint(Issue.FREE_WORKER) : new Hint(issue, item);
    }

    private static boolean gardenProduces(Game g, byte item) {
        for (int i = 0; i < g.gardens.size; i++) {
            if (g.gardens.crop[i] == item && g.people.getFarmerCount(i) > 0) return true;
        }
        return false;
    }

    private static Hint buildHint(Game g, int type, Issue issue) {
        int cost = g.siteBuildCost(type);
        byte missing = g.missingBlueprintMaterial(cost, cost);
        return missing == RESOURCE_NONE ? new Hint(issue, type) : gatherHint(g, Issue.BUILD_MATERIALS, missing);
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

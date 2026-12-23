package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Başlangıç rehberi: ilk işçiden ilk binaya beş adım. Adım Game.guideStep içinde kayıtla birlikte saklanır
 * ve yalnızca ileri gider; oyuncu bir işi rehberden önce yaptıysa o adım kendiliğinden geçilir.
 */
public final class Guide {
    public static final byte ASSIGN_WORKER = 0, ASSIGN_HAULER = 1, FIRST_OFFERING = 2, PICK_BLESSING = 3, FIRST_BUILDING = 4, DONE = 5;

    public static final String[] TITLES = {
        "İşçi ata", "Sunağa taşıyıcı ver", "İlk sunuyu bitir", "Bir lütuf seç", "İlk binanı kur"
    };
    private static final String[] TEXTS = {
        "Alttaki İşçiler düğmesine bas. Bir kaynağın yanındaki + ile boştaki bir Yugg'a iş ver.",
        "İşçiler panelinde Sunak taşıyıcısı satırındaki + düğmesine bas.",
        "Taşıyıcı, sağdaki panelde yazan kotayı depodan sunağa götürüyor. 2× ile zamanı hızlandırabilirsin.",
        "Üç karttan birini seç. Etkisi oyun boyunca sürer.",
        "İnşa düğmesine bas, yapıyı seç ve boş bir kareye tıkla. İkinci sunu için gereken yapı: "
    };

    private static final String SHORT_OF_STONE =
        "Mermer veya bazalt yetmiyor. İşçiler panelinden toplayıcı ata; sunak taşıyıcısını azaltırsan stok daha çabuk birikir.";

    private Guide() {}

    public static boolean active(Game g) {
        return g.guideStep < DONE;
    }

    public static String text(Game g) {
        if (shortOfStone(g)) return SHORT_OF_STONE;
        String text = TEXTS[g.guideStep];
        return g.guideStep == FIRST_BUILDING ? text + Sites.NAMES[recommendedSite(g.demand.lord)] + "." : text;
    }

    /** Bina adımında önerilen yapıya malzeme yetmiyor: taşıyıcılar stoku ikinci sunuya götürmüş olabilir. */
    public static boolean shortOfStone(Game g) {
        if (g.guideStep != FIRST_BUILDING) return false;
        int cost = g.siteBuildCost(recommendedSite(g.demand.lord));
        return !g.canAffordBlueprint(cost, cost);
    }

    /** Lordun ikinci sunuda istediği ürünü işleyen yapı. */
    public static int recommendedSite(int lord) {
        return switch (lord) {
            case DivineDemand.LORD_KORHAN -> Sites.FOUNDRY;
            case DivineDemand.LORD_TASATA -> Sites.CUTTER;
            default -> Sites.STILL;
        };
    }

    public static void skip(Game g) {
        g.guideStep = DONE;
    }

    /** Tamamlanan adımları geçer; adım değiştiyse true döner. */
    public static boolean advance(Game g) {
        byte before = g.guideStep;
        while (g.guideStep < DONE && done(g, g.guideStep)) g.guideStep++;
        return g.guideStep != before;
    }

    private static boolean done(Game g, byte step) {
        return switch (step) {
            case ASSIGN_WORKER -> g.people.getYuggCount() > g.people.getJobCount(JOB_IDLE) || g.demand.level() > 0;
            case ASSIGN_HAULER -> g.people.getJobCount(JOB_HAUL_TO_ALTAR) > 0 || g.demand.level() > 0;
            case FIRST_OFFERING -> g.demand.level() > 0;
            case PICK_BLESSING -> !g.demand.hasPendingBlessingChoice();
            default -> g.sites.size > 0 || g.store.getStorageCount() > 1 || g.mines.getMineCount() > 0;
        };
    }
}

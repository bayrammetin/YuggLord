package com.yugglord.world;

import java.nio.file.*;
import static com.yugglord.world.TileConstants.*;

public class GuideTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    /** Rehberin söylediklerini sırayla yapan oyuncu, her Lord ile baştan sona ilerleyebilmeli. */
    private static void followEveryStep(int lord) throws Exception {
        Game g = new Game(lord);
        check(!Guide.advance(g) && g.guideStep == Guide.ASSIGN_WORKER && Guide.active(g), "Rehber ilk adımdan başlamalı");
        g.people.assignIdleWorkerToJob(JOB_GATHER_MUSHROOM);
        check(Guide.advance(g) && g.guideStep == Guide.ASSIGN_HAULER, "İşçi atanınca ilerlemeli");
        g.people.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR);
        check(Guide.advance(g) && g.guideStep == Guide.FIRST_OFFERING, "Taşıyıcı atanınca ilerlemeli");
        g.people.unassignWorkerFromJob(JOB_HAUL_TO_ALTAR);
        check(!Guide.advance(g) && g.guideStep == Guide.FIRST_OFFERING, "Taşıyıcı geri alınınca adım geri gitmemeli");
        g.people.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR);

        Path file = Files.createTempFile("yugg-guide", ".dat");
        try {
            GameSave.write(g, file);
            check(GameSave.read(file).guideStep == Guide.FIRST_OFFERING, "Adım kayıtta korunmalı");
        } finally {
            Files.delete(file);
        }

        for (int i = 0; i < 6000 && g.demand.level() == 0; i++) g.tick();
        check(Guide.advance(g) && g.guideStep == Guide.PICK_BLESSING, "Sunu bitince lütuf adımına geçmeli");
        g.chooseBlessing(g.demand.getPendingChoice(0));
        check(Guide.advance(g) && g.guideStep == Guide.FIRST_BUILDING, "Lütuf seçilince bina adımına geçmeli");
        int site = Guide.recommendedSite(lord);
        check(Guide.text(g).contains(Sites.NAMES[site]), "Önerilen yapı metinde geçmeli");
        int marble = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        g.store.withdrawAcrossAll(RESOURCE_MARBLE, marble);
        check(Guide.shortOfStone(g) && Guide.text(g).contains("yetmiyor"), "Malzeme yetmiyorsa rehber bunu söylemeli");
        g.store.deposit(0, RESOURCE_MARBLE, marble);
        check(!Guide.shortOfStone(g), "Malzeme yeterken uyarı çıkmamalı");
        boolean built = false;
        for (int x = 25; x < 40 && !built; x++) built = g.sites.build(g, site, x, 37);
        check(built, "Önerilen yapı ilk sunudan sonra kurulabilmeli: " + Sites.NAMES[site]);
        check(Guide.advance(g) && !Guide.active(g), "İlk binayla rehber bitmeli");
    }

    private static void shortcuts() {
        Game g = new Game(0);
        g.people.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR);
        Guide.advance(g);
        check(g.guideStep == Guide.FIRST_OFFERING, "Doğrudan taşıyıcı atamak iki adımı birden geçmeli");
        Guide.skip(g);
        check(!Guide.active(g) && !Guide.advance(g), "Atlanan rehber geri gelmemeli");

        // Rehberden önceki sürümden kalan ilerlemiş koloni (guideStep = 0)
        Game old = new Game(1);
        old.demand.onCycleCompleted();
        old.world.getCentralAltar().completeCurrentCycle();
        check(old.sites.build(old, Sites.HOME, 30, 37) || old.sites.build(old, Sites.HOME, 31, 38), "Konut kurulmalı");
        Guide.advance(old);
        check(!Guide.active(old), "İlerlemiş eski kayıtta rehber çıkmamalı");
    }

    public static void main(String[] args) throws Exception {
        for (int lord = 0; lord < 3; lord++) followEveryStep(lord);
        shortcuts();
        System.out.println("GuideTest: " + tests + " checks passed");
    }
}

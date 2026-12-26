package com.yugglord.world;

import com.yugglord.core.SimulationClock;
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
        Game g = new Game(lord, 421337L);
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
        g = reload(g);
        check(g.guideStep == Guide.PICK_BLESSING && g.demand.hasPendingBlessingChoice(), "Lütuf bekleyen kayıt korunmalı");
        g.chooseBlessing(g.demand.getPendingChoice(0));
        check(Guide.advance(g) && g.guideStep == Guide.FIRST_PRODUCTION, "Lütuf seçilince üretim adımına geçmeli");
        int site = Guide.recommendedSite(lord);
        check(Guide.openingHint(g).target() == site, "Her Lord için doğru atölye önerilmeli");
        int house = place(g, Sites.HOME);
        check(!Guide.advance(g) && Guide.openingHint(g).target() == site, "Konut, atölyenin yerine sayılmamalı");
        check(g.sites.demolish(g, house), "Konut şantiyesi iptal edilebilmeli");
        int marble = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        g.store.withdrawAcrossAll(RESOURCE_MARBLE, marble);
        check(Guide.openingHint(g).issue() == Guide.Issue.BUILD_MATERIALS, "Malzeme yetmiyorsa rehber bunu söylemeli");
        g.store.deposit(0, RESOURCE_MARBLE, marble);
        int workshop = place(g, site);
        check(!Guide.advance(g) && Guide.text(g, "Tab", Guide.openingHint(g)).contains("%"), "Şantiye teslimat sayılmamalı");
        check(g.sites.demolish(g, workshop) && Guide.openingHint(g).target() == site, "İptal sonrası yeni şantiye önerilmeli");
        workshop = place(g, site);

        for (byte role = JOB_GATHER_COPPER; role <= JOB_GATHER_MUSHROOM; role++)
            g.people.assignIdleWorkerToJob(role);
        g.people.assignIdleWorkerToJob(JOB_GATHER_MUSHROOM);
        for (int i = 0; i < 3000 && !g.sites.built[workshop]; i++) g.tick();
        check(g.sites.built[workshop], "Önerilen atölye fiziksel olarak tamamlanmalı");
        check(!Guide.advance(g) && Guide.openingHint(g).issue() == Guide.Issue.CRAFTER, "Bina hazırken işçi ataması açıklanmalı");
        g.people.assignIdleWorkerToJob(JOB_CRAFTER);
        byte product = Guide.requiredProduct(lord);
        for (int i = 0; i < 4000 && !haulerHas(g, product); i++) g.tick();
        check(haulerHas(g, product), "Üretilen ürün bir taşıyıcıya ulaşmalı");
        check(!Guide.advance(g) && Guide.openingHint(g) == null, "Yoldaki ürün teslim edilmiş sayılmamalı");
        g = reload(g);
        check(g.guideStep == Guide.FIRST_PRODUCTION && haulerHas(g, product), "Yoldaki ürün ve rehber kayıtta korunmalı");
        for (int i = 0; i < 400 && Guide.active(g); i++) {
            g.tick();
            Guide.advance(g);
        }
        check(!Guide.active(g) && g.world.getCentralAltar().getLifetimeOfferedAmount(product) > 0,
                "Rehber yalnızca doğru işlenmiş ürün sunağa ulaşınca bitmeli");
    }

    private static boolean haulerHas(Game g, byte product) {
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            if (g.people.getJobRole(i) == JOB_HAUL_TO_ALTAR && g.people.getCarriedItemType(i) == product
                    && g.people.getCarriedItemAmount(i) > 0) return true;
        }
        return false;
    }

    private static int place(Game g, int type) {
        for (int r = 4; r < 20; r++) {
            for (int x = 32 - r; x <= 32 + r; x++) {
                if (g.sites.build(g, type, x, 32 + r)) return g.sites.size - 1;
            }
        }
        throw new AssertionError("Şantiye kurulamadı: " + Sites.NAMES[type]);
    }

    private static Game reload(Game g) throws Exception {
        Path file = Files.createTempFile("yugg-guide", ".dat");
        try {
            GameSave.write(g, file);
            return GameSave.read(file);
        } finally {
            Files.delete(file);
        }
    }

    private static Game secondOffering(int lord) {
        Game g = new Game(lord, 421337L);
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        g.guideStep = Guide.DONE;
        return g;
    }

    private static void shortcuts() throws Exception {
        Game g = new Game(0, 421337L);
        g.people.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR);
        Guide.advance(g);
        check(g.guideStep == Guide.FIRST_OFFERING, "Doğrudan taşıyıcı atamak iki adımı birden geçmeli");
        Guide.skip(g);
        check(!Guide.active(g) && !Guide.advance(g), "Atlanan rehber geri gelmemeli");
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        check(Guide.contextualHint(reload(g)) == null, "Atla, yüklemeden sonra da ikinci sununun ipuçlarını kapatmalı");

        // Yeni alanı henüz kaydetmeyen sürümdeki varsayılan değer.
        Game old = secondOffering(1);
        old.guideHintsEnabled = false;
        check(Guide.contextualHint(reload(old)) == null, "Bitmiş veya atlanmış eski rehber kendiliğinden açılmamalı");
        old.guideStep = Guide.ASSIGN_WORKER;
        check(!Guide.active(reload(old)), "Rehber alanı olmayan ilerlemiş kayıt öğreticiyi başlatmamalı");
        old.guideStep = Guide.FIRST_PRODUCTION;
        check(Guide.active(reload(old)), "Eski kayıtta devam eden rehber korunmalı");

        Game finished = secondOffering(2);
        finished.guideStep = Guide.FIRST_PRODUCTION;
        finished.world.getCentralAltar().completeCurrentCycle();
        check(Guide.advance(finished) && !Guide.active(finished), "Sunu sayacı sıfırlansa bile rehber tamamlanmalı");
        check(Guide.contextualHint(finished) == null, "Üçüncü sunuda otomatik ipucu çıkmamalı");
    }

    private static Game jammedFoundry() {
        Game g = secondOffering(DivineDemand.LORD_KORHAN);
        int site = place(g, Sites.FOUNDRY);
        g.sites.completeBuild(site);
        g.sites.slag[site] = Sites.slagLimit(g);
        g.people.assignIdleWorkerToJob(JOB_CRAFTER);
        g.people.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR);
        return g;
    }

    private static void contextualHints() {
        Game g = jammedFoundry();
        check(Guide.contextualHint(g).issue() == Guide.Issue.SLAG, "Cüruf için atık sahası önerilmeli");
        int second = place(g, Sites.FOUNDRY);
        g.sites.completeBuild(second);
        check(Guide.contextualHint(g) == null, "Diğer dökümhane çalışırken cüruf ipucu çıkmamalı");
        g.sites.slag[second] = Sites.slagLimit(g);
        g.store.deposit(0, ITEM_REFINED_COPPER, 2);
        g.world.getCentralAltar().offerMaterial(RESOURCE_BASALT, g.demand.quota[RESOURCE_BASALT]);
        check(Guide.contextualHint(g) == null, "Depoda ürün bekliyorsa önce taşıyıcı işi tamamlamalı");
        for (int i = 0; i < 400 && !haulerHas(g, ITEM_REFINED_COPPER); i++) g.tick();
        check(haulerHas(g, ITEM_REFINED_COPPER) && Guide.contextualHint(g) == null, "Ürün yoldayken cüruf ipucu çıkmamalı");
        for (int i = 0; i < 400 && haulerHas(g, ITEM_REFINED_COPPER); i++) g.tick();
        check(Guide.contextualHint(g).issue() == Guide.Issue.SLAG, "Teslimat bitince engel yeniden değerlendirilmeli");
        place(g, Sites.DUMP);
        check(Guide.contextualHint(g) == null, "Atık sahası şantiyesi varken aynı yapı tekrar önerilmemeli");

        Game paused = secondOffering(DivineDemand.LORD_KORHAN);
        int foundry = place(paused, Sites.FOUNDRY);
        paused.sites.completeBuild(foundry);
        paused.sites.paused[foundry] = true;
        Guide.Hint resume = Guide.contextualHint(paused);
        check(resume.issue() == Guide.Issue.RESUME && paused.sites.at(resume.x(), resume.y()) == foundry,
                "Duraklatılmış atölye harita konumuyla hedeflenmeli");
        paused.sites.paused[foundry] = false;
        check(Guide.contextualHint(paused).issue() == Guide.Issue.CRAFTER, "Atölye için üretim işçisi önerilmeli");
        paused.people.assignIdleWorkerToJob(JOB_CRAFTER);
        paused.store.withdrawAcrossAll(RESOURCE_COAL, paused.store.getTotalStoredAcrossAll(RESOURCE_COAL));
        check(Guide.contextualHint(paused).issue() == Guide.Issue.FUEL, "Dökümhane yakıtsızsa yakıt önerilmeli");

        Game tasata = secondOffering(DivineDemand.LORD_TASATA);
        tasata.world.getCentralAltar().offerMaterial(ITEM_BASALT_BLOCK, tasata.demand.quota[ITEM_BASALT_BLOCK]);
        check(Guide.contextualHint(tasata).issue() == Guide.Issue.MONUMENT, "Taşata için anıt kotası gösterilmeli");

        Game morya = secondOffering(DivineDemand.LORD_MORYA);
        int still = place(morya, Sites.STILL);
        morya.sites.completeBuild(still);
        morya.sites.setProduct(morya, still, ITEM_FUEL);
        check(Guide.contextualHint(morya).issue() == Guide.Issue.RECIPE
                && Guide.contextualHint(morya).target() == ITEM_MUSHROOM_LIQUOR, "Yanlış imbik reçetesi için likör seçimi önerilmeli");
        morya.world.getCentralAltar().offerMaterial(ITEM_MUSHROOM_LIQUOR, morya.demand.quota[ITEM_MUSHROOM_LIQUOR]);
        check(Guide.contextualHint(morya).issue() == Guide.Issue.SACRIFICE, "Morya için kurban düğmesi gösterilmeli");
        while (morya.people.assignIdleWorkerToJob(JOB_GATHER_MUSHROOM)) {}
        check(Guide.contextualHint(morya).issue() == Guide.Issue.FREE_WORKER, "Kurban adayı yoksa önce boş işçi gerekli");
    }

    private static void hintTiming() {
        for (float speed : new float[]{1, 2, 5}) {
            Game g = jammedFoundry();
            Guide.Hints hints = new Guide.Hints();
            SimulationClock clock = new SimulationClock(20);
            clock.setSpeedMultiplier(speed);
            check(hints.update(g) == null, "İpucu hemen çıkmamalı");
            clock.setPaused(true);
            for (int frame = 0; frame < 360; frame++) g.time += clock.consumeFrameDelta(1f / 60f);
            check(hints.update(g) == null && g.time == 0, "Duraklatma bekleme süresinden sayılmamalı");
            clock.setPaused(false);
            for (int frame = 0; g.time < Guide.HINT_DELAY_TICKS && frame < 360; frame++) {
                g.time += clock.consumeFrameDelta(1f / 60f);
                Guide.Hint hint = hints.update(g);
                check((hint != null) == (g.time >= Guide.HINT_DELAY_TICKS), "Bekleme süresi oyun adımlarına bağlı olmalı");
            }
            check(hints.update(g).issue() == Guide.Issue.SLAG, "Süren engel sonunda görünmeli");
            g.sites.slag[0] = 0;
            check(hints.update(g) == null, "Engel kalktığında ipucu beklemeden kaybolmalı");
        }
    }

    public static void main(String[] args) throws Exception {
        for (int lord = 0; lord < 3; lord++) followEveryStep(lord);
        shortcuts();
        contextualHints();
        hintTiming();
        System.out.println("GuideTest: " + tests + " checks passed");
    }
}

package com.yugglord.preview;

import com.yugglord.world.Game;
import com.yugglord.world.TileConstants;

/** Birimlerin yönü ve adımları ekrandaki gerçek hareketle uyuşmalı. Pencere açmaz. */
public class UnitAnimatorTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    /** Bakış yönü ile o karedeki hareketin iç çarpımı; negatifse birim geri geri gidiyordur. */
    private static float along(byte facing, float dx, float dy) {
        return switch (facing) {
            case UnitAnimator.RIGHT -> dx;
            case UnitAnimator.LEFT -> -dx;
            case UnitAnimator.DOWN -> dy;
            default -> -dy;
        };
    }

    private static int[] simulate(int lord, int speed, float frameTime, int frames) {
        Game g = new Game(lord);
        for (byte job = 1; job <= 8; job++) g.people.assignIdleWorkerToJob(job);
        UnitAnimator a = new UnitAnimator();
        a.update(g, 0f, 1f);
        int[] seen = new int[4];
        int walked = 0;
        float ticks = 0f;
        for (int f = 0; f < frames; f++) {
            for (ticks += frameTime * 20f * speed; ticks >= 1f; ticks--) g.tick();
            if (g.demand.hasPendingBlessingChoice()) g.chooseBlessing(g.demand.getPendingChoice(0));
            int people = g.people.getYuggCount(), animals = g.fauna.size;
            float[] px = a.yuggs.x.clone(), py = a.yuggs.y.clone(), fx = a.fauna.x.clone(), fy = a.fauna.y.clone();
            a.update(g, frameTime, speed);
            for (int i = 0; i < people; i++) {
                float dx = a.yuggs.x[i] - px[i], dy = a.yuggs.y[i] - py[i];
                if (!a.yuggs.walking(i) || Math.hypot(dx, dy) / frameTime < 0.31f || Math.hypot(dx, dy) > 2.4f) continue;
                walked++;
                seen[a.yuggs.facing[i]]++;
                check(along(a.yuggs.facing[i], dx, dy) > 0f, "Yugg " + i + " geri geri yürüyor, kare " + f);
                check(!a.working[i], "Yürüyen Yugg kazma sallamaz");
            }
            for (int i = 0; i < animals; i++) {
                float dx = a.fauna.x[i] - fx[i], dy = a.fauna.y[i] - fy[i];
                if (!a.fauna.walking(i) || Math.hypot(dx, dy) / frameTime < 0.31f || Math.hypot(dx, dy) > 2.4f) continue;
                check(along(a.fauna.facing[i], dx, dy) > 0f, "Hayvan " + i + " geri geri yürüyor, kare " + f);
            }
        }
        check(walked > frames / 4, "Yuggs koloni boyunca yürümeli");
        return seen;
    }

    private static void standsStillWhenPaused() {
        Game g = new Game(0);
        UnitAnimator a = new UnitAnimator();
        for (int f = 0; f < 200; f++) {
            if (f % 3 == 0) g.tick();
            a.update(g, 1f / 60f, 1f);
        }
        for (int f = 0; f < 90; f++) a.update(g, 1f / 60f, 0f);
        int[] frames = new int[g.people.getYuggCount()];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = a.yuggs.frame(i);
            check(!a.yuggs.walking(i), "Duraklatınca Yugg durur");
            check(Math.hypot(a.yuggs.x[i] - g.people.getTilePosX(i), a.yuggs.y[i] - g.people.getTilePosY(i)) < 0.02,
                    "Ekrandaki konum simülasyona yerleşir");
        }
        for (int f = 0; f < 60; f++) a.update(g, 1f / 60f, 0f);
        for (int i = 0; i < frames.length; i++) check(frames[i] == a.yuggs.frame(i), "Duran Yugg'un bacakları oynamaz");
    }

    private static void harvestersSwing() {
        Game g = new Game(0);
        for (int i = 0; i < 4; i++) g.people.assignIdleWorkerToJob(TileConstants.JOB_GATHER_COPPER);
        UnitAnimator a = new UnitAnimator();
        boolean swung = false;
        for (int f = 0; f < 3600 && !swung; f++) {
            if (f % 3 == 0) g.tick();
            a.update(g, 1f / 60f, 1f);
            for (int i = 0; i < g.people.getYuggCount(); i++) swung |= a.working[i];
        }
        check(swung, "Kaynak toplayan Yugg kazma sallar");
    }

    /** Her toplamada alet tam bir kez, ürün çıkmadan önce ve vuruş karesinde iner. */
    private static void impactMatchesHarvest() {
        Game g = new Game(0);
        g.people.assignIdleWorkerToJob(TileConstants.JOB_GATHER_COPPER);
        g.people.assignIdleWorkerToJob(TileConstants.JOB_GATHER_MUSHROOM);
        UnitAnimator a = new UnitAnimator();
        boolean[] windUp = new boolean[g.people.getYuggCount()];
        int[] impacts = new int[windUp.length], harvests = new int[windUp.length];
        int[] sinceImpact = new int[windUp.length];
        boolean[] carrying = new boolean[windUp.length];
        for (int f = 0; f < 18000; f++) {
            if (f % 3 == 0) g.tick();
            a.update(g, 1f / 60f, 1f);
            int strikers = 0;
            for (int i = 0; i < windUp.length; i++) {
                sinceImpact[i]++;
                boolean harvesting = g.people.getState(i) == com.yugglord.world.YuggColonyManager.STATE_HARVESTING;
                if (a.working[i] && a.swingFrame(i) < 2) windUp[i] = true;
                if (a.working[i] && a.swingFrame(i) == 2 && windUp[i]) {
                    strikers++;
                    impacts[i]++;
                    windUp[i] = false;
                    sinceImpact[i] = 0;
                    boolean mushroom = g.people.getJobRole(i) == TileConstants.JOB_GATHER_MUSHROOM;
                    check(a.workKind[i] == (mushroom ? UnitAnimator.WORK_GATHER : UnitAnimator.WORK_PICK), "Poz mesleğe uymalı");
                }
                boolean loaded = !harvesting && g.people.getCarriedItemAmount(i) > 0;
                if (loaded && !carrying[i] && g.people.getState(i) == com.yugglord.world.YuggColonyManager.STATE_WALK_TO_STORAGE_DROP
                        && g.people.getJobRole(i) != TileConstants.JOB_IDLE) {
                    harvests[i]++;
                    check(sinceImpact[i] <= 24, "Vuruş üründen hemen önce olmalı: " + sinceImpact[i] + " kare");
                }
                carrying[i] = loaded;
            }
            check(a.impactCount == strikers, "Ses ve toz yalnızca vuruş karesinde çıkmalı, kare " + f);
        }
        int total = 0;
        for (int i = 0; i < impacts.length; i++) {
            check(impacts[i] == harvests[i] || impacts[i] == harvests[i] + 1, "Her toplamada bir vuruş: " + impacts[i] + " / " + harvests[i]);
            total += impacts[i];
        }
        check(total > 10, "Yeterince toplama izlenmeli: " + total);
        for (int f = 0; f < 60; f++) {
            a.update(g, 1f / 60f, 0f);
            check(a.impactCount == 0, "Duraklatılınca vuruş çıkmamalı");
        }
    }

    private static void everyJobHasItsOwnPose() {
        Game g = new Game(1);
        for (int i = 0; i < 4; i++) g.people.assignIdleWorkerToJob(TileConstants.JOB_HUNTER);
        g.fauna.interact(g, 0, false);
        for (int x = 26; x < 40 && g.sites.size == 0; x++) g.sites.build(g, com.yugglord.world.Sites.SHRINE, x, 37);
        UnitAnimator a = new UnitAnimator();
        boolean hammer = false, spear = false;
        for (int f = 0; f < 7200 && !(hammer && spear); f++) {
            if (f % 3 == 0) g.tick();
            a.update(g, 1f / 60f, 1f);
            for (int i = 0; i < a.impactCount; i++) {
                hammer |= a.impactKind[i] == UnitAnimator.WORK_HAMMER;
                spear |= a.impactKind[i] == UnitAnimator.WORK_SPEAR;
            }
        }
        check(hammer, "İnşaatçı çekiç sallar");
        check(spear, "Avcı mızrak saplar");
    }

    public static void main(String[] args) {
        int[] total = new int[4];
        for (int lord = 0; lord < 3; lord++) {
            for (int speed : new int[]{1, 2, 5}) {
                int[] seen = simulate(lord, speed, speed == 2 ? 1f / 120f : 1f / 60f, 5400);
                for (int d = 0; d < 4; d++) total[d] += seen[d];
            }
        }
        for (int d = 0; d < 4; d++) check(total[d] > 100, "Dört yön de kullanılmalı: " + java.util.Arrays.toString(total));
        standsStillWhenPaused();
        harvestersSwing();
        impactMatchesHarvest();
        everyJobHasItsOwnPose();
        System.out.println("UnitAnimatorTest: " + tests + " checks passed (sağ, sol, ön, arka: "
                + java.util.Arrays.toString(total) + ")");
    }
}

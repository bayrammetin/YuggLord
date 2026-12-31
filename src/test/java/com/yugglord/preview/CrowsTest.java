package com.yugglord.preview;

/** Kargalar seyrek gelmeli, ekrandan geçip gitmeli, gece ve savaşta gelmemeli. Pencere açmaz. */
public class CrowsTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        float dt = 1f / 30f;
        for (int seed = 0; seed < 50; seed++) {
            Crows crows = new Crows(seed);
            int flocks = 0, before = 0, flying = 0, steps = 30 * 1200;
            boolean seen = false;
            for (int k = 0; k < steps; k++) {
                crows.update(dt, true, 10, 20, 47, 41);
                if (k * dt < Crows.FIRST - 1) check(crows.count == 0, "Sürü erken geldi");
                if (crows.count > 0 && before == 0) {
                    flocks++;
                    seen = false;
                    check(crows.count >= 2 && crows.count <= Crows.MAX, "Sürü boyu: " + crows.count);
                }
                if (crows.count > 0) flying++;
                for (int i = 0; i < crows.count; i++) {
                    seen |= crows.x[i] > 12 && crows.x[i] < 45 && crows.y[i] > 21 && crows.y[i] < 40;
                    check(crows.frame(i) >= 0 && crows.frame(i) < 3, "Kanat karesi");
                }
                if (crows.count == 0 && before > 0) check(seen, "Sürü ekrandan geçmedi, tohum " + seed);
                before = crows.count;
            }
            check(flocks >= 8 && flying < steps * .3f, "Sıklık: " + flocks + " sürü, " + flying + " adım");
        }
        Crows quiet = new Crows(1);
        for (int k = 0; k < 9000; k++) quiet.update(dt, false, 0, 0, 40, 30);
        check(quiet.count == 0, "Gece ve savaşta sürü gelmemeli");
        System.out.println("CrowsTest passed");
    }
}

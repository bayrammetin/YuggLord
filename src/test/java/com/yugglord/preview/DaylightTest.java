package com.yugglord.preview;

/** Gün döngüsü kesintisiz olmalı, oyun aydınlık başlamalı ve gece okunur kalmalı. Pencere açmaz. */
public class DaylightTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static float[] at(float phase) {
        Daylight d = new Daylight();
        d.set(phase);
        return new float[]{d.red, d.green, d.blue, d.shadow, d.reach, d.night};
    }

    public static void main(String[] args) {
        float[] before = at(Daylight.phase(0));
        check(before[5] < .1f, "Oyun gündüz başlamalı");
        float darkest = 1f, lowestNight = 1f, highestNight = 0f;
        for (int tick = 1; tick <= Daylight.DAY_TICKS; tick++) {
            float[] now = at(Daylight.phase(tick));
            for (int k = 0; k < now.length; k++) check(Math.abs(now[k] - before[k]) < .01f, "Işık " + tick + ". adımda sıçradı");
            check(now[3] > 0f && now[3] < .6f && now[4] > 0f, "Gölge sınır dışında: " + tick);
            darkest = Math.min(darkest, (now[0] + now[1] + now[2]) / 3f);
            lowestNight = Math.min(lowestNight, now[5]);
            highestNight = Math.max(highestNight, now[5]);
            before = now;
        }
        check(darkest > .3f, "Gece fazla karanlık: " + darkest);
        check(lowestNight == 0f && highestNight == 1f, "Gün hem gündüzü hem geceyi içermeli");
        check(Daylight.phase(0) == Daylight.phase(Daylight.DAY_TICKS), "Gün başa dönmeli");
        System.out.println("DaylightTest passed");
    }
}

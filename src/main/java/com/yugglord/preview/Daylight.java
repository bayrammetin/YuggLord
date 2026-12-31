package com.yugglord.preview;

/**
 * Günün saatine göre ışık. Güneş hep soldan gelir, çünkü yapı görsellerinin ışığı da soldandır; gün boyunca
 * yalnızca gölgenin boyu, koyuluğu ve havanın rengi değişir. Yalnızca görüntüdür, simülasyonu etkilemez.
 */
final class Daylight {
    /** Bir günün simülasyon adımı; oyun gündüz başlar. */
    static final int DAY_TICKS = 9600;
    static final float START = .16f, NOON = .34f;
    /** Saat, renk (.5 görseli olduğu gibi bırakır), gölge koyuluğu, gölge boyu, gece payı. */
    private static final float[][] KEYS = {
            {.00f, .47f, .41f, .43f, .24f, 1.00f, .35f},
            {.10f, .56f, .51f, .45f, .42f, .85f, .00f},
            {.34f, .56f, .54f, .49f, .46f, .62f, .00f},
            {.54f, .57f, .52f, .45f, .46f, .80f, .00f},
            {.66f, .58f, .47f, .39f, .42f, 1.15f, .25f},
            {.75f, .36f, .31f, .41f, .20f, 1.00f, .80f},
            {.82f, .27f, .30f, .44f, .24f, .70f, 1.00f},
            {.93f, .27f, .30f, .44f, .24f, .70f, 1.00f},
            {1.0f, .47f, .41f, .43f, .24f, 1.00f, .35f}};

    float red, green, blue, shadow, reach, night;

    static float phase(long ticks) {
        return (Math.floorMod(ticks, (long) DAY_TICKS) / (float) DAY_TICKS + START) % 1f;
    }

    /** Işık haritasından sonra çizilenler için: rengi günün ışığıyla çarpar. */
    int tint(int rgb) {
        int r = (int) Math.min(255, (rgb >> 16 & 255) * 2 * red), g = (int) Math.min(255, (rgb >> 8 & 255) * 2 * green);
        return r << 16 | g << 8 | (int) Math.min(255, (rgb & 255) * 2 * blue);
    }

    void set(float phase) {
        int k = 1;
        while (k < KEYS.length - 1 && phase > KEYS[k][0]) k++;
        float[] a = KEYS[k - 1], b = KEYS[k];
        float t = Math.clamp((phase - a[0]) / (b[0] - a[0]), 0f, 1f);
        t = t * t * (3f - 2f * t);
        red = a[1] + (b[1] - a[1]) * t;
        green = a[2] + (b[2] - a[2]) * t;
        blue = a[3] + (b[3] - a[3]) * t;
        shadow = a[4] + (b[4] - a[4]) * t;
        reach = a[5] + (b[5] - a[5]) * t;
        night = a[6] + (b[6] - a[6]) * t;
    }
}

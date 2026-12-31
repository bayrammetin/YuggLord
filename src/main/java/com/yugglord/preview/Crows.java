package com.yugglord.preview;

import java.util.Random;

/**
 * Arada bir haritanın üstünden geçen küçük karga sürüsü. Yalnızca görüntüdür: kendi rastgeleliği vardır,
 * simülasyona ve kayıtlara dokunmaz. Aynı anda en fazla bir sürü uçar.
 */
final class Crows {
    static final int MAX = 5;
    /** İlk sürü ve sürüler arası bekleme (saniye), kare/saniye hız, kare cinsinden kanat açıklığı ve uçuş yüksekliği. */
    static final float FIRST = 15f, GAP_MIN = 40f, GAP_MAX = 90f, SPEED = 3.8f, SPAN = 1.05f, HEIGHT = 2.1f;
    private static final float MARGIN = 6f, LONGEST = 60f;
    private static final int[] BEAT = {0, 1, 2, 1};

    final float[] x = new float[MAX], y = new float[MAX];
    private final float[] offX = new float[MAX], offY = new float[MAX], beat = new float[MAX];
    private final Random random;
    int count;
    /** Uçuş yönü, radyan; ekranda aşağı artı. */
    float heading;
    private float wait = FIRST, age, leadX, leadY;

    Crows(long seed) {random = new Random(seed);}

    void clear() {
        count = 0;
        wait = FIRST;
    }

    /** Görünen alan kare cinsindendir. calm değilse (gece, savaş) yeni sürü gelmez, uçan sürü yolunu bitirir. */
    void update(float dt, boolean calm, float left, float top, float right, float bottom) {
        if (count == 0) {
            wait -= dt;
            if (wait > 0f || !calm) return;
            launch(left, top, right, bottom);
            dt = 0f; // uzun bir adım sürüyü ekranın öbür ucuna atmasın
        }
        age += dt;
        leadX += (float) Math.cos(heading) * SPEED * dt;
        leadY += (float) Math.sin(heading) * SPEED * dt;
        for (int i = 0; i < count; i++) {
            x[i] = leadX + offX[i] + (float) Math.sin(age * .7f + beat[i]) * .22f;
            y[i] = leadY + offY[i] + (float) Math.sin(age * .9f + beat[i] * 2f) * .18f;
        }
        boolean gone = Math.cos(heading) > 0 ? leadX > right + MARGIN : leadX < left - MARGIN;
        if (gone || age > LONGEST) {
            count = 0;
            wait = GAP_MIN + random.nextFloat() * (GAP_MAX - GAP_MIN);
        }
    }

    private void launch(float left, float top, float right, float bottom) {
        boolean east = random.nextBoolean();
        float slope = (random.nextFloat() - .5f) * .6f;
        heading = east ? slope : (float) Math.PI - slope;
        count = 2 + random.nextInt(MAX - 1);
        age = 0f;
        leadX = east ? left - 1.5f : right + 1.5f;
        leadY = top + (bottom - top) * (.5f - slope * .8f + (random.nextFloat() - .5f) * .3f);
        for (int i = 0; i < count; i++) { // öncü kuşun arkasında dağınık dizilirler
            offX[i] = i == 0 ? 0f : (east ? -1f : 1f) * (i * .85f + random.nextFloat() * .6f);
            offY[i] = i == 0 ? 0f : ((i & 1) == 0 ? 1f : -1f) * (.7f + i * .3f + random.nextFloat() * .5f);
            beat[i] = random.nextFloat() * 6f;
        }
    }

    /** Kanat karesi: birkaç çırpış, sonra kısa süzülüş. */
    int frame(int i) {
        float t = (age + beat[i]) % 3.2f;
        return t > 2.4f ? 0 : BEAT[(int) (t * 10f) & 3];
    }
}

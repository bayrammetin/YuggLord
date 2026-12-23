package com.yugglord.preview;

import com.yugglord.world.Fauna;
import com.yugglord.world.Game;
import com.yugglord.world.Sites;
import com.yugglord.world.TileConstants;
import com.yugglord.world.YuggColonyManager;

/**
 * Yugg, hayvan ve bineklerin ekrandaki konumunu, baktığı yönü ve adım karesini yönetir.
 *
 * Simülasyon saniyede 20 adım atar, hayvanlar ise kareden kareye sıçrar. Burada her birimin ekrandaki
 * konumu simülasyonu yumuşakça izler; yön ve adım karesi bu gerçek ekran hareketinden hesaplanır. Böylece
 * birim hangi yöne kayıyorsa o yöne bakar, durduğunda bacakları da durur.
 * Yalnızca okur, oyun durumunu değiştirmez ve kayda girmez.
 */
final class UnitAnimator {
    static final byte RIGHT = 0, LEFT = 1, DOWN = 2, UP = 3;

    private static final float SNAP_DISTANCE = 2.5f;   // Daha büyük sıçrama ışınlanmadır (madenden çıkış, yeni doğum)
    private static final float FOLLOW_RATE = 16f;      // Yugg ve binek konumunun simülasyona yetişme hızı (1/sn)
    private static final float FAUNA_SPEED = 0.85f;    // Yabani hayvanın bir kareyi yürüme hızı (kare/sn)
    private static final float MIN_WALK_SPEED = 0.30f; // Bundan yavaş kayma yürüyüş sayılmaz (kare/sn)
    private static final float STOP_DELAY = 0.10f;     // İki simülasyon adımı arasında bacaklar takılmasın
    private static final float STRIDE = 0.24f;         // Bir adım karesinde alınan yol (kare)
    private static final float MAX_FRAMES_PER_SECOND = 14f;
    private static final float WORK_SIDE_STEP = 0.36f; // Çalışan Yugg işin üstünde değil yanında durur (kare)

    static final class Track {
        final float[] x, y;
        final byte[] facing;
        final boolean[] lookLeft; // Kazma gibi yalnızca yandan çizilen pozlar için son yatay yön
        private final float[] vx, vy, gait, still;
        private int count;

        Track(int capacity) {
            x = new float[capacity];
            y = new float[capacity];
            facing = new byte[capacity];
            lookLeft = new boolean[capacity];
            vx = new float[capacity];
            vy = new float[capacity];
            gait = new float[capacity];
            still = new float[capacity];
        }

        boolean walking(int i) {
            return still[i] < STOP_DELAY;
        }

        /** Yürüyüş karesi: 0..3. */
        int frame(int i) {
            return (int) gait[i] & 3;
        }

        private void place(int i, float tx, float ty, byte look) {
            x[i] = tx;
            y[i] = ty;
            vx[i] = vy[i] = 0f;
            still[i] = STOP_DELAY;
            facing[i] = look;
            lookLeft[i] = look == LEFT;
            gait[i] = i & 3; // Aynı anda yola çıkanlar uygun adım yürümesin
        }

        private void advance(int i, float tx, float ty, float dt, float maxStep, float follow) {
            float dx = tx - x[i], dy = ty - y[i];
            float dist = (float) Math.hypot(dx, dy);
            if (dist > SNAP_DISTANCE) {
                place(i, tx, ty, facing[i]);
                return;
            }
            float step = Math.min(dist * follow, maxStep);
            if (dist < 0.004f) step = dist;
            float mx = dist > 0f ? dx / dist * step : 0f, my = dist > 0f ? dy / dist * step : 0f;
            x[i] += mx;
            y[i] += my;

            float blend = 1f - (float) Math.exp(-dt * 22f);
            vx[i] += (mx / dt - vx[i]) * blend;
            vy[i] += (my / dt - vy[i]) * blend;
            if (step / dt < MIN_WALK_SPEED) {
                still[i] = Math.min(STOP_DELAY, still[i] + dt);
                return;
            }
            still[i] = 0f;
            gait[i] = (gait[i] + Math.min(step / STRIDE, MAX_FRAMES_PER_SECOND * dt)) % 4f;
            turn(i, mx, my);
        }

        private void turn(int i, float mx, float my) {
            float ax = Math.abs(vx[i]), ay = Math.abs(vy[i]);
            boolean side = facing[i] == RIGHT || facing[i] == LEFT;
            // Eşikler farklı: çapraz yürüyüşte yan ve ön görünüm arasında titremez
            side = side ? ay <= ax * 1.6f : ay < ax * 1.2f;
            // Eksen yumuşatılmış hızdan, işaret o anki gerçek hareketten gelir: geri geri yürüyüş mümkün değil
            if (side && Math.abs(mx) < Math.abs(my) * .25f) side = false;
            else if (!side && Math.abs(my) < Math.abs(mx) * .25f) side = true;
            facing[i] = side ? (mx < 0f ? LEFT : RIGHT) : (my < 0f ? UP : DOWN);
            if (side) lookLeft[i] = mx < 0f;
        }
    }

    final Track yuggs = new Track(YuggColonyManager.MAX_YUGGS);
    final Track fauna = new Track(Fauna.LIMIT);
    final Track mounts = new Track(Fauna.MAX_MOUNTS);
    final boolean[] working = new boolean[YuggColonyManager.MAX_YUGGS];
    final float[] workShift = new float[YuggColonyManager.MAX_YUGGS];

    void reset() {
        yuggs.count = fauna.count = mounts.count = 0;
    }

    /** @param worldSpeed oyun hızı çarpanı; duraklatıldığında 0 */
    void update(Game g, float dt, float worldSpeed) {
        if (g == null) return;
        dt = Math.min(dt, 0.1f);
        float speed = Math.max(1f, worldSpeed);
        float follow = dt <= 0f ? 1f : 1f - (float) Math.exp(-dt * FOLLOW_RATE * speed);

        YuggColonyManager p = g.people;
        int n = p.getYuggCount();
        for (int i = 0; i < n; i++) {
            move(yuggs, i, p.getTilePosX(i), p.getTilePosY(i), dt, Float.MAX_VALUE, follow, DOWN);
            if (i >= yuggs.count) workShift[i] = 0f;
            working[i] = !yuggs.walking(i) && isAtWork(g, i);
            float shift = working[i] ? (yuggs.lookLeft[i] ? WORK_SIDE_STEP : -WORK_SIDE_STEP) : 0f;
            workShift[i] += (shift - workShift[i]) * (1f - (float) Math.exp(-dt * 12f * speed));
        }
        yuggs.count = n;

        n = g.fauna.size;
        for (int i = 0; i < n; i++) {
            float tx = g.fauna.x[i] + .5f, ty = g.fauna.y[i] + .5f;
            if (g.fauna.respawn[i] != 0) fauna.place(i, tx, ty, i % 2 == 0 ? RIGHT : LEFT);
            else move(fauna, i, tx, ty, dt, FAUNA_SPEED * worldSpeed * dt, 1f, i % 2 == 0 ? RIGHT : LEFT);
        }
        fauna.count = n;

        n = g.fauna.mounts;
        for (int i = 0; i < n; i++) {
            move(mounts, i, g.fauna.mountX[i], g.fauna.mountY[i], dt, Float.MAX_VALUE, follow, i % 2 == 0 ? RIGHT : LEFT);
        }
        mounts.count = n;
    }

    private static void move(Track t, int i, float tx, float ty, float dt, float maxStep, float follow, byte look) {
        if (i >= t.count) t.place(i, tx, ty, look);
        else if (dt > 0f) t.advance(i, tx, ty, dt, maxStep, follow);
    }

    /** Yugg şu an elinde kazmayla çalışıyor mu? */
    private static boolean isAtWork(Game g, int i) {
        YuggColonyManager p = g.people;
        if (p.sleeping[i] || p.mounted[i]) return false;
        byte state = p.getState(i);
        if (state == YuggColonyManager.STATE_HARVESTING || state == YuggColonyManager.STATE_BUILD_WORK
                || state == YuggColonyManager.STATE_LAIR_WORK) return true;
        if (p.getJobRole(i) != TileConstants.JOB_CRAFTER || p.getCarriedItemAmount(i) > 0) return false;
        int s = g.sites.at((int) Math.floor(p.getTilePosX(i)), (int) Math.floor(p.getTilePosY(i)));
        return s >= 0 && g.sites.built[s] && !g.sites.paused[s] && Sites.works(g.sites.type[s]);
    }
}

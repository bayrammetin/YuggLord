package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

import com.yugglord.core.Lang;

/**
 * Askerlerin verisi ve oyuncunun emirleri. Diziler YuggColonyManager ile aynı sıradadır; bir Yugg ayrılınca
 * onRemoved boşalan yeri doldurur. Yürüyüş ve ihtiyaçlar YuggColonyManager.soldier içindedir.
 */
public final class Army implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    /** Yakın dövüşçü ve cida fırlatan. 0: asker değil. */
    public static final byte GUARD = 1, THROWER = 2;
    public static final String[] NAMES = Lang.list("", "army.muhafiz", "army.cidaci");
    public static final byte[] WEAPON = {RESOURCE_NONE, ITEM_WAR_AXE, ITEM_CIDA}, ARMOR = {RESOURCE_NONE, ITEM_PLATE_ARMOR, ITEM_WOVEN_ARMOR};
    /** Kışladaki eğitim süresi: 20 ve 15 saniye. */
    public static final int[] TRAINING_TICKS = {0, 400, 300}, MAX_HP = {0, 140, 80};
    /** Bir kışlada aynı anda yetişen asker. */
    public static final int SLOTS = 2;
    public static final int QUEUE_MAX = 20;
    /** Normal modda canavarın geldiği ordu büyüklüğü. */
    public static final int READY_SIZE = 10;

    final byte[] kind = new byte[YuggColonyManager.MAX_YUGGS];
    final short[] hp = new short[YuggColonyManager.MAX_YUGGS];
    /** Eğitimden kalan süre; 0 ise asker hazırdır. */
    final short[] training = new short[YuggColonyManager.MAX_YUGGS];
    final boolean[] geared = new boolean[YuggColonyManager.MAX_YUGGS];
    final byte[] cooldown = new byte[YuggColonyManager.MAX_YUGGS];
    /** Askerin beklediği kare ve oyuncunun emriyle oraya yürüyüp yürümediği. */
    final int[] postX = new int[YuggColonyManager.MAX_YUGGS], postY = new int[YuggColonyManager.MAX_YUGGS];
    final boolean[] marching = new boolean[YuggColonyManager.MAX_YUGGS];
    /** Saldırılması emredilen canavarın numarası; 0 ise asker kendisi seçer. */
    final int[] foe = new int[YuggColonyManager.MAX_YUGGS];
    /** Emir: savunma (gördüğüne hücum), saldırı (nerede olursa olsun) veya sabit kal (yalnız karşılık verir). */
    public static final byte DEFEND = 0, ATTACK = 1, HOLD = 2;
    byte[] stance = new byte[YuggColonyManager.MAX_YUGGS];
    /** Yaralanan askerin karşılık vereceği adımlar. */
    transient byte[] angry = new byte[YuggColonyManager.MAX_YUGGS];
    private static final byte ANGRY = 80;
    private final int[] queue = new int[3];
    public int lost;
    /** Oyuncunun seçimi kayda girmez. */
    private transient boolean[] selected = new boolean[YuggColonyManager.MAX_YUGGS];
    /** Vurulan askerin yavaşladığı adımlar. */
    transient byte[] stagger = new byte[YuggColonyManager.MAX_YUGGS];
    static final float STAGGER_SPEED = .6f;
    /** Kırbacın savurduğu asker bu kadar adım havada kalır; hızı giderek azalır, toplam yaklaşık bir buçuk kare gider. */
    static final int FLING = 10;
    static final float FLING_SPEED = .27f;
    transient byte[] fling = new byte[YuggColonyManager.MAX_YUGGS];
    transient float[] flingX = new float[YuggColonyManager.MAX_YUGGS], flingY = new float[YuggColonyManager.MAX_YUGGS];

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (stance == null) stance = new byte[YuggColonyManager.MAX_YUGGS];
        angry = new byte[YuggColonyManager.MAX_YUGGS];
        selected = new boolean[YuggColonyManager.MAX_YUGGS];
        stagger = new byte[YuggColonyManager.MAX_YUGGS];
        fling = new byte[YuggColonyManager.MAX_YUGGS];
        flingX = new float[YuggColonyManager.MAX_YUGGS];
        flingY = new float[YuggColonyManager.MAX_YUGGS];
    }

    /** Savrulmanın geçen kısmı: 0 yeni savruldu, 1 yere indi veya savrulmuyor. */
    public float flingProgress(int i) { return 1f - fling[i] / (float) FLING; }

    /** Vuruş parlaması: 1 yeni vuruldu, 0 parlamıyor. */
    public float flashOf(int i) { return Math.max(0, stagger[i] - Siege.STAGGER + Siege.FLASH) / (float) Siege.FLASH; }

    public byte kindOf(int i) { return kind[i]; }
    public int getHp(int i) { return hp[i]; }
    public boolean isTraining(int i) { return training[i] > 0; }
    public int trainingPercent(int i) { return kind[i] == 0 ? 0 : 100 - 100 * training[i] / TRAINING_TICKS[kind[i]]; }
    public boolean isSelected(int i) { return selected[i]; }
    public boolean isMarching(int i) { return marching[i]; }
    /** Korhan'ın sunuları askerleri güçlendirir. */
    public static int maxHp(Game g, int k) { return Math.round(MAX_HP[k] * (100 + g.demand.soldierBonus()) / 100f); }
    static int damage(Game g, int k) { return Math.round(DAMAGE[k] * (100 + g.demand.soldierBonus()) / 100f); }

    /** Eğitimi bitmiş asker. */
    public boolean isReady(Game g, int i) { return g.people.getJobRole(i) == JOB_SOLDIER && training[i] == 0; }

    /** Eğitimi bitmiş askerler; k 0 ise her tür. */
    public int count(Game g, int k) {
        int n = 0;
        if (g.people.getJobCount(JOB_SOLDIER) > 0) for (int i = 0; i < g.people.getYuggCount(); i++) if (isReady(g, i) && (k == 0 || kind[i] == k)) n++;
        return n;
    }

    public int trainees(Game g, int k) {
        int n = 0;
        if (g.people.getJobCount(JOB_SOLDIER) > 0) for (int i = 0; i < g.people.getYuggCount(); i++) if (training[i] > 0 && (k == 0 || kind[i] == k)) n++;
        return n;
    }

    public int queued(int k) { return queue[k]; }

    /** Depodaki silah ve zırhın yettiği asker. */
    public static int gearSets(Game g, int k) {
        return Math.min(g.store.getTotalStoredAcrossAll(WEAPON[k]), g.store.getTotalStoredAcrossAll(ARMOR[k]));
    }

    /** Eğitim sırasına asker ekler veya sıradan çıkarır; sıra depodaki donanımı aşamaz. İstenen sayı sığmadıysa false. */
    public boolean enqueue(Game g, int k, int delta) {
        int wanted = queue[k] + delta;
        queue[k] = Math.clamp(wanted, 0, Math.min(QUEUE_MAX, gearSets(g, k)));
        return queue[k] == wanted;
    }

    /** Kışlada yer, depoda donanım ve boşta Yugg varsa sıradaki askeri eğitime alır. */
    void tick(Game g) {
        if (g.time % 10 != 0 || queue[GUARD] + queue[THROWER] == 0) return;
        for (int k = GUARD; k <= THROWER; k++) queue[k] = Math.min(queue[k], gearSets(g, k)); // Kuleler cida harcayabilir
        for (int b = 0; b < g.sites.size; b++) {
            if (g.sites.type[b] != Sites.BARRACKS || !g.sites.built[b] || g.sites.paused[b] || g.people.recruitsAt(b) >= SLOTS) continue;
            byte k = queue[THROWER] > queue[GUARD] ? THROWER : GUARD; // Sırası uzun olan önce
            if (queue[k] == 0) return;
            int i = g.people.recruit(g.sites, b);
            if (i < 0) return;
            int x = g.sites.x[b], y = g.sites.y[b];
            g.store.withdrawNearest(x, y, WEAPON[k], 1);
            g.store.withdrawNearest(x, y, ARMOR[k], 1);
            clear(i);
            kind[i] = k;
            training[i] = (short) TRAINING_TICKS[k];
            hp[i] = (short) maxHp(g, k);
            queue[k]--;
        }
    }

    private void clear(int i) {
        kind[i] = cooldown[i] = stagger[i] = fling[i] = stance[i] = angry[i] = 0;
        hp[i] = training[i] = 0;
        geared[i] = marching[i] = selected[i] = false;
        foe[i] = 0;
    }

    void onRemoved(int i, int last) {
        kind[i] = kind[last];
        hp[i] = hp[last];
        training[i] = training[last];
        geared[i] = geared[last];
        cooldown[i] = cooldown[last];
        postX[i] = postX[last];
        postY[i] = postY[last];
        marching[i] = marching[last];
        foe[i] = foe[last];
        selected[i] = selected[last];
        stagger[i] = stagger[last];
        fling[i] = fling[last];
        stance[i] = stance[last];
        angry[i] = angry[last];
        flingX[i] = flingX[last];
        flingY[i] = flingY[last];
        clear(last);
    }

    // --- Savaş (Siege çağırır) ---

    static final int[] DAMAGE = {0, 14, 11}, COOLDOWN = {0, 22, 34};
    static final float[] RANGE = {0, 2f, 5.8f}, SIGHT = {0, 7f, 8f};
    /** Sabit duran muhafız, erişimi kendisinden uzun olan canavara da karşılık verebilsin. */
    static final float RETALIATE = 3.2f;
    /** Zırhın geçirdiği hasar, yüzde olarak. */
    private static final int[] TAKEN = {100, 65, 85};

    int nearestSoldier(Game g, float x, float y, float range) {
        if (g.people.getJobCount(JOB_SOLDIER) == 0) return -1;
        int best = -1;
        float bestDist = range * range;
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            if (!isReady(g, i)) continue;
            float dx = g.people.getTilePosX(i) - x, dy = g.people.getTilePosY(i) - y, d = dx * dx + dy * dy;
            if (d > bestDist) continue;
            bestDist = d;
            best = i;
        }
        return best;
    }

    void hurtArea(Game g, float x, float y, float radius, int damage) {
        for (int i = g.people.getYuggCount() - 1; i >= 0; i--) {
            float dx = g.people.getTilePosX(i) - x, dy = g.people.getTilePosY(i) - y;
            if (!isReady(g, i) || dx * dx + dy * dy > radius * radius) continue;
            hp[i] -= (short) (damage * TAKEN[kind[i]] / 100);
            stagger[i] = Siege.STAGGER;
            angry[i] = ANGRY;
            if (hp[i] > 0) continue;
            lost++;
            g.deaths++;
            g.emit(WorldEvents.EVT_SOLDIER_DIES, g.people.getTilePosX(i), g.people.getTilePosY(i), RESOURCE_NONE, 1, kind[i]);
            g.people.fall(g, i);
        }
    }

    /** Merkezin çevresindeki askerleri dışarı savurur. */
    void flingArea(Game g, float x, float y, float radius) {
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            float dx = g.people.getTilePosX(i) - x, dy = g.people.getTilePosY(i) - y, d = (float) Math.hypot(dx, dy);
            if (!isReady(g, i) || d > radius) continue;
            if (d < .1f) { // Tam altındaki asker rastgele değil, sırasına göre bir yöne gider
                dx = (float) Math.cos(i * 2.4);
                dy = (float) Math.sin(i * 2.4);
                d = 1f;
            }
            flingX[i] = dx / d * FLING_SPEED;
            flingY[i] = dy / d * FLING_SPEED;
            fling[i] = FLING;
        }
    }

    /** Saldırı yokken yaralar kapanır. */
    void rest(Game g) {
        if (g.people.getJobCount(JOB_SOLDIER) > 0) for (int i = 0; i < g.people.getYuggCount(); i++) if (isReady(g, i) && hp[i] < maxHp(g, kind[i])) hp[i]++;
    }

    /** Son vuruştan beri geçen adım. */
    public int strikeAge(int i) { return COOLDOWN[kind[i]] - cooldown[i]; }

    /** Eğitimi atlayıp hazır asker yapar. */
    void enlist(Game g, int i, byte k) {
        clear(i);
        kind[i] = k;
        hp[i] = (short) maxHp(g, k);
        geared[i] = true;
        rally(g, i, 32, 36);
    }

    void healAll(Game g) {
        for (int i = 0; i < g.people.getYuggCount(); i++) if (isReady(g, i)) hp[i] = (short) maxHp(g, kind[i]);
    }

    /** Seçili askerlere canavara saldırma emri. */
    public boolean charge(Game g, int beastId) {
        boolean any = false;
        for (int i = 0; i < g.people.getYuggCount(); i++) if (selected[i]) {
            foe[i] = beastId;
            marching[i] = false;
            any = true;
        }
        return any;
    }

    // --- Seçim ve emirler ---

    public int selectedCount() {
        int n = 0;
        for (boolean s : selected) if (s) n++;
        return n;
    }

    public int selectedCount(int k) {
        int n = 0;
        for (int i = 0; i < selected.length; i++) if (selected[i] && kind[i] == k) n++;
        return n;
    }

    public void clearSelection() { java.util.Arrays.fill(selected, false); }

    public void select(Game g, int i) { if (isReady(g, i)) selected[i] = true; }

    /** Dünya koordinatındaki dikdörtgenin içindeki askerleri seçer. */
    public void selectArea(Game g, float x0, float y0, float x1, float y1) {
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            float x = g.people.getTilePosX(i), y = g.people.getTilePosY(i);
            if (x >= x0 && x <= x1 && y >= y0 && y <= y1) select(g, i);
        }
    }

    public void selectAll(Game g) {
        for (int i = 0; i < g.people.getYuggCount(); i++) select(g, i);
    }

    public int stanceOf(int i) { return stance[i]; }

    /** Seçili askerlerin ortak emri; karışıksa -1. */
    public int selectedStance() {
        int found = -1;
        for (int i = 0; i < selected.length; i++) {
            if (!selected[i]) continue;
            if (found >= 0 && found != stance[i]) return -1;
            found = stance[i];
        }
        return found;
    }

    public void setStance(Game g, byte s) {
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            if (!selected[i]) continue;
            stance[i] = s;
            if (s != HOLD) continue;
            foe[i] = 0;
            marching[i] = false;
            stayHere(g, i);
        }
    }

    /** Bulunduğu kare askerin yeni bekleme yeri olur. */
    void stayHere(Game g, int i) {
        postX[i] = (int) Math.floor(g.people.getTilePosX(i));
        postY[i] = (int) Math.floor(g.people.getTilePosY(i));
    }

    /** Seçili askerlerin yürüyeceği kareler; who[n] askeri (x[n], y[n]) karesine gider. */
    public static final class Formation {
        public final int[] who, x, y;
        public int size;

        private Formation(int n) {
            who = new int[n];
            x = new int[n];
            y = new int[n];
        }

        private boolean taken(int tx, int ty) {
            for (int n = 0; n < size; n++) if (x[n] == tx && y[n] == ty) return true;
            return false;
        }
    }

    /**
     * Başlangıçla bitiş aynı karedeyse askerler o karenin çevresine toplanır (muhafızlar ortada). Sürüklenen çizgide
     * ise çizgi boyunca yayılır; sığmayanlar arkaya yeni sıra kurar, muhafızlar ön sırada durur.
     */
    public Formation formation(Game g, int x0, int y0, int x1, int y1) {
        Formation f = new Formation(selectedCount());
        float dx = x1 - x0, dy = y1 - y0, length = (float) Math.hypot(dx, dy);
        int[] order = new int[f.who.length];
        int n = 0;
        float midX = 0, midY = 0;
        for (int k = GUARD; k <= THROWER; k++) for (int i = 0; i < g.people.getYuggCount(); i++) {
            if (!selected[i] || kind[i] != k) continue;
            order[n++] = i;
            midX += g.people.getTilePosX(i);
            midY += g.people.getTilePosY(i);
        }
        if (n == 0) return f;
        if (length < 1f) {
            for (int m = 0; m < n; m++) if (!place(g, f, order[m], x0, y0)) break;
            return f;
        }
        float ux = dx / length, uy = dy / length, backX = -uy, backY = ux;
        // Arka sıralar askerlerin geldiği tarafa kurulur
        if ((midX / n - x0) * backX + (midY / n - y0) * backY < 0) {
            backX = -backX;
            backY = -backY;
        }
        int perRow = (int) length + 1;
        for (int row = 0, from = 0; from < n; row++, from += perRow) {
            int count = Math.min(perRow, n - from);
            // Yolları çaprazlaşmasın diye sıradakiler çizgi yönündeki yerlerine göre dizilir
            for (int a = from + 1; a < from + count; a++) {
                int moved = order[a], b = a;
                float at = along(g, moved, ux, uy);
                for (; b > from && along(g, order[b - 1], ux, uy) > at; b--) order[b] = order[b - 1];
                order[b] = moved;
            }
            for (int m = 0; m < count; m++) {
                float t = count == 1 ? length / 2 : length * m / (count - 1);
                if (!place(g, f, order[from + m], Math.round(x0 + ux * t + backX * row), Math.round(y0 + uy * t + backY * row))) return f;
            }
        }
        return f;
    }

    private static float along(Game g, int i, float ux, float uy) {
        return g.people.getTilePosX(i) * ux + g.people.getTilePosY(i) * uy;
    }

    /** Askeri istenen kareye, doluysa en yakın boş kareye yazar. */
    private static boolean place(Game g, Formation f, int who, int wx, int wy) {
        for (int s = nextSlot(g, wx, wy, 0); s >= 0; s = nextSlot(g, wx, wy, s + 1)) {
            int x = wx + SPIRAL_X[s], y = wy + SPIRAL_Y[s];
            if (f.taken(x, y)) continue;
            f.who[f.size] = who;
            f.x[f.size] = x;
            f.y[f.size++] = y;
            return true;
        }
        return false;
    }

    /** Seçili askerleri dizilişteki yerlerine yollar. */
    public boolean march(Game g, Formation f) {
        for (int n = 0; n < f.size; n++) {
            int i = f.who[n];
            postX[i] = f.x[n];
            postY[i] = f.y[n];
            marching[i] = true;
            foe[i] = 0;
        }
        return f.size > 0;
    }

    public boolean march(Game g, int wx, int wy) { return march(g, formation(g, wx, wy, wx, wy)); }

    /** Seçili askerler görevi bırakır, donanımları depoya döner. */
    public int dismiss(Game g) {
        int n = 0;
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            if (!selected[i]) continue;
            int x = (int) g.people.getTilePosX(i), y = (int) g.people.getTilePosY(i);
            g.store.depositNearest(x, y, WEAPON[kind[i]], 1);
            g.store.depositNearest(x, y, ARMOR[kind[i]], 1);
            clear(i);
            g.people.discharge(i);
            n++;
        }
        return n;
    }

    private static final int SPREAD = 441;
    private static final byte[] SPIRAL_X = new byte[SPREAD], SPIRAL_Y = new byte[SPREAD];

    static {
        for (int n = 0, r = 0; r <= 10; r++) for (int y = -r; y <= r; y++) for (int x = -r; x <= r; x++) {
            if (Math.max(Math.abs(x), Math.abs(y)) != r) continue;
            SPIRAL_X[n] = (byte) x;
            SPIRAL_Y[n++] = (byte) y;
        }
    }

    private static int nextSlot(Game g, int wx, int wy, int from) {
        for (int s = from; s < SPREAD; s++) {
            int x = wx + SPIRAL_X[s], y = wy + SPIRAL_Y[s];
            if (!Pathfinder.isHardObstacle(g.world, x, y) && !Pathfinder.isSurfaceBoulder(g.world, x, y)) return s;
        }
        return -1;
    }

    /** Yeni yapının altında kalan bekleme yerlerini kapının önüne taşır. */
    void clearPosts(Game g, int left, int top, int side, int frontX, int frontY) {
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            if (!isReady(g, i) || postX[i] < left || postX[i] >= left + side || postY[i] < top || postY[i] >= top + side) continue;
            rally(g, i, frontX, frontY);
        }
    }

    /** Yeni asker kışlanın önünde boş bir yer bulur. */
    void rally(Game g, int i, int wx, int wy) {
        for (int s = nextSlot(g, wx, wy, 0); s >= 0; s = nextSlot(g, wx, wy, s + 1)) {
            int x = wx + SPIRAL_X[s], y = wy + SPIRAL_Y[s];
            boolean taken = false;
            for (int j = 0; j < g.people.getYuggCount() && !taken; j++) taken = j != i && isReady(g, j) && postX[j] == x && postY[j] == y;
            if (taken) continue;
            postX[i] = x;
            postY[i] = y;
            return;
        }
        postX[i] = wx;
        postY[i] = wy;
    }
}

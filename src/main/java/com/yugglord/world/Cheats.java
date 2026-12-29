package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/** Geliştirici modunun kısayolları. Yalnızca oyuncu ayarlardan modu açınca çağrılır; olağan oyunu değiştirmez. */
public final class Cheats {
    private Cheats() {}

    /** Süreyi atlar. Oyun biterse veya lütuf seçimi açılırsa durur; geçen adımı döner. */
    public static int skip(Game g, int ticks) {
        int done = 0;
        while (done < ticks && !g.gameOver && !g.demand.hasPendingBlessingChoice()) {
            g.tick();
            done++;
        }
        return done;
    }

    /** İlk depoyu son seviyeye çıkarır ve her ürünü en az bu miktara tamamlar. */
    public static void stock(Game g, int amount) {
        g.store.setLevel(0, (byte) 3);
        for (byte k = 1; k <= LAST_ITEM; k++) {
            if (k == ITEM_SLAG) continue;
            int missing = amount - g.store.getTotalStoredAcrossAll(k);
            if (missing > 0) g.store.depositNearest(32, 32, k, missing);
        }
    }

    /** Eksik malzeme, kurban ve yapı sayılmış olur; sunu bir sonraki adımda olağan yoldan tamamlanır. */
    public static void finishOffering(Game g) {
        CentralAltar altar = g.world.getCentralAltar();
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) if (g.demand.remaining(k) > 0) altar.offerMaterial(k, g.demand.remaining(k));
        if (g.demand.sacrificesLeft() > 0) altar.sacrificeYuggs(g.demand.sacrificesLeft());
        g.demand.structureQuota = Math.min(g.demand.structureQuota, g.sites.monumentScore());
    }

    public static void finishBuildings(Game g) {
        for (int i = 0; i < g.sites.size; i++) g.sites.completeBuild(i);
        for (int i = 0; i < g.store.getStorageCount(); i++) if (!g.store.isStorageBuilt(i)) g.store.completeBuild(i);
        for (int i = 0; i < g.mines.getMineCount(); i++) if (!g.mines.isMineBuilt(i)) g.mines.completeBuild(i);
        g.roads.finishAll(g);
    }

    public static void addYuggs(Game g, int n) {
        for (int i = 0; i < n && g.people.getYuggCount() < YuggColonyManager.MAX_YUGGS; i++) g.people.spawnYugg(32, 35, JOB_IDLE);
    }

    /** Kışla beklemeden donanımlı asker. */
    public static void addSoldiers(Game g, byte kind, int n) {
        for (int k = 0; k < n && g.people.getYuggCount() < YuggColonyManager.MAX_YUGGS; k++) g.army.enlist(g, g.people.spawnYugg(32, 36, JOB_SOLDIER), kind);
    }

    /** Sırada saldırı varsa onun yerine bu canavar gelir. */
    public static void summon(Game g, byte beast) {
        if (g.siege.size < Siege.LIMIT / 2) g.siege.summon(g, beast);
    }

    /** Haritadaki canavarları yener; Golem yine sarsar, Dentra-mûn yine bölünür. */
    public static void slay(Game g) {
        for (int i = g.siege.size - 1; i >= 0; i--) g.siege.hurt(g, i, g.siege.hpOf(i));
    }

    /** Sununun süresini bitirir; Zor modda canavar gelir. */
    public static void endPatience(Game g) {
        g.demand.patienceTicks = Math.min(g.demand.patienceTicks, 1);
    }

    public static void heal(Game g) {
        g.siege.altarHp = Siege.ALTAR_HP;
        g.demand.wrath = 0;
        g.army.healAll(g);
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            g.people.hunger[i] = 0;
            g.people.energy[i] = 100;
            g.people.fear[i] = 0;
        }
    }
}

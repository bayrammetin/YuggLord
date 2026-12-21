package com.yugglord.world;

import java.io.Serializable;
import java.util.Random;
import static com.yugglord.world.TileConstants.*;

/** Complete state of one colony. No rendering or wall-clock dependencies. */
public final class Game implements Serializable {
    private static final long serialVersionUID = 1L;
    public final Random rng = new Random(421337L);
    public final WorldGrid world = new WorldGrid();
    public final StorageManager store = new StorageManager();
    public final MineManager mines = new MineManager();
    public final YuggColonyManager people = new YuggColonyManager();
    public final Sites sites = new Sites();
    public final Routes routes = new Routes();
    public final Fauna fauna = new Fauna();
    public final DivineDemand demand;
    public long time;
    public static final String[] HAZARDS = {"", "Gaz sızıntısı", "Magma cebi", "Su baskını"};
    public final byte[] hazard = new byte[MineManager.MAX_MINES];
    public final int[] downtime = new int[MineManager.MAX_MINES];

    private void geology() {
        for (int m = 0; m < mines.getMineCount(); m++) {
            if (downtime[m] > 0) {
                if (--downtime[m] == 0) hazard[m] = 0;
            } else if (mines.getMineLevel(m) >= 2 && mines.getTotalInsideWorkersInMine(m) > 0
                    && time % 1200 == 0 && rng.nextInt(3) == 0) {
                hazard[m] = (byte)(1 + rng.nextInt(3));
                int mx = mines.getMineWorldX(m), my = mines.getMineWorldY(m);
                downtime[m] = switch (hazard[m]) {
                    case 1 -> store.withdrawNearest(mx, my, ITEM_SALVE, 1) > 0 ? 20 : 160;
                    case 2 -> 240;
                    default -> 120;
                };
                announce(HAZARDS[hazard[m]]+"   •   Maden "+(m+1)+"   •   "+downtime[m]/20+" sn durdu");
            }
        }
    }

    void onMineSwapRemoved(int removed, int last) {
        if (removed < last) {
            hazard[removed] = hazard[last];
            downtime[removed] = downtime[last];
        }
        hazard[last] = 0;
        downtime[last] = 0;
        routes.onMineSwapRemoved(removed, last);
    }

    /** Leave space for incoming processed items and newly unlocked ores across all active storages. */
    int stockLimit(byte item) {
        int totalCap = Math.max(STORAGE_CAPACITY_LVL1, store.getTotalCapacityAcrossAll());
        int limit = item <= RESOURCE_WILD_MUSHROOM ? totalCap / 5 : totalCap / 12;
        return Math.max(limit, Math.min(totalCap / 2, demand.remaining(item)));
    }

    byte nextOre(int mine) {
        byte best = RESOURCE_NONE;
        int amount = 0;
        for (byte k=1; k<MAX_ITEM_TYPES; k++) {
            int n = mines.getReserveAmount(mine,k);
            int stored = store.getTotalStoredAcrossAll(k);
            if (n == 0 || stored >= stockLimit(k)) continue;
            if (demand.remaining(k) > stored) return k;
            if (n > amount) { best = k; amount = n; }
        }
        return best;
    }

    public int births, migrants, deaths, fled, obedience = 90, danger, raids;
    public String news = "";
    public long newsUntil;
    public int newestX, newestY;

    public Game(int lord) {
        Chunk start = world.initializeStartingWorld(rng);
        demand = new DivineDemand(lord, world.getCentralAltar());
        store.addStorageBuilding(world, Routes.DEPOT_X, Routes.DEPOT_Y);
        for (byte i = 1; i <= 4; i++) store.deposit(0, i, i == RESOURCE_WILD_MUSHROOM ? 50 : 80);
        for (int i = 0; i < 12; i++) people.spawnYugg(30+i%6, 33+i/6, JOB_IDLE);
        fauna.populate(start);
        announce("İlk sunu için İşçiler menüsünden sunak taşıyıcısı ata.");
    }

    public void announce(String s) { news = s; newsUntil = time + 180; }
    public int beds() { return 14 + sites.count[Sites.HOME] * 12; }

    public boolean sacrifice() {
        if (demand.sacrificesLeft() == 0 || people.getYuggCount() <= 3 || !people.sacrifice(this)) return false;
        world.getCentralAltar().sacrificeYuggs(1);
        deaths++;
        return true;
    }

    public void tick() {
        time++;
        if (time % 20 == 0) {
            people.needs(this);
            if (time % 120 == 0) sites.drain();
            if (time % 600 == 0 && people.getYuggCount() < Math.min(beds(), YuggColonyManager.MAX_YUGGS)) {
                if (people.getYuggCount() < 4 || time % 1200 != 0) {
                    people.spawnYugg(32, 37, JOB_IDLE);
                    migrants++;
                } else if (obedience >= 55 && store.hasEnoughAcrossAll(RESOURCE_WILD_MUSHROOM, 2)) {
                    store.withdrawNearest(32, 33, RESOURCE_WILD_MUSHROOM, 2);
                    people.spawnYugg(32, 33, JOB_IDLE);
                    births++;
                }
            }
        }
        geology();
        if (time % 4 == 0 || obedience >= 60 || (obedience >= 30 && time % 2 == 0)) mines.updateTick(downtime);
        routes.tick(this);
        people.updateGame(this);
        fauna.tick(this);
        if (demand.percent() == 100) {
            world.getCentralAltar().completeCurrentCycle();
            Chunk c = world.unlockRandomAdjacentChunk(rng);
            newestX = c.chunkX;
            newestY = c.chunkY;
            fauna.populate(c);
            demand.refresh();
            int n = demand.level();
            announce("Bölge açıldı  " + newestX + ", " + newestY + "    •    "
                    + (n < DivineDemand.GIFTS.length ? DivineDemand.GIFTS[n] : "İlahi lütuf"));
        }
    }
}

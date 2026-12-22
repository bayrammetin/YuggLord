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
    }

    /** Leave space for incoming processed items and newly unlocked ores across all active storages. */
    int stockLimit(byte item) {
        int totalCap = Math.max(STORAGE_CAPACITY_LVL1, store.getTotalCapacityAcrossAll());
        int limit = item <= RESOURCE_WILD_MUSHROOM ? totalCap / 5
                : (item == RESOURCE_COAL || item == ITEM_FUEL) ? totalCap / 8 : totalCap / 12;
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

    public static final byte DEFEAT_NONE = 0;
    public static final byte DEFEAT_COLONY_EXTINCT = 1;
    public static final byte DEFEAT_OBEDIENCE_COLLAPSE = 2;
    public static final byte DEFEAT_LORD_WRATH = 3;
    public static final int OBEDIENCE_COLLAPSE_THRESHOLD = 10;
    public static final int OBEDIENCE_COLLAPSE_TICKS = 600; // 20 TPS'de 30 saniye

    public int births, migrants, deaths, fled, obedience = 90, danger, raids;
    public boolean gameOver;
    public byte defeatReason;
    public int collapseTicks;
    public String news = "";
    public long newsUntil;
    public int newestX, newestY;

    public String defeatSummary() {
        return switch (defeatReason) {
            case DEFEAT_COLONY_EXTINCT -> "Kolonide hiç Yugg kalmadı.";
            case DEFEAT_OBEDIENCE_COLLAPSE -> "İtaat tamamen çöktü ve koloni dağıldı.";
            case DEFEAT_LORD_WRATH -> DivineDemand.NAMES[demand.lord] + "'un sabrı tükendi.";
            default -> "";
        };
    }

    private void triggerDefeat(byte reason) {
        if (gameOver) return;
        gameOver = true;
        defeatReason = reason;
        announce("KOLONİ DAĞILDI • " + defeatSummary());
    }

    private void applyWrathStrike() {
        demand.wrathStrikes++;
        demand.wrath = Math.min(DivineDemand.MAX_WRATH, demand.wrath + DivineDemand.WRATH_PER_STRIKE);
        people.applyWrathFearWave(14 + demand.wrath / 5);
        int mineCount = mines.getMineCount();
        if (mineCount > 0) {
            int chosen = -1;
            for (int m = 0; m < mineCount; m++) {
                if (mines.isMineBuilt(m) && downtime[m] == 0) {
                    chosen = m;
                    break;
                }
            }
            if (chosen < 0) {
                for (int m = 0; m < mineCount; m++) {
                    if (mines.isMineBuilt(m)) {
                        chosen = m;
                        break;
                    }
                }
            }
            if (chosen >= 0) {
                hazard[chosen] = (byte) (1 + rng.nextInt(3));
                downtime[chosen] = Math.max(downtime[chosen], 120);
            }
        }
        boolean demandedSacrifice = false;
        if (demand.wrath >= 40 && demand.forcedSacrifices == 0) {
            demand.sacrifices++;
            demand.forcedSacrifices++;
            demandedSacrifice = true;
        }
        String suffix = demandedSacrifice ? " • Zorunlu kurban istendi!" : " • Korku dalgası ve sarsıntı!";
        announce(DivineDemand.NAMES[demand.lord] + " öfkeleniyor! (%" + demand.wrath + ")" + suffix);
        if (demand.wrath >= DivineDemand.MAX_WRATH) {
            triggerDefeat(DEFEAT_LORD_WRATH);
        }
    }

    private void updatePatienceAndWrath() {
        if (gameOver || demand.level() >= DivineDemand.ASCENSION) return;
        if (demand.patienceTicks > 0) {
            demand.patienceTicks--;
            if (demand.patienceTicks == 600) {
                announce(DivineDemand.NAMES[demand.lord] + " sabırsızlanıyor • Sunu için 30 sn kaldı!");
            } else if (demand.patienceTicks == 0) {
                applyWrathStrike();
                demand.wrathCooldownTicks = DivineDemand.WRATH_INTERVAL_TICKS;
            }
        } else {
            if (--demand.wrathCooldownTicks <= 0) {
                demand.wrathCooldownTicks = DivineDemand.WRATH_INTERVAL_TICKS;
                applyWrathStrike();
            }
        }
    }

    private void checkFailStates() {
        if (gameOver) return;
        if (people.getYuggCount() == 0) {
            triggerDefeat(DEFEAT_COLONY_EXTINCT);
            return;
        }
        if (obedience < OBEDIENCE_COLLAPSE_THRESHOLD) {
            collapseTicks++;
            if (collapseTicks == 200) {
                announce("İtaat çöküyor! Koloni dağılmak üzere!");
            }
            if (collapseTicks >= OBEDIENCE_COLLAPSE_TICKS) {
                triggerDefeat(DEFEAT_OBEDIENCE_COLLAPSE);
            }
        } else {
            collapseTicks = Math.max(0, collapseTicks - 2);
        }
    }

    public Game(int lord) {
        Chunk start = world.initializeStartingWorld(rng);
        demand = new DivineDemand(lord, world.getCentralAltar());
        store.addStorageBuilding(world, Routes.DEPOT_X, Routes.DEPOT_Y);
        for (byte i = 1; i <= 4; i++) store.deposit(0, i, i == RESOURCE_WILD_MUSHROOM ? 50 : 80);
        store.deposit(0, RESOURCE_COAL, 24);
        for (int i = 0; i < 12; i++) people.spawnYugg(30+i%6, 33+i/6, JOB_IDLE);
        fauna.populate(start);
        announce("İlk sunu için İşçiler menüsünden sunak taşıyıcısı ata.");
    }

    public void announce(String s) { news = s; newsUntil = time + 180; }
    public int beds() { return 14 + sites.count[Sites.HOME] * 12; }

    /**
     * Aktif şantiyelerin henüz depodan çekilmemiş (ve işçilerin sırtında yolda olmayan) kalan malzeme ihtiyacını hesaplar,
     * yeni bir şantiye kurmak için depolarda yeterli serbest mermer ve bazalt olup olmadığını doğrular.
     */
    public boolean canAffordBlueprint(int marbleCost, int basaltCost) {
        int pendingMarble = 0;
        int pendingBasalt = 0;
        for (int i = 0; i < sites.size; i++) {
            if (!sites.built[i]) {
                pendingMarble += sites.marbleNeed[i];
                pendingBasalt += sites.basaltNeed[i];
            }
        }
        for (int i = 0; i < store.getStorageCount(); i++) {
            if (!store.isStorageBuilt(i)) {
                pendingMarble += store.marbleNeed[i];
                pendingBasalt += store.basaltNeed[i];
            }
        }
        for (int i = 0; i < mines.getMineCount(); i++) {
            if (!mines.isMineBuilt(i)) {
                pendingMarble += mines.marbleNeed[i];
                pendingBasalt += mines.basaltNeed[i];
            }
        }
        pendingMarble = Math.max(0, pendingMarble - people.carriedForBlueprints(RESOURCE_MARBLE));
        pendingBasalt = Math.max(0, pendingBasalt - people.carriedForBlueprints(RESOURCE_BASALT));
        return store.getTotalStoredAcrossAll(RESOURCE_MARBLE) >= pendingMarble + marbleCost
                && store.getTotalStoredAcrossAll(RESOURCE_BASALT) >= pendingBasalt + basaltCost;
    }

    public boolean sacrifice() {
        if (gameOver || demand.sacrificesLeft() == 0 || people.getYuggCount() == 0 || !people.sacrifice(this)) return false;
        world.getCentralAltar().sacrificeYuggs(1);
        deaths++;
        if (demand.wrath > 0) demand.wrath = Math.max(0, demand.wrath - 10);
        if (people.getYuggCount() == 0) triggerDefeat(DEFEAT_COLONY_EXTINCT);
        return true;
    }

    public void tick() {
        if (gameOver) return;
        time++;
        if (time % 20 == 0) {
            people.needs(this);
            sites.refreshFuelFlags(this);
            if (!gameOver && people.getYuggCount() > 0 && obedience >= OBEDIENCE_COLLAPSE_THRESHOLD
                    && time % 600 == 0 && people.getYuggCount() < Math.min(beds(), YuggColonyManager.MAX_YUGGS)) {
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
        boolean wrathMineSlow = demand.wrath >= 40 && time % 2 != 0;
        if (!wrathMineSlow && (time % 4 == 0 || obedience >= 60 || (obedience >= 30 && time % 2 == 0))) {
            mines.updateTick(downtime);
        }
        routes.tick(this);
        fauna.tick(this);
        people.updateGame(this);
        updatePatienceAndWrath();
        checkFailStates();
        if (!gameOver && demand.percent() == 100) {
            world.getCentralAltar().completeCurrentCycle();
            Chunk c = world.unlockRandomAdjacentChunk(rng);
            newestX = c.chunkX;
            newestY = c.chunkY;
            fauna.populate(c);
            demand.onCycleCompleted();
            int n = demand.level();
            announce("Bölge açıldı  " + newestX + ", " + newestY + "    •    "
                    + (n < DivineDemand.GIFTS.length ? DivineDemand.GIFTS[n] : "İlahi lütuf"));
        }
    }
}

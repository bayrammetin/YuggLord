package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import com.yugglord.core.Lang;
import java.io.Serializable;
import java.util.Random;
import static com.yugglord.world.TileConstants.*;

/** Complete state of one colony. No rendering or wall-clock dependencies. */
public final class Game implements Serializable {
    private static final long serialVersionUID = 1L;
    /** Klasik başlangıç haritası. */
    public static final long DEFAULT_SEED = 421337L;
    /** Harita ve simülasyon rastgeleliğinin başlangıç değeri. Eski kayıtlarda 0 olabilir. */
    public final long seed;
    /** Aynı dünya koduyla açılan yeni koloniler de ayrı otomatik kayıtlar alır. */
    final String colonyId = java.util.UUID.randomUUID().toString();
    public final Random rng;
    public final WorldGrid world = new WorldGrid();
    public final StorageManager store = new StorageManager();
    public final MineManager mines = new MineManager();
    public final YuggColonyManager people = new YuggColonyManager();
    public final Sites sites = new Sites();
    public final Fauna fauna = new Fauna();
    public Gardens gardens = new Gardens();
    public Roads roads = new Roads();
    public Wagons wagons = new Wagons();
    public Trade trade = new Trade();
    /** Yeni şölenin verilebileceği an. */
    long festivalReady;
    private Growth growth = new Growth();
    public Army army = new Army();
    public Siege siege = new Siege();
    /** Eski kayıtlarda 0, yani Normal. */
    public static final byte NORMAL = 0, PEACEFUL = 1, HARD = 2;
    public static final String[] DIFFICULTIES = Lang.list("game.normal", "game.bariscil", "game.zor");
    public static final int HARD_QUOTA_PERCENT = 150;
    public final byte difficulty;
    public final DivineDemand demand;
    public long time;
    public int ancientLoreCount;
    /** Başlangıç rehberinin adımı (Guide). */
    public byte guideStep;
    /** Eski kayıtlarda varsayılan false, böylece kapatılmış rehber yeniden açılmaz. */
    boolean guideHintsEnabled = true;
    public static final String[] HAZARDS = Lang.list("", "game.gazSizintisi", "game.magmaCebi", "game.suBaskini");
    public static final String[] RUIN_NAMES = Lang.list("game.kadimMahzen", "game.runluDikilitas", "game.sonmusKadimOcak");
    public static final String[] RUIN_LORE = Lang.list(
        "game.muhurluTasOdadanEski",
        "game.runlerDerinlerinUgultusunuYatistiriyor",
        "game.kulleriSogumusOcaktaNadir"
    );
    public static final String[] VEIN_HAZARDS = Lang.list("", "game.zehirliGazDamari", "game.kizginMagmaDamari", "game.kirilganFayDamari");
    public final byte[] hazard = new byte[MineManager.MAX_MINES];
    public final int[] downtime = new int[MineManager.MAX_MINES];

    private static final int RUIN_FORGE_COAL = 8;

    /** Harabe ödülünün depolarda kaplayacağı yer. */
    public static int ruinSpaceNeeded(Chunk c, int slot) {
        return c.getRuinRewardAmount(slot) + (c.getRuinKind(slot) == RUIN_FORGE ? RUIN_FORGE_COAL : 0);
    }

    public boolean inspectRuin(int wx, int wy) {
        if (gameOver) return false;
        Chunk c = world.getChunk(WorldGrid.toChunkCoord(wx), WorldGrid.toChunkCoord(wy));
        if (c == null) return false;
        int lx = WorldGrid.toLocalCoord(wx), ly = WorldGrid.toLocalCoord(wy);
        int slot = c.getRuinSlot(lx, ly);
        if (slot < 0 || c.isRuinInspected(slot)) return false;

        // Ödül tek seferliktir; sığmıyorsa harabe incelenmemiş kalır
        if (store.getTotalRemainingSpaceAcrossAll() < ruinSpaceNeeded(c, slot)) return false;
        c.markRuinInspected(slot);
        byte kind = c.getRuinKind(slot);
        byte rewardOre = c.getRuinRewardOre(slot);
        int rewardAmt = c.getRuinRewardAmount(slot);
        int stored = store.depositNearest(wx, wy, rewardOre, rewardAmt);
        ancientLoreCount++;

        String bonusText;
        switch (kind) {
            case RUIN_OBELISK -> {
                demand.patienceTicks = Math.min(demand.maxPatienceTicks, demand.patienceTicks + 900);
                demand.wrath = Math.max(0, demand.wrath - 10);
                people.applyCalmWave(20, 10);
                bonusText = t("game.sabir45SnOfke");
            }
            case RUIN_FORGE -> {
                int coalStored = store.depositNearest(wx, wy, RESOURCE_COAL, RUIN_FORGE_COAL);
                people.applyCalmWave(12, 6);
                bonusText = t("game.komurKorku12", coalStored);
            }
            default -> {
                people.applyCalmWave(10, 5);
                bonusText = t("game.korku10Itaat5");
            }
        }
        String name = RUIN_NAMES[Math.max(0, Math.min(RUIN_NAMES.length - 1, kind))];
        String lore = RUIN_LORE[Math.max(0, Math.min(RUIN_LORE.length - 1, kind))];
        int lorePct = Math.min(25, ancientLoreCount * 5);
        announce(t("game.incelendiKadimBilgiMaden", name, stored, getResourceDisplayName(rewardOre), lorePct), EVENT_TONE_RITUAL, wx, wy);
        triggerLordEvent(t("game.kadimBilgi", name, ancientLoreCount),
                lore,
                "+" + stored + " " + getResourceDisplayName(rewardOre) + " • " + bonusText,
                EVENT_TONE_RITUAL, LORD_EVENT_DURATION_TICKS);
        emit(WorldEvents.EVT_RUIN_INSPECTED, wx + 0.5f, wy + 0.5f, rewardOre, stored, kind);
        return true;
    }

    public int handMineTile(int wx, int wy) {
        if (gameOver) return 0;
        byte res = world.getSurfaceResourceTypeAt(wx, wy);
        int space = store.getTotalRemainingSpaceAcrossAll();
        if (res == RESOURCE_NONE || space <= 0) return 0;
        Chunk c = world.getChunk(WorldGrid.toChunkCoord(wx), WorldGrid.toChunkCoord(wy));
        if (c == null) return 0;
        int lx = WorldGrid.toLocalCoord(wx), ly = WorldGrid.toLocalCoord(wy);
        int rvSlot = c.getRichVeinSlot(lx, ly);
        if (rvSlot >= 0) {
            byte hazardType = c.getRichVeinHazard(rvSlot);
            byte bonusOre = c.getRichVeinBonusOre(rvSlot);
            short mined = c.mineSurfaceResource(lx, ly, (short) Math.min(10, space));
            if (mined > 0) {
                store.depositNearest(wx, wy, res, mined);
                int bonusStored = 0;
                if (bonusOre != RESOURCE_NONE && store.getTotalRemainingSpaceAcrossAll() > 0) {
                    bonusStored = store.depositNearest(wx, wy, bonusOre, 2);
                }
                int fearGain = demand.hasBlessing(Blessings.SEISMIC_SUPPORTS) ? 3 : 6;
                people.applyLocalFearWave(wx + 0.5f, wy + 0.5f, 5f, fearGain);
                emit(WorldEvents.EVT_HARVEST, wx + 0.5f, wy + 0.5f, res, mined, 1);
                emit(WorldEvents.EVT_VEIN_HAZARD, wx + 0.5f, wy + 0.5f, bonusOre, bonusStored, hazardType);
                String bonusMsg = bonusStored > 0 ? (" • +" + bonusStored + " " + getResourceDisplayName(bonusOre)) : "";
                announce(VEIN_HAZARDS[hazardType] + " • +" + mined + " " + getResourceDisplayName(res) + bonusMsg, EVENT_TONE_GOLD, wx, wy);
            }
            return mined;
        }
        short mined = c.mineSurfaceResource(lx, ly, (short) Math.min(5, space));
        if (mined > 0) {
            store.depositNearest(wx, wy, res, mined);
            emit(WorldEvents.EVT_HARVEST, wx + 0.5f, wy + 0.5f, res, mined, 1);
        }
        return mined;
    }

    private void geology() {
        boolean korhan = demand.lord == DivineDemand.LORD_KORHAN;
        boolean seismic = demand.hasBlessing(Blessings.SEISMIC_SUPPORTS);
        int minLevel = korhan ? 1 : 2;
        int interval = korhan ? 600 : 1200;
        int chanceDiv = (korhan ? 2 : 3) * (seismic ? 2 : 1);
        for (int m = 0; m < mines.getMineCount(); m++) {
            if (downtime[m] > 0) {
                if (--downtime[m] == 0) hazard[m] = 0;
            } else if (mines.getMineLevel(m) >= minLevel && mines.getTotalInsideWorkersInMine(m) > 0
                    && time % interval == 0 && rng.nextInt(chanceDiv) == 0) {
                hazard[m] = (byte)(1 + rng.nextInt(3));
                int mx = mines.getMineWorldX(m), my = mines.getMineWorldY(m);
                downtime[m] = switch (hazard[m]) {
                    case 1 -> store.withdrawNearest(mx, my, ITEM_SALVE, 1) > 0 ? 20 : 160;
                    case 2 -> 240;
                    default -> 120;
                };
                if (korhan) {
                    downtime[m] += 40;
                    people.applyWrathFearWave(8);
                }
                if (seismic) {
                    downtime[m] = Math.max(20, downtime[m] / 2);
                }
                announce(t("game.madenSnDurdu", HAZARDS[hazard[m]], (m+1), downtime[m]/20), EVENT_TONE_RED, mx, my);
                triggerLordEvent(t("game.madenKazasi", HAZARDS[hazard[m]]),
                        DivineDemand.accidentQuote(demand.lord),
                        t("game.madenSnDurdu2", (m + 1), (downtime[m] / 20), (korhan ? t("game.korku8") : "")),
                        EVENT_TONE_RED, LORD_EVENT_DURATION_TICKS);
                emit(WorldEvents.EVT_MINE_HAZARD, mx + 0.5f, my + 0.5f, RESOURCE_NONE, downtime[m] / 20, hazard[m]);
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
        int limit = item <= RESOURCE_WILD_MUSHROOM || Gardens.isCrop(item) ? totalCap / 5
                : (item == RESOURCE_COAL || item == ITEM_FUEL || item == ITEM_PULP) ? totalCap / 8 : totalCap / 12;
        return Math.max(limit, Math.min(totalCap / 2, demand.remaining(item)));
    }

    /** Önce sunu için eksik olan, sonra depoda tükenmek üzere olan, sonra madende en çok biriken cevher. */
    byte nextOre(int mine) {
        byte best = RESOURCE_NONE;
        int amount = 0;
        for (byte k=1; k<MAX_ITEM_TYPES; k++) {
            int n = mines.getReserveAmount(mine,k);
            int stored = store.getTotalStoredAcrossAll(k);
            if (n == 0 || stored >= stockLimit(k) || store.getRemainingSpaceFor(k) == 0) continue;
            if (demand.remaining(k) > stored) return k;
            if (stored < SCARCE_ORE) n += 1_000_000 - stored * 10_000; // Zincir, madende bekleyen cevher yüzünden durmasın
            if (n > amount) { best = k; amount = n; }
        }
        return best;
    }

    private static final int SCARCE_ORE = 30;

    public static final byte DEFEAT_NONE = 0;
    public static final byte DEFEAT_COLONY_EXTINCT = 1;
    public static final byte DEFEAT_OBEDIENCE_COLLAPSE = 2;
    public static final byte DEFEAT_LORD_WRATH = 3;
    public static final byte DEFEAT_ALTAR = 4;
    /** Lordun sabırsızlandığını söylediği an: son 30 saniye. */
    public static final int IMPATIENCE_TICKS = 600;
    public static final int OBEDIENCE_COLLAPSE_THRESHOLD = 10;
    public static final int OBEDIENCE_COLLAPSE_TICKS = 600; // 20 TPS'de 30 saniye
    public static final int MIRACLE_DURATION_TICKS = 600; // 20 TPS'de 30 saniye
    public static final int LORD_EVENT_DURATION_TICKS = 160; // 20 TPS'de 8 saniye
    public static final byte EVENT_TONE_NONE = 0, EVENT_TONE_GOLD = 1, EVENT_TONE_RED = 2, EVENT_TONE_RITUAL = 3, EVENT_TONE_MINT = 4;
    public static final int EVENT_LOG_CAPACITY = 32;
    public static final int NO_LOG_COORD = Integer.MIN_VALUE;

    public int births, migrants, deaths, fled, obedience = 90, danger, raids;
    public int miracleTicks;
    public int miracleDurationTicks = MIRACLE_DURATION_TICKS;
    public boolean gameOver;
    public byte defeatReason;
    public int collapseTicks;
    public String news = "";
    public long newsUntil;
    public String eventTitle = "", eventBody = "", eventEffect = "";
    public byte eventTone;
    public long eventUntil;
    public int newestX, newestY;
    private String[] logText = new String[EVENT_LOG_CAPACITY];
    private long[] logTick = new long[EVENT_LOG_CAPACITY];
    private byte[] logTone = new byte[EVENT_LOG_CAPACITY];
    private int[] logX = new int[EVENT_LOG_CAPACITY];
    private int[] logY = new int[EVENT_LOG_CAPACITY];
    private int logHead;
    private int logCount;
    private transient long lastUnrestLogTick = -1000L;
    private transient int logSerial;
    private transient int loadedSaveVersion = GameSave.CURRENT_FORMAT_VERSION;
    private transient WorldEvents events;

    public WorldEvents events() {
        if (events == null) events = new WorldEvents();
        return events;
    }

    private void ensureLogInitialized() {
        if (logText == null || logText.length != EVENT_LOG_CAPACITY
                || logTick == null || logTick.length != EVENT_LOG_CAPACITY
                || logTone == null || logTone.length != EVENT_LOG_CAPACITY
                || logX == null || logX.length != EVENT_LOG_CAPACITY
                || logY == null || logY.length != EVENT_LOG_CAPACITY) {
            logText = new String[EVENT_LOG_CAPACITY];
            logTick = new long[EVENT_LOG_CAPACITY];
            logTone = new byte[EVENT_LOG_CAPACITY];
            logX = new int[EVENT_LOG_CAPACITY];
            logY = new int[EVENT_LOG_CAPACITY];
            logHead = 0;
            logCount = 0;
        } else {
            logHead = Math.max(0, Math.min(EVENT_LOG_CAPACITY - 1, logHead));
            logCount = Math.max(0, Math.min(EVENT_LOG_CAPACITY, logCount));
        }
    }

    public void logEvent(String message, byte tone, int wx, int wy) {
        if (message == null || message.isEmpty()) return;
        ensureLogInitialized();
        if (logCount > 0) {
            int latest = logIndex(0);
            if (message.equals(logText[latest]) && (time - logTick[latest]) < 40) {
                return;
            }
        }
        int slot;
        if (logCount < EVENT_LOG_CAPACITY) {
            slot = (logHead + logCount) % EVENT_LOG_CAPACITY;
            logCount++;
        } else {
            slot = logHead;
            logHead = (logHead + 1) % EVENT_LOG_CAPACITY;
        }
        logText[slot] = message;
        logTick[slot] = time;
        logTone[slot] = tone;
        logX[slot] = wx;
        logY[slot] = wy;
        logSerial++;
    }

    /** Bu oturumda eklenen olay sayısı. Günlük 32 kayıtta dolduğu için yeni olaylar getLogCount ile ayırt edilemez. */
    public int getLogSerial() {
        return logSerial;
    }

    public int getLogCount() {
        ensureLogInitialized();
        return logCount;
    }

    private int logIndex(int reverseIndex) {
        return (logHead + logCount - 1 - reverseIndex + EVENT_LOG_CAPACITY) % EVENT_LOG_CAPACITY;
    }

    public String getLogText(int reverseIndex) {
        ensureLogInitialized();
        if (reverseIndex < 0 || reverseIndex >= logCount) return "";
        String t = logText[logIndex(reverseIndex)];
        return t == null ? "" : t;
    }

    public long getLogTick(int reverseIndex) {
        ensureLogInitialized();
        if (reverseIndex < 0 || reverseIndex >= logCount) return 0L;
        return logTick[logIndex(reverseIndex)];
    }

    public byte getLogTone(int reverseIndex) {
        ensureLogInitialized();
        if (reverseIndex < 0 || reverseIndex >= logCount) return EVENT_TONE_GOLD;
        return logTone[logIndex(reverseIndex)];
    }

    public int getLogWorldX(int reverseIndex) {
        ensureLogInitialized();
        if (reverseIndex < 0 || reverseIndex >= logCount) return NO_LOG_COORD;
        return logX[logIndex(reverseIndex)];
    }

    public int getLogWorldY(int reverseIndex) {
        ensureLogInitialized();
        if (reverseIndex < 0 || reverseIndex >= logCount) return NO_LOG_COORD;
        return logY[logIndex(reverseIndex)];
    }

    public boolean hasLogLocation(int reverseIndex) {
        return getLogWorldX(reverseIndex) != NO_LOG_COORD;
    }

    public int getLoadedSaveVersion() {
        return loadedSaveVersion == 0 ? GameSave.CURRENT_FORMAT_VERSION : loadedSaveVersion;
    }

    void emit(byte kind, float x, float y, byte item, int amount, int extra) {
        events().push(kind, x, y, item, amount, extra);
        if (kind == WorldEvents.EVT_BUILD_COMPLETE && amount == 0) { // Sur parçaları günlüğü doldurmasın
            logEvent(t("game.insaatTamamlandi"), EVENT_TONE_MINT, (int) x, (int) y);
        } else if (kind == WorldEvents.EVT_LAIR_RESOLVED) {
            logEvent(extra == 1 ? t("game.faunaYuvasiYatistirildi") : t("game.faunaYuvasiTemizlendi"), EVENT_TONE_MINT, (int) x, (int) y);
        } else if (kind == WorldEvents.EVT_FIGHT_OR_FLEE) {
            if (time - lastUnrestLogTick >= 100) {
                lastUnrestLogTick = time;
                logEvent(t("game.kolonidePanikHuzursuzlukCikti"), EVENT_TONE_RED, (int) x, (int) y);
            }
        }
    }

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (gardens == null) gardens = new Gardens(); // v0.6 kaydı
        if (roads == null) roads = new Roads(); // v0.8 kaydı
        if (wagons == null) wagons = new Wagons();
        if (trade == null) trade = new Trade();
        if (growth == null) growth = new Growth(); // v0.7 kaydı
        if (army == null) army = new Army();
        if (siege == null) siege = new Siege();
        if (news == null) news = "";
        if (eventTitle == null) eventTitle = "";
        if (eventBody == null) eventBody = "";
        if (eventEffect == null) eventEffect = "";
        miracleTicks = Math.max(0, miracleTicks);
        if (miracleDurationTicks <= 0) miracleDurationTicks = MIRACLE_DURATION_TICKS;
        eventUntil = Math.max(0, eventUntil);
        ancientLoreCount = Math.max(0, ancientLoreCount);
        lastUnrestLogTick = -1000L;
        loadedSaveVersion = GameSave.CURRENT_FORMAT_VERSION;
        ensureLogInitialized();
        syncBlessingBonuses();
    }

    void migrateAfterLoad(int saveFormatVersion) {
        this.loadedSaveVersion = saveFormatVersion;
        if (news == null) news = "";
        if (eventTitle == null) eventTitle = "";
        if (eventBody == null) eventBody = "";
        if (eventEffect == null) eventEffect = "";
        lastUnrestLogTick = -1000L;
        ensureLogInitialized();
        store.ensureMigrated();
        syncBlessingBonuses();
        Guide.restore(this);
        int replaced = sites.replaceFarms(this);
        if (replaced > 0) announce(t("game.baglarBahceOldu", replaced), EVENT_TONE_MINT, 32, 32);
        mines.growOld(this);
        int grown = store.growOld(this) + sites.growOld(this);
        if (grown > 0) announce(t("game.yapilarBuyudu", grown), EVENT_TONE_MINT, 32, 32);
        events().clear();
    }

    public void syncBlessingBonuses() {
        store.setBlessingModifiers(
                demand.hasBlessing(Blessings.DEEP_VAULTS) ? 40 : 0,
                demand.hasBlessing(Blessings.DEEP_VAULTS) ? 25 : 0,
                demand.hasBlessing(Blessings.PREFAB_MASONRY) ? 20 : 0);
        mines.setBlessingModifiers(
                demand.hasBlessing(Blessings.PREFAB_MASONRY) ? 20 : 0,
                demand.hasBlessing(Blessings.SEISMIC_SUPPORTS) ? 25 : 0);
    }

    public boolean chooseBlessing(byte blessingId) {
        if (gameOver || !demand.chooseBlessing(blessingId)) return false;
        syncBlessingBonuses();
        if (blessingId == Blessings.LORD_FAVOR) {
            demand.maxPatienceTicks = demand.maxPatienceTicks * 125 / 100;
            demand.patienceTicks = Math.min(demand.maxPatienceTicks, demand.patienceTicks * 125 / 100);
            demand.wrath = Math.max(0, demand.wrath - 20);
        } else if (blessingId == Blessings.BLOOD_FRENZY) {
            miracleDurationTicks = 400;
            miracleTicks = Math.max(miracleTicks, 400);
        }
        announce(t("game.lutufSecildi", Blessings.NAME[blessingId], Blessings.SHORT_EFFECT[blessingId]), EVENT_TONE_RITUAL, 32, 32);
        emit(WorldEvents.EVT_ALTAR_OFFER, 32.5f, 31.05f, RESOURCE_NONE, 0, 1);
        return true;
    }

    public int siteBuildCost(int siteType) {
        int base = Sites.COST[siteType];
        return demand.hasBlessing(Blessings.PREFAB_MASONRY) ? Math.min(base, Math.max(4, base * 80 / 100)) : base;
    }

    public int storageBuildCost() {
        return store.getEffectiveBuildCost();
    }

    public int mineBuildCost() {
        return mines.getEffectiveBuildCost();
    }

    /** Morya'nın bonusunu ekler; artan yüzdeler sonraki hasada kalır, böylece küçük hasatlarda kaybolmaz. */
    int moreFood(int amount) {
        foodRest += amount * demand.foodBonus();
        int extra = foodRest / 100;
        foodRest %= 100;
        return amount + extra;
    }
    private int foodRest;

    /** Ayin Coşkusu lütfu: hız ve üretim kısa süre artar. */
    public boolean isMiracleActive() { return miracleTicks > 0; }

    public int miracleSecondsLeft() { return (Math.max(0, miracleTicks) + 19) / 20; }

    public void triggerLordEvent(String title, String body, String effect, byte tone, int durationTicks) {
        eventTitle = title == null ? "" : title;
        eventBody = body == null ? "" : body;
        eventEffect = effect == null ? "" : effect;
        eventTone = tone;
        eventUntil = time + Math.max(20, durationTicks);
    }

    public boolean hasActiveLordEvent() {
        return time < eventUntil && eventTitle != null && !eventTitle.isEmpty();
    }

    public void dismissLordEvent() {
        eventUntil = 0;
    }

    public String defeatSummary() {
        return switch (defeatReason) {
            case DEFEAT_COLONY_EXTINCT -> t("game.kolonideHicYuggKalmadi");
            case DEFEAT_OBEDIENCE_COLLAPSE -> t("game.itaatTamamenCoktuVe");
            case DEFEAT_LORD_WRATH -> t("game.sabriTukendi", DivineDemand.GENITIVE[demand.lord]);
            case DEFEAT_ALTAR -> t("game.sunakYikildi");
            default -> "";
        };
    }

    void triggerDefeat(byte reason) {
        if (gameOver) return;
        gameOver = true;
        defeatReason = reason;
        announce(t("game.koloniDagildi", defeatSummary()), EVENT_TONE_RED, 32, 32);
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
                emit(WorldEvents.EVT_MINE_HAZARD, mines.getMineWorldX(chosen) + 0.5f,
                        mines.getMineWorldY(chosen) + 0.5f, RESOURCE_NONE, downtime[chosen] / 20, hazard[chosen]);
            }
        }
        boolean demandedSacrifice = false;
        if (demand.wrath >= 40 && demand.forcedSacrifices == 0) {
            demand.sacrifices++;
            demand.forcedSacrifices++;
            demandedSacrifice = true;
        }
        String suffix = demandedSacrifice ? t("game.zorunluKurbanIstendi") : t("game.korkuDalgasiVeSarsinti");
        announce(t("game.ofkeleniyor", DivineDemand.NAMES[demand.lord], demand.wrath, suffix), EVENT_TONE_RED, 32, 32);
        triggerLordEvent(t("game.ofkesi", DivineDemand.GENITIVE[demand.lord], demand.wrath),
                DivineDemand.wrathQuote(demand.lord),
                demandedSacrifice ? t("game.zorunluKurbanIstendiKorku") : t("game.korkuDalgasiVeMaden"),
                EVENT_TONE_RED, LORD_EVENT_DURATION_TICKS);
        emit(WorldEvents.EVT_LORD_WRATH, 32.5f, 31.4f, RESOURCE_NONE, demand.wrath, 0);
        if (demand.wrath >= DivineDemand.MAX_WRATH) {
            triggerDefeat(DEFEAT_LORD_WRATH);
        }
    }

    /** Barışçıl modda sununun süresi yoktur; ordu beklenirken ve canavar haritadayken süre durur. */
    public boolean patienceRuns() {
        return difficulty != PEACEFUL && !underAttack() && !siege.waitingForArmy(this);
    }

    /** Haritada canavar varken göç ve doğum durur. */
    public boolean underAttack() {
        return siege.size > 0;
    }

    int celebrateVictory() {
        return growth.celebrate(this);
    }

    private void updatePatienceAndWrath() {
        if (gameOver || demand.finished() || !patienceRuns()) return;
        // Coşku sabrı yarı hıza indirir; tamamen durdurmaz
        if (isMiracleActive() && time % 2 != 0) return;
        if (demand.patienceTicks > 0) {
            demand.patienceTicks--;
            if (demand.patienceTicks == IMPATIENCE_TICKS && !demand.patienceWarningIssued && demand.percent() < 100) {
                demand.patienceWarningIssued = true;
                announce(t("game.sabirsizlaniyorSunuIcin30", DivineDemand.NAMES[demand.lord]), EVENT_TONE_RED, 32, 32);
                triggerLordEvent(t("game.sabirsizlaniyor", DivineDemand.NAMES[demand.lord]),
                        DivineDemand.impatienceQuote(demand.lord),
                        t(difficulty == HARD && demand.level() >= 1 ? "siege.zorUyari" : "game.sunuIcin30Sn"),
                        EVENT_TONE_RED, LORD_EVENT_DURATION_TICKS);
                emit(WorldEvents.EVT_PATIENCE_WARNING, 32.5f, 31.4f, RESOURCE_NONE, 0, 0);
            } else if (demand.patienceTicks == 0) {
                applyWrathStrike();
                demand.wrathCooldownTicks = DivineDemand.WRATH_INTERVAL_TICKS;
                siege.onPatienceOver(this);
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
                announce(t("game.itaatCokuyorKoloniDagilmak"), EVENT_TONE_RED, 32, 32);
                triggerLordEvent(t("game.koloniCokusu"),
                        t("game.yuggLarItaatiYitiriyor"),
                        t("game.itaat10AcilenYemek"),
                        EVENT_TONE_RED, LORD_EVENT_DURATION_TICKS);
            }
            if (collapseTicks >= OBEDIENCE_COLLAPSE_TICKS) {
                triggerDefeat(DEFEAT_OBEDIENCE_COLLAPSE);
            }
        } else {
            collapseTicks = Math.max(0, collapseTicks - 2);
        }
    }

    /** Her çağrıda farklı ama başlangıç kaynakları yeterli bir haritayla yeni oyun kurar. */
    public static Game random(int lord) {
        return random(lord, NORMAL);
    }

    public static Game random(int lord, byte difficulty) {
        Random seeds = new Random();
        for (int i = 0; i < 200; i++) {
            Game g = withWorldCode(lord, seeds.nextLong(), difficulty);
            if (g != null) return g;
        }
        return new Game(lord, DEFAULT_SEED, difficulty);
    }

    /** Verilen tohum yeterli başlangıç kaynaklarına sahip değilse null döner. */
    public static Game withWorldCode(int lord, long code, byte difficulty) {
        Game g = new Game(lord, code, difficulty);
        return g.world.hasFairStart() ? g : null;
    }

    /** Eski, tohumsuz kayıtlar paylaşılabilir bir dünya kodu içermez. */
    public String worldCode() {
        return seed == 0 && colonyId == null ? null : Long.toString(seed);
    }

    public Game(int lord) {
        this(lord, DEFAULT_SEED);
    }

    public Game(int lord, long seed) {
        this(lord, seed, NORMAL);
    }

    public Game(int lord, long seed, byte difficulty) {
        this.seed = seed;
        this.difficulty = difficulty;
        rng = new Random(seed);
        if (seed != DEFAULT_SEED) world.shiftTerrain(new Random(~seed));
        Chunk start = world.initializeStartingWorld(rng);
        demand = new DivineDemand(lord, world.getCentralAltar(), difficulty == HARD ? HARD_QUOTA_PERCENT : 100);
        store.addStorageBuilding(world, 35, 32, Plot.WEST); // Kapısı sunağa bakar
        for (byte i = 1; i <= 4; i++) store.deposit(0, i, i == RESOURCE_WILD_MUSHROOM ? 50 : 80);
        store.deposit(0, RESOURCE_COAL, 24);
        store.resetFlow();
        for (int i = 0; i < 12; i++) people.spawnYugg(29+i%6, 33+i/6, JOB_IDLE);
        fauna.populate(start);
        announce(t("game.ilkSunuIcinIsciler"), EVENT_TONE_GOLD, 32, 32);
        triggerLordEvent(DivineDemand.introTitle(lord),
                DivineDemand.introBody(lord),
                DivineDemand.introEffect(lord),
                EVENT_TONE_GOLD, LORD_EVENT_DURATION_TICKS);
        events().clear();
    }

    public void announce(String s) {
        announce(s, EVENT_TONE_GOLD, NO_LOG_COORD, NO_LOG_COORD);
    }

    public void announce(String s, byte tone, int wx, int wy) {
        news = s;
        newsUntil = time + 180;
        logEvent(s, tone, wx, wy);
    }

    public int collectBottlenecks(String[] outMessages, byte[] outTones) {
        int max = Math.min(outMessages.length, outTones.length);
        int n = 0;
        int totalCap = store.getTotalCapacityAcrossAll();
        int remSpace = store.getTotalRemainingSpaceAcrossAll();
        if (n < max && remSpace == 0) {
            outMessages[n] = t("game.depolarDoluYeniDepo");
            outTones[n++] = EVENT_TONE_RED;
        } else if (n < max && totalCap > 0 && store.getTotalStoredAcrossAll() * 100 >= totalCap * 90) {
            outMessages[n] = t("game.depolar90DoluKapasite");
            outTones[n++] = EVENT_TONE_GOLD;
        }
        byte blocked = remSpace == 0 ? RESOURCE_NONE : itemWithoutSpace();
        if (n < max && blocked != RESOURCE_NONE) {
            outMessages[n] = t("game.urunIcinYerYok", getResourceDisplayName(blocked));
            outTones[n++] = EVENT_TONE_RED;
        }
        int noFuel = 0, slagJam = 0, activeWorkshops = 0;
        int slagLimit = Sites.slagLimit(this);
        for (int i = 0; i < sites.size; i++) {
            if (!sites.built[i] || sites.paused[i]) continue;
            if (Sites.works(sites.type[i])) activeWorkshops++;
            if (sites.type[i] == Sites.FOUNDRY) {
                if (sites.noFuel[i]) noFuel++;
                if (sites.slag[i] >= slagLimit) slagJam++;
            }
        }
        if (n < max && noFuel > 0) {
            outMessages[n] = t("game.yakitYokDokumhaneDurdu", noFuel);
            outTones[n++] = EVENT_TONE_RED;
        }
        if (n < max && slagJam > 0) {
            outMessages[n] = t("game.curufTikaliDokumhaneAtik", slagJam);
            outTones[n++] = EVENT_TONE_RED;
        }
        int hazMines = 0, mineReserve = 0;
        for (int m = 0; m < mines.getMineCount(); m++) {
            if (!mines.isMineBuilt(m)) continue;
            if (hazard[m] != 0) hazMines++;
            mineReserve += mines.getTotalReserveInMine(m);
        }
        if (n < max && hazMines > 0) {
            outMessages[n] = t("game.madenKazasiMadenDurdu", hazMines);
            outTones[n++] = EVENT_TONE_RED;
        }
        int food = store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM) + store.getTotalStoredAcrossAll(ITEM_MEAT);
        int foodNet = store.getNetPerMinute(RESOURCE_WILD_MUSHROOM) + store.getNetPerMinute(ITEM_MEAT);
        if (n < max && food < Math.max(8, people.getYuggCount())) {
            outMessages[n] = t("game.yiyecekKritikMantarAv", food);
            outTones[n++] = EVENT_TONE_RED;
        } else if (n < max && foodNet < 0) {
            outMessages[n] = t("game.yiyecekEksiliyorDk", foodNet);
            outTones[n++] = EVENT_TONE_GOLD;
        }
        if (n < max && mineReserve >= 20 && people.getJobCount(JOB_MINE_HAULER) + people.getJobCount(JOB_DROVER) + people.getJobCount(JOB_WAGONEER) == 0) {
            outMessages[n] = t("game.madenRezerviBekliyorMaden", mineReserve);
            outTones[n++] = EVENT_TONE_GOLD;
        }
        if (n < max && activeWorkshops > 0 && people.getJobCount(JOB_CRAFTER) == 0) {
            outMessages[n] = t("game.uretimIscisiYokAtolyeler");
            outTones[n++] = EVENT_TONE_GOLD;
        }
        boolean hasQuota = false;
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
            if (demand.remaining(k) > 0) {
                hasQuota = true;
                break;
            }
        }
        if (n < max && hasQuota && people.getJobCount(JOB_HAUL_TO_ALTAR) == 0) {
            outMessages[n] = t("game.sunakTasiyicisiYokSunu");
            outTones[n++] = EVENT_TONE_GOLD;
        }
        if (n < max && people.getYuggCount() >= beds()) {
            outMessages[n] = t("game.konutDoluYeniKonut", people.getYuggCount(), beds());
            outTones[n++] = EVENT_TONE_GOLD;
        }
        if (n < max) {
            for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
                int rem = demand.remaining(k);
                if (rem <= 0) continue;
                int net = store.getNetPerMinute(k);
                if (store.getTotalStoredAcrossAll(k) < rem && net < 0) {
                    outMessages[n] = t("game.azaliyorDk", getResourceDisplayName(k), net);
                    outTones[n++] = EVENT_TONE_GOLD;
                    break;
                }
            }
        }
        return n;
    }

    /** Koloninin topladığı, kazdığı veya ürettiği hâlde kabul eden depolarda yeri kalmayan ilk ürün. */
    public byte itemWithoutSpace() {
        for (byte k = 1; k <= LAST_ITEM; k++) {
            if (StorageManager.isStorable(k) && store.getRemainingSpaceFor(k) == 0 && isProduced(k)) return k;
        }
        return RESOURCE_NONE;
    }

    public boolean isProduced(byte item) {
        byte gatherer = YuggColonyManager.gathererFor(item);
        if (gatherer != JOB_IDLE && people.getJobCount(gatherer) > 0) return true;
        for (int i = 0; i < sites.size; i++) {
            if (sites.built[i] && !sites.paused[i] && sites.product[i] == item) return true;
        }
        for (int m = 0; m < mines.getMineCount(); m++) {
            if (mines.getReserveAmount(m, item) > 0) return true;
            for (int k = 0; k < mines.getUnlockedTunnelCount(m); k++) {
                if (mines.getTunnelAssignedWorkers(m, k) > 0 && mines.getTunnelResource(m, k) == item) return true;
            }
        }
        if (item == ITEM_PULP) return isProduced(ITEM_FIBER);
        if ((item == ITEM_MEAT || item == ITEM_CHITIN) && people.getJobCount(JOB_HUNTER) > 0) {
            for (int i = 0; i < sites.size; i++) if (sites.type[i] == Sites.BARN && sites.product[i] == ITEM_MEAT && sites.getTarget(i) > 0 && fauna.herd(i) > 1) return true;
        }
        for (int i = 0; i < gardens.size; i++) if (gardens.crop[i] == item && people.getFarmerCount(i) > 0) return true;
        return (item == ITEM_MEAT || item == ITEM_HIDE) && people.getJobCount(JOB_HUNTER) > 0;
    }

    public int beds() {
        int extraPerHome = demand.hasBlessing(Blessings.SANCTUARY_HYMN) ? 6 : 0;
        return demand.lord == DivineDemand.LORD_TASATA
                ? (18 + sites.count[Sites.HOME] * (18 + extraPerHome) + 9 * sites.homeUpgrades())
                : (14 + sites.count[Sites.HOME] * (12 + extraPerHome) + 6 * sites.homeUpgrades());
    }

    /**
     * Aktif şantiyelerin henüz depodan çekilmemiş (ve işçilerin sırtında yolda olmayan) kalan malzeme ihtiyacını hesaplar,
     * yeni bir şantiye kurmak için depolarda yeterli serbest mermer ve bazalt olup olmadığını doğrular.
     */
    public boolean canAffordBlueprint(int marbleCost, int basaltCost) {
        return missingBlueprintMaterial(marbleCost, basaltCost) == RESOURCE_NONE;
    }

    /** İnşa düğmesi ve rehber aynı serbest stok hesabını kullanır. */
    byte missingBlueprintMaterial(int marbleCost, int basaltCost) {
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
        if (store.getTotalStoredAcrossAll(RESOURCE_MARBLE) < pendingMarble + marbleCost) return RESOURCE_MARBLE;
        if (store.getTotalStoredAcrossAll(RESOURCE_BASALT) < pendingBasalt + basaltCost) return RESOURCE_BASALT;
        return RESOURCE_NONE;
    }

    public boolean sacrifice() {
        if (gameOver || demand.sacrificesLeft() == 0 || people.getYuggCount() == 0 || !people.sacrifice(this)) return false;
        world.getCentralAltar().sacrificeYuggs(1);
        deaths++;
        emit(WorldEvents.EVT_SACRIFICE, 32.5f, 31.2f, RESOURCE_NONE, 1, 0);
        if (demand.wrath > 0) {
            demand.wrath = Math.max(0, demand.wrath - (demand.hasBlessing(Blessings.LORD_FAVOR) ? 20 : 10));
        }
        if (people.getYuggCount() == 0) triggerDefeat(DEFEAT_COLONY_EXTINCT);
        return true;
    }

    public void tick() {
        if (gameOver) return;
        time++;
        store.tickFlow();
        if (miracleTicks > 0) miracleTicks--;
        demand.builtStructures = sites.monumentScore();
        if (time % 20 == 0) {
            people.needs(this);
            sites.refreshFuelFlags(this);
            growth.second(this);
        }
        geology();
        boolean wrathMineSlow = demand.wrath >= 40 && time % 2 != 0;
        if (!wrathMineSlow && (time % 4 == 0 || obedience >= 60 || (obedience >= 30 && time % 2 == 0))) {
            mines.updateTick(downtime, demand.lord, isMiracleActive(), time, demand.hasBlessing(Blessings.DEEP_DRILLS), this);
        }
        gardens.tick(this);
        fauna.tick(this);
        army.tick(this);
        people.updateGame(this);
        siege.tick(this);
        trade.tick(this);
        updatePatienceAndWrath();
        checkFailStates();
        if (!gameOver && !demand.finished() && demand.percent() == 100) {
            world.getCentralAltar().completeCurrentCycle();
            Chunk c = world.unlockRandomAdjacentChunk(rng);
            newestX = c.chunkX;
            newestY = c.chunkY;
            fauna.populate(c);
            demand.onCycleCompleted();
            siege.onCycle(this);
            demand.builtStructures = sites.monumentScore();
            int n = demand.level();
            String baseUnlock = n < DivineDemand.BASE_UNLOCKS.length ? DivineDemand.BASE_UNLOCKS[n] : "";
            String gift;
            if (!demand.finished()) {
                demand.offerBlessingChoices(rng, n);
                if (demand.hasBlessing(Blessings.BLOOD_FRENZY)) {
                    miracleDurationTicks = 400;
                    miracleTicks = Math.max(miracleTicks, 400);
                }
                gift = baseUnlock.isEmpty() ? t("game.1LutufSecimi") : (t("game.1Lutuf", baseUnlock));
            } else {
                gift = t("game.yukselis");
            }
            announce(t("game.bolgeAcildiHarabeZengin", newestX, newestY, gift),
                    EVENT_TONE_MINT, (newestX << CHUNK_SHIFT) + 32, (newestY << CHUNK_SHIFT) + 32);
            triggerLordEvent(DivineDemand.cycleTitle(demand.lord, n),
                    DivineDemand.cycleBody(demand.lord, n),
                    t("game.bolgeAcildiYeniKesifler", newestX, newestY, gift) + " • " + demand.bonusLabel(),
                    EVENT_TONE_GOLD, LORD_EVENT_DURATION_TICKS);
            emit(WorldEvents.EVT_CYCLE_COMPLETE, 32.5f, 31.05f, RESOURCE_NONE, n, 0);
        }
    }
}

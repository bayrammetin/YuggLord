package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * 3 Seviyeli Depolama Binaları Yöneticisi (StorageManager - SoA / Zero-GC).
 *
 * Mimari Kurallar:
 * - Her Depo binası Seviye 1 olarak inşa edilir ve Seviye 2 -> Seviye 3 olarak yükseltilebilir.
 * - Kapasiteler (Test Değerleri - Daimi Değildir):
 *   - Seviye 1: 500 birim
 *   - Seviye 2: 1.500 birim
 *   - Seviye 3: 5.000 birim
 * - Toplayıcı Yugg'lar yüzey kaynaklarını (Bakır, Mermer, Bazalt, Yabani Mantar) toplayıp en yakın
 *   boş yeri olan Depoya bırakır.
 * - Sunak Taşıyıcısı Yugg'lar ise Yönetim Panelinden seçilen kaynağı Depodan alıp Merkezi Sunağa taşır.
 */
public final class StorageManager implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    public static final int MAX_STORAGE_BUILDINGS = 64;

    private int storageCount = 0;
    private final int[] worldX = new int[MAX_STORAGE_BUILDINGS];
    private final int[] worldY = new int[MAX_STORAGE_BUILDINGS];
    private final byte[] levels = new byte[MAX_STORAGE_BUILDINGS];
    private final int[] totalStored = new int[MAX_STORAGE_BUILDINGS];

    // Düzleştirilmiş 1D stok dizisi: [slot * MAX_ITEM_TYPES + itemType]
    private final int[] inventory = new int[MAX_STORAGE_BUILDINGS * MAX_ITEM_TYPES];

    /**
     * Haritada belirtilen dünya koordinatına Seviye 1 Depo Binası inşa eder.
     *
     * @return Oluşturulan deponun slot indeksi (0..storageCount-1)
     */
    public int addStorageBuilding(WorldGrid world, int wx, int wy) {
        if (storageCount >= MAX_STORAGE_BUILDINGS) {
            throw new IllegalStateException("Maksimum depo binasi sinirina ulasildi: " + MAX_STORAGE_BUILDINGS);
        }
        int cx = WorldGrid.toChunkCoord(wx);
        int cy = WorldGrid.toChunkCoord(wy);
        int lx = WorldGrid.toLocalCoord(wx);
        int ly = WorldGrid.toLocalCoord(wy);

        Chunk chunk = world.getChunk(cx, cy);
        if (chunk == null) {
            throw new IllegalArgumentException("Kara bulutlu (kilitli) Chunk uzerine Depo insa edilemez!");
        }
        if (chunk.hasFlag(lx, ly, FLAG_HAS_BUILDING) || chunk.hasFlag(lx, ly, FLAG_CENTRAL_ALTAR)
                || chunk.hasFlag(lx, ly, FLAG_CAVE_ENTRANCE)) {
            throw new IllegalArgumentException("Bu karede zaten baska bir yapi veya magara bulunuyor!");
        }

        int slot = storageCount++;
        worldX[slot] = wx;
        worldY[slot] = wy;
        levels[slot] = STORAGE_MIN_LEVEL;
        totalStored[slot] = 0;

        chunk.setSurfaceResource(lx, ly, RESOURCE_NONE, (short) 0);
        chunk.setBuildingEntity(lx, ly, STORAGE_ENTITY_ID_BASE + slot);
        chunk.addFlag(lx, ly, FLAG_STORAGE_BUILDING);
        return slot;
    }

    /**
     * Belirtilen slottaki Depo binasının seviyesini 1 artırır (Seviye 1 -> 2 -> Maksimum 3).
     *
     * @return Yükseltme başarılıysa true, zaten Seviye 3 ise false.
     */
    public boolean upgradeStorage(int slot) {
        checkSlot(slot);
        if (levels[slot] >= STORAGE_MAX_LEVEL) {
            return false;
        }
        levels[slot]++;
        return true;
    }

    public static int getCapacityForLevel(byte level) {
        return switch (level) {
            case 1 -> STORAGE_CAPACITY_LVL1;
            case 2 -> STORAGE_CAPACITY_LVL2;
            case 3 -> STORAGE_CAPACITY_LVL3;
            default -> STORAGE_CAPACITY_LVL1;
        };
    }

    public int getCapacity(int slot) {
        checkSlot(slot);
        return getCapacityForLevel(levels[slot]);
    }

    public int getRemainingSpace(int slot) {
        checkSlot(slot);
        return Math.max(0, getCapacity(slot) - totalStored[slot]);
    }

    /**
     * Depoya belirtilen materyalden ekler (Kapasite sınırına kadar).
     *
     * @return Gerçekte depoya eklenebilen miktar.
     */
    public int deposit(int slot, byte itemType, int amount) {
        checkSlot(slot);
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || amount <= 0) {
            return 0;
        }
        int space = getRemainingSpace(slot);
        int toStore = Math.min(space, amount);
        if (toStore <= 0) {
            return 0;
        }
        inventory[slot * MAX_ITEM_TYPES + itemType] += toStore;
        totalStored[slot] += toStore;
        return toStore;
    }

    /**
     * Depodan belirtilen materyalden çeker (Mevcut stok sınırına kadar).
     *
     * @return Gerçekte depodan çekilebilen miktar.
     */
    public int withdraw(int slot, byte itemType, int amount) {
        checkSlot(slot);
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || amount <= 0) {
            return 0;
        }
        int idx = slot * MAX_ITEM_TYPES + itemType;
        int current = inventory[idx];
        int taken = Math.min(current, amount);
        if (taken <= 0) {
            return 0;
        }
        inventory[idx] -= taken;
        totalStored[slot] -= taken;
        return taken;
    }

    public int getStoredAmount(int slot, byte itemType) {
        checkSlot(slot);
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES) {
            return 0;
        }
        return inventory[slot * MAX_ITEM_TYPES + itemType];
    }

    public int getTotalStoredInSlot(int slot) {
        checkSlot(slot);
        return totalStored[slot];
    }

    public int getTotalStoredAcrossAll(byte itemType) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES) {
            return 0;
        }
        int sum = 0;
        for (int s = 0; s < storageCount; s++) {
            sum += inventory[s * MAX_ITEM_TYPES + itemType];
        }
        return sum;
    }

    public int getTotalCapacityAcrossAll() {
        int sum = 0;
        for (int s = 0; s < storageCount; s++) {
            sum += getCapacity(s);
        }
        return sum;
    }

    public int getTotalStoredAcrossAll() {
        int sum = 0;
        for (int s = 0; s < storageCount; s++) {
            sum += totalStored[s];
        }
        return sum;
    }

    public int getStorageSlotAt(int wx, int wy) {
        for (int s = 0; s < storageCount; s++) {
            if (worldX[s] == wx && worldY[s] == wy) {
                return s;
            }
        }
        return -1;
    }

    /**
     * Verilen dünya koordinatına en yakın ve boş kapasitesi bulunan Depo slotunu döner (Yoksa -1).
     */
    public int findNearestStorageWithSpace(int fromWx, int fromWy) {
        int bestSlot = -1;
        int bestDistSq = Integer.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (getRemainingSpace(s) <= 0) {
                continue;
            }
            int dx = worldX[s] - fromWx;
            int dy = worldY[s] - fromWy;
            int distSq = dx * dx + dy * dy;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestSlot = s;
            }
        }
        return bestSlot;
    }

    /**
     * Verilen dünya koordinatına en yakın ve içinde istenen kaynak bulunan Depo slotunu döner (Yoksa -1).
     */
    public int findNearestStorageWithItem(int fromWx, int fromWy, byte itemType) {
        int bestSlot = -1;
        int bestDistSq = Integer.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (getStoredAmount(s, itemType) <= 0) {
                continue;
            }
            int dx = worldX[s] - fromWx;
            int dy = worldY[s] - fromWy;
            int distSq = dx * dx + dy * dy;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestSlot = s;
            }
        }
        return bestSlot;
    }

    /**
     * Tüm depolardaki toplam stok miktarı istenen miktarı karşılıyor mu kontrol eder.
     */
    public boolean hasEnoughAcrossAll(byte itemType, int requiredAmount) {
        if (requiredAmount <= 0) {
            return true;
        }
        return getTotalStoredAcrossAll(itemType) >= requiredAmount;
    }

    /**
     * İki farklı kaynak türünden tüm depolardaki toplam stok yeterli mi kontrol eder,
     * yeterliyse sırayla depolardan düşer (İnşa, Seviye Yükseltme, Tünel Açma maliyetleri için).
     *
     * @return Kaynaklar yeterli olup harcandıysa true, yetersizse hiçbir şey harcamadan false.
     */
    public boolean consumeResourcesAcrossAll(byte resA, int amountA, byte resB, int amountB) {
        if (!hasEnoughAcrossAll(resA, amountA) || !hasEnoughAcrossAll(resB, amountB)) {
            return false;
        }
        withdrawAcrossAll(resA, amountA);
        withdrawAcrossAll(resB, amountB);
        return true;
    }

    /**
     * Belirtilen miktarda kaynağı tüm depolardan sırayla çeker.
     */
    public int withdrawAcrossAll(byte itemType, int totalToWithdraw) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || totalToWithdraw <= 0) {
            return 0;
        }
        int remaining = totalToWithdraw;
        for (int s = 0; s < storageCount && remaining > 0; s++) {
            int taken = withdraw(s, itemType, remaining);
            remaining -= taken;
        }
        return totalToWithdraw - remaining;
    }

    public int getStorageCount() {
        return storageCount;
    }

    public int getStorageWorldX(int slot) {
        checkSlot(slot);
        return worldX[slot];
    }

    public int getStorageWorldY(int slot) {
        checkSlot(slot);
        return worldY[slot];
    }

    public byte getStorageLevel(int slot) {
        checkSlot(slot);
        return levels[slot];
    }

    private void checkSlot(int slot) {
        if (slot < 0 || slot >= storageCount) {
            throw new IndexOutOfBoundsException("Gecersiz Depo slotu: " + slot);
        }
    }
}

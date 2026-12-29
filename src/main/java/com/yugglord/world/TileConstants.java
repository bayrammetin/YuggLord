package com.yugglord.world;

import static com.yugglord.core.Lang.t;

/**
 * Harita, Yüzey/Dağ Kaynakları (Mermer, Bakır, Bazalt, Yabani Mantar),
 * Doğal Mağaralar (1-3 sınır) ve Bitmask bayrakları için
 * sıfır nesne yükü (Zero-Object Overhead) sağlayan ilkel (primitive) sabitler.
 */
public final class TileConstants {

    private TileConstants() {
        // Sabit sınıfı, örneklenemez.
    }

    // --- CHUNK BOYUT SABİTLERİ (64x64 Kare -> Lokal İndeks 0..63) ---
    public static final int CHUNK_SHIFT = 6;                  // 2^6 = 64
    public static final int CHUNK_SIZE = 1 << CHUNK_SHIFT;    // 64 (0..63 lokal koordinatlar)
    public static final int CHUNK_MASK = CHUNK_SIZE - 1;      // 63 (0x3F)
    public static final int TILES_PER_CHUNK = CHUNK_SIZE * CHUNK_SIZE; // 4096

    // --- BAŞLANGIÇ CHUNK VE MERKEZİ SUNAK KOORDİNAT SABİTLERİ ---
    public static final int STARTING_CHUNK_X = 0;
    public static final int STARTING_CHUNK_Y = 0;
    public static final int ALTAR_CENTER_LOCAL_X = CHUNK_SIZE >> 1; // 32 (Chunk'ın tam ortası)
    public static final int ALTAR_CENTER_LOCAL_Y = CHUNK_SIZE >> 1; // 32 (Chunk'ın tam ortası)
    public static final int STARTING_CHUNK_CAVE_COUNT = 1;          // Başlangıç Chunk'ında sadece 1 mağara bulunur

    // --- ZEMİN TÜRLERİ (terrainTypes) ---
    public static final byte TERRAIN_VOID = 0;
    public static final byte TERRAIN_DIRT = 1;
    public static final byte TERRAIN_STONE = 2;
    public static final byte TERRAIN_WATER = 3;

    // --- YÜZEY VE DAĞ KAYNAKLARI / MADEN CEVHERLERİ / MATERYAL TÜRLERİ ---
    public static final byte RESOURCE_NONE = 0;
    public static final byte RESOURCE_MARBLE = 1;            // Mermer (Yüzey / Maden S1+)
    public static final byte RESOURCE_COPPER = 2;            // Ham Bakır (Yüzey / Maden S1+)
    public static final byte RESOURCE_BASALT = 3;            // Bazalt (Yüzey / Maden S1+)
    public static final byte RESOURCE_WILD_MUSHROOM = 4;     // Yabani Mantar (Yüzey / Tarım)
    public static final byte ITEM_REFINED_COPPER = 5;        // Arıtılmış Bakır (Dökümhane ürünü)
    public static final byte ITEM_BASALT_BLOCK = 6;          // İşlenmiş Bazalt Blok
    public static final byte ITEM_GLOWING_MUSHROOM_EXTRACT = 7; // Parlayan Mantar Özütü
    public static final byte ITEM_MUSHROOM_LIQUOR = 8;       // Mantar Likörü
    public static final byte ITEM_SLAG = 9;                  // Cüruf (Dökümhane yan ürünü / atık)
    public static final byte RESOURCE_COAL = 10;             // Kömür (Maden S2+)
    public static final byte RESOURCE_TIN = 11;              // Kalay (Maden S3+)
    public static final byte RESOURCE_IRON = 12;             // Demir (Maden S4+)
    public static final byte RESOURCE_BRAMIT = 13;           // Bramit - Evrene özgü element (Maden S5+)
    public static final byte RESOURCE_RAMTIN = 14;           // Ramtin - Evrene özgü element (Maden S6)
    public static final byte ITEM_SALVE = 15;
    public static final byte ITEM_FUEL = 16;
    public static final byte ITEM_MEAT = 17;
    public static final byte ITEM_BRONZE = 18;               // Bronz (Bakır + Kalay alaşımı)
    public static final byte ITEM_STEEL = 19;                // Çelik (Demir + Kömür alaşımı)
    public static final byte ITEM_ANCIENT_ALLOY = 20;        // Kadim Alaşım (Bramit + Ramtin alaşımı)
    // Atölye ürünleri (Aşama 7)
    public static final byte ITEM_TOOLS = 21, ITEM_HARNESS = 22, ITEM_STEEL_BEAM = 23, ITEM_MONUMENT_STONE = 24, ITEM_RUNE_CORE = 25;
    // Tarım ve hayvancılık ürünleri (Aşama 8)
    public static final byte ITEM_FIBER_MUSHROOM = 26, ITEM_CALM_MUSHROOM = 27, ITEM_FIBER = 28, ITEM_PULP = 29, ITEM_CLOTH = 30, ITEM_CHITIN = 31;
    public static final byte ITEM_HIDE = 32, ITEM_HUNT_GEAR = 33; // İri av postu ve avcının tek kullanımlık takımı
    public static final byte ITEM_WAR_AXE = 34, ITEM_CIDA = 35, ITEM_WOVEN_ARMOR = 36, ITEM_PLATE_ARMOR = 37; // Asker donanımı (Aşama 9)
    public static final byte LAST_ITEM = ITEM_PLATE_ARMOR; // Tanımlı son ürün
    public static final int MAX_ITEM_TYPES = 40;             // İlkel dizi boyutu için üst sınır

    // --- MAĞARA (CAVE) VE 6 SEVİYELİ TÜNELLİ MADEN (MINE) KURALLARI ---
    // Başlangıç Chunk'ında (0,0) her zaman 1 doğal mağara bulunur.
    // İlahi Sunu tamamlandıkça açılan yeni Chunk'larda ise en az 1, en fazla 3 doğal mağara bulunur.
    // Oyuncu mağarayı kaynak harcayıp imar edene kadar adı "Mağara"dır;
    // imar edildiğinde "Maden" (Mine) adında 6 seviyeli ve tünelli özel bir binaya dönüşür.
    public static final int MIN_CAVES_PER_CHUNK = 1;
    public static final int MAX_CAVES_PER_CHUNK = 3;
    public static final int MAX_RUINS_PER_CHUNK = 2;
    public static final int MAX_RICH_VEINS_PER_CHUNK = 4;
    public static final int MAX_LAIRS_PER_CHUNK = 2;

    // --- KEŞİF UNSURLARI (Aşama 5.1) ---
    public static final byte RUIN_VAULT = 0;                 // Kadim Mahzen
    public static final byte RUIN_OBELISK = 1;               // Rünlü Dikilitaş
    public static final byte RUIN_FORGE = 2;                 // Sönmüş Kadim Ocak

    public static final byte VEIN_HAZARD_NONE = 0;
    public static final byte VEIN_HAZARD_GAS = 1;            // Zehirli Gaz Damarı
    public static final byte VEIN_HAZARD_MAGMA = 2;          // Kızgın Magma Damarı
    public static final byte VEIN_HAZARD_TREMOR = 3;         // Kırılgan Fay Damarı

    public static final byte MINE_MIN_LEVEL = 1;
    public static final byte MINE_MAX_LEVEL = 6;
    public static final int MAX_TUNNELS_PER_MINE = 8;        // Seviye 6'da maks tünel: 6 + 2 = 8 tünel
    public static final int BASE_WORKERS_PER_TUNNEL = 5;     // Tünel başına Yugg sınırı = 5 * MadenSeviyesi (S6'da 30)

    // --- DOLULUK VE DURUM BAYRAKLARI (occupancyFlags - Bitmask) ---
    public static final byte FLAG_NONE = 0;
    public static final byte FLAG_SOLID = 1 << 0;            // Bit 0 (1): Yürünebilir mi / Engel var mı?
    public static final byte FLAG_HAS_BUILDING = 1 << 1;     // Bit 1 (2): Üzerinde bina (veya imar edilmiş Maden) var mı?
    public static final byte FLAG_RESERVED = 1 << 2;         // Bit 2 (4): Bahçe karesi: yürünür ama bina kurulamaz
    public static final byte FLAG_CAVE_ENTRANCE = 1 << 3;    // Bit 3 (8): Bu karede doğal bir mağara var mı?
    public static final byte FLAG_CENTRAL_ALTAR = 1 << 4;    // Bit 4 (16): Bu karede Merkezi Altın Sunak (Y-Sort Pivotu) var mı?
    public static final byte FLAG_STORAGE_BUILDING = 1 << 5; // Bit 5 (32): Bu karede Depolama Binası (Seviye 1-3) var mı?
    public static final byte FLAG_ANCIENT_RUIN = 1 << 6;     // Bit 6 (64): Bu karede Kadim Harabe var mı?
    public static final byte FLAG_FAUNA_LAIR = (byte) (1 << 7); // Bit 7 (-128): Bu karede Mağara Faunası yuvası var mı?

    // --- ÖZEL BİNA / YAPI ENTITY SABİTLERİ ---
    public static final int NO_ENTITY = -1;
    public static final int CENTRAL_ALTAR_ENTITY_ID = 1;
    public static final int MINE_ENTITY_ID_BASE = 1000;
    public static final int STORAGE_ENTITY_ID_BASE = 2000;

    // --- 3 SEVİYELİ DEPO (STORAGE) SABİTLERİ (Test Değerleri - Daimi Değildir) ---
    public static final byte STORAGE_MIN_LEVEL = 1;
    public static final byte STORAGE_MAX_LEVEL = 3;
    public static final int STORAGE_CAPACITY_LVL1 = 500;
    public static final int STORAGE_CAPACITY_LVL2 = 1500;
    public static final int STORAGE_CAPACITY_LVL3 = 5000;

    // --- YUGG İŞÇİ GÖREV / ROL SABİTLERİ (SoA / ECS) ---
    public static final byte JOB_IDLE = 0;            // Boşta (Görev bekleyen işçi)
    public static final byte JOB_GATHER_COPPER = 1;   // Yüzeyden Bakır toplayıp Depoya taşıyan
    public static final byte JOB_GATHER_MARBLE = 2;   // Yüzeyden Mermer toplayıp Depoya taşıyan
    public static final byte JOB_GATHER_BASALT = 3;   // Yüzeyden Bazalt toplayıp Depoya taşıyan
    public static final byte JOB_GATHER_MUSHROOM = 4; // Yüzeyden Yabani Mantar toplayıp Depoya taşıyan
    public static final byte JOB_HAUL_TO_ALTAR = 5;   // Seçili kaynağı Depodan alıp Sunağa taşıyan
    public static final byte JOB_MINE_WORKER = 6;     // Madenin içine girip tünelde cevher kazan madenci (Haritada görünmez)
    public static final byte JOB_MINE_HAULER = 7;     // Maden iç rezervinde biriken cevherleri Depoya taşıyan taşımacı
    public static final byte JOB_CRAFTER = 8;
    public static final byte JOB_HUNTER = 9;          // Avcı / Bakıcı Yugg (Fiziksel avlama ve evcilleştirme)
    public static final byte JOB_FARMER = 10;         // Bahçıvan: eker, hasat eder, depoya taşır
    public static final byte JOB_DROVER = 11;         // Kervancı: kertenkeleyi iple götürüp yük taşır
    public static final byte JOB_SOLDIER = 12;        // Asker: kışlada yetişir, oyuncunun emriyle yürür
    public static final byte JOB_WAGONEER = 13;       // Vagoncu: rayda vagon sürer
    public static final int TOTAL_JOB_TYPES = 14;

    public static String getResourceDisplayName(byte resType) {
        return switch (resType) {
            case RESOURCE_COPPER -> t("item.bakir");
            case RESOURCE_BASALT -> t("item.bazalt");
            case RESOURCE_MARBLE -> t("item.mermer");
            case RESOURCE_WILD_MUSHROOM -> t("item.mantar");
            case RESOURCE_COAL -> t("item.komur");
            case RESOURCE_TIN -> t("item.kalay");
            case RESOURCE_IRON -> t("item.demir");
            case RESOURCE_BRAMIT -> t("item.bramit");
            case RESOURCE_RAMTIN -> t("item.ramtin");
            case ITEM_REFINED_COPPER -> t("item.safBakir");
            case ITEM_BASALT_BLOCK -> t("item.bazaltBlok");
            case ITEM_SLAG -> t("item.curuf");
            case ITEM_MUSHROOM_LIQUOR -> t("item.mantarLikoru");
            case ITEM_GLOWING_MUSHROOM_EXTRACT -> t("item.mantarOzu");
            case ITEM_SALVE -> t("item.merhem");
            case ITEM_FUEL -> t("item.biyoyakit");
            case ITEM_MEAT -> t("item.et");
            case ITEM_BRONZE -> t("item.bronz");
            case ITEM_STEEL -> t("item.celik");
            case ITEM_ANCIENT_ALLOY -> t("item.kadimAlasim");
            case ITEM_TOOLS -> t("item.aletTakimi");
            case ITEM_HARNESS -> t("item.kosum");
            case ITEM_STEEL_BEAM -> t("item.celikKiris");
            case ITEM_MONUMENT_STONE -> t("item.anitTasi");
            case ITEM_RUNE_CORE -> t("item.runluCekirdek");
            case ITEM_FIBER_MUSHROOM -> t("item.lifMantari");
            case ITEM_CALM_MUSHROOM -> t("item.sakinMantar");
            case ITEM_FIBER -> t("item.lif");
            case ITEM_PULP -> t("item.posa");
            case ITEM_CLOTH -> t("item.kumas");
            case ITEM_CHITIN -> t("item.kitin");
            case ITEM_HIDE -> t("item.post");
            case ITEM_HUNT_GEAR -> t("item.avTakimi");
            case ITEM_WAR_AXE -> t("item.savasBaltasi");
            case ITEM_CIDA -> t("item.cida");
            case ITEM_WOVEN_ARMOR -> t("item.orguZirh");
            case ITEM_PLATE_ARMOR -> t("item.levhaZirh");
            default -> t("item.yok");
        };
    }
}

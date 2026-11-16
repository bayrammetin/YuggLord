package com.yugglord.world;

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

    // --- YÜZEY VE DAĞ KAYNAKLARI / MATERYAL TÜRLERİ ---
    public static final byte RESOURCE_NONE = 0;
    public static final byte RESOURCE_MARBLE = 1;            // Mermer (Yüzey/Maden)
    public static final byte RESOURCE_COPPER = 2;            // Ham Bakır (Yüzey/Maden)
    public static final byte RESOURCE_BASALT = 3;            // Bazalt (Yüzey/Maden)
    public static final byte RESOURCE_WILD_MUSHROOM = 4;     // Yabani Mantar (Yüzey/Tarım)
    public static final byte ITEM_REFINED_COPPER = 5;        // Arıtılmış Bakır (Dökümhane ürünü)
    public static final byte ITEM_BASALT_BLOCK = 6;          // İşlenmiş Bazalt Blok
    public static final byte ITEM_GLOWING_MUSHROOM_EXTRACT = 7; // Parlayan Mantar Özütü
    public static final byte ITEM_MUSHROOM_LIQUOR = 8;       // Mantar Likörü
    public static final byte ITEM_SLAG = 9;                  // Cüruf (Dökümhane yan ürünü / atık)
    public static final int MAX_ITEM_TYPES = 16;             // İlkel dizi boyutu için üst sınır

    // --- MAĞARA (CAVE) KURALLARI ---
    // Başlangıç Chunk'ında (0,0) her zaman 1 doğal mağara bulunur.
    // İlahi Sunu tamamlandıkça açılan yeni Chunk'larda ise en az 1, en fazla 3 doğal mağara bulunur.
    // Oyuncu mağarayı kaynak harcayıp imar edene kadar adı "Mağara"dır;
    // imar edildiğinde "Maden" (Mine) adında özel bir binaya (buildingEntity) dönüşür.
    public static final int MIN_CAVES_PER_CHUNK = 1;
    public static final int MAX_CAVES_PER_CHUNK = 3;

    // --- DOLULUK VE DURUM BAYRAKLARI (occupancyFlags - Bitmask) ---
    public static final byte FLAG_NONE = 0;
    public static final byte FLAG_SOLID = 1 << 0;         // Bit 0 (1): Yürünebilir mi / Engel var mı?
    public static final byte FLAG_HAS_BUILDING = 1 << 1;  // Bit 1 (2): Üzerinde bina (veya imar edilmiş Maden) var mı?
    public static final byte FLAG_RESERVED = 1 << 2;      // Bit 2 (4): Bir Yugg tarafından rezerve edildi mi?
    public static final byte FLAG_CAVE_ENTRANCE = 1 << 3; // Bit 3 (8): Bu karede doğal bir mağara var mı?
    public static final byte FLAG_CENTRAL_ALTAR = 1 << 4; // Bit 4 (16): Bu karede Merkezi Altın Sunak (Y-Sort Pivotu) var mı?

    // --- ÖZEL BİNA / YAPI ENTITY SABİTLERİ ---
    public static final int NO_ENTITY = -1;
    public static final int CENTRAL_ALTAR_ENTITY_ID = 1;
}

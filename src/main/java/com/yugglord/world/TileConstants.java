package com.yugglord.world;

/**
 * Harita, Yüzey Madenleri (Mermer, Bakır), Mağaralar ve Bitmask bayrakları için
 * sıfır nesne yükü (Zero-Object Overhead) sağlayan ilkel (primitive) sabitler.
 */
public final class TileConstants {

    private TileConstants() {
        // Sabit sınıfı, örneklenemez.
    }

    // --- CHUNK BOYUT SABİTLERİ ---
    public static final int CHUNK_SHIFT = 5;                  // 2^5 = 32
    public static final int CHUNK_SIZE = 1 << CHUNK_SHIFT;    // 32
    public static final int CHUNK_MASK = CHUNK_SIZE - 1;      // 31 (0x1F)
    public static final int TILES_PER_CHUNK = CHUNK_SIZE * CHUNK_SIZE; // 1024

    // --- ZEMİN TÜRLERİ (terrainTypes) ---
    public static final byte TERRAIN_VOID = 0;
    public static final byte TERRAIN_DIRT = 1;
    public static final byte TERRAIN_STONE = 2;
    public static final byte TERRAIN_WATER = 3;

    // --- YÜZEY MADENLERİ (surfaceResourceTypes) ---
    public static final byte RESOURCE_NONE = 0;
    public static final byte RESOURCE_MARBLE = 1; // Mermer
    public static final byte RESOURCE_COPPER = 2; // Bakır

    // --- MAĞARA (CAVE) KURALLARI VE TÜRLERİ ---
    public static final int MIN_CAVES_PER_CHUNK = 1;
    public static final int MAX_CAVES_PER_CHUNK = 3;

    public static final byte CAVE_NONE = 0;
    public static final byte CAVE_UNEXPLORED = 1;     // Henüz geliştirilmemiş ham mağara
    public static final byte CAVE_DEEP_QUARRY = 2;    // Maden odaklı geliştirilmiş mağara
    public static final byte CAVE_YUGG_WARREN = 3;    // Barınma/Üreme odaklı geliştirilmiş mağara
    public static final byte CAVE_SHRINE_VAULT = 4;   // Tapınak/Kült odaklı geliştirilmiş mağara

    // --- DOLULUK VE DURUM BAYRAKLARI (occupancyFlags - Bitmask) ---
    public static final byte FLAG_NONE = 0;
    public static final byte FLAG_SOLID = 1 << 0;         // Bit 0 (1): Yürünebilir mi / Engel var mı?
    public static final byte FLAG_HAS_BUILDING = 1 << 1;  // Bit 1 (2): Üzerinde bina veya bant var mı?
    public static final byte FLAG_RESERVED = 1 << 2;      // Bit 2 (4): Bir Yugg tarafından rezerve edildi mi?
    public static final byte FLAG_CAVE_ENTRANCE = 1 << 3; // Bit 3 (8): Bu kare bir mağara girişi mi?

    // --- BOŞ ENTITY SABİTİ ---
    public static final int NO_ENTITY = -1;
}

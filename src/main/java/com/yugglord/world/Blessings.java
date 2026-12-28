package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import com.yugglord.core.Lang;

/**
 * Aşama 3.3: Seçimli Lütuf / Teknoloji Kartları (Zero-GC sabit veri tabloları).
 * Her sunu tamamlandığında 3 stratejik yoldan (Sanayi, Lojistik, Koloni & Ritüel)
 * 3 kart sunulur; oyuncu birini seçer.
 */
public final class Blessings {
    private Blessings() {}

    public static final int PATH_INDUSTRY = 0;
    public static final int PATH_LOGISTICS = 1;
    public static final int PATH_COLONY = 2;
    public static final String[] PATH_NAMES = Lang.list("blessing.sanayi", "blessing.lojistik", "blessing.koloniRituel");

    public static final byte DEEP_DRILLS = 0;
    public static final byte BLAST_FURNACE = 1;
    public static final byte CLEAN_SMELTING = 2;
    public static final byte SEISMIC_SUPPORTS = 3;
    public static final byte STRONG_HAULERS = 4;
    public static final byte PREFAB_MASONRY = 5;
    public static final byte SWIFT_MOUNTS = 6;
    public static final byte DEEP_VAULTS = 7;
    public static final byte BOUNTIFUL_SPORES = 8;
    public static final byte SANCTUARY_HYMN = 9;
    public static final byte LORD_FAVOR = 10;
    public static final byte BLOOD_FRENZY = 11;

    public static final int COUNT = 12;
    public static final int MAX_CHOSEN = 8;
    public static final int CHOICES_PER_CYCLE = 3;

    public static final int[] PATH = {
        PATH_INDUSTRY, PATH_INDUSTRY, PATH_INDUSTRY, PATH_INDUSTRY,
        PATH_LOGISTICS, PATH_LOGISTICS, PATH_LOGISTICS, PATH_LOGISTICS,
        PATH_COLONY, PATH_COLONY, PATH_COLONY, PATH_COLONY
    };

    public static final int[] MIN_CYCLE = {
        1, 1, 1, 2,
        1, 1, 2, 1,
        1, 1, 1, 1
    };

    public static final String[] NAME = Lang.list(
        "blessing.derinMatkaplar",
        "blessing.yuksekFirinlar",
        "blessing.aritilmisIzabe",
        "blessing.celikTahkimat",
        "blessing.gucluTasiyicilar",
        "blessing.hizliTascilik",
        "blessing.hizliBinekler",
        "blessing.derinMahzenler",
        "blessing.ciftHasat",
        "blessing.kutsalIlahi",
        "blessing.kadimSabir",
        "blessing.ayinCoskusu"
    );

    public static final String[] SHORT_EFFECT = Lang.list(
        "blessing.35MadenHizi",
        "blessing.30UretimSuresi6",
        "blessing.1AtolyeCiktisiYari",
        "blessing.50Kaza25Maden",
        "blessing.60Tasima15Hiz",
        "blessing.2InsaHizi20",
        "blessing.35BinekHizi10",
        "blessing.40DepoAlani25",
        "blessing.2MantarBagi6",
        "blessing.50Tapinak6Konut",
        "blessing.25SunuSuresi20",
        "blessing.50GocDogumCosku"
    );

    public static final String[] DESC1 = Lang.list(
        "blessing.tumMadenTunelleri35",
        "blessing.atolyeVeDokumhaneIsleme",
        "blessing.dokumhaneTasAtolyesiVe",
        "blessing.madenKazasiSikligiVe",
        "blessing.tumYuggLarinTasima",
        "blessing.santiyeler2DahaHizli",
        "blessing.evcilTasBocegiVe",
        "blessing.tumDepolarinKapasitesi40",
        "blessing.mantarBaglariHerHasatta",
        "blessing.tapinaklarinKorkuBastirmaVe",
        "blessing.aktifVeSonrakiSunularin",
        "blessing.gocVeDogumSikligi"
    );

    public static final String[] DESC2 = Lang.list(
        "blessing.derinCevherVeAlasim",
        "blessing.dokumhaneTikanmaSiniri4",
        "blessing.dokumhaneCurufUretimiYariya",
        "blessing.madenYukseltmeVeTunel",
        "blessing.yuruyusHizi15Artar",
        "blessing.binaDepoVeMaden",
        "blessing.herBineginYukTasima",
        "blessing.depoSeviyeYukseltmeBedeli",
        "blessing.avlananHayvanlardan12Yerine",
        "blessing.herKonut6Ek",
        "blessing.sunuVeKurbanlarLord",
        "blessing.sunudanSonraCosku"
    );

    public static boolean isValid(byte id) {
        return id >= 0 && id < COUNT;
    }

    public static String pathName(byte id) {
        return isValid(id) ? PATH_NAMES[PATH[id]] : "";
    }
}

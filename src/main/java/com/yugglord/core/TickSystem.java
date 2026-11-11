package com.yugglord.core;

/**
 * Her sabit simülasyon adımında (örn. saniyede 20 kez - 20 TPS) çalışacak olan
 * veri odaklı alt sistemlerin (Yugg Koloni, Madencilik, Lojistik/Vagon, İlahi Sunak vb.)
 * uygulayacağı temel arayüz.
 */
public interface TickSystem {

    /**
     * Sabit zamanlı simülasyon döngüsünde her tick çağrılır.
     *
     * @param currentTick Oyun başlangıcından itibaren geçen toplam simülasyon adımı (1, 2, 3...)
     */
    void onTick(long currentTick);
}

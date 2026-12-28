package com.yugglord.world;

import com.yugglord.core.Lang;
import java.util.List;

import static com.yugglord.world.TileConstants.*;

/** Ansiklopedi her içeriği anlatmalı; yeni ürün, yapı veya canavar eklenince boş sayfa kalmamalı. */
public class CodexTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static boolean says(Codex.Entry e, String text) {
        return e.lines().stream().anyMatch(l -> l.text().contains(text));
    }

    public static void main(String[] args) {
        for (String language : Lang.CODES) {
            Lang.use(language);
            for (int lord = 0; lord < 3; lord++) {
                Game g = new Game(lord, 5, lord == 0 ? Game.HARD : Game.NORMAL);
                for (int c = 0; c < Codex.CATEGORIES.length; c++) {
                    List<Codex.Entry> entries = Codex.entries(g, c);
                    check(entries.size() >= 3, "Bölüm dolu: " + Codex.CATEGORIES[c]);
                    for (Codex.Entry e : entries) {
                        check(!e.title().isBlank() && e.lines().size() >= 2, "Madde dolu: " + e.title());
                        for (Codex.Line l : e.lines()) check(!l.text().isBlank() && !l.text().contains("{") && !l.text().startsWith("codex."), e.title() + ": " + l.text());
                    }
                }
            }
        }
        Lang.use("tr");
        Game g = new Game(0);
        check(Codex.entries(g, Codex.GOODS).size() == LAST_ITEM, "Her ürünün maddesi var");
        check(Codex.entries(g, Codex.SITES).size() == Sites.NAMES.length + 2, "Her yapı, bahçe, depo ve maden var");
        check(Codex.entries(g, Codex.WAR).size() == 3 + Siege.NAMES.length, "Her asker ve canavar var");
        for (Codex.Entry e : Codex.entries(g, Codex.GOODS))
            check(e.lines().stream().filter(Codex.Line::header).count() >= 1 && !e.lines().get(e.lines().size() - 1).header(), "Ürünün kaynağı yazılı: " + e.title());
        Codex.Entry steel = Codex.entries(g, Codex.GOODS).get(ITEM_STEEL - 1), korhan = Codex.entries(g, Codex.LORDS).get(0);
        check(says(steel, "2 Demir + 2 Kömür + 1 yakıt → 2 Çelik") && says(steel, "Çelik kiriş") && says(steel, "Korhan ister: 5. sunu"), "Çeliğin tarifi, kullanımı ve sunusu yazılı");
        check(says(korhan, "9. sunu") && says(korhan, "20 Savaş baltası"), "Lordun bütün sunuları yazılı");
        check(Codex.recipe(new Game(1), ITEM_BASALT_BLOCK).endsWith("3 Bazalt Blok"), "Tarif lordun verimini gösterir");
        System.out.println("CodexTest: " + tests + " checks passed");
    }
}

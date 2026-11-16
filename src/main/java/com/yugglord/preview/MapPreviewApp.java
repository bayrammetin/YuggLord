package com.yugglord.preview;

import com.yugglord.core.SimulationEngine;
import com.yugglord.world.Chunk;
import com.yugglord.world.WorldGrid;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Random;

import static com.yugglord.world.TileConstants.*;

/**
 * Yugg Lord - Görsel Harita, Chunk, Mağara ve 20 TPS Simülasyon Önizleyicisi.
 *
 * Özellikler:
 * 1. Kullanıcının yüklediği görselleri (dirt, stone, cave) otomatik olarak 32x32 piksel standardına
 *    dönüştürür ve mağara görselinin beyaz arka planını şeffaflaştırır (alpha transparency).
 * 2. WorldGrid üzerinde 2x2 Chunk (64x64 kare = 4096 tile) örnek bir dağ/vadi haritası üretir.
 *    Her Chunk'a kural gereği 1 ila 3 adet doğal Mağara yerleştirir.
 * 3. WASD / Ok tuşları ile kamera hareketi, Mouse Wheel ile Zoom (Mikro <-> Makro geçişi),
 *    Mouse Hover ile karenin tüm verilerini (Zemin, Yüzey Madeni, Mağara/Maden durumu) inceleme,
 *    Sol Tık ile doğal mağarayı "Maden Binası"na imar etme veya yüzey madenini kazma imkanı sunar.
 */
public final class MapPreviewApp extends JPanel implements ActionListener {

    public static final int TILE_PIXEL_SIZE = 32;

    private final WorldGrid world;
    private final SimulationEngine simEngine;

    private BufferedImage dirtTex32;
    private BufferedImage stoneTex32;
    private BufferedImage caveTex64; // Mağaralar heybetli dursun diye 64x64 (veya 32x32 merkezli)
    private BufferedImage altarTex128; // 128x128 (4x4 görsel), ama mantıksal olarak TEK KARE (Y-Sort Pivot)
    private final BufferedImage[] yuggWalkFrames = new BufferedImage[4]; // 24x24 doku, 16x16 dünya boyutunda çizilir

    // Merkezi Altın Sunak sadece TEK BİR ZEMİN KARESİ kaplar (Chunk(0,0) tam ortası: 32, 32)
    private static final int ALTAR_TILE_X = ALTAR_CENTER_LOCAL_X;
    private static final int ALTAR_TILE_Y = ALTAR_CENTER_LOCAL_Y;

    private final Random worldRng = new Random(421337L);

    // Kamera ve Etkileşim Durumu
    private float camX = ALTAR_TILE_X * TILE_PIXEL_SIZE;
    private float camY = ALTAR_TILE_Y * TILE_PIXEL_SIZE;
    private float zoom = 1.0f;

    private int hoverWorldX = 0;
    private int hoverWorldY = 0;
    private boolean upPressed, downPressed, leftPressed, rightPressed, shiftPressed;
    private boolean showGridLines = true;

    public MapPreviewApp() throws IOException {
        this.world = new WorldGrid();
        this.simEngine = new SimulationEngine();

        loadAndProcessTextures();
        generateSampleMountainWorld();

        // 20 TPS Simülasyon Sistemi: İmar edilmiş Maden binalarının üretim sayacını ilerletir
        simEngine.registerSystem(currentTick -> {
            // Simülasyon her 20 TPS'de çalışır
        });

        setPreferredSize(new Dimension(1280, 800));
        setBackground(new Color(18, 18, 22));
        setFocusable(true);
        setupInputHandlers();

        // 60 FPS Render Döngüsü (16ms)
        Timer renderTimer = new Timer(16, this);
        renderTimer.start();
    }

    /**
     * Ham görselleri okur, mağaranın beyaz arka planını şeffaf yapar ve 32x32 / 48x48 ölçekli
     * optimize PNG dosyalarını assets/textures/ altına kaydeder.
     */
    private void loadAndProcessTextures() throws IOException {
        BufferedImage rawDirt = ImageIO.read(new File("assets/textures/dirt_raw.jpg"));
        BufferedImage rawStone = ImageIO.read(new File("assets/textures/stone_raw.jpg"));
        BufferedImage rawCave = ImageIO.read(new File("assets/textures/cave_raw.png"));

        // 32x32 piksel keskin (Nearest Neighbor) ölçeklendirme
        dirtTex32 = scalePixelArt(rawDirt, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);
        stoneTex32 = scalePixelArt(rawStone, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);

        // Mağara görselinin beyaz arka planını şeffaf (transparent) yap ve 48x48 boyutlandır
        BufferedImage transparentCave = removeWhiteBackground(rawCave);
        caveTex64 = scalePixelArt(transparentCave, 48, 48);

        // İşlenmiş temiz PNG'leri kaydet
        ImageIO.write(dirtTex32, "PNG", new File("assets/textures/dirt_32.png"));
        ImageIO.write(stoneTex32, "PNG", new File("assets/textures/stone_32.png"));
        ImageIO.write(caveTex64, "PNG", new File("assets/textures/cave_transparent.png"));

        // 24x24 Yugg 4-kare yürüme sprite sheet'ini yükle (96x24 -> 4 adet 24x24 kare)
        File yuggSheetFile = new File("assets/textures/yugg_walk_24x24.png");
        if (yuggSheetFile.exists()) {
            BufferedImage sheet = ImageIO.read(yuggSheetFile);
            for (int i = 0; i < 4; i++) {
                yuggWalkFrames[i] = sheet.getSubimage(i * 24, 0, 24, 24);
            }
        }

        // 128x128 Altın İlahi Sunak dokusunu yükle (Tek kare etkileşim / Custom Pivot + Y-Sorting)
        File altarFile = new File("assets/textures/altar_golden_128.png");
        if (altarFile.exists()) {
            altarTex128 = ImageIO.read(altarFile);
        }
    }

    private static BufferedImage removeWhiteBackground(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = src.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                int r = (argb >> 16) & 0xFF;
                int g = (argb >> 8) & 0xFF;
                int b = argb & 0xFF;
                // Zaten şeffaf olan veya beyaz arka plan olan pikselleri tamamen şeffaf yap
                if (a < 30 || (r > 235 && g > 235 && b > 235)) {
                    out.setRGB(x, y, 0x00000000);
                } else {
                    out.setRGB(x, y, argb);
                }
            }
        }
        return out;
    }

    private static BufferedImage scalePixelArt(BufferedImage src, int targetW, int targetH) {
        BufferedImage dst = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = dst.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.drawImage(src, 0, 0, targetW, targetH, null);
        g2.dispose();
        return dst;
    }

    /**
     * Oyun başlangıcında SADECE tek bir Chunk (0,0) (64x64 kare, 0..63) oluşturur.
     * Ortasına (32, 32) Merkezi Altın Sunağı yerleştirir ve kural gereği başlangıç Chunk'ına SADECE 1 mağara koyar.
     * Diğer tüm komşu Chunk'lar açılana kadar "Kara Bulutlar" ile kaplıdır.
     */
    private void generateSampleMountainWorld() {
        world.initializeStartingWorld(worldRng);
    }

    private void setupInputHandlers() {
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_W, KeyEvent.VK_UP -> upPressed = true;
                    case KeyEvent.VK_S, KeyEvent.VK_DOWN -> downPressed = true;
                    case KeyEvent.VK_A, KeyEvent.VK_LEFT -> leftPressed = true;
                    case KeyEvent.VK_D, KeyEvent.VK_RIGHT -> rightPressed = true;
                    case KeyEvent.VK_SHIFT -> shiftPressed = true;
                    case KeyEvent.VK_G -> showGridLines = !showGridLines;
                    case KeyEvent.VK_SPACE -> simEngine.getClock().setPaused(!simEngine.getClock().isPaused());
                    case KeyEvent.VK_U -> {
                        world.getCentralAltar().completeCurrentCycle();
                        world.unlockRandomAdjacentChunk(worldRng);
                        repaint();
                    }
                }
            }

            @Override
            public void keyReleased(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_W, KeyEvent.VK_UP -> upPressed = false;
                    case KeyEvent.VK_S, KeyEvent.VK_DOWN -> downPressed = false;
                    case KeyEvent.VK_A, KeyEvent.VK_LEFT -> leftPressed = false;
                    case KeyEvent.VK_D, KeyEvent.VK_RIGHT -> rightPressed = false;
                    case KeyEvent.VK_SHIFT -> shiftPressed = false;
                }
            }
        });

        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                updateHoverCoords(e.getX(), e.getY());
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                updateHoverCoords(e.getX(), e.getY());
            }
        });

        addMouseWheelListener(e -> {
            if (e.getWheelRotation() < 0) {
                zoom = Math.min(3.0f, zoom * 1.15f);
            } else {
                zoom = Math.max(0.35f, zoom / 1.15f);
            }
            updateHoverCoords(e.getX(), e.getY());
            repaint();
        });

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                updateHoverCoords(e.getX(), e.getY());
                int cx = WorldGrid.toChunkCoord(hoverWorldX);
                int cy = WorldGrid.toChunkCoord(hoverWorldY);
                int lx = WorldGrid.toLocalCoord(hoverWorldX);
                int ly = WorldGrid.toLocalCoord(hoverWorldY);
                Chunk chunk = world.getChunk(cx, cy);
                if (chunk == null) return;

                // Eğer tıklanan kare doğal bir mağara ise ve henüz imar edilmemişse -> Maden Binasına dönüştür!
                if (chunk.hasFlag(lx, ly, FLAG_CAVE_ENTRANCE)) {
                    int targetIdx = Chunk.toIndex(lx, ly);
                    for (int s = 0; s < chunk.getCaveCount(); s++) {
                        if (chunk.getCaveTileIndex(s) == targetIdx && !chunk.isCaveConvertedToMine(s)) {
                            chunk.convertCaveToMineBuilding(s, 1000 + (int) simEngine.getClock().getCurrentTick());
                            break;
                        }
                    }
                } else if (chunk.getSurfaceResourceType(lx, ly) != RESOURCE_NONE) {
                    // Yüzey madenine tıklandıysa 25 birim kaz!
                    chunk.mineSurfaceResource(lx, ly, (short) 25);
                }
                repaint();
            }
        });
    }

    private void updateHoverCoords(int screenX, int screenY) {
        float worldPixelX = (screenX - getWidth() / 2.0f) / zoom + camX;
        float worldPixelY = (screenY - getHeight() / 2.0f) / zoom + camY;
        hoverWorldX = (int) Math.floor(worldPixelX / TILE_PIXEL_SIZE);
        hoverWorldY = (int) Math.floor(worldPixelY / TILE_PIXEL_SIZE);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        float baseSpeed = shiftPressed ? 52.0f : 26.0f;
        float moveSpeed = baseSpeed / zoom;
        if (upPressed) camY -= moveSpeed;
        if (downPressed) camY += moveSpeed;
        if (leftPressed) camX -= moveSpeed;
        if (rightPressed) camX += moveSpeed;

        // 60 FPS -> 20 TPS Simülasyon Güncellemesi
        simEngine.update(0.016f);
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        renderMap((Graphics2D) g, getWidth(), getHeight());
    }

    public void renderMap(Graphics2D g2, int viewW, int viewH) {
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        // Kamera dönüşümü
        var oldTransform = g2.getTransform();
        g2.translate(viewW / 2.0, viewH / 2.0);
        g2.scale(zoom, zoom);
        g2.translate(-camX, -camY);

        // 1) Tüm Chunk'ları (-2..2) Tara: Açık olanları çiz, kapalı olanların üstüne KARA BULUTLAR çiz
        for (int cy = -2; cy <= 2; cy++) {
            for (int cx = -2; cx <= 2; cx++) {
                Chunk chunk = world.getChunk(cx, cy);
                int chunkPixelX = cx * CHUNK_SIZE * TILE_PIXEL_SIZE;
                int chunkPixelY = cy * CHUNK_SIZE * TILE_PIXEL_SIZE;
                int chunkPixelSize = CHUNK_SIZE * TILE_PIXEL_SIZE;

                if (chunk == null) {
                    // Henüz açılmamış Chunk: KARA BULUTLAR (Fog of War)
                    g2.setColor(new Color(10, 11, 16, 245));
                    g2.fillRect(chunkPixelX, chunkPixelY, chunkPixelSize, chunkPixelSize);

                    // Kara bulut doku/girdap efekti
                    g2.setColor(new Color(24, 26, 38, 200));
                    for (int by = 0; by < 4; by++) {
                        for (int bx = 0; bx < 4; bx++) {
                            g2.fillOval(
                                chunkPixelX + bx * 512 + 40,
                                chunkPixelY + by * 512 + 40,
                                420, 320
                            );
                        }
                    }

                    g2.setColor(new Color(70, 60, 90, 140));
                    g2.setStroke(new BasicStroke(2.0f));
                    g2.drawRect(chunkPixelX, chunkPixelY, chunkPixelSize, chunkPixelSize);

                    g2.setFont(new Font("Consolas", Font.BOLD, 24));
                    g2.setColor(new Color(140, 130, 165, 180));
                    g2.drawString("KARA BULUTLAR (KILITLI CHUNK " + cx + "," + cy + ")",
                        chunkPixelX + chunkPixelSize / 2 - 240,
                        chunkPixelY + chunkPixelSize / 2);
                    continue;
                }

                for (int ly = 0; ly < CHUNK_SIZE; ly++) {
                    for (int lx = 0; lx < CHUNK_SIZE; lx++) {
                        int wx = (cx << CHUNK_SHIFT) | lx;
                        int wy = (cy << CHUNK_SHIFT) | ly;
                        int px = wx * TILE_PIXEL_SIZE;
                        int py = wy * TILE_PIXEL_SIZE;

                        byte terrain = chunk.getTerrain(lx, ly);
                        if (terrain == TERRAIN_STONE) {
                            g2.drawImage(stoneTex32, px, py, null);
                        } else {
                            g2.drawImage(dirtTex32, px, py, null);
                        }

                        // Izgara çizgisi (isteğe bağlı, hafif şeffaf)
                        if (showGridLines && zoom >= 0.7f) {
                            g2.setColor(new Color(0, 0, 0, 45));
                            g2.drawRect(px, py, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);
                        }

                        // Yüzey Madenleri (Mermer, Bakır, Bazalt, Yabani Mantar) göstergeleri
                        byte resType = chunk.getSurfaceResourceType(lx, ly);
                        if (resType != RESOURCE_NONE) {
                            drawSurfaceResourceOverlay(g2, px, py, resType);
                        }
                    }
                }

                // 2) Chunk içindeki Mağaraları (veya Maden Binalarını) Çiz
                for (int s = 0; s < chunk.getCaveCount(); s++) {
                    short tileIdx = chunk.getCaveTileIndex(s);
                    int lx = tileIdx & CHUNK_MASK;
                    int ly = tileIdx >> CHUNK_SHIFT;
                    int wx = (cx << CHUNK_SHIFT) | lx;
                    int wy = (cy << CHUNK_SHIFT) | ly;
                    int px = wx * TILE_PIXEL_SIZE;
                    int py = wy * TILE_PIXEL_SIZE;

                    // Mağarayı 48x48 olarak karenin merkezine oturtarak çiz
                    g2.drawImage(caveTex64, px - 8, py - 10, null);

                    boolean isMine = chunk.isCaveConvertedToMine(s);
                    if (isMine) {
                        // İmar edilmiş "MADEN" binası çerçevesi ve etiketi
                        g2.setColor(new Color(255, 195, 40, 220));
                        g2.setStroke(new BasicStroke(2.0f));
                        g2.drawRect(px - 6, py - 8, 44, 44);
                        g2.setFont(new Font("Consolas", Font.BOLD, 10));
                        g2.setColor(new Color(20, 20, 20, 210));
                        g2.fillRect(px - 8, py - 20, 50, 12);
                        g2.setColor(new Color(255, 215, 60));
                        g2.drawString("MADEN S1", px - 6, py - 10);

                        // Maden binası önünde çalışan örnek Yugg'ları (24x24 doku -> 16x16 dünya boyutunda) animasyonlu çiz
                        if (yuggWalkFrames[0] != null) {
                            long tick = simEngine.getClock().getCurrentTick();
                            int frameIdx = (int) ((tick / 3) & 3);
                            int offset = (int) ((tick % 40) < 20 ? (tick % 20) : (20 - (tick % 20)));
                            g2.drawImage(yuggWalkFrames[frameIdx], px + 36 + offset, py + 8, 16, 16, null);
                            g2.drawImage(yuggWalkFrames[(frameIdx + 2) & 3], px + 8, py + 38 + (offset / 2), 16, 16, null);
                        }
                    } else {
                        // Henüz doğal "MAĞARA" etiketi
                        g2.setFont(new Font("Consolas", Font.PLAIN, 9));
                        g2.setColor(new Color(0, 0, 0, 180));
                        g2.fillRect(px - 4, py - 18, 40, 11);
                        g2.setColor(new Color(200, 210, 220));
                        g2.drawString("MAGARA", px - 2, py - 9);
                    }
                }

                // 4) Merkezi İlahi Sunak ve Y-Sort (Custom Pivot / Transparency Sort Axis) Çizimi:
                // Sunak 128x128 (4x4 kare) görünür ama SADECE TEK BİR ZEMİN KARESİNDE (ALTAR_TILE_X, ALTAR_TILE_Y) yer alır!
                // Y-Sorting kuralı: Y koordinatı sunağın zemin karesinden küçük olan Yugg'lar HEYKELİN ARKASINDAN yürür (önce çizilir),
                // Y koordinatı sunağın zemin karesine eşit veya büyük olan Yugg'lar ise SUNAĞIN MERDİVENİNDEN ÇIKIYORMUŞ GİBİ ÖNÜNDE/ÜSTÜNDE çizilir!
                if (cx == 0 && cy == 0 && altarTex128 != null) {
                    int altarPx = ALTAR_TILE_X * TILE_PIXEL_SIZE;
                    int altarPy = ALTAR_TILE_Y * TILE_PIXEL_SIZE;
                    long tick = simEngine.getClock().getCurrentTick();
                    int frameIdx = (int) ((tick / 3) & 3);
                    int walkCycle = (int) (tick % 80);
                    int backYuggOffsetX = (walkCycle < 40) ? (walkCycle * 2) : ((80 - walkCycle) * 2);

                    // A) ÖNCE: Y < altarPy olan Yugg'lar (Heykelin ve gürzün ARKASINDAN geçen Yugg'lar)
                    if (yuggWalkFrames[0] != null) {
                        g2.drawImage(yuggWalkFrames[frameIdx], altarPx - 32 + backYuggOffsetX, altarPy - 56, 16, 16, null);
                        g2.drawImage(yuggWalkFrames[(frameIdx + 1) & 3], altarPx + 28 - (backYuggOffsetX / 2), altarPy - 40, 16, 16, null);
                    }

                    // B) ORTADA: 128x128 Altın İlahi Sunak (Alt-Merkez Merdiven Kaidesi tam tek kareye [altarPx, altarPy] oturur!)
                    // 128x128 görselin alt merdiven tabanı (X: -48px ortalı, Y: -92px yukarı uzanan heykel, +36px taban)
                    g2.drawImage(altarTex128, altarPx - 48, altarPy - 92, 128, 128, null);

                    // Sadece tek etkileşim karesini belli eden hafif altın taban vurgusu
                    if (showGridLines && zoom >= 0.7f) {
                        g2.setColor(new Color(255, 215, 0, 140));
                        g2.drawRect(altarPx, altarPy, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);
                    }

                    // C) SONRA: Y >= altarPy olan Yugg'lar (Sunağın merdivenlerine tırmanan / üstüne çıkıp etkileşime giren Yugg'lar!)
                    if (yuggWalkFrames[0] != null) {
                        int stairClimb = (int) ((tick % 30) < 15 ? (tick % 15) : (15 - (tick % 15)));
                        // Tam sunağın tek etkileşim karesinin (merdivenlerin) üstüne çıkan Yugg
                        g2.drawImage(yuggWalkFrames[(frameIdx + 2) & 3], altarPx + 8, altarPy + 14 - stairClimb, 16, 16, null);
                        // Sağ basamaklardan sunağa yaklaşan Yugg
                        g2.drawImage(yuggWalkFrames[(frameIdx + 3) & 3], altarPx + 26 - (stairClimb / 2), altarPy + 18 - (stairClimb / 2), 16, 16, null);
                    }
                }

                // 5) Chunk Sınır Çizgisi (32x32 kare = 1024x1024 piksel)
                g2.setColor(new Color(255, 180, 60, 110));
                g2.setStroke(new BasicStroke(2.0f));
                g2.drawRect(
                    cx * CHUNK_SIZE * TILE_PIXEL_SIZE,
                    cy * CHUNK_SIZE * TILE_PIXEL_SIZE,
                    CHUNK_SIZE * TILE_PIXEL_SIZE,
                    CHUNK_SIZE * TILE_PIXEL_SIZE
                );
            }
        }

        // 4) Mouse Hover Seçim Karesi
        int hpx = hoverWorldX * TILE_PIXEL_SIZE;
        int hpy = hoverWorldY * TILE_PIXEL_SIZE;
        g2.setColor(new Color(255, 255, 255, 200));
        g2.setStroke(new BasicStroke(2.0f));
        g2.drawRect(hpx, hpy, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);

        g2.setTransform(oldTransform);

        // 5) Veri Odaklı Üst/Yan Bilgi Paneli (HUD)
        drawHudOverlay(g2, viewW, viewH);
    }

    private void drawSurfaceResourceOverlay(Graphics2D g2, int px, int py, byte resType) {
        switch (resType) {
            case RESOURCE_MARBLE -> {
                // Mermer (Parlak beyaz/gri damarlar)
                g2.setColor(new Color(235, 240, 245, 210));
                g2.fillRect(px + 6, py + 6, 8, 8);
                g2.fillRect(px + 16, py + 15, 9, 8);
                g2.setColor(new Color(140, 150, 165));
                g2.drawRect(px + 6, py + 6, 8, 8);
            }
            case RESOURCE_COPPER -> {
                // Bakır (Turuncu/Bakır cevher damarları)
                g2.setColor(new Color(225, 120, 55, 220));
                g2.fillRect(px + 7, py + 8, 7, 7);
                g2.fillRect(px + 17, py + 14, 8, 8);
                g2.setColor(new Color(110, 190, 150)); // Oksitlenmiş bakır yeşili detayı
                g2.fillRect(px + 10, py + 18, 5, 5);
            }
            case RESOURCE_BASALT -> {
                // Bazalt (Koyu köşeli sütun kayalar)
                g2.setColor(new Color(35, 40, 48, 230));
                g2.fillRect(px + 5, py + 5, 10, 12);
                g2.fillRect(px + 17, py + 12, 9, 12);
                g2.setColor(new Color(95, 105, 120));
                g2.drawRect(px + 5, py + 5, 10, 12);
            }
            case RESOURCE_WILD_MUSHROOM -> {
                // Yabani Mantar (16x16 ölçekli parlayan dağ mantarı)
                g2.setColor(new Color(190, 175, 150));
                g2.fillRect(px + 13, py + 16, 6, 9); // Gövde
                g2.setColor(new Color(130, 80, 210));
                g2.fillOval(px + 8, py + 9, 16, 10); // Şapka
                g2.setColor(new Color(190, 240, 255));
                g2.fillRect(px + 12, py + 12, 3, 3);
                g2.fillRect(px + 18, py + 13, 2, 2);
            }
        }
    }

    private void drawHudOverlay(Graphics2D g2, int viewW, int viewH) {
        // Sol Üst: Simülasyon & Kamera Durumu
        g2.setColor(new Color(15, 18, 24, 225));
        g2.fillRoundRect(14, 14, 410, 155, 8, 8);
        g2.setColor(new Color(90, 105, 125));
        g2.drawRoundRect(14, 14, 410, 155, 8, 8);

        g2.setFont(new Font("Consolas", Font.BOLD, 14));
        g2.setColor(new Color(240, 200, 90));
        g2.drawString("YUGG LORD - HARITA & CHUNK ONIZLEYICI", 26, 36);

        g2.setFont(new Font("Consolas", Font.PLAIN, 12));
        g2.setColor(new Color(210, 220, 230));
        g2.drawString(String.format("Simulasyon Tick (20 TPS) : #%d %s",
            simEngine.getClock().getCurrentTick(),
            simEngine.getClock().isPaused() ? "[DURAKLATILDI]" : "[AKTIF]"), 26, 58);
        g2.drawString(String.format("Acik Chunk Sayisi        : %d (Her Chunk 64x64 = 4096 Kare)",
            world.getLoadedChunkCount()), 26, 76);
        g2.drawString(String.format("Kamera Zoom              : %.2fx (%s)",
            zoom, zoom < 0.7f ? "MAKRO - Song of Syx" : "MIKRO - Mindustry"), 26, 94);
        g2.setColor(new Color(160, 185, 210));
        g2.drawString("Kontroller: [WASD] Kamera | [Tekerlek] Zoom | [G] Izgara", 26, 120);
        g2.drawString("[Sol Tik] Magara->Maden Imar Et | [U] Komsu Chunk Ac", 26, 138);
        g2.drawString("[Bosluk] Simulasyonu Duraklat/Baslat", 26, 156);

        // Sağ Üst: Mouse Hover Kare Denetçisi (Inspector)
        int cx = WorldGrid.toChunkCoord(hoverWorldX);
        int cy = WorldGrid.toChunkCoord(hoverWorldY);
        int lx = WorldGrid.toLocalCoord(hoverWorldX);
        int ly = WorldGrid.toLocalCoord(hoverWorldY);
        Chunk chunk = world.getChunk(cx, cy);

        int boxW = 340;
        int boxX = viewW - boxW - 14;
        g2.setColor(new Color(15, 18, 24, 230));
        g2.fillRoundRect(boxX, 14, boxW, 135, 8, 8);
        g2.setColor(new Color(90, 105, 125));
        g2.drawRoundRect(boxX, 14, boxW, 135, 8, 8);

        g2.setFont(new Font("Consolas", Font.BOLD, 13));
        g2.setColor(new Color(130, 210, 255));
        g2.drawString("MOUSE HOVER KARE DENETCISI", boxX + 14, 35);

        g2.setFont(new Font("Consolas", Font.PLAIN, 12));
        g2.setColor(Color.WHITE);
        g2.drawString(String.format("Dunya Koordinati : (%d, %d)", hoverWorldX, hoverWorldY), boxX + 14, 56);
        g2.drawString(String.format("Chunk / Lokal    : Chunk(%d, %d) | Lokal(%d, %d)", cx, cy, lx, ly), boxX + 14, 74);

        if (chunk != null) {
            byte terrain = chunk.getTerrain(lx, ly);
            String terrainName = (terrain == TERRAIN_STONE) ? "Dag Kayasi (stone.png)" : "Toprak (dirt.png)";
            g2.drawString("Zemin Turu       : " + terrainName, boxX + 14, 92);

            if (chunk.hasFlag(lx, ly, FLAG_CENTRAL_ALTAR)) {
                g2.setColor(new Color(255, 215, 0));
                g2.drawString("Ozel Yapi        : ALTIN ILAHI SUNAK (1x1 Pivot / Y-Sort)", boxX + 14, 112);
            } else if (chunk.hasFlag(lx, ly, FLAG_CAVE_ENTRANCE)) {
                boolean isMine = chunk.hasFlag(lx, ly, FLAG_HAS_BUILDING);
                g2.setColor(new Color(255, 210, 70));
                g2.drawString("Ozel Yapi        : " + (isMine
                    ? "MADEN BINASI (ID: " + chunk.getBuildingEntity(lx, ly) + ")"
                    : "DOGAL MAGARA (Imar Edilebilir)"), boxX + 14, 112);
            } else {
                byte res = chunk.getSurfaceResourceType(lx, ly);
                short amt = chunk.getSurfaceResourceAmount(lx, ly);
                String resName = switch (res) {
                    case RESOURCE_MARBLE -> "Mermer (" + amt + " rezerv)";
                    case RESOURCE_COPPER -> "Bakir (" + amt + " rezerv)";
                    case RESOURCE_BASALT -> "Bazalt (" + amt + " rezerv)";
                    case RESOURCE_WILD_MUSHROOM -> "Yabani Mantar (" + amt + " adet)";
                    default -> "Yok";
                };
                g2.setColor(new Color(180, 230, 180));
                g2.drawString("Yuzey Kaynagi    : " + resName, boxX + 14, 112);
            }
        } else {
            g2.setColor(new Color(185, 160, 220));
            g2.drawString("Durum            : KARA BULUTLAR (Kilitli Chunk)", boxX + 14, 96);
            g2.drawString("Acma Kosulu      : Ilahi Sunu Tamamlanmali!", boxX + 14, 114);
        }
    }

    /**
     * Haritanın anlık görüntüsünü PNG dosyasına kaydeder (Test ve doğrulama için).
     */
    public void exportPreviewImage(File outFile) throws IOException {
        int w = 1280;
        int h = 800;
        this.camX = ALTAR_TILE_X * TILE_PIXEL_SIZE;
        this.camY = (ALTAR_TILE_Y - 2) * TILE_PIXEL_SIZE;
        this.zoom = 1.6f;
        this.hoverWorldX = ALTAR_TILE_X;
        this.hoverWorldY = ALTAR_TILE_Y;

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        g2.setColor(new Color(18, 18, 22));
        g2.fillRect(0, 0, w, h);
        renderMap(g2, w, h);
        g2.dispose();
        ImageIO.write(img, "PNG", outFile);
    }

    public static void main(String[] args) throws Exception {
        MapPreviewApp app = new MapPreviewApp();

        // Her çalıştığında güncel önizleme görselini de kaydet
        File previewFile = new File("assets/textures/map_preview_screenshot.png");
        app.exportPreviewImage(previewFile);
        System.out.println("[OK] Harita onizleme gorseli uretildi: " + previewFile.getAbsolutePath());

        if (args.length > 0 && args[0].equals("--headless")) {
            System.exit(0);
            return;
        }

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Yugg Lord - Görsel Harita ve Chunk Testi (32x32 Pixel Art)");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(app);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            app.requestFocusInWindow();
        });
    }
}

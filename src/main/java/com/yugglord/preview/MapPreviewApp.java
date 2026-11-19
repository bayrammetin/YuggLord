package com.yugglord.preview;

import com.yugglord.core.SimulationEngine;
import com.yugglord.world.CentralAltar;
import com.yugglord.world.Chunk;
import com.yugglord.world.StorageManager;
import com.yugglord.world.WorldGrid;
import com.yugglord.world.YuggColonyManager;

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
 * Yugg Lord - Görsel Harita, Chunk, 3 Seviyeli Depo, Yugg Toplama/Taşıma ve 20 TPS Simülasyon Önizleyicisi.
 *
 * Özellikler:
 * 1. 64x64 Tek Chunk başlangıç, ortada (32, 32) Altın İlahi Sunak (1x1 Y-Sort Pivot) ve Kara Bulutlar.
 * 2. 24x24 yüzey kaynakları (Bakır, Mermer, Bazalt, Yabani Mantar) ve 3 Seviyeli Depolama Binası (StorageManager).
 * 3. İşçi & Lojistik Yönetim Paneli (TAB veya üst bardaki butonla açılır/kapanır):
 *    - Boşta Yugg'ları Bakır / Mermer / Bazalt / Mantar toplama işine (Kaynak -> Depo) atama (+/-).
 *    - Boşta Yugg'ları Sunak Taşıyıcısı (Depo -> Sunak) işine atama ve hangi kaynağın Sunağa taşınacağını seçme.
 *    - Depo Binasını Seviye 1 -> Seviye 2 -> Seviye 3 olarak yükseltme ve anlık stokları izleme.
 * 4. F11 ile açılıp kapanan teknik bilgi ve Mouse Hover kare denetçisi pencereleri.
 */
public final class MapPreviewApp extends JPanel implements ActionListener {

    public static final int TILE_PIXEL_SIZE = 32;

    private final WorldGrid world;
    private final StorageManager storageManager;
    private final YuggColonyManager colonyManager;
    private final SimulationEngine simEngine;

    private BufferedImage dirtTex32;
    private BufferedImage stoneTex32;
    private BufferedImage caveTex64;
    private BufferedImage altarTex128;
    private BufferedImage copperTex24;
    private BufferedImage marbleTex24;
    private BufferedImage basaltTex24;
    private BufferedImage mushroomTex24;
    private final BufferedImage[] storageLevelTextures = new BufferedImage[3]; // Seviye 1, 2, 3 Depo görselleri
    private final BufferedImage[] yuggWalkFrames = new BufferedImage[4];

    // Merkezi Altın Sunak sadece TEK BİR ZEMİN KARESİ kaplar (Chunk(0,0) tam ortası: 32, 32)
    private static final int ALTAR_TILE_X = ALTAR_CENTER_LOCAL_X;
    private static final int ALTAR_TILE_Y = ALTAR_CENTER_LOCAL_Y;

    // Başlangıç Depo Binası Konumu (Sunağın 3 kare sağında: 35, 32)
    private static final int START_STORAGE_X = ALTAR_CENTER_LOCAL_X + 3;
    private static final int START_STORAGE_Y = ALTAR_CENTER_LOCAL_Y;

    private final Random worldRng = new Random(421337L);

    // Kamera ve Etkileşim Durumu
    private float camX = ALTAR_TILE_X * TILE_PIXEL_SIZE;
    private float camY = ALTAR_TILE_Y * TILE_PIXEL_SIZE;
    private float zoom = 1.0f;

    private int hoverWorldX = 0;
    private int hoverWorldY = 0;
    private boolean upPressed, downPressed, leftPressed, rightPressed, shiftPressed;
    private boolean showGridLines = true;
    private boolean showInfoPanels = false;      // F11 ile açılıp kapanır (Varsayılan: kapalı)
    private boolean showManagementPanel = true;  // TAB veya üst bar butonu ile açılıp kapanır (İşçi & Depo Yönetimi)

    public MapPreviewApp() throws IOException {
        this.world = new WorldGrid();
        this.storageManager = new StorageManager();
        this.colonyManager = new YuggColonyManager();
        this.simEngine = new SimulationEngine();

        loadAndProcessTextures();
        generateSampleMountainWorld();

        // 20 TPS Simülasyon Sistemi: Yugg toplama (Kaynak -> Depo) ve taşıma (Depo -> Sunak) döngüsü
        simEngine.registerSystem(currentTick -> {
            colonyManager.updateTick(world, storageManager, currentTick);
        });

        setPreferredSize(new Dimension(1280, 800));
        setBackground(new Color(18, 18, 22));
        setFocusable(true);
        setFocusTraversalKeysEnabled(false); // TAB tuşunun yönetim panelini açıp kapatabilmesi için
        setupInputHandlers();

        // 60 FPS Render Döngüsü (16ms)
        Timer renderTimer = new Timer(16, this);
        renderTimer.start();
    }

    private void loadAndProcessTextures() throws IOException {
        BufferedImage rawDirt = ImageIO.read(new File("assets/textures/dirt_raw.jpg"));
        BufferedImage rawStone = ImageIO.read(new File("assets/textures/stone_raw.jpg"));
        BufferedImage rawCave = ImageIO.read(new File("assets/textures/cave_raw.png"));

        dirtTex32 = scalePixelArt(rawDirt, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);
        stoneTex32 = scalePixelArt(rawStone, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);

        BufferedImage transparentCave = removeWhiteBackground(rawCave);
        caveTex64 = scalePixelArt(transparentCave, 48, 48);

        ImageIO.write(dirtTex32, "PNG", new File("assets/textures/dirt_32.png"));
        ImageIO.write(stoneTex32, "PNG", new File("assets/textures/stone_32.png"));
        ImageIO.write(caveTex64, "PNG", new File("assets/textures/cave_transparent.png"));

        File yuggSheetFile = new File("assets/textures/yugg_walk_24x24.png");
        if (yuggSheetFile.exists()) {
            BufferedImage sheet = ImageIO.read(yuggSheetFile);
            for (int i = 0; i < 4; i++) {
                yuggWalkFrames[i] = sheet.getSubimage(i * 24, 0, 24, 24);
            }
        }

        File altarFile = new File("assets/textures/altar_golden_128.png");
        if (altarFile.exists()) {
            altarTex128 = ImageIO.read(altarFile);
        }

        File copperFile = new File("assets/textures/copper_24.png");
        if (copperFile.exists()) copperTex24 = ImageIO.read(copperFile);
        File marbleFile = new File("assets/textures/marble_24.png");
        if (marbleFile.exists()) marbleTex24 = ImageIO.read(marbleFile);
        File basaltFile = new File("assets/textures/basalt_24.png");
        if (basaltFile.exists()) basaltTex24 = ImageIO.read(basaltFile);
        File mushroomFile = new File("assets/textures/mushroom_24.png");
        if (mushroomFile.exists()) mushroomTex24 = ImageIO.read(mushroomFile);

        // 3 Seviyeli Depo Görselleri (Kullanıcı assets/textures/storage_lvl1..3.png eklediğinde otomatik yüklenir)
        for (int lvl = 1; lvl <= 3; lvl++) {
            File storageFile = new File("assets/textures/storage_lvl" + lvl + ".png");
            if (storageFile.exists()) {
                storageLevelTextures[lvl - 1] = ImageIO.read(storageFile);
            }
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
     * Ortasına (32, 32) Merkezi Altın Sunağı, yanına (28, 32) Seviye 1 Başlangıç Deposunu
     * ve 8 adet başlangıç Yugg işçisini yerleştirir.
     */
    private void generateSampleMountainWorld() {
        Chunk startChunk = world.initializeStartingWorld(worldRng);

        // Başlangıç Deposunun (28, 32) mağara ile çakışmadığından emin ol ve Seviye 1 Depo inşa et
        startChunk.removeFlag(START_STORAGE_X, START_STORAGE_Y, FLAG_CAVE_ENTRANCE);
        storageManager.addStorageBuilding(world, START_STORAGE_X, START_STORAGE_Y);

        // Başlangıçta Sunak ve Depo çevresinde 8 adet Boşta (JOB_IDLE) Yugg işçisi oluştur
        for (int i = 0; i < 8; i++) {
            float sx = ALTAR_TILE_X - 2 + (i % 4) * 1.2f;
            float sy = ALTAR_TILE_Y - 1 + (i / 4) * 2.0f;
            colonyManager.spawnYugg(sx, sy, JOB_IDLE);
        }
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
                    case KeyEvent.VK_TAB, KeyEvent.VK_M -> {
                        showManagementPanel = !showManagementPanel;
                        repaint();
                    }
                    case KeyEvent.VK_F11 -> {
                        showInfoPanels = !showInfoPanels;
                        repaint();
                    }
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
                // 1) Önce Üst Bar veya İşçi & Depo Yönetim Paneli üzerindeki butonlara tıklanıp tıklanmadığını kontrol et
                if (handleUiMouseClick(e.getX(), e.getY())) {
                    repaint();
                    return;
                }

                // 2) Harita üzerindeki karelere tıklama etkileşimi
                updateHoverCoords(e.getX(), e.getY());
                int cx = WorldGrid.toChunkCoord(hoverWorldX);
                int cy = WorldGrid.toChunkCoord(hoverWorldY);
                int lx = WorldGrid.toLocalCoord(hoverWorldX);
                int ly = WorldGrid.toLocalCoord(hoverWorldY);
                Chunk chunk = world.getChunk(cx, cy);
                if (chunk == null) return;

                // Tıklanan karede Depo Binası varsa -> Seviyesini yükselt (S1 -> S2 -> S3)
                if (chunk.hasFlag(lx, ly, FLAG_STORAGE_BUILDING)) {
                    int slot = storageManager.getStorageSlotAt(hoverWorldX, hoverWorldY);
                    if (slot >= 0) {
                        storageManager.upgradeStorage(slot);
                    }
                } else if (chunk.hasFlag(lx, ly, FLAG_CAVE_ENTRANCE)) {
                    // Doğal bir mağaraya tıklandıysa -> Maden Binasına dönüştür ve koloniye +2 yeni Yugg ekle!
                    int targetIdx = Chunk.toIndex(lx, ly);
                    for (int s = 0; s < chunk.getCaveCount(); s++) {
                        if (chunk.getCaveTileIndex(s) == targetIdx && !chunk.isCaveConvertedToMine(s)) {
                            chunk.convertCaveToMineBuilding(s, 1000 + (int) simEngine.getClock().getCurrentTick());
                            colonyManager.spawnYugg(hoverWorldX + 0.5f, hoverWorldY + 1.0f, JOB_IDLE);
                            colonyManager.spawnYugg(hoverWorldX + 1.0f, hoverWorldY + 0.5f, JOB_IDLE);
                            break;
                        }
                    }
                } else if (chunk.getSurfaceResourceType(lx, ly) != RESOURCE_NONE) {
                    // Yüzey madenine tıklandıysa manuel 25 birim kaz ve doğrudan Depoya ekle
                    byte resType = chunk.getSurfaceResourceType(lx, ly);
                    short mined = chunk.mineSurfaceResource(lx, ly, (short) 25);
                    if (mined > 0 && storageManager.getStorageCount() > 0) {
                        storageManager.deposit(0, resType, mined);
                    }
                }
                repaint();
            }
        });
    }

    /**
     * Üst Bar ve İşçi/Depo Yönetim Paneli üzerindeki buton tıklamalarını işler.
     *
     * @return Tıklama bir UI paneli tarafından yakalandıysa true.
     */
    private boolean handleUiMouseClick(int mx, int my) {
        // Nüfus bilgisinin hemen altındaki yeşil [TAB: Isci & Depo] kutucuğu (x: 14..179, y: 50..76)
        if (mx >= 14 && mx <= 179 && my >= 50 && my <= 76) {
            showManagementPanel = !showManagementPanel;
            return true;
        }

        if (!showManagementPanel) {
            return false;
        }

        int panelX = 14;
        int panelY = getHeight() - 330;
        int panelW = 440;
        int panelH = 316;

        // Tıklama Yönetim Paneli sınırları içinde değilse haritaya geçsin
        if (mx < panelX || mx > panelX + panelW || my < panelY || my > panelY + panelH) {
            return false;
        }

        // [+1 Yugg Ekle] test butonu (panelX + 315..425, panelY + 34..54)
        if (mx >= panelX + 315 && mx <= panelX + 425 && my >= panelY + 34 && my <= panelY + 56) {
            colonyManager.spawnYugg(ALTAR_TILE_X + 0.5f, ALTAR_TILE_Y + 1.5f, JOB_IDLE);
            return true;
        }

        // 5 Görev Satırı İçin [-] ve [+] Butonları:
        // Satır 0: Bakır Toplayıcı (JOB_GATHER_COPPER)
        // Satır 1: Mermer Toplayıcı (JOB_GATHER_MARBLE)
        // Satır 2: Bazalt Toplayıcı (JOB_GATHER_BASALT)
        // Satır 3: Mantar Toplayıcı (JOB_GATHER_MUSHROOM)
        // Satır 4: Sunak Taşıyıcısı (JOB_HAUL_TO_ALTAR - Depo -> Sunak)
        byte[] jobs = {
            JOB_GATHER_COPPER,
            JOB_GATHER_MARBLE,
            JOB_GATHER_BASALT,
            JOB_GATHER_MUSHROOM,
            JOB_HAUL_TO_ALTAR
        };

        int rowStartY = panelY + 68;
        int rowStepY = 26;
        int minusBtnX = panelX + 275;
        int plusBtnX = panelX + 355;
        int btnW = 28;
        int btnH = 20;

        for (int r = 0; r < jobs.length; r++) {
            int ry = rowStartY + r * rowStepY;
            if (my >= ry && my <= ry + btnH) {
                if (mx >= minusBtnX && mx <= minusBtnX + btnW) {
                    colonyManager.unassignWorkerFromJob(jobs[r]);
                    return true;
                }
                if (mx >= plusBtnX && mx <= plusBtnX + btnW) {
                    colonyManager.assignIdleWorkerToJob(jobs[r]);
                    return true;
                }
            }
        }

        // Depodan -> Sunağa taşınacak kaynak seçimi butonları (4 adet: Bakır, Mermer, Bazalt, Mantar)
        byte[] selectableResources = {
            RESOURCE_COPPER,
            RESOURCE_MARBLE,
            RESOURCE_BASALT,
            RESOURCE_WILD_MUSHROOM
        };
        int resBtnY = panelY + 216;
        for (int idx = 0; idx < selectableResources.length; idx++) {
            int bx = panelX + 14 + idx * 102;
            if (mx >= bx && mx <= bx + 96 && my >= resBtnY && my <= resBtnY + 22) {
                colonyManager.setSelectedAltarHaulResource(selectableResources[idx]);
                return true;
            }
        }

        // [DEPO YUKSELT (S1->S2->S3)] butonu (panelX + 295..425, panelY + 250..274)
        if (mx >= panelX + 295 && mx <= panelX + 425 && my >= panelY + 250 && my <= panelY + 274) {
            if (storageManager.getStorageCount() > 0) {
                storageManager.upgradeStorage(0);
            }
            return true;
        }

        return true; // Panel içindeki diğer tıklamalar haritaya geçmesin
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
                    g2.setColor(new Color(10, 11, 16, 245));
                    g2.fillRect(chunkPixelX, chunkPixelY, chunkPixelSize, chunkPixelSize);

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

                        if (showGridLines && zoom >= 0.7f) {
                            g2.setColor(new Color(0, 0, 0, 45));
                            g2.drawRect(px, py, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);
                        }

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

                    g2.drawImage(caveTex64, px - 8, py - 10, null);

                    boolean isMine = chunk.isCaveConvertedToMine(s);
                    if (isMine) {
                        g2.setColor(new Color(255, 195, 40, 220));
                        g2.setStroke(new BasicStroke(2.0f));
                        g2.drawRect(px - 6, py - 8, 44, 44);
                        g2.setFont(new Font("Consolas", Font.BOLD, 10));
                        g2.setColor(new Color(20, 20, 20, 210));
                        g2.fillRect(px - 8, py - 20, 50, 12);
                        g2.setColor(new Color(255, 215, 60));
                        g2.drawString("MADEN S1", px - 6, py - 10);
                    } else {
                        g2.setFont(new Font("Consolas", Font.PLAIN, 9));
                        g2.setColor(new Color(0, 0, 0, 180));
                        g2.fillRect(px - 4, py - 18, 40, 11);
                        g2.setColor(new Color(200, 210, 220));
                        g2.drawString("MAGARA", px - 2, py - 9);
                    }
                }

                // 3) Chunk Sınır Çizgisi
                g2.setColor(new Color(255, 180, 60, 110));
                g2.setStroke(new BasicStroke(2.0f));
                g2.drawRect(chunkPixelX, chunkPixelY, chunkPixelSize, chunkPixelSize);
            }
        }

        // 4) 3 Seviyeli Depo Binalarını Çiz
        drawStorageBuildings(g2);

        // 5) Y-Sorting ile Yugg'ları ve Merkezi Altın İlahi Sunağı Çiz:
        //    A) Önce Y < ALTAR_TILE_Y olan Yugg'lar (Heykelin arkasından geçenler)
        drawColonyYuggs(g2, true);

        //    B) Ortada 128x128 Altın İlahi Sunak (1x1 Pivot karesi: ALTAR_TILE_X, ALTAR_TILE_Y)
        if (altarTex128 != null) {
            int altarPx = ALTAR_TILE_X * TILE_PIXEL_SIZE;
            int altarPy = ALTAR_TILE_Y * TILE_PIXEL_SIZE;
            g2.drawImage(altarTex128, altarPx - 48, altarPy - 92, 128, 128, null);

            if (showGridLines && zoom >= 0.7f) {
                g2.setColor(new Color(255, 215, 0, 140));
                g2.drawRect(altarPx, altarPy, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);
            }
        }

        //    C) Sonra Y >= ALTAR_TILE_Y olan Yugg'lar (Sunağın merdivenlerinden çıkan / önünde yürüyenler)
        drawColonyYuggs(g2, false);

        // 6) Mouse Hover Seçim Karesi
        int hpx = hoverWorldX * TILE_PIXEL_SIZE;
        int hpy = hoverWorldY * TILE_PIXEL_SIZE;
        g2.setColor(new Color(255, 255, 255, 200));
        g2.setStroke(new BasicStroke(2.0f));
        g2.drawRect(hpx, hpy, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);

        g2.setTransform(oldTransform);

        // 7) Üst Nüfus Barı, İşçi/Depo Yönetim Paneli ve F11 Bilgi Pencereleri
        drawHudOverlay(g2, viewW, viewH);
    }

    /**
     * 3 Seviyeli Depo Binalarını çizer.
     * Kullanıcı assets/textures/storage_lvl1..3.png eklediğinde doğrudan o görseli çizer;
     * henüz eklenmemişse seviyeye göre (S1, S2, S3) piksel-art ambar görünümü çizer.
     */
    private void drawStorageBuildings(Graphics2D g2) {
        for (int s = 0; s < storageManager.getStorageCount(); s++) {
            int wx = storageManager.getStorageWorldX(s);
            int wy = storageManager.getStorageWorldY(s);
            byte lvl = storageManager.getStorageLevel(s);
            int px = wx * TILE_PIXEL_SIZE;
            int py = wy * TILE_PIXEL_SIZE;

            BufferedImage tex = (lvl >= 1 && lvl <= 3) ? storageLevelTextures[lvl - 1] : null;
            if (tex != null) {
                // Depo görselini (48x48 merkezli) 32x32 etkileşim karesinin üstüne heybetli şekilde oturt
                g2.drawImage(tex, px - 8, py - 10, 48, 48, null);
            } else {
                // Geçici 3 Seviyeli Pixel-Art Depo Görünümü (Kullanıcı görseli hazır olana kadar)
                if (lvl == 1) {
                    // Seviye 1: Ahşap & Taş Tabanlı İlkel Depo
                    g2.setColor(new Color(95, 65, 38));
                    g2.fillRect(px + 2, py + 4, 28, 26);
                    g2.setColor(new Color(145, 105, 62));
                    g2.fillRect(px + 5, py + 7, 10, 10);
                    g2.fillRect(px + 17, py + 7, 10, 10);
                    g2.fillRect(px + 5, py + 18, 22, 9);
                    g2.setColor(new Color(50, 35, 20));
                    g2.drawRect(px + 2, py + 4, 28, 26);
                } else if (lvl == 2) {
                    // Seviye 2: Bakır Perçinli & Bazalt Duvarlı Güçlendirilmiş Depo
                    g2.setColor(new Color(60, 68, 78));
                    g2.fillRect(px + 1, py + 2, 30, 28);
                    g2.setColor(new Color(205, 115, 55));
                    g2.drawRect(px + 2, py + 3, 28, 26);
                    g2.fillRect(px + 5, py + 6, 10, 10);
                    g2.fillRect(px + 17, py + 6, 10, 10);
                    g2.setColor(new Color(160, 175, 190));
                    g2.fillRect(px + 5, py + 18, 22, 9);
                } else {
                    // Seviye 3: Altın Kemerli & Mermer Sütunlu Usta Koloni Ambarı
                    g2.setColor(new Color(45, 40, 58));
                    g2.fillRect(px, py, 32, 31);
                    g2.setColor(new Color(245, 200, 65));
                    g2.setStroke(new BasicStroke(2.0f));
                    g2.drawRect(px + 1, py + 1, 30, 29);
                    g2.setColor(new Color(225, 230, 240));
                    g2.fillRect(px + 4, py + 5, 11, 11);
                    g2.fillRect(px + 17, py + 5, 11, 11);
                    g2.setColor(new Color(235, 175, 50));
                    g2.fillRect(px + 4, py + 18, 24, 10);
                }
            }

            // Depo Üst Etiketi (Seviye ve Doluluk)
            int stored = storageManager.getTotalStoredInSlot(s);
            int cap = storageManager.getCapacity(s);
            String label = "DEPO S" + lvl + " (" + stored + "/" + cap + ")";
            g2.setFont(new Font("Consolas", Font.BOLD, 9));
            g2.setColor(new Color(15, 18, 24, 215));
            g2.fillRect(px - 18, py - 14, 72, 12);
            g2.setColor(lvl == 3 ? new Color(255, 225, 80) : new Color(150, 230, 255));
            g2.drawString(label, px - 16, py - 5);
        }
    }

    /**
     * YuggColonyManager içindeki tüm gerçek işçileri Y-Sorting sırasına göre ve sırtlarındaki
     * 10x10 piksel kaynak yükleriyle birlikte çizer.
     */
    private void drawColonyYuggs(Graphics2D g2, boolean behindAltarPass) {
        if (yuggWalkFrames[0] == null) {
            return;
        }
        long tick = simEngine.getClock().getCurrentTick();
        int count = colonyManager.getYuggCount();

        for (int i = 0; i < count; i++) {
            float tx = colonyManager.getTilePosX(i);
            float ty = colonyManager.getTilePosY(i);
            boolean isBehindAltar = ty < ALTAR_TILE_Y;
            if (isBehindAltar != behindAltarPass) {
                continue;
            }

            int px = Math.round(tx * TILE_PIXEL_SIZE) - 8;
            int py = Math.round(ty * TILE_PIXEL_SIZE) - 10;
            int frameIdx = (int) (((tick / 3) + i) & 3);

            // 16x16 dünya boyutunda Yugg'u çiz
            g2.drawImage(yuggWalkFrames[frameIdx], px, py, 16, 16, null);

            // Eğer sırtında kaynak taşıyorsa (Kaynak -> Depo veya Depo -> Sunak), sırtında 10x10 ikonu çiz
            short carriedAmt = colonyManager.getCarriedItemAmount(i);
            if (carriedAmt > 0) {
                BufferedImage itemTex = getResourceTexture(colonyManager.getCarriedItemType(i));
                if (itemTex != null) {
                    g2.drawImage(itemTex, px + 3, py - 6, 10, 10, null);
                }
            }
        }
    }

    private BufferedImage getResourceTexture(byte resType) {
        return switch (resType) {
            case RESOURCE_COPPER -> copperTex24;
            case RESOURCE_MARBLE -> marbleTex24;
            case RESOURCE_BASALT -> basaltTex24;
            case RESOURCE_WILD_MUSHROOM -> mushroomTex24;
            default -> null;
        };
    }

    private void drawSurfaceResourceOverlay(Graphics2D g2, int px, int py, byte resType) {
        BufferedImage tex = getResourceTexture(resType);
        if (tex != null) {
            g2.drawImage(tex, px + 4, py + 4, 24, 24, null);
        }
    }

    private void drawHudOverlay(Graphics2D g2, int viewW, int viewH) {
        int totalYuggs = colonyManager.getYuggCount();
        int idleYuggs = colonyManager.getJobCount(JOB_IDLE);

        // 1) HER ZAMAN GÖRÜNÜR ÜST BAR: Haritadaki Yugg Nüfusu + F11 İpucu
        int topBarY = 10;
        int topBarH = 34;
        int topBarW = 365;
        g2.setColor(new Color(15, 18, 24, 235));
        g2.fillRoundRect(14, topBarY, topBarW, topBarH, 8, 8);
        g2.setColor(new Color(120, 140, 165));
        g2.drawRoundRect(14, topBarY, topBarW, topBarH, 8, 8);

        if (yuggWalkFrames[0] != null) {
            g2.drawImage(yuggWalkFrames[0], 22, topBarY + 7, 20, 20, null);
        }
        g2.setFont(new Font("Consolas", Font.BOLD, 13));
        g2.setColor(new Color(255, 220, 100));
        g2.drawString("YUGG NUFUSU: " + totalYuggs + " (Bosta: " + idleYuggs + ")", 46, topBarY + 22);

        g2.setFont(new Font("Consolas", Font.PLAIN, 11));
        g2.setColor(new Color(155, 175, 195));
        g2.drawString("[F11: Bilgi]", 288, topBarY + 21);

        // Nüfus Bilgisinin Hemen Aşağısında: Yeşil [TAB: Isci & Depo] Kutucuğu
        int tabBoxY = topBarY + topBarH + 6; // 50px
        int tabBoxW = 165;
        int tabBoxH = 26;
        g2.setColor(showManagementPanel ? new Color(45, 95, 70, 235) : new Color(32, 42, 54, 235));
        g2.fillRoundRect(14, tabBoxY, tabBoxW, tabBoxH, 7, 7);
        g2.setColor(new Color(120, 210, 160));
        g2.drawRoundRect(14, tabBoxY, tabBoxW, tabBoxH, 7, 7);
        g2.setFont(new Font("Consolas", Font.BOLD, 12));
        g2.setColor(Color.WHITE);
        g2.drawString("[TAB: Isci & Depo]", 26, tabBoxY + 17);

        // 2) SOL ALT: İŞÇİ, TOPLAMA VE 3 SEVİYELİ DEPO YÖNETİM PANELİ
        if (showManagementPanel) {
            drawWorkerAndStorageManagementPanel(g2, viewH);
        }

        // 3) SADECE F11 TUŞUNA BASILDIĞINDA GÖRÜNEN BİLGİ PENCERELERİ (Yeşil Kutucuğun Aşağısında)
        if (!showInfoPanels) {
            return;
        }

        int panelTopY = tabBoxY + tabBoxH + 8; // 84px (Nüfus ve yeşil kutucuğun hemen aşağısı)

        // Sol Panel (Nüfus bilgisinin aşağısında): Simülasyon & Kamera Durumu
        g2.setColor(new Color(15, 18, 24, 225));
        g2.fillRoundRect(14, panelTopY, 410, 160, 8, 8);
        g2.setColor(new Color(90, 105, 125));
        g2.drawRoundRect(14, panelTopY, 410, 160, 8, 8);

        g2.setFont(new Font("Consolas", Font.BOLD, 14));
        g2.setColor(new Color(240, 200, 90));
        g2.drawString("YUGG LORD - HARITA & CHUNK ONIZLEYICI", 26, panelTopY + 22);

        g2.setFont(new Font("Consolas", Font.PLAIN, 12));
        g2.setColor(new Color(210, 220, 230));
        g2.drawString(String.format("Simulasyon Tick (20 TPS) : #%d %s",
            simEngine.getClock().getCurrentTick(),
            simEngine.getClock().isPaused() ? "[DURAKLATILDI]" : "[AKTIF]"), 26, panelTopY + 44);
        g2.drawString(String.format("Acik Chunk Sayisi        : %d (Her Chunk 64x64 = 4096 Kare)",
            world.getLoadedChunkCount()), 26, panelTopY + 62);
        g2.drawString(String.format("Kamera Zoom              : %.2fx (%s)",
            zoom, zoom < 0.7f ? "MAKRO - Song of Syx" : "MIKRO - Mindustry"), 26, panelTopY + 80);
        g2.setColor(new Color(160, 185, 210));
        g2.drawString("Kontroller: [WASD] Kamera | [Tekerlek] Zoom | [G] Izgara", 26, panelTopY + 106);
        g2.drawString("[Sol Tik] Magara->Maden / Depo Yukselt | [U] Chunk Ac", 26, panelTopY + 124);
        g2.drawString("[Bosluk] Duraklat/Baslat | [F11] Bilgi Pencereleri Gizle", 26, panelTopY + 142);

        // Sağ Panel (Nüfus bilgisinin aşağısındaki hizada): Mouse Hover Kare Denetçisi (Inspector)
        int cx = WorldGrid.toChunkCoord(hoverWorldX);
        int cy = WorldGrid.toChunkCoord(hoverWorldY);
        int lx = WorldGrid.toLocalCoord(hoverWorldX);
        int ly = WorldGrid.toLocalCoord(hoverWorldY);
        Chunk chunk = world.getChunk(cx, cy);

        int boxW = 340;
        int boxX = viewW - boxW - 14;
        g2.setColor(new Color(15, 18, 24, 230));
        g2.fillRoundRect(boxX, panelTopY, boxW, 135, 8, 8);
        g2.setColor(new Color(90, 105, 125));
        g2.drawRoundRect(boxX, panelTopY, boxW, 135, 8, 8);

        g2.setFont(new Font("Consolas", Font.BOLD, 13));
        g2.setColor(new Color(130, 210, 255));
        g2.drawString("MOUSE HOVER KARE DENETCISI", boxX + 14, panelTopY + 21);

        g2.setFont(new Font("Consolas", Font.PLAIN, 12));
        g2.setColor(Color.WHITE);
        g2.drawString(String.format("Dunya Koordinati : (%d, %d)", hoverWorldX, hoverWorldY), boxX + 14, panelTopY + 42);
        g2.drawString(String.format("Chunk / Lokal    : Chunk(%d, %d) | Lokal(%d, %d)", cx, cy, lx, ly), boxX + 14, panelTopY + 60);

        if (chunk != null) {
            byte terrain = chunk.getTerrain(lx, ly);
            String terrainName = (terrain == TERRAIN_STONE) ? "Dag Kayasi (stone.png)" : "Toprak (dirt.png)";
            g2.drawString("Zemin Turu       : " + terrainName, boxX + 14, panelTopY + 78);

            if (chunk.hasFlag(lx, ly, FLAG_CENTRAL_ALTAR)) {
                g2.setColor(new Color(255, 215, 0));
                g2.drawString("Ozel Yapi        : ALTIN ILAHI SUNAK (1x1 Pivot / Y-Sort)", boxX + 14, panelTopY + 98);
            } else if (chunk.hasFlag(lx, ly, FLAG_STORAGE_BUILDING)) {
                int slot = storageManager.getStorageSlotAt(hoverWorldX, hoverWorldY);
                byte lvl = slot >= 0 ? storageManager.getStorageLevel(slot) : 1;
                g2.setColor(new Color(130, 230, 255));
                g2.drawString("Ozel Yapi        : DEPO BINASI (Seviye " + lvl + "/3)", boxX + 14, panelTopY + 98);
            } else if (chunk.hasFlag(lx, ly, FLAG_CAVE_ENTRANCE)) {
                boolean isMine = chunk.hasFlag(lx, ly, FLAG_HAS_BUILDING);
                g2.setColor(new Color(255, 210, 70));
                g2.drawString("Ozel Yapi        : " + (isMine
                    ? "MADEN BINASI (ID: " + chunk.getBuildingEntity(lx, ly) + ")"
                    : "DOGAL MAGARA (Imar Edilebilir)"), boxX + 14, panelTopY + 98);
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
                g2.drawString("Yuzey Kaynagi    : " + resName, boxX + 14, panelTopY + 98);
            }
        } else {
            g2.setColor(new Color(185, 160, 220));
            g2.drawString("Durum            : KARA BULUTLAR (Kilitli Chunk)", boxX + 14, panelTopY + 82);
            g2.drawString("Acma Kosulu      : Ilahi Sunu Tamamlanmali!", boxX + 14, panelTopY + 100);
        }
    }

    /**
     * İşçi Atama (Kaynak -> Depo & Depo -> Sunak) ve 3 Seviyeli Depo Yönetim Panelini çizer.
     */
    private void drawWorkerAndStorageManagementPanel(Graphics2D g2, int viewH) {
        int panelX = 14;
        int panelY = viewH - 330;
        int panelW = 440;
        int panelH = 316;

        g2.setColor(new Color(14, 17, 23, 238));
        g2.fillRoundRect(panelX, panelY, panelW, panelH, 10, 10);
        g2.setColor(new Color(110, 130, 155));
        g2.drawRoundRect(panelX, panelY, panelW, panelH, 10, 10);

        g2.setFont(new Font("Consolas", Font.BOLD, 13));
        g2.setColor(new Color(245, 205, 85));
        g2.drawString("ISCI, TOPLAMA VE DEPO YONETIM PANELI", panelX + 14, panelY + 22);

        // Boşta İşçi Sayısı & [+1 Yugg Ekle] Butonu
        int idleCount = colonyManager.getJobCount(JOB_IDLE);
        g2.setFont(new Font("Consolas", Font.BOLD, 12));
        g2.setColor(new Color(180, 235, 190));
        g2.drawString("Bosta Atanabilir Yugg : " + idleCount, panelX + 14, panelY + 48);

        g2.setColor(new Color(45, 75, 105));
        g2.fillRoundRect(panelX + 315, panelY + 34, 110, 20, 6, 6);
        g2.setColor(new Color(120, 185, 240));
        g2.drawRoundRect(panelX + 315, panelY + 34, 110, 20, 6, 6);
        g2.setFont(new Font("Consolas", Font.BOLD, 11));
        g2.setColor(Color.WHITE);
        g2.drawString("[+1 Yugg Ekle]", panelX + 324, panelY + 48);

        // 5 Görev Satırı: 4 Toplama (Kaynak -> Depo) + 1 Sunak Taşıyıcısı (Depo -> Sunak)
        String[] rowLabels = {
            "Bakir Toplayici  (-> Depo)",
            "Mermer Toplayici (-> Depo)",
            "Bazalt Toplayici (-> Depo)",
            "Mantar Toplayici (-> Depo)",
            "Sunak Tasiyicisi (Depo -> Sunak)"
        };
        byte[] jobs = {
            JOB_GATHER_COPPER,
            JOB_GATHER_MARBLE,
            JOB_GATHER_BASALT,
            JOB_GATHER_MUSHROOM,
            JOB_HAUL_TO_ALTAR
        };
        BufferedImage[] rowIcons = {
            copperTex24,
            marbleTex24,
            basaltTex24,
            mushroomTex24,
            altarTex128
        };

        int rowStartY = panelY + 68;
        int rowStepY = 26;
        int minusBtnX = panelX + 275;
        int plusBtnX = panelX + 355;

        for (int r = 0; r < jobs.length; r++) {
            int ry = rowStartY + r * rowStepY;
            if (rowIcons[r] != null) {
                g2.drawImage(rowIcons[r], panelX + 14, ry + 2, 16, 16, null);
            }
            g2.setFont(new Font("Consolas", Font.PLAIN, 12));
            g2.setColor(r == 4 ? new Color(255, 220, 110) : new Color(220, 228, 238));
            g2.drawString(rowLabels[r], panelX + 36, ry + 15);

            // [-] Butonu
            g2.setColor(new Color(85, 40, 45));
            g2.fillRoundRect(minusBtnX, ry, 28, 20, 5, 5);
            g2.setColor(new Color(210, 110, 110));
            g2.drawRoundRect(minusBtnX, ry, 28, 20, 5, 5);
            g2.setFont(new Font("Consolas", Font.BOLD, 13));
            g2.setColor(Color.WHITE);
            g2.drawString("-", minusBtnX + 10, ry + 15);

            // Atanmış İşçi Sayısı
            int assigned = colonyManager.getJobCount(jobs[r]);
            g2.setColor(new Color(255, 235, 140));
            g2.drawString(String.valueOf(assigned), minusBtnX + 48, ry + 15);

            // [+] Butonu
            g2.setColor(new Color(40, 85, 55));
            g2.fillRoundRect(plusBtnX, ry, 28, 20, 5, 5);
            g2.setColor(new Color(110, 215, 140));
            g2.drawRoundRect(plusBtnX, ry, 28, 20, 5, 5);
            g2.setColor(Color.WHITE);
            g2.drawString("+", plusBtnX + 10, ry + 15);
        }

        // Depodan -> Sunağa Taşınacak Kaynak Seçimi
        g2.setFont(new Font("Consolas", Font.BOLD, 11));
        g2.setColor(new Color(210, 195, 145));
        g2.drawString("Depodan Sunaga Tasinacak Kaynak Secimi:", panelX + 14, panelY + 210);

        byte[] selectableResources = {
            RESOURCE_COPPER,
            RESOURCE_MARBLE,
            RESOURCE_BASALT,
            RESOURCE_WILD_MUSHROOM
        };
        String[] resNames = {"Bakir", "Mermer", "Bazalt", "Mantar"};
        byte currentSelected = colonyManager.getSelectedAltarHaulResource();
        int resBtnY = panelY + 216;

        for (int idx = 0; idx < selectableResources.length; idx++) {
            int bx = panelX + 14 + idx * 102;
            boolean active = (currentSelected == selectableResources[idx]);
            g2.setColor(active ? new Color(110, 85, 25) : new Color(32, 38, 48));
            g2.fillRoundRect(bx, resBtnY, 96, 22, 6, 6);
            g2.setColor(active ? new Color(255, 215, 70) : new Color(90, 105, 125));
            g2.drawRoundRect(bx, resBtnY, 96, 22, 6, 6);
            g2.setFont(new Font("Consolas", active ? Font.BOLD : Font.PLAIN, 11));
            g2.setColor(active ? new Color(255, 240, 150) : new Color(200, 210, 220));
            g2.drawString((active ? "> " : "  ") + resNames[idx], bx + 12, resBtnY + 15);
        }

        // 3 Seviyeli Depo Bilgisi, Yükseltme Butonu ve Stoklar
        byte depLvl = storageManager.getStorageCount() > 0 ? storageManager.getStorageLevel(0) : 1;
        int depStored = storageManager.getTotalStoredAcrossAll();
        int depCap = storageManager.getTotalCapacityAcrossAll();

        g2.setFont(new Font("Consolas", Font.BOLD, 12));
        g2.setColor(new Color(135, 220, 255));
        g2.drawString(String.format("DEPO SEVIYESI: %d/3 (%d / %d)", depLvl, depStored, depCap),
            panelX + 14, panelY + 266);

        // [DEPO YUKSELT] Butonu
        boolean canUpgrade = depLvl < STORAGE_MAX_LEVEL;
        g2.setColor(canUpgrade ? new Color(45, 85, 110) : new Color(45, 48, 55));
        g2.fillRoundRect(panelX + 295, panelY + 250, 130, 22, 6, 6);
        g2.setColor(canUpgrade ? new Color(120, 215, 255) : new Color(90, 95, 105));
        g2.drawRoundRect(panelX + 295, panelY + 250, 130, 22, 6, 6);
        g2.setFont(new Font("Consolas", Font.BOLD, 11));
        g2.setColor(canUpgrade ? Color.WHITE : new Color(150, 155, 165));
        g2.drawString(canUpgrade ? "[DEPO YUKSELT]" : "[MAKS SEVIYE 3]", panelX + 305, panelY + 265);

        // Depo Stokları ve Sunağa Teslim Edilenler Özeti
        g2.setFont(new Font("Consolas", Font.PLAIN, 11));
        g2.setColor(new Color(200, 235, 200));
        g2.drawString(String.format("Depo Stok : Bakir:%d | Mermer:%d | Bazalt:%d | Mantar:%d",
            storageManager.getTotalStoredAcrossAll(RESOURCE_COPPER),
            storageManager.getTotalStoredAcrossAll(RESOURCE_MARBLE),
            storageManager.getTotalStoredAcrossAll(RESOURCE_BASALT),
            storageManager.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM)),
            panelX + 14, panelY + 288);

        CentralAltar altar = world.getCentralAltar();
        g2.setColor(new Color(255, 215, 110));
        g2.drawString(String.format("Sunak Sunu: Bakir:%d | Mermer:%d | Bazalt:%d | Mantar:%d",
            altar.getCurrentOfferedAmount(RESOURCE_COPPER),
            altar.getCurrentOfferedAmount(RESOURCE_MARBLE),
            altar.getCurrentOfferedAmount(RESOURCE_BASALT),
            altar.getCurrentOfferedAmount(RESOURCE_WILD_MUSHROOM)),
            panelX + 14, panelY + 306);
    }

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

        File previewFile = new File("assets/textures/map_preview_screenshot.png");
        app.exportPreviewImage(previewFile);
        System.out.println("[OK] Harita onizleme gorseli uretildi: " + previewFile.getAbsolutePath());

        if (args.length > 0 && args[0].equals("--headless")) {
            System.exit(0);
            return;
        }

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Yugg Lord - Görsel Harita, 3 Seviyeli Depo ve İşçi Yönetimi");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(app);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            app.requestFocusInWindow();
        });
    }
}

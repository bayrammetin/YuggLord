package com.yugglord.preview;

import com.yugglord.core.SimulationEngine;
import com.yugglord.world.CentralAltar;
import com.yugglord.world.Chunk;
import com.yugglord.world.MineManager;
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
 * Yugg Lord - Görsel Harita, Chunk, 3 Seviyeli Depo, 6 Seviyeli Tünelli Maden ve 20 TPS Simülasyon Önizleyicisi.
 *
 * Özellikler:
 * 1. 64x64 Tek Chunk başlangıç, ortada (32, 32) Altın İlahi Sunak (1x1 Y-Sort Pivot) ve Kara Bulutlar.
 * 2. 24x24 yüzey kaynakları (Bakır, Mermer, Bazalt, Yabani Mantar) ve 3 Seviyeli Depolama Binası (StorageManager).
 * 3. 6 Seviyeli, Tünelli ve İç Rezervli Maden Binası (MineManager):
 *    - Doğal mağaraya sol tıklandığında Seviye 1 Maden Binasına dönüşür ve yanında sürüklenebilir Maden Yönetim Paneli açılır.
 *    - Seviye 1: 1 tünel (Bakır, Bazalt, Mermer). Seviye 2+: (Seviye + 2) maksimum tünel (Kömür, Kalay, Demir, Bramit, Ramtin).
 *    - Tünel başına Yugg sınırı = 5 * MadenSeviyesi (S6'da 8 tünel * 30 Yugg = 240 Yugg).
 *    - Tünele atanan Yugg yürüyerek madene girer, haritada görünmez olur ve çıkardığı cevherler maden iç rezervinde birikir.
 * 4. İşçi & Lojistik Yönetim Paneli (TAB veya üst bardaki butonla açılır/kapanır):
 *    - Boşta Yugg'ları Bakır/Mermer/Bazalt/Mantar toplayıcı (Kaynak -> Depo),
 *      Maden Taşıyıcısı (Maden Rezervi -> Depo) veya Sunak Taşıyıcısı (Depo -> Sunak) görevlerine atama (+/-).
 */
public final class MapPreviewApp extends JPanel implements ActionListener {

    public static final int TILE_PIXEL_SIZE = 32;

    private final WorldGrid world;
    private final StorageManager storageManager;
    private final MineManager mineManager;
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
    private final BufferedImage[] storageLevelTextures = new BufferedImage[3]; // Seviye 1..3 Depo görselleri
    private final BufferedImage[] mineLevelTextures = new BufferedImage[6];    // Seviye 1..6 Maden görselleri (hazır olduğunda otomatik yüklenir)
    private final BufferedImage[] yuggWalkFrames = new BufferedImage[4];

    // Yeni maden cevherleri için prosedürel 24x24 piksel-art ikonlar (Kullanıcı png ekleyene kadar)
    private BufferedImage coalTex24;
    private BufferedImage tinTex24;
    private BufferedImage ironTex24;
    private BufferedImage bramitTex24;
    private BufferedImage ramtinTex24;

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

    // --- SÜRÜKLENEBİLİR (DRAGGABLE) MADEN YÖNETİM PANELİ DURUMU ---
    private int selectedMineSlot = -1;
    private int openDropdownTunnelIdx = -1; // Tünel cevher seçimi açılır menüsü (-1 = kapalı)
    private int minePanelX = 480;
    private int minePanelY = 90;
    private static final int MINE_PANEL_WIDTH = 360;
    private boolean draggingMinePanel = false;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    public MapPreviewApp() throws IOException {
        this.world = new WorldGrid();
        this.storageManager = new StorageManager();
        this.mineManager = new MineManager();
        this.colonyManager = new YuggColonyManager();
        this.simEngine = new SimulationEngine();

        loadAndProcessTextures();
        generateSampleMountainWorld();

        // 20 TPS Simülasyon Sistemi: Maden içi üretim + Yugg toplama/taşıma döngüsü
        simEngine.registerSystem(currentTick -> {
            mineManager.updateTick();
            colonyManager.updateTick(world, storageManager, mineManager, currentTick);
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

        // 3 Seviyeli Depo Görselleri
        for (int lvl = 1; lvl <= 3; lvl++) {
            File storageFile = new File("assets/textures/storage_lvl" + lvl + ".png");
            if (storageFile.exists()) {
                storageLevelTextures[lvl - 1] = ImageIO.read(storageFile);
            }
        }

        // 6 Seviyeli Maden Görselleri (Kullanıcı assets/textures/mine_lvl1..6.png eklediğinde otomatik yüklenir)
        for (int lvl = 1; lvl <= 6; lvl++) {
            File mineFile = new File("assets/textures/mine_lvl" + lvl + ".png");
            if (mineFile.exists()) {
                mineLevelTextures[lvl - 1] = ImageIO.read(mineFile);
            }
        }

        // Derin Maden Cevherleri (Kömür, Kalay, Demir, Bramit, Ramtin)
        coalTex24 = loadOrGenerateOreIcon("assets/textures/coal_24.png", new Color(35, 38, 44), new Color(75, 80, 92));
        tinTex24 = loadOrGenerateOreIcon("assets/textures/tin_24.png", new Color(165, 185, 200), new Color(225, 240, 250));
        ironTex24 = loadOrGenerateOreIcon("assets/textures/iron_24.png", new Color(135, 95, 85), new Color(195, 155, 145));
        bramitTex24 = loadOrGenerateOreIcon("assets/textures/bramit_24.png", new Color(145, 45, 210), new Color(220, 120, 255));
        ramtinTex24 = loadOrGenerateOreIcon("assets/textures/ramtin_24.png", new Color(20, 195, 175), new Color(130, 255, 235));
    }

    private static BufferedImage loadOrGenerateOreIcon(String path, Color baseColor, Color highlightColor) throws IOException {
        File f = new File(path);
        if (f.exists()) {
            return ImageIO.read(f);
        }
        BufferedImage icon = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = icon.createGraphics();
        g.setColor(new Color(15, 15, 20, 220));
        g.fillRoundRect(3, 4, 18, 16, 6, 6);
        g.setColor(baseColor);
        g.fillRoundRect(4, 5, 16, 14, 5, 5);
        g.setColor(highlightColor);
        g.fillRect(7, 7, 5, 4);
        g.fillRect(13, 11, 4, 4);
        g.dispose();
        return icon;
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
     * Ortasına (32, 32) Merkezi Altın Sunağı, yanına (35, 32) Seviye 1 Başlangıç Deposunu
     * ve 10 adet başlangıç Yugg işçisini yerleştirir.
     */
    private void generateSampleMountainWorld() {
        Chunk startChunk = world.initializeStartingWorld(worldRng);

        startChunk.removeFlag(START_STORAGE_X, START_STORAGE_Y, FLAG_CAVE_ENTRANCE);
        int storageSlot = storageManager.addStorageBuilding(world, START_STORAGE_X, START_STORAGE_Y);

        // Başlangıç testi için depoya başlangıç inşaat malzemeleri (Bakır, Mermer, Bazalt) koy
        storageManager.deposit(storageSlot, RESOURCE_COPPER, 80);
        storageManager.deposit(storageSlot, RESOURCE_MARBLE, 80);
        storageManager.deposit(storageSlot, RESOURCE_BASALT, 80);

        // Başlangıçta Sunak ve Depo çevresinde 10 adet Boşta (JOB_IDLE) Yugg işçisi oluştur
        for (int i = 0; i < 10; i++) {
            float sx = ALTAR_TILE_X - 2 + (i % 5) * 1.1f;
            float sy = ALTAR_TILE_Y - 1 + (i / 5) * 2.0f;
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
                    case KeyEvent.VK_ESCAPE -> {
                        selectedMineSlot = -1;
                        draggingMinePanel = false;
                        repaint();
                    }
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
                if (draggingMinePanel && selectedMineSlot >= 0) {
                    int panelH = getMinePanelHeight(selectedMineSlot);
                    minePanelX = Math.max(4, Math.min(getWidth() - MINE_PANEL_WIDTH - 4, e.getX() - dragOffsetX));
                    minePanelY = Math.max(4, Math.min(getHeight() - panelH - 4, e.getY() - dragOffsetY));
                    repaint();
                    return;
                }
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
                // 1) Önce Sürüklenebilir Maden Yönetim Paneli açık mı ve üzerine tıklandı mı kontrol et
                if (handleMinePanelMousePress(e.getX(), e.getY())) {
                    repaint();
                    return;
                }

                // 2) Üst Bar veya İşçi & Depo Yönetim Paneli üzerindeki butonlara tıklanıp tıklanmadığını kontrol et
                if (handleUiMouseClick(e.getX(), e.getY())) {
                    repaint();
                    return;
                }

                // 3) Harita üzerindeki karelere tıklama etkileşimi
                updateHoverCoords(e.getX(), e.getY());
                int cx = WorldGrid.toChunkCoord(hoverWorldX);
                int cy = WorldGrid.toChunkCoord(hoverWorldY);
                int lx = WorldGrid.toLocalCoord(hoverWorldX);
                int ly = WorldGrid.toLocalCoord(hoverWorldY);
                Chunk chunk = world.getChunk(cx, cy);
                if (chunk == null) return;

                if (chunk.hasFlag(lx, ly, FLAG_STORAGE_BUILDING)) {
                    int slot = storageManager.getStorageSlotAt(hoverWorldX, hoverWorldY);
                    if (slot >= 0) {
                        storageManager.upgradeStorage(slot);
                    }
                } else if (chunk.hasFlag(lx, ly, FLAG_CAVE_ENTRANCE)) {
                    // Doğal mağara veya imar edilmiş Maden Binası!
                    int existingMineSlot = mineManager.getMineSlotAt(hoverWorldX, hoverWorldY);
                    if (existingMineSlot >= 0) {
                        // Zaten Maden Binası ise -> Yanında Sürüklenebilir Maden Yönetim Panelini aç
                        openMinePanelNextToTile(existingMineSlot, e.getX(), e.getY());
                    } else {
                        // Doğal mağaraysa -> Seviye 1 Maden Binasına dönüştür (Depoda kaynak varsa harcar, yoksa test için ücretsiz kurar)
                        int newMineSlot = mineManager.constructMineOnCave(world, hoverWorldX, hoverWorldY, storageManager);
                        if (newMineSlot < 0) {
                            newMineSlot = mineManager.constructMineOnCave(world, hoverWorldX, hoverWorldY, null);
                        }
                        if (newMineSlot >= 0) {
                            openMinePanelNextToTile(newMineSlot, e.getX(), e.getY());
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

            @Override
            public void mouseReleased(MouseEvent e) {
                draggingMinePanel = false;
            }
        });
    }

    /**
     * Madene tıklandığında Maden Yönetim Panelini madenin ekrandaki konumunun hemen yanına açar.
     */
    private void openMinePanelNextToTile(int mineSlot, int clickScreenX, int clickScreenY) {
        selectedMineSlot = mineSlot;
        openDropdownTunnelIdx = -1;
        int panelH = getMinePanelHeight(mineSlot);
        int targetX = clickScreenX + 28;
        int targetY = clickScreenY - 40;
        if (targetX + MINE_PANEL_WIDTH > getWidth() - 10) {
            targetX = Math.max(10, clickScreenX - MINE_PANEL_WIDTH - 28);
        }
        targetY = Math.max(48, Math.min(getHeight() - panelH - 10, targetY));
        minePanelX = targetX;
        minePanelY = targetY;
    }

    private int getMinePanelHeight(int mineSlot) {
        if (mineSlot < 0 || mineSlot >= mineManager.getMineCount()) {
            return 180;
        }
        int openTunnels = mineManager.getUnlockedTunnelCount(mineSlot);
        int maxTunnels = mineManager.getMaxTunnelCount(mineSlot);
        boolean showUnlockBtn = (openTunnels < maxTunnels);
        boolean hasReserves = (mineManager.getTotalReserveInMine(mineSlot) > 0);
        int reserveBoxH = hasReserves ? 32 : 0;
        return 74 + reserveBoxH + openTunnels * 28 + (showUnlockBtn ? 32 : 8);
    }

    /**
     * Sürüklenebilir Maden Yönetim Paneli üzerindeki sürükleme, kapatma, seviye yükseltme,
     * yeni tünel açma, aşağı açılır (dropdown) tünel cevher menüsü ve tünele Yugg atama (+/-) tıklamalarını işler.
     */
    private boolean handleMinePanelMousePress(int mx, int my) {
        if (selectedMineSlot < 0 || selectedMineSlot >= mineManager.getMineCount()) {
            return false;
        }

        byte lvl = mineManager.getMineLevel(selectedMineSlot);
        int openTunnels = mineManager.getUnlockedTunnelCount(selectedMineSlot);
        int maxTunnels = mineManager.getMaxTunnelCount(selectedMineSlot);
        boolean hasReserves = (mineManager.getTotalReserveInMine(selectedMineSlot) > 0);
        int tunnelStartY = minePanelY + (hasReserves ? 102 : 70);
        int rowStepY = 28;

        // 1) Eğer bir tünelin aşağı açılır (dropdown) cevher seçim listesi açıksa önce onu kontrol et!
        if (openDropdownTunnelIdx >= 0 && openDropdownTunnelIdx < openTunnels) {
            int availCount = MineManager.getAvailableResourceCountForLevel(lvl);
            int dropX = minePanelX + 86;
            int dropY = tunnelStartY + openDropdownTunnelIdx * rowStepY + 23;
            int dropW = 122;
            int itemH = 22;
            int dropH = availCount * itemH + 4;

            if (mx >= dropX && mx <= dropX + dropW && my >= dropY && my <= dropY + dropH) {
                int clickedIdx = (my - (dropY + 2)) / itemH;
                if (clickedIdx >= 0 && clickedIdx < availCount) {
                    byte chosenRes = MineManager.getAvailableResourceAt(lvl, clickedIdx);
                    mineManager.setTunnelResource(selectedMineSlot, openDropdownTunnelIdx, chosenRes);
                }
                openDropdownTunnelIdx = -1;
                return true;
            }
            // Açılır menü dışına tıklandıysa menüyü kapat
            openDropdownTunnelIdx = -1;
        }

        int panelH = getMinePanelHeight(selectedMineSlot);
        if (mx < minePanelX || mx > minePanelX + MINE_PANEL_WIDTH || my < minePanelY || my > minePanelY + panelH) {
            return false;
        }

        // [X] Kapatma Butonu (Sağ üst köşe: minePanelX + 324..352, minePanelY + 6..26)
        if (mx >= minePanelX + 324 && mx <= minePanelX + 352 && my >= minePanelY + 6 && my <= minePanelY + 26) {
            selectedMineSlot = -1;
            openDropdownTunnelIdx = -1;
            draggingMinePanel = false;
            return true;
        }

        // Başlık Çubuğu (minePanelY .. minePanelY + 30) -> Pencereyi fareyle istediğin yere sürükleme
        if (my >= minePanelY && my <= minePanelY + 30) {
            draggingMinePanel = true;
            dragOffsetX = mx - minePanelX;
            dragOffsetY = my - minePanelY;
            return true;
        }

        // [SEVIYE YUKSELT] Butonu (minePanelX + 220..348, minePanelY + 36..60)
        if (mx >= minePanelX + 220 && mx <= minePanelX + 348 && my >= minePanelY + 36 && my <= minePanelY + 60) {
            if (!mineManager.upgradeMineLevel(selectedMineSlot, storageManager)) {
                mineManager.upgradeMineLevel(selectedMineSlot, null);
            }
            return true;
        }

        // Tüneller Listesi Satırları
        for (int t = 0; t < openTunnels; t++) {
            int ry = tunnelStartY + t * rowStepY;
            if (my >= ry && my <= ry + 22) {
                // 1) [Cevher Açılır Menü (Dropdown) Kutusu] (minePanelX + 86..208)
                if (mx >= minePanelX + 86 && mx <= minePanelX + 208) {
                    openDropdownTunnelIdx = (openDropdownTunnelIdx == t) ? -1 : t;
                    return true;
                }
                // 2) [-] Tünelden Yugg Çıkar Butonu (minePanelX + 220..248)
                if (mx >= minePanelX + 220 && mx <= minePanelX + 248) {
                    colonyManager.unassignWorkerFromMineTunnel(mineManager, selectedMineSlot, t);
                    return true;
                }
                // 3) [+] Tünele Yugg Ata Butonu (minePanelX + 318..346)
                if (mx >= minePanelX + 318 && mx <= minePanelX + 346) {
                    colonyManager.assignIdleWorkerToMineTunnel(mineManager, selectedMineSlot, t);
                    return true;
                }
            }
        }

        // [+ YENI TUNEL AC] Butonu (Sadece bu seviyede açılabilecek tünel varsa görünür)
        if (openTunnels < maxTunnels) {
            int unlockBtnY = tunnelStartY + openTunnels * rowStepY + 4;
            if (mx >= minePanelX + 12 && mx <= minePanelX + 348 && my >= unlockBtnY && my <= unlockBtnY + 24) {
                if (!mineManager.unlockNewTunnel(selectedMineSlot, storageManager)) {
                    mineManager.unlockNewTunnel(selectedMineSlot, null);
                }
                return true;
            }
        }

        return true;
    }

    /**
     * Üst Bar ve İşçi/Depo Yönetim Paneli üzerindeki buton tıklamalarını işler.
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
        int panelY = getHeight() - 365;
        int panelW = 450;
        int panelH = 350;

        if (mx < panelX || mx > panelX + panelW || my < panelY || my > panelY + panelH) {
            return false;
        }

        // [+1 Yugg Ekle] test butonu (panelX + 325..435, panelY + 34..56)
        if (mx >= panelX + 325 && mx <= panelX + 435 && my >= panelY + 34 && my <= panelY + 56) {
            colonyManager.spawnYugg(ALTAR_TILE_X + 0.5f, ALTAR_TILE_Y + 1.5f, JOB_IDLE);
            return true;
        }

        // 6 Görev Satırı İçin [-] ve [+] Butonları:
        byte[] jobs = {
            JOB_GATHER_COPPER,
            JOB_GATHER_MARBLE,
            JOB_GATHER_BASALT,
            JOB_GATHER_MUSHROOM,
            JOB_MINE_HAULER,
            JOB_HAUL_TO_ALTAR
        };

        int rowStartY = panelY + 64;
        int rowStepY = 25;
        int minusBtnX = panelX + 285;
        int plusBtnX = panelX + 365;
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

        // Depodan -> Sunağa taşınacak kaynak seçimi butonları (Tıkladıkça 9 kaynak arasında geçiş veya 4 ana buton)
        byte[] selectableResources = {
            RESOURCE_COPPER,
            RESOURCE_MARBLE,
            RESOURCE_BASALT,
            RESOURCE_WILD_MUSHROOM,
            RESOURCE_COAL,
            RESOURCE_TIN,
            RESOURCE_IRON,
            RESOURCE_BRAMIT,
            RESOURCE_RAMTIN
        };
        int resBtnY = panelY + 234;
        if (my >= resBtnY && my <= resBtnY + 22 && mx >= panelX + 14 && mx <= panelX + 436) {
            int col = (mx - (panelX + 14)) / 47;
            if (col >= 0 && col < selectableResources.length) {
                colonyManager.setSelectedAltarHaulResource(selectableResources[col]);
                return true;
            }
        }

        // [DEPO YUKSELT (S1->S2->S3)] butonu (panelX + 305..435, panelY + 266..290)
        if (mx >= panelX + 305 && mx <= panelX + 435 && my >= panelY + 266 && my <= panelY + 290) {
            if (storageManager.getStorageCount() > 0) {
                storageManager.upgradeStorage(0);
            }
            return true;
        }

        return true;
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

        // 1) Tüm Chunk'ları (-2..2) Tara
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

                // 2) Chunk içindeki Mağaraları veya 6 Seviyeli Maden Binalarını Çiz
                for (int s = 0; s < chunk.getCaveCount(); s++) {
                    short tileIdx = chunk.getCaveTileIndex(s);
                    int lx = tileIdx & CHUNK_MASK;
                    int ly = tileIdx >> CHUNK_SHIFT;
                    int wx = (cx << CHUNK_SHIFT) | lx;
                    int wy = (cy << CHUNK_SHIFT) | ly;
                    int px = wx * TILE_PIXEL_SIZE;
                    int py = wy * TILE_PIXEL_SIZE;

                    boolean isMine = chunk.isCaveConvertedToMine(s);
                    if (isMine) {
                        int mSlot = mineManager.getMineSlotAt(wx, wy);
                        byte mLvl = (mSlot >= 0) ? mineManager.getMineLevel(mSlot) : 1;

                        // Seviye 1-2: 48x48 px | Seviye 3-4: 56x56 px | Seviye 5-6: 64x64 px
                        int drawSize = (mLvl <= 2) ? 48 : ((mLvl <= 4) ? 56 : 64);
                        int drawX = px + (TILE_PIXEL_SIZE - drawSize) / 2;
                        int drawY = py + TILE_PIXEL_SIZE - drawSize + 6;

                        BufferedImage customMineTex = (mLvl >= 1 && mLvl <= 6) ? mineLevelTextures[mLvl - 1] : null;
                        if (customMineTex != null) {
                            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                            g2.drawImage(customMineTex, drawX, drawY, drawSize, drawSize, null);
                            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                        } else {
                            g2.drawImage(caveTex64, px - 8, py - 10, null);
                        }

                        g2.setFont(new Font("Consolas", Font.BOLD, 9));
                        g2.setColor(new Color(14, 16, 22, 200));
                        int tagY = drawY - 12;
                        g2.fillRect(px - 2, tagY, 36, 11);
                        g2.setColor(new Color(255, 220, 75));
                        g2.drawString("MADEN", px + 2, tagY + 9);
                    } else {
                        g2.drawImage(caveTex64, px - 8, py - 10, null);
                        g2.setFont(new Font("Consolas", Font.PLAIN, 9));
                        g2.setColor(new Color(0, 0, 0, 180));
                        g2.fillRect(px - 4, py - 18, 40, 11);
                        g2.setColor(new Color(200, 210, 220));
                        g2.drawString("MAGARA", px - 1, py - 9);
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

        // 5) Y-Sorting ile Yugg'ları ve Merkezi Altın İlahi Sunağı Çiz (Madenin içindeki Yugg'lar çizilmez!)
        drawColonyYuggs(g2, true);

        if (altarTex128 != null) {
            int altarPx = ALTAR_TILE_X * TILE_PIXEL_SIZE;
            int altarPy = ALTAR_TILE_Y * TILE_PIXEL_SIZE;
            g2.drawImage(altarTex128, altarPx - 48, altarPy - 92, 128, 128, null);

            if (showGridLines && zoom >= 0.7f) {
                g2.setColor(new Color(255, 215, 0, 140));
                g2.drawRect(altarPx, altarPy, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);
            }
        }

        drawColonyYuggs(g2, false);

        // 6) Mouse Hover Seçim Karesi
        int hpx = hoverWorldX * TILE_PIXEL_SIZE;
        int hpy = hoverWorldY * TILE_PIXEL_SIZE;
        g2.setColor(new Color(255, 255, 255, 200));
        g2.setStroke(new BasicStroke(2.0f));
        g2.drawRect(hpx, hpy, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE);

        g2.setTransform(oldTransform);

        // 7) Üst Nüfus Barı, İşçi/Depo Yönetim Paneli, Sürüklenebilir Maden Paneli ve F11 Bilgi Pencereleri
        drawHudOverlay(g2, viewW, viewH);
    }

    private void drawStorageBuildings(Graphics2D g2) {
        for (int s = 0; s < storageManager.getStorageCount(); s++) {
            int wx = storageManager.getStorageWorldX(s);
            int wy = storageManager.getStorageWorldY(s);
            byte lvl = storageManager.getStorageLevel(s);
            int px = wx * TILE_PIXEL_SIZE;
            int py = wy * TILE_PIXEL_SIZE;

            BufferedImage tex = (lvl >= 1 && lvl <= 3) ? storageLevelTextures[lvl - 1] : null;
            if (tex != null) {
                g2.drawImage(tex, px - 8, py - 10, 48, 48, null);
            } else {
                if (lvl == 1) {
                    g2.setColor(new Color(95, 65, 38));
                    g2.fillRect(px + 2, py + 4, 28, 26);
                } else if (lvl == 2) {
                    g2.setColor(new Color(60, 68, 78));
                    g2.fillRect(px + 1, py + 2, 30, 28);
                } else {
                    g2.setColor(new Color(45, 40, 58));
                    g2.fillRect(px, py, 32, 31);
                }
            }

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
     * YuggColonyManager içindeki haritada görünür olan işçileri çizer.
     * Kural: Madenin içine girmiş olan (isYuggInsideMine == true) Yugg'lar haritada GÖRÜNMEZ!
     */
    private void drawColonyYuggs(Graphics2D g2, boolean behindAltarPass) {
        if (yuggWalkFrames[0] == null) {
            return;
        }
        long tick = simEngine.getClock().getCurrentTick();
        int count = colonyManager.getYuggCount();

        for (int i = 0; i < count; i++) {
            // Madenin içindeki Yugg'ları haritada çizme!
            if (colonyManager.isYuggInsideMine(i)) {
                continue;
            }

            float tx = colonyManager.getTilePosX(i);
            float ty = colonyManager.getTilePosY(i);
            boolean isBehindAltar = ty < ALTAR_TILE_Y;
            if (isBehindAltar != behindAltarPass) {
                continue;
            }

            int px = Math.round(tx * TILE_PIXEL_SIZE) - 8;
            int py = Math.round(ty * TILE_PIXEL_SIZE) - 10;
            int frameIdx = (int) (((tick / 3) + i) & 3);

            g2.drawImage(yuggWalkFrames[frameIdx], px, py, 16, 16, null);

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
            case RESOURCE_COAL -> coalTex24;
            case RESOURCE_TIN -> tinTex24;
            case RESOURCE_IRON -> ironTex24;
            case RESOURCE_BRAMIT -> bramitTex24;
            case RESOURCE_RAMTIN -> ramtinTex24;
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
        int mineWorkers = colonyManager.getJobCount(JOB_MINE_WORKER);

        // 1) HER ZAMAN GÖRÜNÜR ÜST BAR: Haritadaki Yugg Nüfusu + Madende Çalışanlar + F11 İpucu
        int topBarY = 10;
        int topBarH = 34;
        int topBarW = 470;
        g2.setColor(new Color(15, 18, 24, 235));
        g2.fillRoundRect(14, topBarY, topBarW, topBarH, 8, 8);
        g2.setColor(new Color(120, 140, 165));
        g2.drawRoundRect(14, topBarY, topBarW, topBarH, 8, 8);

        if (yuggWalkFrames[0] != null) {
            g2.drawImage(yuggWalkFrames[0], 22, topBarY + 7, 20, 20, null);
        }
        g2.setFont(new Font("Consolas", Font.BOLD, 13));
        g2.setColor(new Color(255, 220, 100));
        g2.drawString("YUGG: " + totalYuggs + " (Bosta:" + idleYuggs + " | Madende:" + mineWorkers + ")", 46, topBarY + 22);

        g2.setFont(new Font("Consolas", Font.PLAIN, 11));
        g2.setColor(new Color(155, 175, 195));
        g2.drawString("[F11: Bilgi]", 395, topBarY + 21);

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

        // 3) SÜRÜKLENEBİLİR MADEN VE TÜNEL YÖNETİM PANELİ (Seçili bir Maden varsa)
        if (selectedMineSlot >= 0 && selectedMineSlot < mineManager.getMineCount()) {
            drawDraggableMineManagementPanel(g2, selectedMineSlot);
        }

        // 4) SADECE F11 TUŞUNA BASILDIĞINDA GÖRÜNEN BİLGİ PENCERELERİ
        if (!showInfoPanels) {
            return;
        }

        int panelTopY = tabBoxY + tabBoxH + 8; // 84px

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
        g2.drawString("[Sol Tik] Magara->Maden & Maden Paneli | [U] Chunk Ac", 26, panelTopY + 124);
        g2.drawString("[Bosluk] Duraklat/Baslat | [F11] Bilgi Pencereleri Gizle", 26, panelTopY + 142);

        int cx = WorldGrid.toChunkCoord(hoverWorldX);
        int cy = WorldGrid.toChunkCoord(hoverWorldY);
        int lx = WorldGrid.toLocalCoord(hoverWorldX);
        int ly = WorldGrid.toLocalCoord(hoverWorldY);
        Chunk chunk = world.getChunk(cx, cy);

        int boxW = 350;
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
                g2.drawString("Ozel Yapi        : ALTIN ILAHI SUNAK (1x1 Pivot)", boxX + 14, panelTopY + 98);
            } else if (chunk.hasFlag(lx, ly, FLAG_STORAGE_BUILDING)) {
                int slot = storageManager.getStorageSlotAt(hoverWorldX, hoverWorldY);
                byte lvl = slot >= 0 ? storageManager.getStorageLevel(slot) : 1;
                g2.setColor(new Color(130, 230, 255));
                g2.drawString("Ozel Yapi        : DEPO BINASI (Seviye " + lvl + "/3)", boxX + 14, panelTopY + 98);
            } else if (chunk.hasFlag(lx, ly, FLAG_CAVE_ENTRANCE)) {
                int mSlot = mineManager.getMineSlotAt(hoverWorldX, hoverWorldY);
                g2.setColor(new Color(255, 210, 70));
                if (mSlot >= 0) {
                    g2.drawString("Ozel Yapi        : MADEN S" + mineManager.getMineLevel(mSlot)
                        + " (Tunel: " + mineManager.getUnlockedTunnelCount(mSlot) + "/" + mineManager.getMaxTunnelCount(mSlot) + ")",
                        boxX + 14, panelTopY + 98);
                } else {
                    g2.drawString("Ozel Yapi        : DOGAL MAGARA (Tikla -> Maden Kur)", boxX + 14, panelTopY + 98);
                }
            } else {
                byte res = chunk.getSurfaceResourceType(lx, ly);
                short amt = chunk.getSurfaceResourceAmount(lx, ly);
                g2.setColor(new Color(180, 230, 180));
                g2.drawString("Yuzey Kaynagi    : " + getResourceDisplayName(res) + " (" + amt + ")", boxX + 14, panelTopY + 98);
            }
        }
    }

    /**
     * Sürüklenebilir (Draggable) 6 Seviyeli Maden ve Tünel Yönetim Penceresi.
     * Sadeleştirilmiş tasarım: Gereksiz başlıklar, 0 olan stoklar ve uyarı kutuları gösterilmez;
     * tünel cevherleri aşağı açılır (dropdown) menü ile seçilir.
     */
    private void drawDraggableMineManagementPanel(Graphics2D g2, int mineSlot) {
        int px = minePanelX;
        int py = minePanelY;
        int pw = MINE_PANEL_WIDTH;
        int ph = getMinePanelHeight(mineSlot);

        byte lvl = mineManager.getMineLevel(mineSlot);
        int openTunnels = mineManager.getUnlockedTunnelCount(mineSlot);
        int maxTunnels = mineManager.getMaxTunnelCount(mineSlot);
        int maxWorkersPerTunnel = mineManager.getMaxWorkersPerTunnel(mineSlot);

        // Pencere Arka Planı
        g2.setColor(new Color(16, 19, 27, 244));
        g2.fillRoundRect(px, py, pw, ph, 10, 10);
        g2.setColor(new Color(235, 185, 65));
        g2.setStroke(new BasicStroke(2.0f));
        g2.drawRoundRect(px, py, pw, ph, 10, 10);

        // Sürüklenebilir Başlık Çubuğu
        g2.setColor(new Color(38, 44, 62, 245));
        g2.fillRoundRect(px + 2, py + 2, pw - 4, 28, 8, 8);
        g2.setFont(new Font("Consolas", Font.BOLD, 13));
        g2.setColor(new Color(255, 215, 80));
        g2.drawString(String.format("MADEN #%d (%d,%d)",
            mineSlot + 1, mineManager.getMineWorldX(mineSlot), mineManager.getMineWorldY(mineSlot)),
            px + 12, py + 20);

        // [X] Kapat Butonu
        g2.setColor(new Color(140, 45, 50));
        g2.fillRoundRect(px + 324, py + 6, 28, 20, 5, 5);
        g2.setColor(new Color(240, 130, 130));
        g2.drawRoundRect(px + 324, py + 6, 28, 20, 5, 5);
        g2.setColor(Color.WHITE);
        g2.drawString("X", px + 334, py + 20);

        // Seviye Bilgisi ve [SEVIYE YUKSELT] Butonu
        g2.setFont(new Font("Consolas", Font.BOLD, 12));
        g2.setColor(new Color(145, 225, 255));
        g2.drawString(String.format("Seviye: %d/6  (Tunel: %d/%d)", lvl, openTunnels, maxTunnels), px + 12, py + 52);

        boolean canUpgrade = lvl < MINE_MAX_LEVEL;
        g2.setColor(canUpgrade ? new Color(45, 90, 120) : new Color(45, 48, 55));
        g2.fillRoundRect(px + 220, py + 36, 128, 22, 6, 6);
        g2.setColor(canUpgrade ? new Color(120, 215, 255) : new Color(90, 95, 105));
        g2.drawRoundRect(px + 220, py + 36, 128, 22, 6, 6);
        g2.setFont(new Font("Consolas", Font.BOLD, 11));
        g2.setColor(canUpgrade ? Color.WHITE : new Color(155, 160, 170));
        g2.drawString(canUpgrade ? "Seviye Yukselt S" + (lvl + 1) : "Maks Seviye 6", px + 230, py + 51);

        int availCount = MineManager.getAvailableResourceCountForLevel(lvl);

        // Maden İç Rezervi: Sarı başlık kaldırıldı; SADECE miktarı > 0 olan cevherler gösterilir!
        boolean hasReserves = (mineManager.getTotalReserveInMine(mineSlot) > 0);
        if (hasReserves) {
            g2.setColor(new Color(28, 33, 44));
            g2.fillRoundRect(px + 10, py + 66, pw - 20, 26, 6, 6);
            g2.setColor(new Color(85, 100, 125));
            g2.drawRoundRect(px + 10, py + 66, pw - 20, 26, 6, 6);

            byte[] allOres = {
                RESOURCE_COPPER, RESOURCE_BASALT, RESOURCE_MARBLE, RESOURCE_COAL,
                RESOURCE_TIN, RESOURCE_IRON, RESOURCE_BRAMIT, RESOURCE_RAMTIN
            };
            StringBuilder activeReserves = new StringBuilder();
            for (byte ore : allOres) {
                int amt = mineManager.getReserveAmount(mineSlot, ore);
                if (amt > 0) {
                    if (activeReserves.length() > 0) activeReserves.append("  ");
                    activeReserves.append(getResourceDisplayName(ore)).append(":").append(amt);
                }
            }
            g2.setFont(new Font("Consolas", Font.BOLD, 11));
            g2.setColor(new Color(225, 235, 245));
            g2.drawString(activeReserves.toString(), px + 16, py + 83);
        }

        int tunnelStartY = py + (hasReserves ? 102 : 70);
        int rowStepY = 28;

        for (int t = 0; t < openTunnels; t++) {
            int ry = tunnelStartY + t * rowStepY;
            byte tunnelRes = mineManager.getTunnelResource(mineSlot, t);
            int assigned = mineManager.getTunnelAssignedWorkers(mineSlot, t);
            int inside = mineManager.getTunnelInsideWorkers(mineSlot, t);

            // "1.Tunel", "2.Tunel", "3.Tunel" yazımı
            g2.setFont(new Font("Consolas", Font.BOLD, 12));
            g2.setColor(new Color(230, 235, 245));
            g2.drawString((t + 1) + ".Tunel", px + 14, ry + 16);

            // [Cevher Açılır Menü (Dropdown) Kutusu] (px + 86..208) - "[Degistir]" yazısı kaldırıldı
            boolean isDropOpen = (openDropdownTunnelIdx == t);
            g2.setColor(isDropOpen ? new Color(60, 78, 105) : new Color(45, 58, 78));
            g2.fillRoundRect(px + 86, ry, 122, 22, 6, 6);
            g2.setColor(isDropOpen ? new Color(255, 215, 90) : new Color(130, 185, 240));
            g2.drawRoundRect(px + 86, ry, 122, 22, 6, 6);

            BufferedImage oreIcon = getResourceTexture(tunnelRes);
            if (oreIcon != null) {
                g2.drawImage(oreIcon, px + 92, ry + 3, 16, 16, null);
            }
            g2.setFont(new Font("Consolas", Font.BOLD, 11));
            g2.setColor(new Color(255, 235, 150));
            g2.drawString(getResourceDisplayName(tunnelRes), px + 114, ry + 15);
            g2.setColor(new Color(180, 210, 245));
            g2.drawString("v", px + 194, ry + 15);

            // [-] Butonu (px + 220..248)
            g2.setColor(new Color(85, 40, 45));
            g2.fillRoundRect(px + 220, ry, 28, 22, 5, 5);
            g2.setColor(new Color(210, 110, 110));
            g2.drawRoundRect(px + 220, ry, 28, 22, 5, 5);
            g2.setFont(new Font("Consolas", Font.BOLD, 13));
            g2.setColor(Color.WHITE);
            g2.drawString("-", px + 230, ry + 16);

            // Sayı Gösterimi ("Iceride:" yazısı kaldırıldı -> sadece "0 / 5")
            g2.setFont(new Font("Consolas", Font.BOLD, 12));
            g2.setColor(inside > 0 ? new Color(130, 245, 160) : new Color(220, 200, 130));
            g2.drawString(String.format("%d / %d", assigned, maxWorkersPerTunnel), px + 258, ry + 16);

            // [+] Butonu (px + 318..346)
            boolean canAddWorker = assigned < maxWorkersPerTunnel && colonyManager.getJobCount(JOB_IDLE) > 0;
            g2.setColor(canAddWorker ? new Color(40, 85, 55) : new Color(45, 48, 55));
            g2.fillRoundRect(px + 318, ry, 28, 22, 5, 5);
            g2.setColor(canAddWorker ? new Color(110, 215, 140) : new Color(90, 95, 105));
            g2.drawRoundRect(px + 318, ry, 28, 22, 5, 5);
            g2.setFont(new Font("Consolas", Font.BOLD, 13));
            g2.setColor(Color.WHITE);
            g2.drawString("+", px + 328, ry + 16);
        }

        // [+ Yeni Tunel Ac] Butonu (Sadece bu seviyede yeni tünel açılabiliyorsa çizilir; gri uyarı kutusu tamamen kaldırıldı!)
        if (openTunnels < maxTunnels) {
            int unlockBtnY = tunnelStartY + openTunnels * rowStepY + 4;
            g2.setColor(new Color(50, 90, 65));
            g2.fillRoundRect(px + 12, unlockBtnY, pw - 24, 24, 6, 6);
            g2.setColor(new Color(120, 230, 155));
            g2.drawRoundRect(px + 12, unlockBtnY, pw - 24, 24, 6, 6);
            g2.setFont(new Font("Consolas", Font.BOLD, 11));
            g2.setColor(Color.WHITE);
            g2.drawString(String.format("+ %d.Tunel Ac (%d Bakir, %d Mermer)",
                openTunnels + 1,
                MineManager.getUnlockTunnelCopperCost(openTunnels),
                MineManager.getUnlockTunnelMarbleCost(openTunnels)), px + 44, unlockBtnY + 16);
        }

        // Eğer bir tünelin aşağı açılır (dropdown) cevher seçim menüsü açıksa en üst katmanda çiz!
        if (openDropdownTunnelIdx >= 0 && openDropdownTunnelIdx < openTunnels) {
            int dropX = px + 86;
            int dropY = tunnelStartY + openDropdownTunnelIdx * rowStepY + 23;
            int dropW = 122;
            int itemH = 22;
            int dropH = availCount * itemH + 4;
            byte currentTunnelRes = mineManager.getTunnelResource(mineSlot, openDropdownTunnelIdx);

            g2.setColor(new Color(20, 25, 36, 252));
            g2.fillRoundRect(dropX, dropY, dropW, dropH, 6, 6);
            g2.setColor(new Color(235, 195, 75));
            g2.drawRoundRect(dropX, dropY, dropW, dropH, 6, 6);

            for (int i = 0; i < availCount; i++) {
                byte optionRes = MineManager.getAvailableResourceAt(lvl, i);
                int itemY = dropY + 2 + i * itemH;
                boolean isCurrent = (optionRes == currentTunnelRes);

                if (isCurrent) {
                    g2.setColor(new Color(65, 85, 115));
                    g2.fillRoundRect(dropX + 3, itemY, dropW - 6, itemH - 2, 4, 4);
                }

                BufferedImage icon = getResourceTexture(optionRes);
                if (icon != null) {
                    g2.drawImage(icon, dropX + 8, itemY + 2, 16, 16, null);
                }
                g2.setFont(new Font("Consolas", isCurrent ? Font.BOLD : Font.PLAIN, 11));
                g2.setColor(isCurrent ? new Color(255, 235, 140) : new Color(220, 230, 240));
                g2.drawString(getResourceDisplayName(optionRes), dropX + 30, itemY + 15);
            }
        }
    }

    /**
     * İşçi Atama (Kaynak -> Depo, Maden -> Depo, Depo -> Sunak) ve 3 Seviyeli Depo Yönetim Panelini çizer.
     */
    private void drawWorkerAndStorageManagementPanel(Graphics2D g2, int viewH) {
        int panelX = 14;
        int panelY = viewH - 365;
        int panelW = 450;
        int panelH = 350;

        g2.setColor(new Color(14, 17, 23, 238));
        g2.fillRoundRect(panelX, panelY, panelW, panelH, 10, 10);
        g2.setColor(new Color(110, 130, 155));
        g2.drawRoundRect(panelX, panelY, panelW, panelH, 10, 10);

        g2.setFont(new Font("Consolas", Font.BOLD, 13));
        g2.setColor(new Color(245, 205, 85));
        g2.drawString("ISCI, MADEN TASIMA VE DEPO YONETIM PANELI", panelX + 14, panelY + 22);

        int idleCount = colonyManager.getJobCount(JOB_IDLE);
        int insideMineCount = colonyManager.getJobCount(JOB_MINE_WORKER);
        g2.setFont(new Font("Consolas", Font.BOLD, 12));
        g2.setColor(new Color(180, 235, 190));
        g2.drawString("Bosta Yugg: " + idleCount + "  (Maden Icinde: " + insideMineCount + ")", panelX + 14, panelY + 48);

        g2.setColor(new Color(45, 75, 105));
        g2.fillRoundRect(panelX + 325, panelY + 34, 110, 20, 6, 6);
        g2.setColor(new Color(120, 185, 240));
        g2.drawRoundRect(panelX + 325, panelY + 34, 110, 20, 6, 6);
        g2.setFont(new Font("Consolas", Font.BOLD, 11));
        g2.setColor(Color.WHITE);
        g2.drawString("[+1 Yugg Ekle]", panelX + 334, panelY + 48);

        String[] rowLabels = {
            "Bakir Toplayici  (Yuzey -> Depo)",
            "Mermer Toplayici (Yuzey -> Depo)",
            "Bazalt Toplayici (Yuzey -> Depo)",
            "Mantar Toplayici (Yuzey -> Depo)",
            "Maden Tasiyicisi (Maden -> Depo)",
            "Sunak Tasiyicisi (Depo  -> Sunak)"
        };
        byte[] jobs = {
            JOB_GATHER_COPPER,
            JOB_GATHER_MARBLE,
            JOB_GATHER_BASALT,
            JOB_GATHER_MUSHROOM,
            JOB_MINE_HAULER,
            JOB_HAUL_TO_ALTAR
        };
        BufferedImage[] rowIcons = {
            copperTex24,
            marbleTex24,
            basaltTex24,
            mushroomTex24,
            mineLevelTextures[0] != null ? mineLevelTextures[0] : caveTex64,
            altarTex128
        };

        int rowStartY = panelY + 64;
        int rowStepY = 25;
        int minusBtnX = panelX + 285;
        int plusBtnX = panelX + 365;

        for (int r = 0; r < jobs.length; r++) {
            int ry = rowStartY + r * rowStepY;
            if (rowIcons[r] != null) {
                g2.drawImage(rowIcons[r], panelX + 14, ry + 2, 16, 16, null);
            }
            g2.setFont(new Font("Consolas", Font.PLAIN, 12));
            g2.setColor(r == 4 ? new Color(135, 230, 255) : (r == 5 ? new Color(255, 220, 110) : new Color(220, 228, 238)));
            g2.drawString(rowLabels[r], panelX + 36, ry + 15);

            g2.setColor(new Color(85, 40, 45));
            g2.fillRoundRect(minusBtnX, ry, 28, 20, 5, 5);
            g2.setColor(new Color(210, 110, 110));
            g2.drawRoundRect(minusBtnX, ry, 28, 20, 5, 5);
            g2.setFont(new Font("Consolas", Font.BOLD, 13));
            g2.setColor(Color.WHITE);
            g2.drawString("-", minusBtnX + 10, ry + 15);

            int assigned = colonyManager.getJobCount(jobs[r]);
            g2.setColor(new Color(255, 235, 140));
            g2.drawString(String.valueOf(assigned), minusBtnX + 48, ry + 15);

            g2.setColor(new Color(40, 85, 55));
            g2.fillRoundRect(plusBtnX, ry, 28, 20, 5, 5);
            g2.setColor(new Color(110, 215, 140));
            g2.drawRoundRect(plusBtnX, ry, 28, 20, 5, 5);
            g2.setColor(Color.WHITE);
            g2.drawString("+", plusBtnX + 10, ry + 15);
        }

        // Depodan -> Sunağa Taşınacak Kaynak Seçimi (9 kaynak türü)
        g2.setFont(new Font("Consolas", Font.BOLD, 11));
        g2.setColor(new Color(210, 195, 145));
        g2.drawString("Depodan Sunaga Tasinacak Kaynak Secimi:", panelX + 14, panelY + 228);

        byte[] selectableResources = {
            RESOURCE_COPPER,
            RESOURCE_MARBLE,
            RESOURCE_BASALT,
            RESOURCE_WILD_MUSHROOM,
            RESOURCE_COAL,
            RESOURCE_TIN,
            RESOURCE_IRON,
            RESOURCE_BRAMIT,
            RESOURCE_RAMTIN
        };
        String[] shortNames = {"Bakr", "Mrmr", "Bzlt", "Mntr", "Komr", "Kaly", "Demr", "Brmt", "Rmtn"};
        byte currentSelected = colonyManager.getSelectedAltarHaulResource();
        int resBtnY = panelY + 234;

        for (int idx = 0; idx < selectableResources.length; idx++) {
            int bx = panelX + 14 + idx * 47;
            boolean active = (currentSelected == selectableResources[idx]);
            g2.setColor(active ? new Color(110, 85, 25) : new Color(32, 38, 48));
            g2.fillRoundRect(bx, resBtnY, 44, 22, 5, 5);
            g2.setColor(active ? new Color(255, 215, 70) : new Color(90, 105, 125));
            g2.drawRoundRect(bx, resBtnY, 44, 22, 5, 5);
            g2.setFont(new Font("Consolas", active ? Font.BOLD : Font.PLAIN, 10));
            g2.setColor(active ? new Color(255, 240, 150) : new Color(200, 210, 220));
            g2.drawString(shortNames[idx], bx + 8, resBtnY + 15);
        }

        // 3 Seviyeli Depo Bilgisi ve Yükseltme Butonu
        byte depLvl = storageManager.getStorageCount() > 0 ? storageManager.getStorageLevel(0) : 1;
        int depStored = storageManager.getTotalStoredAcrossAll();
        int depCap = storageManager.getTotalCapacityAcrossAll();

        g2.setFont(new Font("Consolas", Font.BOLD, 12));
        g2.setColor(new Color(135, 220, 255));
        g2.drawString(String.format("DEPO SEVIYESI: %d/3 (%d / %d)", depLvl, depStored, depCap),
            panelX + 14, panelY + 282);

        boolean canUpgrade = depLvl < STORAGE_MAX_LEVEL;
        g2.setColor(canUpgrade ? new Color(45, 85, 110) : new Color(45, 48, 55));
        g2.fillRoundRect(panelX + 305, panelY + 266, 130, 22, 6, 6);
        g2.setColor(canUpgrade ? new Color(120, 215, 255) : new Color(90, 95, 105));
        g2.drawRoundRect(panelX + 305, panelY + 266, 130, 22, 6, 6);
        g2.setFont(new Font("Consolas", Font.BOLD, 11));
        g2.setColor(canUpgrade ? Color.WHITE : new Color(150, 155, 165));
        g2.drawString(canUpgrade ? "[DEPO YUKSELT]" : "[MAKS SEVIYE 3]", panelX + 315, panelY + 281);

        // Depo Stokları (Sadece miktarı > 0 olanlar gösterilir, 0 olanlar yazılmaz)
        byte[] allResources = {
            RESOURCE_COPPER, RESOURCE_MARBLE, RESOURCE_BASALT, RESOURCE_WILD_MUSHROOM,
            RESOURCE_COAL, RESOURCE_TIN, RESOURCE_IRON, RESOURCE_BRAMIT, RESOURCE_RAMTIN
        };
        StringBuilder depLine = new StringBuilder("Depo : ");
        boolean anyStored = false;
        for (byte r : allResources) {
            int amt = storageManager.getTotalStoredAcrossAll(r);
            if (amt > 0) {
                if (anyStored) depLine.append(" | ");
                depLine.append(getResourceDisplayName(r)).append(":").append(amt);
                anyStored = true;
            }
        }
        if (!anyStored) depLine.append("-");

        g2.setFont(new Font("Consolas", Font.PLAIN, 11));
        g2.setColor(new Color(200, 235, 200));
        g2.drawString(depLine.toString(), panelX + 14, panelY + 308);

        CentralAltar altar = world.getCentralAltar();
        StringBuilder altarLine = new StringBuilder("Sunak: ");
        boolean anyOffered = false;
        for (byte r : allResources) {
            int amt = altar.getCurrentOfferedAmount(r);
            if (amt > 0) {
                if (anyOffered) altarLine.append(" | ");
                altarLine.append(getResourceDisplayName(r)).append(":").append(amt);
                anyOffered = true;
            }
        }
        if (!anyOffered) altarLine.append("-");

        g2.setColor(new Color(255, 215, 110));
        g2.drawString(altarLine.toString(), panelX + 14, panelY + 328);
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
            JFrame frame = new JFrame("Yugg Lord - Görsel Harita, 6 Seviyeli Tünelli Maden ve İşçi Yönetimi");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(app);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            app.requestFocusInWindow();
        });
    }
}

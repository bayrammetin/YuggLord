package com.yugglord.preview;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import com.badlogic.gdx.Gdx;
import com.yugglord.world.Sites;
import com.yugglord.world.TileConstants;
import java.io.IOException;

/** One nearest-neighbour atlas. Rasterize Turkish UI glyphs once at launch. */
final class Art {
    static final int SMALL = 0, BODY = 1, HEADER = 2, TITLE = 3;
    final TextureRegion[] goods = new TextureRegion[TileConstants.MAX_ITEM_TYPES], sites = new TextureRegion[Sites.NAMES.length],
            mines = new TextureRegion[7], stores = new TextureRegion[4],
            lords = new TextureRegion[3],
            dirts = new TextureRegion[64], stones = new TextureRegion[64],
            crow = new TextureRegion[3], foliage = new TextureRegion[7], stoneInner = new TextureRegion[4];
    /** İş pozları: [UnitAnimator iş türü][kare]. */
    final TextureRegion[][] yuggWork = new TextureRegion[5][4];
    /** Yürüyüş kareleri [görünüm][kare]; görünüm: 0 yan (sağa bakar), 1 ön, 2 arka. */
    final TextureRegion[][] yugg = new TextureRegion[3][4],
            lizard = new TextureRegion[3][4], beetle = new TextureRegion[3][4];
    /** İri hayvanlar: [boğa, ayı][yan, ön, arka][kare]. */
    static final int BEAST_CELL = 96, BEAST_BASELINE = 92;
    final TextureRegion[][][] beasts = new TextureRegion[2][3][4];
    /**
     * Haritadaki yapılar [yapı veya seviye][görünüm]; görünüm: 0 ön, 1 kapısı sağa bakan yan, 2 arka. Batıya bakan yapı yanın aynasıdır.
     * sites, stores, mines ve barn aynı yapıların kare panel simgeleridir.
     */
    final TextureRegion[][] buildings = new TextureRegion[Sites.NAMES.length][], depots = new TextureRegion[4][], barns = new TextureRegion[4][], pits = new TextureRegion[7][];
    /** İnşaat aşamaları [yapı][aşama][görünüm]; BuildingArt üretir. */
    final TextureRegion[][][] siteStages = new TextureRegion[Sites.NAMES.length][][];
    final TextureRegion[][] depotStages, barnStages, pitStages;
    /** Bahçe ekinleri [Gardens.CROPS sırası][filiz, yarım, olgun] ve toprak: sıradan, bereketli. */
    final TextureRegion[][] crops = new TextureRegion[3][3];
    final TextureRegion[] soil = new TextureRegion[2];
    /** Ahır simgesi [seviye], ağıl zemini ve çit parçaları. */
    final TextureRegion[] barn = new TextureRegion[4];
    final TextureRegion penFloor, fence, fenceSide, gate;
    final TextureRegion[] flames = new TextureRegion[BuildingArt.FLAMES], saws = new TextureRegion[BuildingArt.SAWS],
            smoke = new TextureRegion[BuildingArt.PUFFS], dust = new TextureRegion[BuildingArt.PUFFS];
    /** Dökümhanenin canlı ocağı [görünüm][kare]; arkadan görünmez. */
    final TextureRegion[][] hearth = new TextureRegion[BuildingArt.VIEWS][BuildingArt.HEARTH_FRAMES];
    static final int UNIT_CELL = 64, UNIT_BASELINE = 61;
    /** Askerler [muhafız, cidacı][yan, ön, arka yürüyüş, saldırı][kare]. */
    static final int SOLDIER_CELL = 96;
    final TextureRegion[][][] soldiers = new TextureRegion[2][4][4];
    /** Canavarlar [Siege türü][yürüyüş, saldırı][kare]; hepsi sağa bakar. */
    static final int MONSTER_CELL = 160, MONSTER_BASELINE = 150;
    final TextureRegion[][][] monsters = new TextureRegion[4][2][4];
    /** Vuruş parlaması için aynı karelerin düz beyaz gölgeleri. */
    final TextureRegion[][][] soldierFlash = new TextureRegion[2][4][4], monsterFlash = new TextureRegion[4][2][4];
    /** Halatın dört burguluk parçasının dilimleri, sarmaşık kırbacın dipten uca dilimleri, havadaki cida ve tasma. */
    final TextureRegion[] rope = new TextureRegion[3], whip = new TextureRegion[24];
    final TextureRegion javelin, collar;
    final TextureRegion rubble, rock;
    /** Alçak bazalt sur; dizin komşu surların yönleridir. */
    /** Patika ve ray; dizin komşu karelerin yönleridir (WALL_UP...). */
    final TextureRegion[] paths = new TextureRegion[16], rails = new TextureRegion[16];
    /** Vagon [yandan, önden]. */
    final TextureRegion[] wagon = new TextureRegion[2];
    static final int WALL_UP=1, WALL_DOWN=2, WALL_LEFT=4, WALL_RIGHT=8;
    final TextureRegion[] walls = new TextureRegion[16];
    final TextureRegion yuggIcon;
    final TextureRegion[][] stoneEdges = new TextureRegion[2][16];
    final TextureRegion white, dirt, stone, cave, altar, glow, smokePuff, spark, buildingPad, contactShadow,
            darkCloud, darkCloudAlt, mysticRing,
            ancientRuin, ancientRuinSpent, faunaLair, faunaLairPacified, richVeinOverlay;
    final TextureRegion[][] glyphs = new TextureRegion[4][9000];
    final int[][] advances = new int[4][9000];
    /** Büyük yapı kareleri ayrı atlastadır; sprite hangi atlastan gelirse gelsin aynı biçimde çizilir. */
    final Texture texture, buildingTexture;
    private Texture page;
    private static final int ATLAS_HEIGHT = 4096;
    private BufferedImage sheet;
    private Graphics2D pen;
    private int x, y, row;

    private BufferedImage load(String name) throws IOException {
        try (var stream = Gdx.files.internal("assets/textures/" + name + ".png").read()) {
            return ImageIO.read(stream);
        }
    }

    private static BufferedImage silhouette(BufferedImage frame) {
        BufferedImage out = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int j = 0; j < out.getHeight(); j++) for (int i = 0; i < out.getWidth(); i++) out.setRGB(i, j, frame.getRGB(i, j) | 0xffffff);
        return out;
    }
    private TextureRegion region(int w, int h) {
        if (x+w >= sheet.getWidth()) { x=1; y+=row+2; row=0; }
        if (y+h >= sheet.getHeight()) throw new IllegalStateException("Atlas doldu");
        TextureRegion r = new TextureRegion(page,x,y,w,h);
        row = Math.max(h,row);
        x += w+2;
        return r;
    }

    private TextureRegion add(BufferedImage image, int w, int h) {
        TextureRegion r = region(w,h);
        pen.drawImage(image,r.getRegionX(),r.getRegionY(),w,h,null);
        return r;
    }

    private TextureRegion cell(BufferedImage image, int column, int line, int height) {
        return add(image.getSubimage(column*UNIT_CELL,line*UNIT_CELL,UNIT_CELL,height),UNIT_CELL,height);
    }

    private BufferedImage tint(BufferedImage src, float rf, float gf, float bf) {
        int w = src.getWidth(), h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                int argb = src.getRGB(px, py);
                int a = (argb >>> 24) & 0xFF;
                if (a == 0) continue;
                int r = Math.min(255, Math.round(((argb >> 16) & 0xFF) * rf));
                int g = Math.min(255, Math.round(((argb >> 8) & 0xFF) * gf));
                int b = Math.min(255, Math.round((argb & 0xFF) * bf));
                out.setRGB(px, py, (a << 24) | (r << 16) | (g << 8) | b);
            }
        }
        return out;
    }

    private TextureRegion add(String name) throws IOException {
        BufferedImage img = load(name);
        return add(img,img.getWidth(),img.getHeight());
    }

    private void open(Texture target, int size) {
        page = target;
        sheet = new BufferedImage(size,4096,BufferedImage.TYPE_INT_ARGB);
        pen = sheet.createGraphics();
        x = y = 1;
        row = 0;
    }

    private void close() {
        pen.dispose();
        int width = sheet.getWidth(), height = Math.min(sheet.getHeight(),y+row+1);
        int[] line = new int[width];
        Pixmap pix = new Pixmap(width,sheet.getHeight(),Pixmap.Format.RGBA8888);
        pix.setBlending(Pixmap.Blending.None);
        for(int j=0;j<height;j++){
            sheet.getRGB(0,j,width,1,line,0,width);
            for(int i=0;i<width;i++) if(line[i]!=0) pix.drawPixel(i,j,Integer.rotateLeft(line[i],8));
        }
        page.draw(pix,0,0);
        pix.dispose();
        sheet=null;
        pen=null;
    }

    private static BufferedImage view(BufferedImage strip, int v) {
        return strip.getSubimage(v*BuildingArt.CELL_W,0,BuildingArt.CELL_W,BuildingArt.CELL_H);
    }

    private TextureRegion[] views(String name) throws IOException {
        BufferedImage strip = load(name);
        TextureRegion[] out = new TextureRegion[strip.getWidth()/BuildingArt.CELL_W];
        for(int v=0;v<out.length;v++) out[v]=add(view(strip,v),BuildingArt.CELL_W,BuildingArt.CELL_H);
        return out;
    }

    private TextureRegion[][] stages(String name, int[][][] embers) throws IOException {
        BufferedImage strip = load(name);
        TextureRegion[][] out = new TextureRegion[BuildingArt.STAGES][strip.getWidth()/BuildingArt.CELL_W];
        for(int s=0;s<out.length;s++) for(int v=0;v<out[s].length;v++)
            out[s][v]=add(BuildingArt.construction(view(strip,v),s,embers==null?new int[0][]:embers[v]),BuildingArt.CELL_W,BuildingArt.CELL_H);
        return out;
    }

    /** Yapının önden görünüşünden 80 piksellik panel simgesi. */
    private TextureRegion portrait(String name) throws IOException {
        BufferedImage icon = new BufferedImage(80,80,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = icon.createGraphics();
        double k = 78.0/BuildingArt.CELL_H;
        int wide = (int)Math.round(BuildingArt.CELL_W*k), high = (int)Math.round(BuildingArt.CELL_H*k);
        g.drawImage(view(load(name),0).getScaledInstance(wide,high,Image.SCALE_AREA_AVERAGING),(80-wide)/2,1,null);
        g.dispose();
        return add(icon,80,80);
    }

    Art() throws IOException {
        buildingTexture = new Texture(4096,4096,Pixmap.Format.RGBA8888);
        open(buildingTexture,4096);
        for(int i=0;i<sites.length;i++) if(BUILDINGS[i]!=null){
            buildings[i]=views(BUILDINGS[i]);
            siteStages[i]=stages(BUILDINGS[i],BuildingArt.EMBERS[i]);
        }
        for(int i=1;i<=3;i++){
            depots[i]=views("storage_lvl"+i);
            barns[i]=views("barn_lvl"+i);
        }
        for(int i=1;i<=6;i++) pits[i]=views("mine_lvl"+i);
        depotStages=stages("storage_lvl1",null);
        barnStages=stages("barn_lvl1",null);
        pitStages=stages("mine_lvl1",null);
        close();
        texture = new Texture(2048,ATLAS_HEIGHT,Pixmap.Format.RGBA8888);
        open(texture,2048);
        white = region(2,2);
        pen.setColor(Color.WHITE);
        pen.fillRect(1,1,2,2);
        BufferedImage dirtSheet = load("ground_dirt"), rockSheet = load("ground_rock");
        for(int i=0;i<64;i++){
            dirts[i] = add(dirtSheet.getSubimage(i%8*48,i/8*48,48,48),48,48);
            stones[i] = add(rockSheet.getSubimage(i%8*48,i/8*48,48,48),48,48);
        }
        dirt = dirts[0];
        stone = stones[0];
        BufferedImage foliageStrip = load("ground_foliage");
        for(int i=0;i<7;i++) foliage[i] = add(foliageStrip.getSubimage(i*36,0,36,36),36,36);
        for(int i=0;i<3;i++) crow[i] = add(makeCrow(i),64,64);
        BufferedImage edgeSheet = load("stone_edges");
        for(int v=0;v<2;v++) for(int m=1;m<16;m++)
            stoneEdges[v][m] = add(edgeSheet.getSubimage((m%8)*64,(v*2+m/8)*64,64,64),64,64);
        for(int i=0;i<4;i++) stoneInner[i] = add(edgeSheet.getSubimage(i*64,256,64,64),64,64);
        cave = add("cave_transparent");
        altar = add("altar_golden_128");
        String[] names = {"","marble","copper","basalt","mushroom","ingot","block","extract","liquor",
                "slag","coal","tin","iron","bramit","ramtin","salve","fuel","meat"};
        for(int k=1;k<names.length;k++) goods[k]=add(names[k]+"_24");
        BufferedImage ingotImg = load("ingot_24");
        goods[TileConstants.ITEM_BRONZE] = add(tint(ingotImg, 0.85f, 0.56f, 0.28f), 24, 24);
        goods[TileConstants.ITEM_STEEL] = add(tint(ingotImg, 0.72f, 0.82f, 0.94f), 24, 24);
        goods[TileConstants.ITEM_ANCIENT_ALLOY] = add(tint(ingotImg, 0.88f, 0.65f, 1.0f), 24, 24);
        String[] crafted = {"tools","harness","beam","monument","runecore"};
        for(int k=0;k<crafted.length;k++) goods[TileConstants.ITEM_TOOLS+k]=add(crafted[k]+"_24");
        String[] farmed = {"fibershroom","calmshroom","fiber","pulp","cloth","chitin","hide","huntgear","waraxe","cida","wovenarmor","platearmor"};
        for(int k=0;k<farmed.length;k++) goods[TileConstants.ITEM_FIBER_MUSHROOM+k]=add(farmed[k]+"_24");
        BufferedImage cropSheet = load("crops");
        for(int c=0;c<3;c++) for(int s=0;s<3;s++) crops[c][s]=add(cropSheet.getSubimage(s*48,c*48,48,48),48,48);
        for(int i=0;i<2;i++) soil[i]=add(makeSoil(i==1),32,32);
        for(int i=0;i<sites.length;i++) if(BUILDINGS[i]!=null) sites[i] = portrait(BUILDINGS[i]);
        for(int i=1;i<=3;i++) barn[i]=portrait("barn_lvl"+i);
        sites[Sites.BARN] = barn[1];
        penFloor = add(makePen(),64,64);
        fence = add(makeFence(false),48,22);
        gate = add(makeFence(true),48,22);
        fenceSide = add(makeFenceSide(),8,48);
        for(int i=1;i<=6;i++) mines[i]=portrait("mine_lvl"+i);
        for(int i=1;i<=3;i++) stores[i]=portrait("storage_lvl"+i);
        for(int i=0;i<flames.length;i++) flames[i]=add(BuildingArt.flame(i),BuildingArt.FLAME_W,BuildingArt.FLAME_H);
        BufferedImage smelter = load("smelter");
        for(int v=0;v<hearth.length;v++) if(BuildingArt.HEARTH[v]!=null) for(int i=0;i<BuildingArt.HEARTH_FRAMES;i++){
            BufferedImage lit = BuildingArt.hearth(view(smelter,v),v,i);
            hearth[v][i]=add(lit,lit.getWidth(),lit.getHeight());
        }
        for(int i=0;i<BuildingArt.PUFFS;i++){
            smoke[i]=add(BuildingArt.puff(false,i),BuildingArt.PUFF,BuildingArt.PUFF);
            dust[i]=add(BuildingArt.puff(true,i),BuildingArt.PUFF,BuildingArt.PUFF);
        }
        for(int i=0;i<saws.length;i++) saws[i]=add(BuildingArt.saw(i),BuildingArt.SAW_W,BuildingArt.SAW_H);
        BufferedImage people = load("yugg_sheet"), jobs = load("yugg_jobs"), fauna = load("fauna_sheet");
        for(int i=0;i<4;i++){
            for(int v=0;v<3;v++)yugg[v][i]=cell(people,i,v,UNIT_CELL);
            yuggWork[UnitAnimator.WORK_PICK][i]=cell(people,i,3,UNIT_CELL);
            for(int v=0;v<4;v++)yuggWork[UnitAnimator.WORK_HAMMER+v][i]=cell(jobs,i,v,UNIT_CELL);
            lizard[0][i]=cell(fauna,i,0,UNIT_CELL);
            beetle[0][i]=cell(fauna,i,1,UNIT_CELL);
        }
        for(int v=1;v<3;v++)for(int i=0;i<2;i++){
            lizard[v][i]=lizard[v][i+2]=cell(fauna,(v-1)*2+i,2,UNIT_CELL);
            beetle[v][i]=beetle[v][i+2]=cell(fauna,(v-1)*2+i,3,UNIT_CELL);
        }
        String[] ranks = {"soldier_guard","soldier_cida"};
        for(int k=0;k<2;k++){
            BufferedImage troop = load(ranks[k]);
            for(int v=0;v<4;v++)for(int i=0;i<4;i++){
                BufferedImage frame=troop.getSubimage(i*SOLDIER_CELL,v*SOLDIER_CELL,SOLDIER_CELL,SOLDIER_CELL);
                soldiers[k][v][i]=add(frame,SOLDIER_CELL,SOLDIER_CELL);
                soldierFlash[k][v][i]=add(silhouette(frame),SOLDIER_CELL,SOLDIER_CELL);
            }
        }
        String[] giants = {"antalagon","golem","dentra","sapling"};
        for(int k=0;k<4;k++){
            BufferedImage giant = load(giants[k]);
            for(int v=0;v<2;v++)for(int i=0;i<4;i++){
                BufferedImage frame=giant.getSubimage(i*MONSTER_CELL,v*MONSTER_CELL,MONSTER_CELL,MONSTER_CELL);
                monsters[k][v][i]=add(frame,MONSTER_CELL,MONSTER_CELL);
                monsterFlash[k][v][i]=add(silhouette(frame),MONSTER_CELL,MONSTER_CELL);
            }
        }
        BufferedImage cords = load("ropes");
        for(int i=0;i<rope.length;i++)rope[i]=add(cords.getSubimage(i*8,0,8,9),8,9);
        for(int i=0;i<whip.length;i++)whip[i]=add(cords.getSubimage(i*10,10,10,33),10,33);
        javelin = add(cords.getSubimage(0,44,72,8),72,8);
        collar = add(cords.getSubimage(80,44,20,13),20,13);
        rubble = add(makeRubble(),48,48);
        for(int m=0;m<16;m++)walls[m]=add(makeWall(m),32,40);
        sites[Sites.WALL]=walls[WALL_LEFT|WALL_RIGHT];
        for(int m=0;m<16;m++){
            paths[m]=add(makePath(m),32,32);
            rails[m]=add(makeRail(m),32,32);
        }
        wagon[0] = add(makeWagon(40,3,8),40,30);
        wagon[1] = add(makeWagon(28,3,6),28,30);
        rock = add(makeRock(),20,20);
        String[] big = {"bull","bear"};
        for(int b=0;b<2;b++){
            BufferedImage sheetOf = load(big[b]);
            for(int i=0;i<4;i++){
                beasts[b][0][i]=add(sheetOf.getSubimage(i*BEAST_CELL,0,BEAST_CELL,BEAST_CELL),BEAST_CELL,BEAST_CELL);
                TextureRegion turned=add(sheetOf.getSubimage(i*BEAST_CELL,BEAST_CELL,BEAST_CELL,BEAST_CELL),BEAST_CELL,BEAST_CELL);
                beasts[b][1+i/2][i%2]=beasts[b][1+i/2][i%2+2]=turned;
            }
        }
        yuggIcon = add(people.getSubimage(UNIT_CELL+9,UNIT_CELL+15,47,47),47,47);
        BufferedImage portraits = load("lords");
        int width=portraits.getWidth()/3;
        pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        for(int i=0;i<3;i++) lords[i]=add(portraits.getSubimage(i*width,0,width,portraits.getHeight()),320,320);
        BufferedImage halo = new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
        for(int j=0;j<128;j++) for(int i=0;i<128;i++){
            double a=Math.max(0,1-Math.hypot(i-64,j-64)/64);
            halo.setRGB(i,j,((int)(255*a*a)<<24)|0xffffff);
        }
        glow = add(halo,128,128);
        BufferedImage puffImg = new BufferedImage(24,24,BufferedImage.TYPE_INT_ARGB);
        for(int j=0;j<24;j++) for(int i=0;i<24;i++){
            double a0=Math.max(0,1-Math.hypot(i-11.5,j-11.5)/9.5);
            double a1=Math.max(0,1-Math.hypot(i-8.0,j-13.0)/6.8)*0.7;
            double a2=Math.max(0,1-Math.hypot(i-15.5,j-12.5)/6.4)*0.65;
            double a3=Math.max(0,1-Math.hypot(i-12.5,j-8.2)/6.2)*0.6;
            double a=Math.min(1,Math.max(Math.max(a0,a1),Math.max(a2,a3)));
            a=a*a;
            puffImg.setRGB(i,j,((int)(255*a)<<24)|0xffffff);
        }
        smokePuff = add(puffImg,24,24);
        BufferedImage sparkImg = new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        for(int j=0;j<16;j++) for(int i=0;i<16;i++){
            double dx=Math.abs(i-7.5),dy=Math.abs(j-7.5);
            double core=Math.max(0,1-Math.hypot(dx,dy)/4.2);
            double star=Math.max(0,1-(dx+dy)/7.4);
            double rayX=Math.max(0,1-dy/1.9)*Math.max(0,1-dx/7.5)*0.85;
            double rayY=Math.max(0,1-dx/1.9)*Math.max(0,1-dy/7.5)*0.85;
            double a=Math.min(1,Math.max(Math.max(core*core,star*star*0.75),Math.max(rayX,rayY)));
            sparkImg.setRGB(i,j,((int)(255*a)<<24)|0xffffff);
        }
        spark = add(sparkImg,16,16);
        BufferedImage padImg = new BufferedImage(48,48,BufferedImage.TYPE_INT_ARGB);
        for(int j=0;j<48;j++) for(int i=0;i<48;i++){
            int h=(i*73856093)^(j*19349663);
            h=(h^(h>>>13))*1274126177;
            int n=(h>>>24)&255;
            double ex=Math.min(i,47-i), ey=Math.min(j,47-j);
            double corner=0;
            if(ex<5 && ey<5) corner=Math.max(0,5-Math.hypot(5-ex,5-ey));
            double edge=Math.min(Math.min(ex,ey),Math.min(ex,ey)-corner+ (corner>0?0:5));
            double fade=Math.max(0,Math.min(1,(Math.min(ex,ey)+0.5)/4.5));
            if(ex<5 && ey<5){
                double rCorner=Math.hypot(4.5-ex,4.5-ey);
                fade=Math.max(0,Math.min(1,(5.0-rCorner)/3.2));
            }
            boolean bevel=edge>=3 && edge<=4.5;
            int cr=56+(n%15)-(bevel?7:0);
            int cg=50+(n%13)-(bevel?6:0);
            int cb=44+(n%12)-(bevel?5:0);
            int alpha=(int)Math.round((bevel?162:145)*fade);
            if(alpha>0) padImg.setRGB(i,j,(alpha<<24)|(cr<<16)|(cg<<8)|cb);
        }
        buildingPad = add(padImg,48,48);
        BufferedImage shadowImg = new BufferedImage(64,48,BufferedImage.TYPE_INT_ARGB);
        for(int j=0;j<48;j++) for(int i=0;i<64;i++){
            double nx=(i-31.5)/29.0, ny=(j-23.5)/20.0;
            double ell=Math.hypot(nx,ny);
            double dia=Math.abs(nx)*0.85+Math.abs(ny)*0.85;
            double d=ell*0.55+dia*0.45;
            double a=Math.max(0.0,1.0-d);
            int alpha=(int)Math.round(255.0*a*a*0.72);
            if(alpha>0) shadowImg.setRGB(i,j,(alpha<<24)|0x080a10);
        }
        contactShadow = add(shadowImg,64,48);
        BufferedImage cloudImg = new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
        double[][] lobesA = {
            {64,62,40,1.00},{40,70,29,0.88},{89,68,30,0.86},
            {52,44,28,0.82},{79,48,26,0.78},{66,80,27,0.80}
        };
        for(int j=0;j<128;j++) for(int i=0;i<128;i++){
            double a=0;
            for(double[] l:lobesA){
                double d=Math.hypot(i-l[0],j-l[1])/l[2];
                if(d<1){
                    double v=(1-d*d);
                    a=Math.max(a,v*v*l[3]);
                }
            }
            double warp=0.86+0.14*Math.sin(i*0.14+j*0.09)*Math.cos(j*0.13-i*0.07);
            double edge=Math.max(0,Math.min(1,(60.0-Math.hypot(i-63.5,j-63.5))/18.0));
            int alpha=(int)Math.round(255*Math.min(1,a*warp)*edge);
            if(alpha>0) cloudImg.setRGB(i,j,(alpha<<24)|0xffffff);
        }
        darkCloud = add(cloudImg,128,128);
        BufferedImage cloudAltImg = new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
        double[][] lobesB = {
            {58,64,34,0.86},{82,56,30,0.76},{38,58,25,0.70},
            {72,78,28,0.72},{50,42,22,0.62},{94,70,20,0.56}
        };
        for(int j=0;j<128;j++) for(int i=0;i<128;i++){
            double a=0;
            for(double[] l:lobesB){
                double d=Math.hypot(i-l[0],(j-l[1])*1.18)/l[2];
                if(d<1){
                    double v=(1-d);
                    a=Math.max(a,v*v*l[3]);
                }
            }
            double swirl=0.78+0.22*Math.sin(i*0.11-j*0.16+Math.sin(j*0.08)*1.8);
            double edge=Math.max(0,Math.min(1,(59.0-Math.hypot(i-63.5,j-63.5))/20.0));
            int alpha=(int)Math.round(255*Math.min(1,a*swirl)*edge);
            if(alpha>0) cloudAltImg.setRGB(i,j,(alpha<<24)|0xffffff);
        }
        darkCloudAlt = add(cloudAltImg,128,128);
        BufferedImage ringImg = new BufferedImage(96,96,BufferedImage.TYPE_INT_ARGB);
        for(int j=0;j<96;j++) for(int i=0;i<96;i++){
            double dx=i-47.5, dy=j-47.5;
            double r=Math.hypot(dx,dy)/46.0;
            if(r>1) continue;
            double ang=Math.atan2(dy,dx);
            double shimmer=0.84+0.16*Math.cos(ang*8.0);
            double band=Math.max(0,1.0-Math.abs(r-0.72)/0.16);
            band=band*band*shimmer;
            double inner=Math.max(0,1.0-r/0.78);
            double a=Math.min(1.0,band*0.92+inner*inner*0.20);
            int alpha=(int)Math.round(255*a);
            if(alpha>0) ringImg.setRGB(i,j,(alpha<<24)|0xffffff);
        }
        mysticRing = add(ringImg,96,96);
        ancientRuin = add(makeRuinSprite(true),48,48);
        ancientRuinSpent = add(makeRuinSprite(false),48,48);
        faunaLair = add(makeLairSprite(true),48,48);
        faunaLairPacified = add(makeLairSprite(false),48,48);
        richVeinOverlay = add(makeRichVeinSprite(),36,36);
        pen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Font text = Fonts.load(Fonts.TEXT), heading = Fonts.load(Fonts.HEADING);
        makeFont(SMALL, text.deriveFont(13f), text);
        makeFont(BODY, text.deriveFont(16f), text);
        makeFont(HEADER, heading.deriveFont(23f), text);
        makeFont(TITLE, heading.deriveFont(56f), text);
        close();
    }

    /** Yapıların görsel adları; ahır, sur ve eski mantar bağı burada yoktur. */
    static final String[] BUILDINGS = {"house","temple","smelter","mason","dump",null,"still","workshop","weaver",null,"smithy","armory","barracks",null,"tower","tavern","market"};

    /** Sürülmüş toprak: üç karık; bereketli toprak daha koyu ve yosunludur. */
    private static BufferedImage makeSoil(boolean rich) {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        int[] ridge = rich ? new int[]{0x2a2018, 0x3b2c1f, 0x4a3a28, 0x35281c} : new int[]{0x33241a, 0x4a3324, 0x5d422d, 0x422e20};
        for (int j = 0; j < 32; j++) for (int i = 0; i < 32; i++) {
            int n = (i * 73856093 ^ j * 19349663) * 1274126177 >>> 24, wave = j + (i * 3 + n % 2 & 31) / 16;
            int band = wave % 10, tone = band < 2 ? 0 : band < 4 ? 1 : band < 7 ? 2 : 3;
            int rgb = ridge[n > 236 ? (tone + 1) % 4 : tone];
            if (rich && n < 12) rgb = 0x4f6a3e;
            if (i == 0 || j == 0) rgb = ridge[0];
            img.setRGB(i, j, 0xff000000 | rgb);
        }
        return img;
    }

    /** Çiğnenmiş toprak ve saman. */
    private static BufferedImage makePen() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int j = 0; j < 64; j++) for (int i = 0; i < 64; i++) {
            int n = ((i / 2) * 73856093 ^ (j / 2) * 19349663) * 1274126177 >>> 24;
            img.setRGB(i, j, 0xff000000 | (n < 60 ? 0x4a3626 : n < 190 ? 0x553f2b : n < 246 ? 0x5e4730 : 0x3e2d20));
        }
        java.util.Random r = new java.util.Random(7);
        for (int k = 0; k < 46; k++) {
            int x = r.nextInt(58), y = r.nextInt(62), len = 3 + r.nextInt(4), slope = r.nextInt(3) - 1;
            int c = new int[]{0xffb08a45, 0xff8f6f38, 0xffc9a45a}[r.nextInt(3)];
            for (int q = 0; q < len; q++) img.setRGB(Math.min(63, x + q), Math.floorMod(y + slope * q / 2, 64), c);
        }
        return img;
    }

    private static final int FENCE_INK = 0xff1c1620, FENCE_DARK = 0xff5a3a22, FENCE_MID = 0xff8a5c32, FENCE_LIGHT = 0xffb07c46;

    private static void beam(BufferedImage img, int x0, int y0, int w, int h, boolean post) {
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            boolean rim = i == 0 || j == 0 || i == w - 1 || j == h - 1;
            int c = rim ? FENCE_INK : post ? (i == 1 || j == 1 ? FENCE_LIGHT : i == w - 2 ? FENCE_DARK : FENCE_MID)
                    : j == 1 ? FENCE_LIGHT : j == h - 2 ? FENCE_DARK : FENCE_MID;
            if (!rim && !post && (i * 7 + j * 13) % 23 == 0) c = FENCE_DARK;
            img.setRGB(x0 + i, y0 + j, c);
        }
    }

    /** Bir kare genişliğinde çit; kapıda kirişler çapraz bağlıdır. */
    private static BufferedImage makeFence(boolean gate) {
        BufferedImage img = new BufferedImage(48, 22, BufferedImage.TYPE_INT_ARGB);
        beam(img, 0, 6, 48, 5, false);
        beam(img, 0, 13, 48, 5, false);
        if (gate) for (int i = 6; i < 42; i++) for (int k = -1; k <= 2; k++) {
            int y = 17 - (i - 6) * 10 / 35 + k;
            if (y > 5 && y < 19) img.setRGB(i, y, k == -1 || k == 2 ? FENCE_INK : FENCE_LIGHT);
        }
        beam(img, 0, 1, 7, 21, true);
        beam(img, 41, 1, 7, 21, true);
        if (!gate) beam(img, 21, 3, 6, 19, true);
        return img;
    }

    private static BufferedImage makeFenceSide() {
        BufferedImage img = new BufferedImage(8, 48, BufferedImage.TYPE_INT_ARGB);
        beam(img, 1, 0, 6, 48, true);
        beam(img, 0, 6, 8, 12, true);
        beam(img, 0, 30, 8, 12, true);
        return img;
    }

    /** 32 × 40: kare alttaki 32 pikseldir, sur 8 piksel yükselir. */
    private static BufferedImage makeWall(int links) {
        boolean[][] top = new boolean[40][32];
        fillTop(top, 9, 9, 23, 23);
        if ((links & WALL_UP) != 0) fillTop(top, 11, 0, 21, 16);
        if ((links & WALL_DOWN) != 0) fillTop(top, 11, 16, 21, 32);
        if ((links & WALL_LEFT) != 0) fillTop(top, 0, 11, 16, 21);
        if ((links & WALL_RIGHT) != 0) fillTop(top, 16, 11, 32, 21);
        BufferedImage img = new BufferedImage(32, 40, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 40; y++) for (int x = 0; x < 32; x++) {
            int n = (x / 2 * 73856093 ^ y / 2 * 19349663) * 1274126177 >>> 28;
            if (top[y][x]) {
                boolean rim = y == 0 ? (links & WALL_UP) == 0 : !top[y - 1][x], side = x > 0 && !top[y][x - 1] || x < 31 && !top[y][x + 1];
                boolean joint = (x + (y / 6 & 1) * 5) % 10 == 0 || y % 6 == 5;
                img.setRGB(x, y, 0xff000000 | (rim ? 0x9aa3b4 : side ? 0x3a404d : joint ? 0x4b5262 : n < 3 ? 0x7d8698 : n < 6 ? 0x5f6778 : 0x6c7587));
                continue;
            }
            int above = 0;
            while (above < 9 && y - above > 0 && !top[y - above][x]) above++;
            if (above == 9 || !top[y - above][x]) continue;
            boolean joint = above == 5 || (x + (above > 5 ? 4 : 0)) % 9 == 0;
            img.setRGB(x, y, 0xff000000 | (above >= 8 ? 0x14171e : joint ? 0x20242e : n < 4 ? 0x3b4250 : 0x303643));
        }
        return img;
    }
    /** Çiğnenmiş toprağa gömülü yassı taşlar; komşusu olmayan kenarda kıyısı düzensiz biter. */
    private static BufferedImage makePath(int links) {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        int[][] stones = {{4,4,5,3},{14,3,4,3},{25,5,5,4},{8,12,5,4},{19,12,5,4},{30,14,4,3},{3,20,4,3},{13,21,5,4},{25,21,5,3},{7,28,4,3},{18,29,5,3},{29,28,4,3}};
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int n = (x * 73856093 ^ y * 19349663) * 1274126177 >>> 24, wave = (x * 7 + y * 5) / 9 % 3;
            int left = (links & WALL_LEFT) != 0 ? 99 : x, right = (links & WALL_RIGHT) != 0 ? 99 : 31 - x;
            int up = (links & WALL_UP) != 0 ? 99 : y, down = (links & WALL_DOWN) != 0 ? 99 : 31 - y;
            int edge = Math.min(Math.min(left, right), Math.min(up, down)) - 2 - wave;
            if (edge < 0) continue;
            int rgb = n < 40 ? 0x6b5236 : n < 90 ? 0x5a4530 : 0x634b33;
            if (edge < 2) rgb = 0x3d2d20;
            else for (int k = 0; k < stones.length; k++) {
                double dx = (x - stones[k][0]) / (stones[k][2] + .5), dy = (y - stones[k][1]) / (stones[k][3] + .5), d = dx * dx + dy * dy;
                if (d > 1.35) continue;
                int tone = new int[]{0x8d8778, 0x7c7769, 0x999384}[k % 3];
                rgb = d > 1 ? 0x453522 : dy < -.45 ? tone + 0x151412 : dy > .5 ? tone - 0x1c1b18 : n < 30 ? tone - 0x0c0c0b : tone;
                break;
            }
            img.setRGB(x, y, 0xff000000 | rgb);
        }
        return img;
    }

    /** İki demir ray ve altında ahşap traversler; iki komşu yönde dönemeç, üç ve dört yönde makas olur. */
    private static BufferedImage makeRail(int links) {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        boolean across = (links & (WALL_LEFT | WALL_RIGHT)) != 0, along = (links & (WALL_UP | WALL_DOWN)) != 0 || !across;
        boolean curve = Integer.bitCount(links) == 2 && across && (links & (WALL_UP | WALL_DOWN)) != 0;
        double cx = (links & WALL_LEFT) != 0 ? -.5 : 31.5, cy = (links & WALL_UP) != 0 ? -.5 : 31.5;
        for (int pass = 0; pass < 2; pass++) for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            if (curve) railPixel(img, pass, x, y, Math.hypot(x - cx, y - cy) - 16, Math.abs(Math.atan2(y - cy, x - cx)) % (Math.PI / 2) / (Math.PI / 2) * 24 + 4);
            else {
                if (along) railPixel(img, pass, x, y, x - 15.5, y);
                if (across) railPixel(img, pass, x, y, y - 15.5, x);
            }
        }
        return img;
    }
    /** off: hattın ortasına uzaklık, at: hat boyunca yer. */
    private static void railPixel(BufferedImage img, int pass, int x, int y, double off, double at) {
        double d = Math.abs(off), tie = at % 8;
        if (pass == 0) {
            if (d < 11.5 && tie >= 2 && tie < 6) img.setRGB(x, y, 0xff000000 | (d > 10.5 || tie >= 5 ? 0x2a1c14 : tie < 3 ? 0x7a5637 : 0x5f422b));
        } else if (d >= 5 && d < 9) img.setRGB(x, y, 0xff000000 | (d < 6 || d >= 8 ? 0x1f232b : off < 0 == d < 7 ? 0x8b94a4 : 0xb9c2d0));
    }
    /** Demir çemberli ahşap vagon; top üst kenarın, bottom tabanın yandan boşluğudur. */
    private static BufferedImage makeWagon(int w, int top, int bottom) {
        BufferedImage img = new BufferedImage(w, 30, BufferedImage.TYPE_INT_ARGB);
        for (int y = 3; y < 23; y++) {
            double inset = top + (bottom - top) * (y - 3) / 19.0;
            for (int x = (int) Math.round(inset); x < w - Math.round(inset); x++) {
                int side = Math.min(x - (int) Math.round(inset), w - 1 - (int) Math.round(inset) - x), n = (x * 73856093 ^ y / 2 * 19349663) * 1274126177 >>> 28;
                boolean band = side < 4 || w > 30 && Math.abs(x - w / 2) < 2, rim = y < 8;
                int rgb = side == 0 || y == 3 || y == 22 || y == 8 ? 0x14161c : rim ? (y == 4 ? 0xaab3c2 : y < 7 ? 0x6b7484 : 0x474e5c)
                        : band ? (side == 1 ? 0x8b94a4 : 0x596170) : (y - 8) % 5 == 4 ? 0x3a261a : n < 4 ? 0x6a472d : n > 12 ? 0x8d6440 : 0x7a5435;
                if (rim && (x + 2) % 8 == 0 && y == 6) rgb = 0xc9d1de;
                img.setRGB(x, y, 0xff000000 | rgb);
            }
        }
        for (int cx : new int[]{w / 4 + 1, w - w / 4 - 2}) for (int y = 19; y < 30; y++) for (int x = cx - 5; x <= cx + 5; x++) {
            double d = w > 30 ? Math.hypot(x - cx, y - 24.5) : Math.max(Math.abs(x - cx) * 2.2, Math.abs(y - 24.5));
            if (d <= 5.2) img.setRGB(x, y, 0xff000000 | (d > 4 ? 0x14161c : d > 2.6 ? 0x808999 : d > 1.2 ? 0x3b424f : 0xaab3c2));
        }
        return img;
    }
    private static void fillTop(boolean[][] top, int x0, int y0, int x1, int y1) {
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) top[y][x] = true;
    }
    /** Bir taş: alttan gölgeli, üstten ışıklı. */
    private static void stoneChunk(BufferedImage img, double cx, double cy, double rx, double ry, int rgb) {
        for (int j = 0; j < img.getHeight(); j++) for (int i = 0; i < img.getWidth(); i++) {
            double dx = (i - cx) / rx, dy = (j - cy) / ry, d = Math.max(Math.abs(dx) * .8 + Math.abs(dy) * .55, Math.max(Math.abs(dx), Math.abs(dy)));
            if (d > 1) continue;
            float light = d > .8 ? .35f : dy < -.25 ? 1.3f : dx > .4 || dy > .4 ? .65f : 1f;
            int r = Math.min(255, (int) ((rgb >> 16 & 255) * light)), g = Math.min(255, (int) ((rgb >> 8 & 255) * light)), b = Math.min(255, (int) ((rgb & 255) * light));
            img.setRGB(i, j, 0xff000000 | r << 16 | g << 8 | b);
        }
    }
    /** Yıkılan yapının taş ve kırık kiriş yığını. */
    private static BufferedImage makeRubble() {
        BufferedImage img = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
        double[][] stones = {{13,25,7,6},{34,24,8,6},{24,20,8,7},{22,30,9,6},{38,33,6,5},{9,35,6,5},{30,37,8,6},{18,39,6,5}};
        int[] tones = {0x59606e, 0x6d7482, 0x4a505d, 0x7d8492};
        for (int k = 0; k < stones.length; k++) {
            stoneChunk(img, stones[k][0], stones[k][1], stones[k][2], stones[k][3], tones[k % 4]);
            if (k != 3) continue;
            Graphics2D g = img.createGraphics();
            g.setStroke(new BasicStroke(5));
            g.setColor(new Color(0x2a1c14));
            g.drawLine(8, 17, 29, 33);
            g.setStroke(new BasicStroke(3));
            g.setColor(new Color(0x7a5232));
            g.drawLine(8, 17, 29, 33);
            g.dispose();
        }
        return img;
    }
    /** Üstten görünen, sağa uçan karga; kare büyüdükçe kanatlar kapanır. */
    private static BufferedImage makeCrow(int beat) {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double open = new double[]{1, .76, .46}[beat], back = new double[]{0, 3, 7}[beat];
        double[][] wing = {{39,0},{42,-9},{40,-19},{34,-29},{31,-28},{31,-25},{27,-26},{27,-22},{23,-22},{24,-18},{20,-17},{23,-10},{24,0}};
        double[][] sheen = {{37,-4},{39,-10},{37,-18},{33,-24},{32,-17},{31,-8}};
        for (int side = -1; side <= 1; side += 2) {
            crowShape(g, wing, side, open, back, 0x232733, true);
            crowShape(g, sheen, side, open, back, side < 0 ? 0x4a536b : 0x363d50, false);
        }
        crowShape(g, new double[][]{{22,-3},{9,-6},{6,-3},{7,0},{6,3},{9,6},{22,3}}, 1, 1, 0, 0x1d212c, true); // kuyruk
        g.setColor(new Color(0x0d0f16));
        g.fill(new java.awt.geom.Ellipse2D.Double(17, 26, 29, 12));
        g.fill(new java.awt.geom.Ellipse2D.Double(39, 26.5, 13, 11));
        g.setColor(new Color(0x2b303e));
        g.fill(new java.awt.geom.Ellipse2D.Double(18.5, 27.5, 26, 9));
        g.fill(new java.awt.geom.Ellipse2D.Double(40.5, 28, 10, 8));
        crowShape(g, new double[][]{{50,-2.5},{58,0},{50,2.5}}, 1, 1, 0, 0x8b8378, true); // gaga
        g.dispose();
        return img;
    }
    /** Noktalar gövde ekseninden uzaklıkla verilir; open kanadı kısaltır, back ucunu geriye çeker. */
    private static void crowShape(Graphics2D g, double[][] at, int side, double open, double back, int rgb, boolean outline) {
        var path = new java.awt.geom.Path2D.Double();
        for (int k = 0; k < at.length; k++) {
            double px = at[k][0] + back * at[k][1] / 29, py = 32 + side * at[k][1] * open;
            if (k == 0) path.moveTo(px, py); else path.lineTo(px, py);
        }
        path.closePath();
        g.setColor(new Color(rgb));
        g.fill(path);
        if (!outline) return;
        g.setColor(new Color(0x0d0f16));
        g.setStroke(new java.awt.BasicStroke(2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        g.draw(path);
    }
    private static BufferedImage makeRock() {
        BufferedImage img = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        stoneChunk(img, 9.5, 9.5, 9, 8, 0x59606e);
        return img;
    }

    private BufferedImage makeRuinSprite(boolean active) {
        BufferedImage img = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // Kaide ve kırık taş platform
        g.setColor(new Color(44, 48, 56, 235));
        g.fillRoundRect(5, 29, 38, 15, 6, 6);
        g.setColor(new Color(92, 98, 110));
        g.fillRoundRect(7, 27, 34, 12, 5, 5);
        // Sol ve sağ kırık sütunlar
        g.setColor(new Color(74, 80, 92));
        g.fillRect(10, 14, 7, 17);
        g.fillRect(31, 18, 7, 13);
        g.setColor(new Color(122, 128, 138));
        g.fillRect(10, 14, 3, 17);
        g.fillRect(31, 18, 3, 13);
        // Orta dikilitaş
        int[] xs = {18, 24, 30, 30, 18};
        int[] ys = {12, 4, 12, 33, 33};
        g.setColor(active ? new Color(102, 110, 124) : new Color(72, 76, 84));
        g.fillPolygon(xs, ys, 5);
        g.setColor(active ? new Color(148, 156, 170) : new Color(96, 100, 108));
        g.drawPolygon(xs, ys, 5);
        // Rün oyması
        g.setColor(active ? new Color(116, 234, 214, 240) : new Color(80, 88, 96, 130));
        g.fillRect(23, 11, 2, 14);
        g.fillRect(20, 16, 8, 2);
        g.fillOval(21, 9, 6, 4);
        if (active) {
            g.setColor(new Color(238, 200, 110, 190));
            g.fillOval(22, 15, 4, 4);
        }
        g.dispose();
        return img;
    }

    private BufferedImage makeLairSprite(boolean hostile) {
        BufferedImage img = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // Dış toprak/kaya tümseği
        g.setColor(hostile ? new Color(68, 42, 38) : new Color(46, 62, 56));
        g.fillOval(3, 13, 42, 30);
        g.setColor(hostile ? new Color(94, 62, 54) : new Color(68, 94, 82));
        g.fillOval(6, 15, 36, 24);
        // Karanlık yuva ağzı
        g.setColor(new Color(18, 14, 16));
        g.fillOval(12, 20, 24, 16);
        // Diş/sivri kaya kenarları
        g.setColor(hostile ? new Color(128, 98, 86) : new Color(110, 134, 120));
        g.fillPolygon(new int[]{10, 14, 18}, new int[]{24, 12, 22}, 3);
        g.fillPolygon(new int[]{30, 34, 38}, new int[]{22, 11, 24}, 3);
        // Göz / spor parıltısı
        g.setColor(hostile ? new Color(255, 86, 68, 235) : new Color(112, 228, 178, 220));
        g.fillOval(18, 26, 4, 3);
        g.fillOval(26, 26, 4, 3);
        if (hostile) {
            g.setColor(new Color(224, 186, 140, 200));
            g.fillRect(15, 35, 7, 2);
            g.fillRect(28, 36, 6, 2);
        }
        g.dispose();
        return img;
    }

    private BufferedImage makeRichVeinSprite() {
        BufferedImage img = new BufferedImage(36, 36, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // Çatlak parıltılı damar halkası
        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(255, 198, 78, 210));
        g.drawOval(4, 4, 28, 28);
        g.setColor(new Color(255, 102, 56, 235));
        g.drawLine(8, 11, 14, 16);
        g.drawLine(28, 10, 22, 15);
        g.drawLine(10, 26, 16, 21);
        g.drawLine(27, 25, 21, 20);
        // Köşe elmas parıltıları
        g.setColor(new Color(255, 234, 142, 245));
        int[] dx = {18, 20, 18, 16};
        int[] dy = {1, 5, 9, 5};
        g.fillPolygon(dx, dy, 4);
        g.fillOval(3, 16, 4, 4);
        g.fillOval(29, 16, 4, 4);
        g.dispose();
        return img;
    }

    private void makeFont(int style, Font font, Font text) {
        Font fallback = text.deriveFont(font.getSize2D());
        String all = style==TITLE ? "YUG LORD" : Fonts.glyphs();
        for(char c:all.toCharArray()){
            Font active = font.canDisplay(c) ? font : fallback;
            pen.setFont(active);
            FontMetrics fm=pen.getFontMetrics();
            int width=Math.max(1,fm.charWidth(c));
            int height=Math.max(1,fm.getHeight());
            TextureRegion r=region(width+4,height);
            pen.drawString(String.valueOf(c),r.getRegionX()+2,r.getRegionY()+fm.getAscent());
            glyphs[style][c]=r;
            advances[style][c]=width;
        }
    }
}

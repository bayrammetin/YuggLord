package com.yugglord.preview;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import com.badlogic.gdx.Gdx;
import com.yugglord.world.TileConstants;
import java.io.IOException;

/** One nearest-neighbour atlas. Rasterize Turkish UI glyphs once at launch. */
final class Art {
    static final int SMALL = 0, BODY = 1, HEADER = 2, TITLE = 3;
    final TextureRegion[] goods = new TextureRegion[TileConstants.MAX_ITEM_TYPES], sites = new TextureRegion[7],
            mines = new TextureRegion[7], stores = new TextureRegion[4], workers = new TextureRegion[4],
            animals = new TextureRegion[4], lords = new TextureRegion[3],
            dirts = new TextureRegion[3], stones = new TextureRegion[3],
            foliage = new TextureRegion[7], stoneInner = new TextureRegion[4];
    final TextureRegion[][] stoneEdges = new TextureRegion[2][16];
    final TextureRegion[] railTiles = new TextureRegion[16], channelTiles = new TextureRegion[16];
    final TextureRegion white, dirt, stone, cave, altar, wagon, glow, smokePuff, spark;
    final TextureRegion[][] glyphs = new TextureRegion[4][9000];
    final int[][] advances = new int[4][9000];
    final Texture texture;
    private BufferedImage sheet = new BufferedImage(2048,2048,BufferedImage.TYPE_INT_ARGB);
    private Graphics2D pen = sheet.createGraphics();
    private int x=1, y=1, row;

    private BufferedImage load(String name) throws IOException {
        try (var stream = Gdx.files.internal("assets/textures/" + name + ".png").read()) {
            return ImageIO.read(stream);
        }
    }

    private TextureRegion region(int w, int h) {
        if (x+w >= sheet.getWidth()) { x=1; y+=row+2; row=0; }
        if (y+h >= sheet.getHeight()) throw new IllegalStateException("Atlas doldu");
        TextureRegion r = new TextureRegion(texture,x,y,w,h);
        row = Math.max(h,row);
        x += w+2;
        return r;
    }

    private TextureRegion add(BufferedImage image, int w, int h) {
        TextureRegion r = region(w,h);
        pen.drawImage(image,r.getRegionX(),r.getRegionY(),w,h,null);
        return r;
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

    Art() throws IOException {
        texture = new Texture(2048,2048,Pixmap.Format.RGBA8888);
        white = region(2,2);
        pen.setColor(Color.WHITE);
        pen.fillRect(1,1,2,2);
        String[] terrainSuffix = {"", "_2", "_3"};
        for(int i=0;i<3;i++){
            dirts[i] = add("dirt_32"+terrainSuffix[i]);
            stones[i] = add("stone_32"+terrainSuffix[i]);
        }
        dirt = dirts[0];
        stone = stones[0];
        BufferedImage foliageStrip = load("ground_foliage");
        for(int i=0;i<7;i++) foliage[i] = add(foliageStrip.getSubimage(i*36,0,36,36),36,36);
        BufferedImage edgeSheet = load("stone_edges");
        for(int v=0;v<2;v++) for(int m=1;m<16;m++)
            stoneEdges[v][m] = add(edgeSheet.getSubimage((m%8)*64,(v*2+m/8)*64,64,64),64,64);
        for(int i=0;i<4;i++) stoneInner[i] = add(edgeSheet.getSubimage(i*64,256,64,64),64,64);
        BufferedImage railSheet = load("rail_tiles");
        BufferedImage chanSheet = load("channel_tiles");
        for(int m=1;m<16;m++){
            railTiles[m] = add(railSheet.getSubimage(m*32,0,32,32),32,32);
            channelTiles[m] = add(chanSheet.getSubimage(m*32,0,32,32),32,32);
        }
        cave = add("cave_transparent");
        altar = add("altar_golden_128");
        wagon = add("wagon");
        String[] names = {"","marble","copper","basalt","mushroom","ingot","block","extract","liquor",
                "slag","coal","tin","iron","bramit","ramtin","salve","fuel","meat"};
        for(int k=1;k<names.length;k++) goods[k]=add(names[k]+"_24");
        BufferedImage ingotImg = load("ingot_24");
        goods[TileConstants.ITEM_BRONZE] = add(tint(ingotImg, 0.85f, 0.56f, 0.28f), 24, 24);
        goods[TileConstants.ITEM_STEEL] = add(tint(ingotImg, 0.72f, 0.82f, 0.94f), 24, 24);
        goods[TileConstants.ITEM_ANCIENT_ALLOY] = add(tint(ingotImg, 0.88f, 0.65f, 1.0f), 24, 24);
        String[] buildings = {"house","temple","smelter","mason","dump","farm","still"};
        for(int i=0;i<sites.length;i++) sites[i] = add(buildings[i]);
        for(int i=1;i<=6;i++) mines[i]=add("mine_lvl"+i);
        for(int i=1;i<=3;i++) stores[i]=add("storage_lvl"+i);
        BufferedImage frames = load("yugg_walk_24x24");
        for(int i=0;i<4;i++){
            workers[i]=add(frames.getSubimage(i*24,0,24,24),24,24);
            animals[i]=add((i<2?"beetle":"lizard")+(i%2));
        }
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
        pen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        makeFont(SMALL,new Font("Segoe UI",Font.BOLD,13));
        makeFont(BODY,new Font("Segoe UI",Font.BOLD,16));
        makeFont(HEADER,new Font("Georgia",Font.BOLD,23));
        makeFont(TITLE,new Font("Georgia",Font.BOLD,56));
        pen.dispose();
        Pixmap pix = new Pixmap(2048,2048,Pixmap.Format.RGBA8888);
        pix.setBlending(Pixmap.Blending.None);
        for(int j=0;j<=y+row;j++) for(int i=0;i<2048;i++){
            int argb=sheet.getRGB(i,j);
            pix.drawPixel(i,j,Integer.rotateLeft(argb,8));
        }
        texture.draw(pix,0,0);
        pix.dispose();
        sheet=null;
        pen=null;
    }

    private void makeFont(int style,Font font) {
        pen.setFont(font);
        FontMetrics fm=pen.getFontMetrics();
        String all="ÇĞİÖŞÜçğıöşüâîû•×→–";
        for(char c=32;c<127;c++) all+=c;
        if (style==TITLE) all="YUG LORD";
        for(char c:all.toCharArray()){
            int width=fm.charWidth(c);
            TextureRegion r=region(width+4,fm.getHeight());
            pen.drawString(String.valueOf(c),r.getRegionX()+2,r.getRegionY()+fm.getAscent());
            glyphs[style][c]=r;
            advances[style][c]=width;
        }
    }
}

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Source for the small, hard-edged item and building sprites. Run with java tools/PixelArt.java. */
class PixelArt {
    static BufferedImage img;
    static Graphics2D g;
    static final int INK=0x171323, TRIM=0xffce74, DARK=0x462938, STONE=0x697286, LIGHT=0xb9c4ce;
    static void begin(int size) {
        img = new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        g=img.createGraphics();
    }
    static void save(String name) throws Exception {
        g.dispose();
        ImageIO.write(img,"png",new File("assets/textures/"+name+".png"));
    }
    static void rect(int c,int x,int y,int w,int h) {
        g.setColor(new Color(c));
        g.fillRect(x,y,w,h);
    }
    static void oval(int c,int x,int y,int w,int h) {
        g.setColor(new Color(c));
        g.fillOval(x,y,w,h);
    }
    static void poly(int c,int... pts) {
        Polygon p=new Polygon();
        for(int i=0;i<pts.length;i+=2)p.addPoint(pts[i],pts[i+1]);
        g.setColor(new Color(c));
        g.fillPolygon(p);
    }
    static int dark(int c){return new Color(c).darker().darker().getRGB();}
    static void gem(int x,int y,int c,int hi) {
        poly(INK,x-7,y+4,x-5,y-4,x+2,y-8,x+6,y-4,x+7,y+4,x,y+7);
        poly(dark(c),x-6,y+3,x-4,y-3,x+2,y-7,x+5,y-3,x+6,y+3,x,y+6);
        poly(c,x-6,y+3,x-4,y-3,x+1,y-2,x+3,y+2,x-1,y+5);
        poly(hi,x-4,y-3,x+2,y-7,x+5,y-3,x+1,y-1);
        rect(0xfff4cc,x+1,y-5,2,1);
    }
    static void mushroom(int x,int y,int c) {
        rect(INK,x-3,y,6,9);
        rect(0xd6b793,x-2,y,4,8);
        oval(INK,x-7,y-6,14,9);
        oval(c,x-6,y-5,12,6);
        rect(0xecd6ff,x-3,y-4,3,2);
        rect(0xfddacb,x+3,y-2,2,1);
    }
    static void building(int t) throws Exception {
        begin(40);
        oval(INK,1,25,38,14);
        for(int r=0;r<3;r++) for(int a=0;a<4;a++){
            int x=4+a*8+(r%2)*2,y=24+r*4;
            rect(INK,x-1,y-1,9,5);
            rect((r+a)%2==0?STONE:0x535062,x,y,7,3);
            rect(LIGHT,x,y,6,1);
        }
        if(t==4) {
            for(int j=0;j<3;j++)gem(10+j*9,24-j%2*6,0x635362,0xff883c);
            for(int x=4;x<37;x+=10) rect(DARK,x,24,4,12);
            rect(0xb5673b,3,28,34,4);
            rect(TRIM,3,28,34,1);
        } else if(t==5) {
            rect(0x32615d,5,24,29,8);
            mushroom(21,13,0x854ae2);
            mushroom(12,20,0x51d0bd);
            mushroom(28,22,0xcf64e7);
            mushroom(19,25,0x7445bb);
        } else if(t==1){
            for(int r=0;r<4;r++){
                rect(INK,7+r*2,27-r*3,26-r*4,4);
                rect(TRIM,8+r*2,27-r*3,24-r*4,2);
            }
            poly(INK,11,12,20,0,29,12,20,24);
            poly(0xd18127,13,12,20,2,27,12,20,22);
            poly(0xffef98,13,12,20,2,20,22);
            gem(20,12,0x2bd4c6,0xb8ffff);
        } else if(t==2){
            rect(INK,21,5,12,25);
            rect(STONE,23,7,8,21);
            for(int y=6;y<25;y+=5)rect(0x382e44,21,y,12,2);
            rect(0xff6322,21,4,12,2);
            rect(TRIM,24,1,2,2);
            oval(INK,4,11,26,25);
            oval(0x995139,6,13,22,21);
            oval(INK,9,17,16,16);
            rect(INK,9,24,16,11);
            poly(0xff5b18,10,32,11,23,14,26,17,18,20,26,22,22,24,32);
            poly(0xffed65,12,32,16,24,18,29,20,26,22,32);
            rect(0xfc7728,10,34,14,2);
        } else {
            int c=t==0?0xb24531:t==3?0x38789d:0x864aba;
            rect(INK,5,14,30,19);
            rect(0x915232,7,16,26,15);
            for(int x=8;x<34;x+=5)rect(0x583340,x,16,2,16);
            rect(INK,13,21,12,14);
            rect(0xffaf43,15,23,8,9);
            rect(DARK,18,22,2,10);
            rect(DARK,15,26,9,2);
            for(int y=0;y<6;y++){
                int x=16-y*3;
                rect(INK,x-2,2+y*3,44-2*x,5);
                rect(c,x,3+y*3,40-2*x,3);
                rect(dark(c),20,3+y*3,20-x,3);
                rect(TRIM,x,3+y*3,3,1);
            }
            if(t==3) {
                for(int i=0;i<3;i++){
                    rect(INK,22+i%2*5,32-i*5,12,6);
                    rect(LIGHT,23+i%2*5,33-i*5,10,3);
                    rect(STONE,23+i%2*5,34-i*5,10,2);
                }
            }
            if(t==6) {
                oval(INK,20,21,17,15);
                oval(0x4ad7ac,22,23,13,10);
                rect(0xdda76c,20,22,17,3);
                rect(0x7afbc5,26,16,3,3);
                rect(0xafffe4,31,11,2,2);
            }
        }
        save(new String[]{"house","temple","smelter","mason","dump","farm","still"}[t]);
    }
    public static void main(String[] args) throws Exception {
        String[] ore={"coal","tin","iron","bramit","ramtin","slag"};
        int[] colors={0x3b3e50,0xbcd8e2,0x99645b,0x9947f6,0x17c7ac,0x5c4751};
        int[] highlights={0x797d96,0xfaffff,0xf6b682,0xf899ff,0xacfff1,0xff762b};
        for(int k=0;k<6;k++){
            begin(24);
            gem(12,8,colors[k],highlights[k]);
            gem(7,15,colors[k],highlights[k]);
            gem(16,16,colors[k],highlights[k]);
            save(ore[k]+"_24");
        }
        for(int k=0;k<7;k++)building(k);
        for(int c:new int[]{0xe57837,0x6e839d}){
            begin(24);
            for(int k=0;k<3;k++){
                int x=2+(k==2?4:k*9), y=12-(k/2)*7;
                rect(INK,x-1,y-1,12,9);
                rect(dark(c),x,y,10,7);
                rect(c,x,y,8,6);
                rect(c==0xe57837?TRIM:LIGHT,x,y,9,2);
            }
            save(c==0xe57837?"ingot_24":"block_24");
        }
        int[] fluids={0x83b8ff,0xc666ff,0x49cf88,0xff9e2d};
        for(int k=0;k<4;k++){
            begin(24);
            rect(INK,8,2,8,11);
            rect(0xd89847,9,3,6,3);
            rect(LIGHT,10,6,4,5);
            oval(INK,3,7,18,16);
            oval(LIGHT,5,8,14,13);
            oval(dark(fluids[k]),6,10,12,10);
            oval(fluids[k],6,10,10,7);
            rect(0xffffff,8,11,2,3);
            save(new String[]{"extract","liquor","salve","fuel"}[k]+"_24");
        }
        begin(24);
        rect(INK,13,13,7,7);
        rect(0xffedc9,14,14,7,7);
        oval(INK,2,2,17,16);
        oval(0xc74942,3,3,15,14);
        oval(0xffb492,4,4,11,9);
        oval(0xd66445,6,5,8,6);
        save("meat_24");
        for(int f=0;f<2;f++){
            begin(24);
            for(int i=0;i<3;i++)rect(INK,5+i*5,5+(f+i)%2,3,15);
            oval(INK,2,5,20,14);
            oval(0x675470,3,6,15,11);
            oval(0xae8bcd,4,7,11,6);
            rect(INK,10,6,2,12);
            rect(TRIM,18,9,2,2);
            save("beetle"+f);
            begin(24);
            for(int i=0;i<2;i++)rect(INK,7+i*7+f,9,3,10);
            poly(INK,0,16,7,7,22,7,24,14,7,16);
            poly(0x4aaf85,1,15,8,8,21,8,23,13,8,14);
            for(int i=0;i<3;i++)rect(TRIM,8+i*3,6+i%2,2,4);
            rect(INK,19,9,2,2);
            save("lizard"+f);
        }
        begin(24);
        for(int i:new int[]{3,14}){
            oval(INK,i,14,7,8);
            oval(LIGHT,i+2,16,3,4);
        }
        rect(INK,1,5,22,12);
        rect(0xa85a37,3,7,18,8);
        rect(TRIM,2,6,20,2);
        rect(STONE,3,11,18,2);
        save("wagon");
    }
}

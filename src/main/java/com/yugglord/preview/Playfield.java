package com.yugglord.preview;

import static com.yugglord.core.Lang.t;
import com.yugglord.core.Lang;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.*;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.ScreenUtils;
import com.yugglord.core.HudLayout;
import com.yugglord.world.*;
import java.util.Arrays;
import static com.yugglord.world.TileConstants.*;
import static com.yugglord.preview.Art.*;

class Playfield extends ApplicationAdapter {
    static final int INK=0x161b23, NAVY=0x222832, RIM=0x7c5f3d, GOLD=0xe8c482,
            TEXT=0xf0e8d8, MUTED=0xa3a9b3, BAR_GOLD=0xd29e62, RITUAL=0xd29ef5;
    /** Anlam taşıyan renkler: iyi, uyarı, bilgi. Renk körlüğü paleti bunları değiştirir. */
    static int MINT, RED, BLUE;
    static{palette(false);}
    /** Renk körlüğünde yeşil-kırmızı yerine mavi-turuncu kullanılır; parlaklıkları da farklıdır. */
    static void palette(boolean colorBlind){
        MINT=colorBlind?0x5eb0ff:0x6fd4a8;
        RED=colorBlind?0xff8a1f:0xe67260;
        BLUE=colorBlind?0xd6dcf2:0x92c0e6;
    }
    Settings settings;
    static final int PLACE_STORAGE = 100, PLACE_GARDEN = 101, PLACE_PATH = 102, PLACE_RAIL = 103, PLACE_CLEAR = 104;
    /** Basılı tutulup çizilen patika, ray veya sökme hattı. */
    static boolean isRoadTool(int placing){return placing>=PLACE_PATH && placing<=PLACE_CLEAR;}
    static byte roadKind(int placing){return placing==PLACE_RAIL?Roads.RAIL:Roads.PATH;}
    /** Bahçe çizilirken farenin bastığı kare. */
    int gardenX, gardenY;
    boolean gardenDrag;
    /** Paneli açık bahçe veya -1; kenarındaki tutamaklardan boyutu değişir. */
    int gardenOpen = -1;
    /** Paneli açık kulenin menzili çizilir; yoksa -1. */
    int towerOpen = -1;
    static final int GRIP_LEFT = 1, GRIP_RIGHT = 2, GRIP_TOP = 4, GRIP_BOTTOM = 8;
    /** Sürüklenen kenarlar; 0 ise sürükleme yok. */
    int gardenGrip;
    private float mouseX, mouseY;
    static final String[] MODES=Lang.list("map.dogal","map.isi","map.lojistik","map.tehlike","map.verim");
    static final int[] TINT={0,0xff7427,0x24def9,0xff3450,0x43e99c};
    static final String[] MOODS=Lang.list("map.sakin","map.panik","map.kavga","map.kriz");
    Art art;
    UiSkin skin;
    SpriteBatch batch;
    int w,h,mx,my,tx,ty,mode;
    float ui=1, cx=32.5f, cy=32, tile=43;
    Game g;
    boolean grid=false,debug=false;
    String inspection="", details="";
    final VfxSystem vfx=new VfxSystem();
    float shakePxX, shakePxY;
    float animTime, workAnimTime;
    final UnitAnimator units=new UnitAnimator();
    private final Matrix4 matrix=new Matrix4();

    private static final int MAX_KNOWN_CHUNKS=128, MAX_DISSOLVES=16;
    private static final float DISSOLVE_DURATION=3.2f, DISSOLVE_MAX_WAIT=14f;
    private final long[] knownChunks=new long[MAX_KNOWN_CHUNKS];
    private int knownChunkCount, lastLoadedChunkCount=-1;
    private final int[] dissolveCx=new int[MAX_DISSOLVES], dissolveCy=new int[MAX_DISSOLVES];
    private final float[] dissolveAge=new float[MAX_DISSOLVES], dissolveWait=new float[MAX_DISSOLVES];
    private int dissolveCount;
    private final byte[] siteActivity=vfx.siteActivity;
    private final byte[] mineActivity=new byte[MineManager.MAX_MINES];

    /** Yerleştirilen yapının kapısının baktığı yön; R ile döner, sonraki yapılarda da korunur. */
    byte placeDir=Plot.SOUTH;
    /** Yapı farenin altında ortalanır; dönen değer kapı karesidir. */
    int placeX(int side){return Plot.doorX(Math.round(mouseX-side*.5f),side,placeDir);}
    int placeY(int side){return Plot.doorY(Math.round(mouseY-side*.5f),side,placeDir);}
    static int placeSide(int placing){return placing==PLACE_STORAGE?Plot.SIDE:Sites.sideOf(placing);}

    private static final byte RK_CAVE_MINE=0, RK_SITE=1, RK_STORAGE=2, RK_ALTAR=3,
            RK_FAUNA=4, RK_MOUNT=5, RK_YUGG=6, RK_RUIN=7, RK_LAIR=8, RK_FENCE=9, RK_MONSTER=10, RK_RUBBLE=11, RK_WAGON=12, RK_TRADER=13;
    private float[] rSortY=new float[512], rSortX=new float[512];
    private byte[] rKind=new byte[512];
    private int[] rA=new int[512], rB=new int[512], rOrder=new int[512], rTmp=new int[512];
    private int rCount;

    private void pushRender(byte kind,float sortY,float sortX,int a,int b){
        if(rCount==rKind.length){
            int n=rKind.length*2;
            rSortY=Arrays.copyOf(rSortY,n);
            rSortX=Arrays.copyOf(rSortX,n);
            rKind=Arrays.copyOf(rKind,n);
            rA=Arrays.copyOf(rA,n);
            rB=Arrays.copyOf(rB,n);
            rOrder=Arrays.copyOf(rOrder,n);
            rTmp=Arrays.copyOf(rTmp,n);
        }
        int idx=rCount++;
        rKind[idx]=kind;
        rSortY[idx]=sortY;
        rSortX[idx]=sortX;
        rA[idx]=a;
        rB[idx]=b;
        rOrder[idx]=idx;
    }

    private boolean renderLess(int a,int b){
        if(rSortY[a]!=rSortY[b])return rSortY[a]<rSortY[b];
        if(rSortX[a]!=rSortX[b])return rSortX[a]<rSortX[b];
        return rKind[a]<rKind[b];
    }

    private void sortRenderQueue(){
        if(rCount>1)mergeSortRender(0,rCount);
    }

    private void mergeSortRender(int lo,int hi){
        if(hi-lo<=16){
            for(int i=lo+1;i<hi;i++){
                int key=rOrder[i];
                int j=i-1;
                while(j>=lo && renderLess(key,rOrder[j])){
                    rOrder[j+1]=rOrder[j];
                    j--;
                }
                rOrder[j+1]=key;
            }
            return;
        }
        int mid=(lo+hi)>>>1;
        mergeSortRender(lo,mid);
        mergeSortRender(mid,hi);
        if(!renderLess(rOrder[mid],rOrder[mid-1]))return;
        int i=lo,j=mid,k=lo;
        while(i<mid && j<hi){
            if(!renderLess(rOrder[j],rOrder[i]))rTmp[k++]=rOrder[i++];
            else rTmp[k++]=rOrder[j++];
        }
        while(i<mid)rTmp[k++]=rOrder[i++];
        while(j<hi)rTmp[k++]=rOrder[j++];
        System.arraycopy(rTmp,lo,rOrder,lo,hi-lo);
    }

    void layout(){
        int width=Gdx.graphics.getWidth(),height=Gdx.graphics.getHeight();
        ui=HudLayout.computeUiScale(width,height,settings==null?1f:settings.textScale/100f);
        w=Math.round(width/ui);
        h=Math.round(height/ui);
        batch.setProjectionMatrix(matrix.setToOrtho2D(0,0,w,h));
        float fx=Gdx.input.getX()/ui;
        float fy=Gdx.input.getY()/ui;
        mx=Math.round(fx);
        my=Math.round(fy);
        mouseX=cx+(fx-w*.5f)/tile;
        mouseY=cy+(fy-h*.5f)/tile;
        tx=(int)Math.floor(mouseX);
        ty=(int)Math.floor(mouseY);
    }

    void sprite(TextureRegion r,float x,float y,float width,float height,int color,float alpha){
        batch.setColor((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f,alpha);
        batch.draw(r,x,h-y-height,width,height);
    }
    void icon(TextureRegion r,float x,float y,float size){sprite(r,x,y,size,size,0xffffff,1);}
    void fill(float x,float y,float width,float height,int color,float alpha){sprite(art.white,x,y,width,height,color,alpha);}
    void box(int x,int y,int width,int height,int color){fill(x,y,width,height,color,1);}
    void frame(int x,int y,int width,int height,int color){
        box(x,y,width,1,color);
        box(x,y+height-1,width,1,color);
        box(x,y,1,height,color);
        box(x+width-1,y,1,height,color);
    }
    int width(String s,int font){
        int line=0;
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(c<art.advances[font].length)line+=art.advances[font][c];
        }
        return line;
    }
    void label(String s,int x,int y,int font,int color){
        labelAlpha(s,x+1,y+1,font,0x080a0e,0.78f);
        labelAlpha(s,x,y,font,color,1f);
    }
    void labelAlpha(String s,int x,int y,int font,int color,float alpha){
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(c>=art.glyphs[font].length)continue;
            TextureRegion r=art.glyphs[font][c];
            if(r==null) continue;
            sprite(r,x-2,y,r.getRegionWidth(),r.getRegionHeight(),color,alpha);
            x+=art.advances[font][c];
        }
    }
    void center(String s,int x,int y,int font,int color){label(s,x-width(s,font)/2,y,font,color);}
    void centerAlpha(String s,int x,int y,int font,int color,float alpha){labelAlpha(s,x-width(s,font)/2,y,font,color,alpha);}
    int centerWrapped(String s,int cx,int y,int maxWidth,int lineHeight,int font,int color){
        if(s==null || s.isEmpty()) return y;
        int curY=y;
        String[] words=s.split(" ");
        StringBuilder line=new StringBuilder();
        for(String word:words){
            if(word.isEmpty()) continue;
            if(line.isEmpty()){
                line.append(word);
            }else if(width(line+" "+word,font)<=maxWidth){
                line.append(' ').append(word);
            }else{
                center(line.toString(),cx,curY,font,color);
                curY+=lineHeight;
                line.setLength(0);
                line.append(word);
            }
        }
        if(!line.isEmpty()){
            center(line.toString(),cx,curY,font,color);
            curY+=lineHeight;
        }
        return curY;
    }
    int labelWrapped(String s,int x,int y,int maxWidth,int lineHeight,int font,int color){
        if(s==null || s.isEmpty()) return y;
        int curY=y;
        String[] words=s.split(" ");
        StringBuilder line=new StringBuilder();
        for(String word:words){
            if(word.isEmpty()) continue;
            if(line.isEmpty()){
                line.append(word);
            }else if(width(line+" "+word,font)<=maxWidth){
                line.append(' ').append(word);
            }else{
                label(line.toString(),x,curY,font,color);
                curY+=lineHeight;
                line.setLength(0);
                line.append(word);
            }
        }
        if(!line.isEmpty()){
            label(line.toString(),x,curY,font,color);
            curY+=lineHeight;
        }
        return curY;
    }
    void tag(String s,int x,int y,int color){
        int half=width(s,SMALL)/2+7;
        if(skin!=null) skin.drawTag(batch,h,x-half,y,half*2,21,0x6b5336);
        else fill(x-half,y,half*2,21,INK,.94f);
        center(s,x,y+2,SMALL,color);
    }

    int sx(float x){return Math.round(w*.5f+(x-cx)*tile+shakePxX);}
    int sy(float y){return Math.round(h*.5f+(y-cy)*tile+shakePxY);}
    void unit(TextureRegion r,float x,float y,float scale){
        int size=Math.max(4,Math.round(tile*scale));
        icon(r,sx(x)-size/2,sy(y)-size/2,size);
    }
    void spot(float x,float y,float radius,int color,float opacity){
        sprite(art.glow,sx(x-radius),sy(y-radius),2*radius*tile,2*radius*tile,color,opacity);
    }
    void haloRing(float x,float y,float radius,int color,float opacity){
        sprite(art.mysticRing,sx(x-radius),sy(y-radius),2*radius*tile,2*radius*tile,color,opacity);
    }
    private static float clamp01(float v){return v<0f?0f:(v>1f?1f:v);}
    private static float fireFlicker(float t,int seed){
        float p=seed*1.73f;
        return 1f+0.09f*(float)Math.sin(t*7.3f+p)+0.06f*(float)Math.sin(t*13.1f+p*2.1f)+0.03f*(float)Math.cos(t*21.7f-p);
    }
    private void unitAnim(TextureRegion r,float x,float y,float scale,float stretchX,float stretchY,float offPxX,float offPxY,int color,float alpha){
        float base=Math.max(4f,tile*scale);
        float dw=base*stretchX, dh=base*stretchY;
        sprite(r,sx(x)-dw*.5f+offPxX,sy(y)+base*.5f-dh+offPxY,dw,dh,color,alpha);
    }
    private static final float YUGG_SCALE=1.08f, ANIMAL_SCALE=.90f;

    /** Yapı görselini left, top köşesindeki side × side karelik tabanına oturtur; batıya bakan yapı aynalanır. */
    void drawBuilding(TextureRegion[] views,float left,float top,float side,int dir,int color,float alpha){
        drawBuilding(views,left,top,side,dir,1f,0f,0f,color,alpha);
    }
    private void drawBuilding(TextureRegion[] views,float left,float top,float side,int dir,float stretch,float offX,float offY,int color,float alpha){
        float k=side*tile/BuildingArt.PLOT,dw=BuildingArt.CELL_W*k,dh=BuildingArt.CELL_H*k*stretch;
        float py=sy(top+side)-BuildingArt.PLOT_Y*k*stretch+offY;
        TextureRegion r=views[BuildingArt.view(dir)%views.length];
        if(dir==Plot.WEST)sprite(r,sx(left+side)+BuildingArt.PLOT_X*k+offX,py,-dw,dh,color,alpha);
        else sprite(r,sx(left)-BuildingArt.PLOT_X*k+offX,py,dw,dh,color,alpha);
    }
    /** Yapı görselindeki bir pikselin haritadaki yeri. */
    static float partX(Sites s,int i,float px){
        float at=(px-BuildingArt.PLOT_X)/BuildingArt.PLOT*s.side[i];
        return s.dir[i]==Plot.WEST?s.left(i)+s.side[i]-at:s.left(i)+at;
    }
    static float partY(Sites s,int i,float py){return s.top(i)+s.side[i]+(py-BuildingArt.PLOT_Y)/BuildingArt.PLOT*s.side[i];}

    /** Çalışan yapının alevleri ve testeresi. Konumlar yapı görselinin pikselleridir. */
    private void drawLivingParts(Sites s,int i,byte act){
        if(tile*s.side[i]<14f)return;
        int kind=s.type[i],view=BuildingArt.view(s.dir[i]);
        float k=s.side[i]*tile/BuildingArt.PLOT;
        if(kind==Sites.FOUNDRY && BuildingArt.HEARTH[view]!=null){
            int[] box=BuildingArt.HEARTH[view];
            int frame=(int)(animTime*(act==2?13f:9f)+i*2.3f)%BuildingArt.HEARTH_FRAMES;
            boolean west=s.dir[i]==Plot.WEST; // drawBuilding ile aynı köşeden ölçülür, görselle üst üste oturur
            float left=west?sx(s.left(i)+s.side[i])+(BuildingArt.PLOT_X-box[0])*k:sx(s.left(i))+(box[0]-BuildingArt.PLOT_X)*k;
            sprite(art.hearth[view][frame],left,sy(s.top(i)+s.side[i])+(box[1]-BuildingArt.PLOT_Y)*k,(west?-1:1)*(box[2]-box[0])*k,(box[3]-box[1])*k,0xffffff,1f);
        }
        float[][] fires=BuildingArt.FIRES[kind][view];
        for(int f=0;f<fires.length;f++){
            int frame=(int)(animTime*(act==2?13f:9f)+i*2.3f+f*1.7f)%BuildingArt.FLAMES;
            float wide=fires[f][2],high=wide*BuildingArt.FLAME_H/BuildingArt.FLAME_W;
            float x=partX(s,i,fires[f][0]),y=partY(s,i,fires[f][1]);
            if(kind!=Sites.FOUNDRY)sprite(art.flames[frame],sx(x)-wide*k*.5f,sy(y)-high*k,wide*k,high*k,0xffffff,1f);
            float flick=fireFlicker(animTime,i*31+f*7),r=wide/BuildingArt.PLOT*s.side[i];
            spot(x,y-r*.6f,r*1.5f,0xff9a32,(act==2?.34f:.24f)*flick);
        }
        if(kind==Sites.CUTTER && view==0){
            int frame=act==2?(int)(workAnimTime*22f+i)%BuildingArt.SAWS:0; // Yalnızca başında işçi varken döner
            float wide=BuildingArt.SAW_W*BuildingArt.SAW_ZOOM*k,high=BuildingArt.SAW_H*BuildingArt.SAW_ZOOM*k;
            sprite(art.saws[frame],sx(partX(s,i,BuildingArt.SAW_X))-wide*.5f,sy(partY(s,i,BuildingArt.SAW_Y))-high,wide,high,0xffffff,1f);
        }
    }

    /** Birim karesini ayak tabanından yerleştirir; sola bakan birim aynalanır. */
    private void stand(TextureRegion r,float x,float footY,float scale,boolean mirror,float stretch,float liftPx,float alpha){
        stand(r,x,footY,scale,mirror,stretch,liftPx,alpha,0xffffff);
    }
    private static final int HIT_COLOR=0xff2a1c;
    private void stand(TextureRegion r,float x,float footY,float scale,boolean mirror,float stretch,float liftPx,float alpha,int color){
        float s=tile*scale, dw=s*(2f-stretch), dh=s*stretch;
        float px=sx(x)-dw*.5f, py=sy(footY)-dh*Art.UNIT_BASELINE/Art.UNIT_CELL-liftPx;
        sprite(r,mirror?px+dw:px,py,mirror?-dw:dw,dh,color,alpha);
    }
    private static int view(byte facing){return facing==UnitAnimator.DOWN?1:(facing==UnitAnimator.UP?2:0);}

    /** Ağılın zemini ile arka ve yan çitleri; ön çit hayvanlardan sonra çizilir. Kapının olduğu yan kenarda bir karelik açıklık kalır. */
    private void drawPen(int x0,int y0,int side,int dir){
        if(tile<14){
            box(sx(x0),sy(y0),Math.round(tile*side),Math.round(tile*side),0x553f2b);
            return;
        }
        for(int j=0;j<side;j+=2)for(int i=0;i<side;i+=2)
            sprite(art.penFloor,sx(x0+i),sy(y0+j),sx(x0+i+2)-sx(x0+i),sy(y0+j+2)-sy(y0+j),0xffffff,1f);
        int doorX=Plot.doorX(x0,side,dir)-x0,doorY=Plot.doorY(y0,side,dir)-y0;
        for(int i=0;i<side;i++)drawFence(dir==Plot.NORTH && i==doorX?art.gate:art.fence,x0+i,y0+.12f,1f);
        for(int j=0;j<side;j++){
            if(dir!=Plot.WEST || j!=doorY)drawFenceSide(x0,y0+j);
            if(dir!=Plot.EAST || j!=doorY)drawFenceSide(x0+side,y0+j);
        }
    }
    private void drawPenFront(int x0,int y0,int side,int dir){
        if(tile<14)return;
        int doorX=Plot.doorX(x0,side,dir)-x0;
        for(int i=0;i<side;i++)drawFence(dir==Plot.SOUTH && i==doorX?art.gate:art.fence,x0+i,y0+side,1f);
    }
    /** Ağılın ortasındaki ahır binası. */
    private void drawBarn(TextureRegion[] views,int x0,int y0,int side,int dir,int color){
        float wide=side*BARN_WIDE;
        drawBuilding(views,x0+(side-wide)*.5f,y0+side*BARN_FOOT-wide,wide,dir,color,1f);
    }
    /** Ahır binasının ağıla göre genişliği ve ön duvarının yeri. */
    private static final float BARN_WIDE=.62f,BARN_FOOT=.84f;
    private void drawFenceSide(int x,int y){
        sprite(art.fenceSide,sx(x)-tile*.08f,sy(y),tile*.16f,sy(y+1)-sy(y),0xffffff,1f);
    }
    /** Kapının önündeki taş eşik: girişin hangi yanda olduğunu gösterir. */
    private void drawDoorstep(int x,int y,int dir){
        if(tile<14)return;
        sprite(art.buildingPad,sx(x+Plot.dx(dir)+.04f),sy(y+Plot.dy(dir)+.04f),tile*.92f,tile*.92f,0xffffff,.9f);
    }
    /** Bahçe çiti alçaktır; öndeki sıranın mantarlarını örtmez. */
    private static final float GARDEN_FENCE=.72f;
    private void drawFence(TextureRegion r,int x,float footY,float height){
        float hi=tile*22f/48f*height;
        sprite(r,sx(x),sy(footY)-hi,sx(x+1)-sx(x),hi,0xffffff,1f);
    }

    /** Eğri boyunca dizilen halat ve kırbaç noktaları; ekran pikseli. */
    private final float[] cordX=new float[64],cordY=new float[64];
    /** Dilimleri cordX/cordY noktalarının arasına sırayla döşer; kıvrımlarda boşluk kalmasın diye uçları biraz bindirir. */
    private void drawCord(TextureRegion[] slices,int points,float thick){
        batch.setColor(1f,1f,1f,1f);
        for(int k=0;k+1<points;k++){
            float dx=cordX[k+1]-cordX[k],dy=cordY[k+1]-cordY[k],len=(float)Math.hypot(dx,dy);
            batch.draw(slices[k%slices.length],cordX[k],h-cordY[k]-thick*.5f,0f,thick*.5f,len+thick*.18f,thick,1f,1f,(float)Math.toDegrees(Math.atan2(-dy,dx)));
        }
    }

    private static final float ROPE_LENGTH=1.75f;
    /** Kervancının elinden hayvanın tasmasına uzanan halat: yakınken sarkar, hayvan geride kalınca gerilir, yürürken dalgalanır. */
    private void drawRope(int m){
        UnitAnimator.Track a=units.mounts,b=units.yuggs;
        int i=g.fauna.leaderOf(m);
        byte look=a.facing[m],lead=b.facing[i];
        boolean moving=b.walking(i);
        // Halatı hayvana yakın eliyle, yürürken adımına uyarak tutar
        float swing=moving?.03f*(float)Math.sin(b.frame(i)*Math.PI*.5):0f;
        float x0=b.x[i]+(lead==UnitAnimator.LEFT?.13f:lead==UnitAnimator.RIGHT?-.13f:a.x[m]<b.x[i]?-.2f:.2f)+swing,y0=b.y[i]+.05f;
        float neckX=a.x[m]+(look==UnitAnimator.LEFT?-.2f:look==UnitAnimator.RIGHT?.2f:0f),neckY=a.y[m]+(look==UnitAnimator.UP?-.02f:.08f);
        float dx=neckX-x0,dy=neckY-y0,span=(float)Math.hypot(dx,dy);
        float slack=(float)Math.sqrt(Math.max(0f,ROPE_LENGTH*ROPE_LENGTH-span*span)),sag=Math.min(.24f,.04f+slack*.16f);
        float wave=moving?.028f*Math.min(1f,span):.008f,nx=span>.01f?-dy/span:0f,ny=span>.01f?dx/span:1f;
        float thick=Math.max(3f,tile*.1f);
        int points=Math.clamp(Math.round(span*tile/(thick*.9f)),4,cordX.length-1)+1;
        for(int k=0;k<points;k++){
            float t=k/(float)(points-1),hang=4f*t*(1f-t),sway=wave*hang*(float)Math.sin(t*9f-animTime*9f+m);
            cordX[k]=sx(0f)+(x0+dx*t+nx*sway)*tile;
            cordY[k]=sy(0f)+(y0+dy*t+ny*sway+sag*hang)*tile;
        }
        float wide=tile*(look==UnitAnimator.UP||look==UnitAnimator.DOWN?.30f:.24f),high=wide*13f/20f;
        sprite(art.collar,cordX[points-1]-wide*.5f,cordY[points-1]-high*.55f,wide,high,0xffffff,1f);
        drawCord(art.rope,points,thick);
    }

    private void drawAnimal(boolean beetle,byte facing,boolean walking,int frame,int seed,float x,float footY){
        drawAnimal(beetle,facing,walking,frame,seed,x,footY,1f);
    }
    private void drawAnimal(boolean beetle,byte facing,boolean walking,int frame,int seed,float x,float footY,float grown){
        TextureRegion[][] set=beetle?art.beetle:art.lizard;
        float breathe=walking?1f:1f+.018f*(float)Math.sin(animTime*2.2f+seed*1.7f);
        float lift=walking && (frame&1)==1?tile*.018f:0f;
        stand(set[view(facing)][walking?frame:0],x,footY,ANIMAL_SCALE*(.5f+.5f*grown),facing==UnitAnimator.LEFT,breathe,lift,1f);
    }

    private static final float BEAST_SCALE=1.75f;
    private void drawBeast(int i){
        UnitAnimator.Track t=units.fauna;
        float x=t.x[i],foot=t.y[i]+.36f,s=tile*BEAST_SCALE;
        boolean left=t.facing[i]==UnitAnimator.LEFT,walking=t.walking(i);
        float breathe=walking?1f:1f+.014f*(float)Math.sin(animTime*1.5f+i*1.7f),dw=s*(2f-breathe),dh=s*breathe;
        TextureRegion r=art.beasts[g.fauna.animalSpecies(i)-Fauna.SPECIES_BULL][view(t.facing[i])][walking?t.frame(i):0];
        float px=sx(x)-dw*.5f,py=sy(foot)-dh*Art.BEAST_BASELINE/Art.BEAST_CELL;
        sprite(r,left?px+dw:px,py,left?-dw:dw,dh,0xffffff,1f);
    }
    private void drawCarcass(int i){
        float x=g.fauna.x[i]+.5f,y=g.fauna.y[i]+.5f;
        if(g.fauna.getCarcassHide(i)>0)unit(art.goods[TileConstants.ITEM_HIDE],x-.18f,y-.08f,.85f);
        if(g.fauna.getCarcassMeat(i)>0)unit(art.goods[TileConstants.ITEM_MEAT],x+.2f,y+.12f,.70f);
    }

    /** Hayvan bir sonraki kareye yürürken de tıklanabilsin: önce göründüğü yere, sonra simülasyondaki karesine bakar. */
    int animalUnderMouse(){
        for(int i=0;i<g.fauna.size;i++)if(g.fauna.respawn[i]==0
                && Math.abs(sx(units.fauna.x[i])-mx)<tile*(g.fauna.isBeast(i)?.75f:.45f) && Math.abs(sy(units.fauna.y[i])-my)<tile*(g.fauna.isBeast(i)?.6f:.45f))return i;
        return g.fauna.at(tx,ty);
    }

    private void drawCarried(byte item,float x,float y){
        if(item!=0)unit(art.goods[item],x,y,.34f);
    }

    /** Asker kareleri silah sığsın diye daha geniştir; gövde Yugg boyundadır. */
    private static final float SOLDIER_SCALE=YUGG_SCALE*Art.SOLDIER_CELL/Art.UNIT_CELL;
    boolean wallDrag;
    int wallX,wallY;
    private static final float[] MONSTER_SCALE={5f,4.7f,4.5f,3.3f},
            /** Çizimin kare içindeki boyu. */
            MONSTER_TALL={.47f,.72f,.86f,.62f};
    /** Canavarların ekrandaki yeri; adımlar arasını yumuşatır. */
    private final float[] monsterX=new float[Siege.LIMIT],monsterY=new float[Siege.LIMIT];
    private final int[] monsterId=new int[Siege.LIMIT];
    /** Vuruşun geçen adımı, kareler arasında akıcı; vurmuyorsa -1. */
    private final float[] monsterStrike=new float[Siege.LIMIT];
    private float monsterClock;
    private void followMonsters(){
        Siege s=g.siege;
        float dt=Math.clamp(animTime-monsterClock,0f,.2f),k=1f-(float)Math.exp(-dt*9f);
        monsterClock=animTime;
        for(int i=0;i<s.size;i++){
            if(monsterId[i]!=s.idOf(i)){
                monsterId[i]=s.idOf(i);
                monsterX[i]=s.xOf(i);
                monsterY[i]=s.yOf(i);
            }
            monsterX[i]+=(s.xOf(i)-monsterX[i])*k;
            monsterY[i]+=(s.yOf(i)-monsterY[i])*k;
            int step=s.strikeOf(i);
            monsterStrike[i]=step<0?-1f:Math.clamp(monsterStrike[i]+dt*20f,step,step+1f);
        }
    }
    private void drawMonster(int i){
        Siege m=g.siege;
        byte k=m.typeOf(i);
        float s=tile*MONSTER_SCALE[k],x=monsterX[i],foot=monsterY[i]+.45f,sink=0f,shake=0f;
        int hit=m.strikeOf(i),row=hit>=0?1:0,frame=hit>=0?Math.min(3,hit*4/(2*Siege.WINDUP)):m.isWalking(i)?(int)(animTime*(k==Siege.GOLEM?2.3f:k==Siege.DENTRA?4.2f:6f)+i*2)&3:0;
        if(m.isFallen(i)){ // Dizlerinin üstüne çöker, sarsıntıya dek titrer
            float gone=1f-m.quakeTicksLeft(i)/(float)Siege.QUAKE_DELAY;
            sink=Math.min(.42f,gone*1.6f);
            shake=(float)Math.sin(animTime*60f)*tile*.05f*gone;
        }
        float breathe=1f+.012f*(float)Math.sin(animTime*1.8f+i);
        if(k==Siege.GOLEM && m.isWalking(i))breathe=1f-.035f*(float)Math.exp(-3.5f*((animTime*2.3f+i*2)%2f)); // Her basışta ağırlığıyla çöker
        float dw=s*(2f-breathe),dh=s*breathe*(1f-sink);
        float px=sx(x)-dw*.5f+shake,py=sy(foot)-dh*Art.MONSTER_BASELINE/Art.MONSTER_CELL;
        boolean left=m.facesLeft(i);
        sprite(art.monsters[k][row][frame],left?px+dw:px,py,left?-dw:dw,dh,m.isFallen(i)?0x9a9aa8:0xffffff,1f);
        float flash=m.flashOf(i);
        if(flash>0f && !m.isFallen(i))sprite(art.monsterFlash[k][row][frame],left?px+dw:px,py,left?-dw:dw,dh,HIT_COLOR,.6f*flash);
        if(k==Siege.DENTRA && monsterStrike[i]>=0f){
            float hx=WHIP_HAND[frame][0]/Art.MONSTER_CELL*dw;
            drawWhip(monsterStrike[i],left?px+dw-hx:px+hx,py+WHIP_HAND[frame][1]/Art.MONSTER_CELL*dh,left?-1f:1f);
        }
    }
    /** Saldırı karelerinde yumruğun kare içindeki yeri. */
    private static final float[][] WHIP_HAND={{32f,95f},{60f,13f},{152f,68f},{80f,105f}};
    /** Kırbacı tutan elin yönü, derece: 0 ileri, 90 yukarı, 180 geri. {adım, yön} */
    private static final float[][] WHIP_SWING={{-4f,218f},{0f,208f},{4f,170f},{6.5f,112f},{8f,38f},{9.5f,2f},{13f,-10f},{18f,-28f}};
    private static final float WHIP_LENGTH=3.4f,WHIP_LAG=3.6f;
    private static float whipAngle(float step){
        if(step<=WHIP_SWING[0][0])return WHIP_SWING[0][1];
        for(int k=1;k<WHIP_SWING.length;k++)if(step<WHIP_SWING[k][0]){
            float t=(step-WHIP_SWING[k-1][0])/(WHIP_SWING[k][0]-WHIP_SWING[k-1][0]);
            return WHIP_SWING[k-1][1]+(WHIP_SWING[k][1]-WHIP_SWING[k-1][1])*t;
        }
        return WHIP_SWING[WHIP_SWING.length-1][1];
    }
    /** Sarmaşık kırbaç: ucu ele göre geç kalır, böylece savruluş dipten uca bir dalga gibi ilerler. */
    private void drawWhip(float step,float x,float y,float side){
        float grow=clamp01((step+1f)/3f)*clamp01((2*Siege.WINDUP+1f-step)/4f);
        int parts=art.whip.length;
        float piece=WHIP_LENGTH*tile*grow/parts;
        for(int k=0;k<=parts;k++){
            cordX[k]=x;
            cordY[k]=y;
            float p=k/(float)parts;
            double angle=Math.toRadians(whipAngle(step-WHIP_LAG*p)+20f*p*(float)Math.sin(p*8f-step*.9f));
            x+=side*piece*(float)Math.cos(angle);
            y-=piece*(float)Math.sin(angle);
        }
        drawCord(art.whip,parts+1,WHIP_LENGTH*tile*.2f*(.4f+.6f*grow));
    }

    /** Havadaki cida ve kayalar: yay çizerek gider. */
    private void drawShots(){
        Siege m=g.siege;
        for(int s=0;s<m.shots;s++){
            float p=m.shotProgress(s),dx=m.shotDirX(s),dy=m.shotDirY(s),len=(float)Math.hypot(dx,dy);
            boolean rock=m.shotKind(s)==Siege.SHOT_ROCK;
            float lift=(rock?.32f:.13f)*len,x=m.shotX(s),y=m.shotY(s)-4f*lift*p*(1f-p);
            if(rock){
                float size=tile*.62f;
                drawShadow(x,m.shotY(s)+.2f,.5f,.25f,.6f);
                batch.setColor(1f,1f,1f,1f);
                batch.draw(art.rock,sx(x)-size*.5f,h-sy(y)-size*.5f,size*.5f,size*.5f,size,size,1f,1f,animTime*300f);
                continue;
            }
            float vy=dy-4f*lift*(1f-2f*p),angle=(float)Math.toDegrees(Math.atan2(-vy,dx)),a=tile*.95f,b=Math.max(4f,a*.15f);
            batch.setColor(1f,1f,1f,1f);
            batch.draw(art.javelin,sx(x)-a*.5f,h-sy(y)-b*.5f,a*.5f,b*.5f,a,b,1f,1f,angle);
        }
    }
    private void drawWall(int x,int y,boolean up,boolean down,boolean left,boolean right,int color,float alpha){
        int x0=sx(x),x1=sx(x+1),y1=sy(y+1);
        float high=(sy(y+1)-sy(y))*40f/32f;
        sprite(art.walls[(up?Art.WALL_UP:0)|(down?Art.WALL_DOWN:0)|(left?Art.WALL_LEFT:0)|(right?Art.WALL_RIGHT:0)],x0,y1-high+tile*.12f,x1-x0,high,color,alpha);
    }
    /** Yapının henüz onarılmamış hasarı. */
    private void damageBar(int x,int y,float middle,float top){
        int damage=g.siege.damageAt(g,x,y);
        if(damage>0){
            int full=Siege.buildingHp(g,x,y);
            healthBar(middle,top,.9f,full-damage,full);
        }
    }
    /** Yapının çatısının üstü; etiketler buraya yazılır. */
    private static float roof(float top,float side){return top-side*.28f;}

    private void selectionRing(float x,float foot){
        float a=tile*.86f,b=tile*.40f;
        sprite(art.mysticRing,sx(x)-a*.5f,sy(foot)-b*.6f,a,b,MINT,1f);
        sprite(art.mysticRing,sx(x)-a*.5f,sy(foot)-b*.6f,a,b,MINT,.7f);
    }
    void healthBar(float x,float y,float wide,int value,int max){
        int bw=Math.max(8,Math.round(wide*tile)),bx=sx(x)-bw/2,by=sy(y);
        box(bx-1,by-1,bw+2,5,0x0b0e14);
        box(bx,by,Math.max(1,bw*Math.max(0,value)/max),3,value*3<max?RED:value*3<max*2?GOLD:MINT);
    }

    /** Tüccar kapının önündeki karenin yanında bekler ki yol kapanmasın. */
    private float traderX(int market){byte d=g.sites.dir[market];return g.sites.frontX(market)+.5f+(d==Plot.SOUTH || d==Plot.NORTH?-1.6f:.6f*Plot.dx(d));}
    private float traderY(int market){byte d=g.sites.dir[market];return g.sites.frontY(market)+.5f+(d==Plot.SOUTH || d==Plot.NORTH?.1f:1.4f);}
    /** Altın pelerinli tüccar ve yük taşıyan kertenkelesi. */
    private void drawTrader(int market){
        float x=traderX(market),y=traderY(market);
        if(tile<16){box(sx(x)-2,sy(y)-2,5,5,GOLD);return;}
        float seen=Math.min(1f,Math.min(g.trade.ticksHere(),g.trade.ticksLeft())/20f);
        stand(art.lizard[0][0],x+.45f,y+.28f,1.05f,false,1f+.012f*(float)Math.sin(animTime*1.9f),0f,seen);
        for(int k=0;k<2;k++)if(g.trade.isOpen(k))unit(art.goods[g.trade.getItem(k)],x+.33f+k*.24f,y-.13f,.36f);
        stand(art.yugg[1][0],x-.45f,y+.30f,YUGG_SCALE,false,1f+.014f*(float)Math.sin(animTime*2.4f),0f,seen,0xffc45a);
        if(tile>=22)tag(t("map.tuccar"),sx(x),sy(y-.75f)-16,GOLD);
    }

    private void drawWagon(int k){
        float x=units.wagons.x[k],y=units.wagons.y[k];
        if(tile<16){box(sx(x)-2,sy(y)-2,5,4,0x8b94a4);return;}
        byte item=g.wagons.getItem(k),dir=g.wagons.getDir(k);
        boolean side=dir==Plot.EAST || dir==Plot.WEST;
        if(item!=0){ // Cevher yığını üst kenarın arkasından taşar
            float full=g.wagons.getCargo(k)/(float)Wagons.capacity(g),lift=.10f+.12f*Math.min(1f,full);
            for(int n=-1;n<=1;n++)unit(art.goods[item],x+n*(side?.24f:.14f),y-lift-(n==0?.06f:0f),.42f);
        }
        float wide=side?1.16f:.81f,high=.87f;
        sprite(art.wagon[side?0:1],sx(x-wide*.5f),sy(y+.36f-high),wide*tile,high*tile,0xffffff,1f);
    }

    private void drawYugg(YuggColonyManager p,int i){
        UnitAnimator.Track t=units.yuggs;
        boolean riding=p.getState(i)==YuggColonyManager.STATE_WAGON_DRIVE;
        float x=t.x[i],y=t.y[i],foot=y+(riding?-.02f:.30f); // Vagoncu vagonun içinde durur
        byte facing=t.facing[i],carried=p.getCarriedItemType(i);
        boolean left=facing==UnitAnimator.LEFT,walking=t.walking(i) && !riding;
        int frame=t.frame(i),view=view(facing);

        boolean soldier=p.getJobRole(i)==JOB_SOLDIER && !g.army.isTraining(i);
        if(soldier && g.army.isSelected(i))selectionRing(x,foot);
        if(p.sleeping[i]){
            float s=tile*YUGG_SCALE,breathe=1f+.03f*(float)Math.sin(animTime*1.7f+i);
            batch.setColor(.86f,.88f,.96f,1f);
            // Sırtüstü uzanır: yan görünüm 90° döner, nefes göğsü kaldırır
            batch.draw(art.yugg[0][1],sx(x)-s*.5f,h-sy(y+.12f)-s*.5f,s*.5f,s*.5f,s,s,breathe,1f,90f);
            return;
        }
        if(units.working[i]){
            stand(art.yuggWork[units.workKind[i]][units.swingFrame(i)],x+units.workShift[i],foot,YUGG_SCALE,t.lookLeft[i],1f,0f,1f);
            return;
        }
        x+=units.workShift[i];
        float bob=walking && (frame&1)==1?.022f:0f;
        float breathe=walking?1f:1f+.014f*(float)Math.sin(animTime*2.4f+i*1.3f);
        if(soldier)bob+=.38f*(float)Math.sin(Math.PI*g.army.flingProgress(i)); // Savrulan asker yay çizerek uçar
        boolean back=facing==UnitAnimator.UP;
        if(back)drawCarried(carried,x+.17f,foot-.50f-bob);
        if(soldier){
            int rank=g.army.kindOf(i)-1,full=Army.maxHp(g,rank+1),hp=g.army.getHp(i);
            if(p.getState(i)==YuggColonyManager.STATE_SOLDIER_FIGHT){
                int foe=g.siege.nearest(x,y,12f);
                view=3;
                frame=Math.min(3,g.army.strikeAge(i)/3);
                if(foe>=0)left=g.siege.xOf(foe)<x;
                breathe=1f;
                bob=0f;
            }else if(!walking)frame=1;
            stand(art.soldiers[rank][view][frame],x,foot,SOLDIER_SCALE,left,breathe,bob*tile,1f);
            float flash=g.army.flashOf(i);
            if(flash>0f)stand(art.soldierFlash[rank][view][frame],x,foot,SOLDIER_SCALE,left,breathe,bob*tile,.65f*flash,HIT_COLOR);
            if(hp<full || g.army.isSelected(i))healthBar(x,foot-.95f,.7f,hp,full);
            return;
        }
        stand(art.yugg[view][walking?frame:1],x,foot,YUGG_SCALE,left,breathe,bob*tile,1f);
        if(!back)drawCarried(carried,x+(view==1?0f:(left?-.19f:.19f)),foot-.25f-bob);
    }

    /** Hayvanın nerede ve ne durumda olduğu. */
    String herdNote(int m){
        Fauna f=g.fauna;
        String place=f.leaderOf(m)>=0?t("map.kervanda"):f.barnOf(m)<0?t("map.ahirsiz"):f.isPenned(m)?t("map.ahirda"):t("map.disarida");
        if(!f.isAdult(m))place+="  •  "+t("map.yavru",Math.round(f.grown(m)*100));
        return f.isHungry(m)?place+"  •  "+t("map.ac"):place;
    }
    private String packNote(int m){
        byte item=g.fauna.getCargoType(m);
        return item==0?"":"  •  "+g.fauna.getCargoAmount(m)+" "+getResourceDisplayName(item);
    }

    private boolean hasKnownChunk(long key){
        for(int i=0;i<knownChunkCount;i++)if(knownChunks[i]==key)return true;
        return false;
    }
    private void recordKnownChunk(long key){
        if(knownChunkCount<MAX_KNOWN_CHUNKS && !hasKnownChunk(key))knownChunks[knownChunkCount++]=key;
    }
    private int dissolveIndex(int cxPos,int cyPos){
        for(int i=0;i<dissolveCount;i++)if(dissolveCx[i]==cxPos && dissolveCy[i]==cyPos)return i;
        return -1;
    }
    private void startChunkDissolve(int cxPos,int cyPos){
        if(dissolveIndex(cxPos,cyPos)>=0)return;
        int idx;
        if(dissolveCount<MAX_DISSOLVES)idx=dissolveCount++;
        else{
            idx=0;
            for(int i=1;i<MAX_DISSOLVES;i++)if(dissolveAge[i]>dissolveAge[idx])idx=i;
        }
        dissolveCx[idx]=cxPos;
        dissolveCy[idx]=cyPos;
        dissolveAge[idx]=0f;
        dissolveWait[idx]=0f;
    }
    void resetAtmosphere(Game game){
        knownChunkCount=0;
        dissolveCount=0;
        workAnimTime=0f;
        units.reset();
        crows.clear();
        if(game==null){lastLoadedChunkCount=0;return;}
        WorldGrid world=game.world;
        for(int y=-8;y<=8;y++)for(int x=-8;x<=8;x++){
            if(world.isChunkUnlocked(x,y))recordKnownChunk(WorldGrid.getChunkKey(x,y));
        }
        if(world.isChunkUnlocked(game.newestX,game.newestY))
            recordKnownChunk(WorldGrid.getChunkKey(game.newestX,game.newestY));
        lastLoadedChunkCount=world.getLoadedChunkCount();
    }
    void updateAtmosphere(Game game,float dt,float worldSpeed,boolean allowDissolve,int left,int top,int endX,int endY){
        if(dt>0f){
            animTime+=dt;
            if(worldSpeed>0f)workAnimTime+=dt*worldSpeed;
        }
        if(game==null)return;
        WorldGrid world=game.world;
        int loaded=world.getLoadedChunkCount();
        if(loaded!=lastLoadedChunkCount){
            if(lastLoadedChunkCount<0){
                resetAtmosphere(game);
            }else{
                boolean matched=false;
                if(world.isChunkUnlocked(game.newestX,game.newestY)){
                    long nk=WorldGrid.getChunkKey(game.newestX,game.newestY);
                    if(!hasKnownChunk(nk)){
                        recordKnownChunk(nk);
                        startChunkDissolve(game.newestX,game.newestY);
                        matched=true;
                    }
                }
                if(!matched || loaded>lastLoadedChunkCount+1){
                    for(int y=-8;y<=8;y++)for(int x=-8;x<=8;x++){
                        if(!world.isChunkUnlocked(x,y))continue;
                        long key=WorldGrid.getChunkKey(x,y);
                        if(!hasKnownChunk(key)){
                            recordKnownChunk(key);
                            startChunkDissolve(x,y);
                        }
                    }
                }
                lastLoadedChunkCount=loaded;
            }
        }
        if(!allowDissolve || dt<=0f)return;
        crows.update(dt,sun.night<.5f && game.siege.size==0,worldX(0),worldY(0),worldX(w),worldY(h));
        for(int i=dissolveCount-1;i>=0;i--){
            int x0=dissolveCx[i]<<6, y0=dissolveCy[i]<<6;
            boolean vis=x0+63>=left && x0<=endX && y0+63>=top && y0<=endY;
            if(dissolveAge[i]==0f && !vis && dissolveWait[i]<DISSOLVE_MAX_WAIT){
                dissolveWait[i]+=dt;
                continue;
            }
            dissolveAge[i]+=dt;
            if(dissolveAge[i]>=DISSOLVE_DURATION){
                int last=--dissolveCount;
                if(i<last){
                    dissolveCx[i]=dissolveCx[last];
                    dissolveCy[i]=dissolveCy[last];
                    dissolveAge[i]=dissolveAge[last];
                    dissolveWait[i]=dissolveWait[last];
                }
            }
        }
    }
    void zoom(float next){
        float old=tile;
        tile=Math.clamp(next,5f,92f);
        cx+=(mx-w*.5f)*(1/old-1/tile);
        cy+=(my-h*.5f)*(1/old-1/tile);
    }
    float worldX(float px){return cx+(px-w*.5f-shakePxX)/tile;}
    float worldY(float py){return cy+(py-h*.5f-shakePxY)/tile;}
    /** Fare altındaki ayakta canavarın numarası; yoksa 0. */
    int monsterUnderMouse(){
        for(int i=0;i<g.siege.size;i++){
            float s=tile*MONSTER_SCALE[g.siege.typeOf(i)];
            if(!g.siege.isFallen(i) && Math.abs(sx(monsterX[i])-mx)<s*.3f && my<sy(monsterY[i])+s*.1f && my>sy(monsterY[i])-s*MONSTER_TALL[g.siege.typeOf(i)])return g.siege.idOf(i);
        }
        return 0;
    }
    int soldierUnderMouse(){
        for(int i=0;i<g.people.getYuggCount();i++)
            if(g.army.isReady(g,i) && Math.abs(sx(units.yuggs.x[i])-mx)<tile*.34f && Math.abs(sy(units.yuggs.y[i])-tile*.08f-my)<tile*.46f)return i;
        return -1;
    }
    void focus(int x,int y){cx=x+.5f;cy=y+.5f;tile=43;}

    /** Şantiye: tabanın çerçevesi ile ilerleme çubuğu. Bina görselini çağıran önceden çizer. */
    private void drawScaffoldFrame(int left,int top,int side,int percent){
        int x0=sx(left),y0=sy(top),wide=Math.max(4,sx(left+side)-x0),high=Math.max(4,sy(top+side)-y0);
        frame(x0,y0,wide,high,GOLD);
        if(tile<16)return;
        box(x0+2,y0+high-7,wide-4,5,INK);
        box(x0+2,y0+high-7,(wide-4)*percent/100,5,MINT);
    }
    private void drawScaffoldTag(float middle,float top,int percent){
        if(tile>18)tag(t("map.santiye",percent),sx(middle),sy(top)-18,GOLD);
    }

    static int terrainHash(int x,int y){
        int h=x*374761393+y*668265263;
        h=(h^(h>>>13))*1274126177;
        return (h^(h>>>16))&0x7fffffff;
    }

    private void drawPad(int left,int top,int side,float alpha){
        if(tile<14)return;
        sprite(art.buildingPad,sx(left-.06f),sy(top-.06f),(side+.12f)*tile,(side+.12f)*tile,0xffffff,alpha);
    }

    private void drawShadow(float cxTile,float cyTile,float wTiles,float hTiles,float alpha){
        if(tile<14)return;
        float sw=wTiles*tile, sh=hTiles*tile;
        sprite(art.contactShadow,sx(cxTile)-sw*.5f,sy(cyTile)-sh*.5f,sw,sh,0xffffff,alpha);
    }

    private void drawFoliage(WorldGrid world,int x,int y,boolean rock){
        if(world.hasFlagAt(x,y,FLAG_HAS_BUILDING) || world.hasFlagAt(x,y,FLAG_CAVE_ENTRANCE) || world.getRoadAt(x,y)!=0
                || (Math.abs(x-32)<=1 && y>=30 && y<=33))return;
        int h=terrainHash(x*3+17,y*5-11);
        int roll=h&255;
        int kind=-1;
        if(rock){
            if(roll<31){
                int[] pool={3,4,5,5,2};
                kind=pool[(h>>>8)%pool.length];
            }
        }else{
            boolean nearRock=world.getTerrainAt(x,y-1)==TERRAIN_STONE || world.getTerrainAt(x,y+1)==TERRAIN_STONE
                    || world.getTerrainAt(x-1,y)==TERRAIN_STONE || world.getTerrainAt(x+1,y)==TERRAIN_STONE;
            if(nearRock && roll<86){
                int[] pool={2,3,4,5,6};
                kind=pool[(h>>>8)%pool.length];
            }else if(!nearRock && roll<46){
                int[] pool={0,1,2,0,3,5};
                kind=pool[(h>>>8)%pool.length];
            }
        }
        if(kind<0)return;
        float jx=((h>>>11&15)-7.5f)*.021f;
        float jy=((h>>>15&15)-7.5f)*.021f;
        float scale=(kind<=2?.72f:.50f)+((h>>>19&7)*.016f); // ot, salındığı görülecek kadar iri
        int size=Math.max(4,Math.round(tile*scale));
        float left=sx(x+.5f+jx)-size/2f,head=sy(y+.5f+jy)-size/2f;
        if(kind<=2)sway(art.foliage[kind],left,head,size,wind(x+jx,y+jy,h)*size); // 0-2 kuru ot, kalanı yosun ve taş
        else sprite(art.foliage[kind],left,head,size,size,0xffffff,.93f);
    }
    /** Otun tepesinin yana kayması (boyunun oranı). Esinti haritadan soldan sağa dalga gibi geçer; arada ot neredeyse durur. */
    private float wind(float x,float y,int hash){
        float gust=Math.max(0f,(float)Math.sin(animTime*1.1f-x*.26f-y*.11f));
        gust*=gust;
        return .05f*(float)Math.sin(animTime*1.7f+(hash&63))+gust*(.40f+.09f*(float)Math.sin(animTime*6.5f+(hash&63)));
    }
    /** Görselin tabanı yerinde kalır, tepesi push piksel kayar. */
    private void sway(TextureRegion r,float left,float top,float size,float push){
        float color=Color.toFloatBits(1f,1f,1f,.93f);
        corner(0,left,top+size,r.getU(),r.getV2());
        corner(1,left+push,top,r.getU(),r.getV());
        corner(2,left+size+push,top,r.getU2(),r.getV());
        corner(3,left+size,top+size,r.getU2(),r.getV2());
        for(int k=0;k<4;k++)quad[k*5+2]=color;
        batch.draw(r.getTexture(),quad,0,20);
    }

    /** Geçen kargalar veya yerdeki gölgeleri. */
    Crows crows=new Crows(System.nanoTime());
    private void drawCrows(boolean shadow){
        if(tile<16)return;
        float size=Crows.SPAN*tile,turn=-(float)Math.toDegrees(crows.heading);
        if(shadow)batch.setColor(0f,0f,0f,1f);
        else batch.setColor(1f,1f,1f,1f);
        for(int i=0;i<crows.count;i++){
            float x=crows.x[i],y=crows.y[i];
            if(shadow){x+=Crows.HEIGHT*sun.reach;y+=Crows.HEIGHT*(1f+SUN_FALL);}
            float px=w*.5f+(x-cx)*tile+shakePxX,py=h-(h*.5f+(y-cy)*tile+shakePxY);
            batch.draw(art.crow[crows.frame(i)],px-size*.5f,py-size*.5f,size*.5f,size*.5f,size,size,1f,1f,turn);
        }
    }

    private int gardenEndX(){return gardenX+Math.clamp(tx-gardenX,1-Gardens.MAX_SIDE,Gardens.MAX_SIDE-1);}
    private int gardenEndY(){return gardenY+Math.clamp(ty-gardenY,1-Gardens.MAX_SIDE,Gardens.MAX_SIDE-1);}
    int gardenLeft(){return Math.min(gardenX,gardenEndX());}
    int gardenTop(){return Math.min(gardenY,gardenEndY());}
    int gardenWide(){return Math.abs(gardenEndX()-gardenX)+1;}
    int gardenHigh(){return Math.abs(gardenEndY()-gardenY)+1;}

    /** Farenin altındaki bahçe kenarı; köşede iki kenar birden, uzaktaysa 0. */
    int gripAt(int i){
        Gardens f=g.gardens;
        if(i<0 || i>=f.size)return 0;
        float reach=Math.max(.3f,9f/tile),l=mouseX-f.x[i],r=mouseX-f.x[i]-f.w[i],t=mouseY-f.y[i],b=mouseY-f.y[i]-f.h[i];
        if(l<-reach || r>reach || t<-reach || b>reach)return 0;
        return (Math.abs(l)<=reach?GRIP_LEFT:Math.abs(r)<=reach?GRIP_RIGHT:0)|(Math.abs(t)<=reach?GRIP_TOP:Math.abs(b)<=reach?GRIP_BOTTOM:0);
    }
    /** Sürüklenen bahçenin yeni alanı: sol, üst, en, boy. Karşı kenar yerinde kalır. */
    int[] gripArea(){
        Gardens f=g.gardens;
        int i=gardenOpen,x0=f.x[i],y0=f.y[i],x1=x0+f.w[i],y1=y0+f.h[i],ex=Math.round(mouseX),ey=Math.round(mouseY);
        if((gardenGrip&GRIP_LEFT)!=0)x0=Math.clamp(ex,x1-Gardens.MAX_SIDE,x1-Gardens.MIN_SIDE);
        if((gardenGrip&GRIP_RIGHT)!=0)x1=Math.clamp(ex,x0+Gardens.MIN_SIDE,x0+Gardens.MAX_SIDE);
        if((gardenGrip&GRIP_TOP)!=0)y0=Math.clamp(ey,y1-Gardens.MAX_SIDE,y1-Gardens.MIN_SIDE);
        if((gardenGrip&GRIP_BOTTOM)!=0)y1=Math.clamp(ey,y0+Gardens.MIN_SIDE,y0+Gardens.MAX_SIDE);
        return new int[]{x0,y0,x1-x0,y1-y0};
    }
    private void drawGrips(){
        Gardens f=g.gardens;
        if(gardenOpen<0 || gardenOpen>=f.size)return;
        int gx=f.x[gardenOpen],gy=f.y[gardenOpen],gw=f.w[gardenOpen],gh=f.h[gardenOpen],hot=gardenGrip!=0?gardenGrip:mx>0?gripAt(gardenOpen):0;
        if(gardenGrip!=0){
            int[] a=gripArea();
            gx=a[0];gy=a[1];gw=a[2];gh=a[3];
        }
        int x0=sx(gx),y0=sy(gy),bw=sx(gx+gw)-x0,bh=sy(gy+gh)-y0;
        int color=gardenGrip==0 || g.gardens.canResize(g,gardenOpen,gx,gy,gw,gh)?MINT:RED;
        if(gardenGrip!=0){
            fill(x0,y0,bw,bh,color,.22f);
            tag(gw+" × "+gh,x0+bw/2,y0+bh/2-10,color);
        }
        frame(x0,y0,bw,bh,color);
        for(int v=0;v<3;v++)for(int u=0;u<3;u++){
            if(u==1 && v==1)continue;
            int grip=(u==0?GRIP_LEFT:u==2?GRIP_RIGHT:0)|(v==0?GRIP_TOP:v==2?GRIP_BOTTOM:0),half=grip==hot?6:4;
            int px=x0+bw*u/2,py=y0+bh*v/2;
            box(px-half-1,py-half-1,2*half+3,2*half+3,INK);
            box(px-half,py-half,2*half+1,2*half+1,grip==hot?GOLD:color);
        }
    }

    /** Yataklar ve üstlerindeki mantarlar; Yugg'lar üstünden yürüdüğü için zemin katmanındadır. */
    private void renderGardens(int left,int top,int endX,int endY){
        Gardens f=g.gardens;
        for(int i=0;i<f.size;i++){
            int gx=f.x[i],gy=f.y[i],gw=f.w[i],gh=f.h[i];
            if(gx>endX || gy>endY || gx+gw<left || gy+gh<top)continue;
            int x0=sx(gx),y0=sy(gy),x1=sx(gx+gw),y1=sy(gy+gh);
            for(int p=0;p<Gardens.PLOTS;p++){
                if(!f.inside(i,p))continue;
                int x=f.plotX(i,p),y=f.plotY(i,p),px=sx(x),py=sy(y);
                byte s=f.state(i,p);
                if(s==Gardens.ROCK)continue;
                if(tile<14)box(px,py,sx(x+1)-px,sy(y+1)-py,s==Gardens.RIPE?0x5d7a4a:0x3d2c20);
                else sprite(art.soil[f.rich(i,p)?1:0],px,py,sx(x+1)-px,sy(y+1)-py,0xffffff,1f);
                if(x==tx && y==ty)inspection=t("map.bahce",getResourceDisplayName(s==Gardens.EMPTY?f.crop[i]:f.planted(i,p)),
                        s==Gardens.EMPTY?t("map.ekilecek"):s==Gardens.RIPE?t("map.olgun"):t("hud.text",Math.round(f.ripeness(i,p)*100f)));
            }
            if(tile<14)for(int k=0;k<2;k++)frame(x0-k,y0-k,x1-x0+2*k,y1-y0+2*k,k==0?0x7a5a36:INK);
            else {
                for(int k=0;k<gw;k++)drawFence(art.fence,gx+k,gy+.1f,GARDEN_FENCE);
                for(int k=0;k<gh;k++){drawFenceSide(gx,gy+k);drawFenceSide(gx+gw,gy+k);}
            }
        }
    }
    /** Mantarlar komşu yatağın toprağının altında kalmasın diye bütün topraklardan sonra çizilir. */
    private void renderCrops(int left,int top,int endX,int endY){
        if(tile<14)return;
        Gardens f=g.gardens;
        for(int i=0;i<f.size;i++)for(int p=0;p<Gardens.PLOTS;p++){
            if(!f.inside(i,p))continue;
            byte s=f.state(i,p);
            int x=f.plotX(i,p),y=f.plotY(i,p);
            if(s!=Gardens.GROWING && s!=Gardens.RIPE || x<left || x>endX || y<top || y>endY)continue;
            int row=0;
            while(Gardens.CROPS[row]!=f.planted(i,p))row++;
            float r=f.ripeness(i,p);
            boolean ripe=s==Gardens.RIPE;
            if(ripe && row==2 && mode==0)spot(x+.5f,y+.45f,.8f,0x59d4dc,.20f+.06f*(float)Math.sin(animTime*1.8f+x+y*2));
            float sway=.8f*(float)Math.sin(animTime*1.3f+x*.9f+y*1.7f);
            unitAnim(art.crops[row][ripe?2:r<.45f?0:1],x+.5f,y+.40f,1f,1f,1f,ripe?sway:0f,0f,0xffffff,1f);
        }
    }

    /** Kurulu ve sırada bekleyen patikalar, üstlerinde raylar. */
    private void renderRoads(int left,int top,int endX,int endY){
        WorldGrid world=g.world;
        if(g.roads.pathCount()+g.roads.railCount()+g.roads.waitingCount()==0)return;
        for(byte kind=Roads.PATH;kind<=Roads.RAIL;kind++)for(int y=top;y<=endY;y++)for(int x=left;x<=endX;x++){
            int road=world.getRoadAt(x,y);
            if((road&kind)!=0)drawRoad(kind,x,y,roadLinks(kind,x,y),0xffffff,1f);
            else if((road&kind<<2)!=0)drawRoad(kind,x,y,roadLinks(kind,x,y),0x9db4ff,.45f);
        }
        int road=world.getRoadAt(tx,ty);
        if(road==0)return;
        boolean rail=(road&(Roads.RAIL|Roads.RAIL<<2))!=0;
        inspection=t(rail?"map.ray":"map.patika");
        details=(road&3)==0?t("map.dosenecek"):rail?"":t("map.patikaHizi",Math.round((Roads.PATH_SPEED-1f)*100f));
    }
    /** Aynı türden komşular; kurulmamış kareler de sayılır ki hat döşenirken biçim değiştirmesin. */
    private int roadLinks(byte kind,int x,int y){
        int any=kind|kind<<2;
        WorldGrid world=g.world;
        return ((world.getRoadAt(x,y-1)&any)!=0?Art.WALL_UP:0)|((world.getRoadAt(x,y+1)&any)!=0?Art.WALL_DOWN:0)
                |((world.getRoadAt(x-1,y)&any)!=0?Art.WALL_LEFT:0)|((world.getRoadAt(x+1,y)&any)!=0?Art.WALL_RIGHT:0);
    }
    private void drawRoad(byte kind,int x,int y,int links,int color,float alpha){
        int px=sx(x),py=sy(y),tw=sx(x+1)-px,th=sy(y+1)-py;
        if(tile>=14)sprite((kind==Roads.RAIL?art.rails:art.paths)[links],px,py,tw,th,color,alpha);
        else fill(px,py,tw,th,kind==Roads.RAIL?0x8b94a4:0x8a7454,alpha);
    }

    /** Çizilen hattın önizlemesi: uygun kare yeşil, engelli kare kırmızı, sökülecek kare turuncu. */
    private void drawRoadTool(int placing){
        int[] line=wallDrag?Roads.line(wallX,wallY,tx,ty):new int[]{tx,ty};
        boolean clear=placing==PLACE_CLEAR;
        byte kind=roadKind(placing);
        byte[] plan=clear?null:g.roads.plan(g,kind,line);
        int count=0;
        for(int k=0;k<line.length/2;k++){
            int x=line[2*k],y=line[2*k+1];
            boolean ok=clear?g.world.getRoadAt(x,y)!=0:plan[k]!=Roads.BLOCKED;
            if(clear?ok:plan[k]==Roads.FREE)count++;
            if(!clear && plan[k]==Roads.FREE){
                int links=0;
                for(int j=k-1;j<=k+1;j+=2)if(j>=0 && j<line.length/2)
                    links|=line[2*j]<x?Art.WALL_LEFT:line[2*j]>x?Art.WALL_RIGHT:line[2*j+1]<y?Art.WALL_UP:Art.WALL_DOWN;
                drawRoad(kind,x,y,links|roadLinks(kind,x,y),0xffffff,.6f);
            }
            frame(sx(x),sy(y),sx(x+1)-sx(x),sy(y+1)-sy(y),clear?(ok?GOLD:MUTED):ok?MINT:RED);
        }
        if(!wallDrag)return;
        String text=t("map.kareSayisi",count);
        if(!clear)for(int k=0,cost[]=Roads.cost(kind);k<cost.length;k+=2)text+=(k==0?": ":" + ")+count*cost[k+1]+" "+getResourceDisplayName((byte)cost[k]);
        tag(text,mx,my-34,GOLD);
    }

    /** Güneş gölgeleri ve ışık haritası ayrı görüntülere çizilir, sonra sahneye bir kez bindirilir. */
    final Daylight sun=new Daylight();
    private FrameBuffer shadeLayer,lightLayer;
    private final float[] quad=new float[20];
    private static final float SUN_FALL=.34f;

    private FrameBuffer layer(FrameBuffer old,int wide,int high){
        if(old!=null && old.getWidth()==wide && old.getHeight()==high)return old;
        if(old!=null)old.dispose();
        FrameBuffer made=new FrameBuffer(Pixmap.Format.RGBA8888,wide,high,false);
        made.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
        return made;
    }
    private void openLayer(FrameBuffer target,float r,float g,float b,float a){
        batch.end();
        target.begin();
        ScreenUtils.clear(r,g,b,a);
        batch.begin();
    }
    private void closeLayer(FrameBuffer target){
        batch.end();
        target.end();
        batch.begin();
    }
    void disposeLight(){
        if(shadeLayer!=null)shadeLayer.dispose();
        if(lightLayer!=null)lightLayer.dispose();
    }

    private void corner(int k,float x,float y,float u,float v){
        quad[k*5]=x;
        quad[k*5+1]=h-y;
        quad[k*5+2]=Color.BLACK.toFloatBits();
        quad[k*5+3]=u;
        quad[k*5+4]=v;
    }
    /** Köşeleri sırayla verilen düz siyah dörtgen. */
    private void shade(float x0,float y0,float x1,float y1,float x2,float y2,float x3,float y3){
        TextureRegion r=art.white;
        float u=(r.getU()+r.getU2())*.5f,v=(r.getV()+r.getV2())*.5f;
        corner(0,x0,y0,u,v);corner(1,x1,y1,u,v);corner(2,x2,y2,u,v);corner(3,x3,y3,u,v);
        batch.draw(r.getTexture(),quad,0,20);
    }
    /** Tabanı left, top, right, bottom olan ve tall kare yükselen kutunun yere düşen gölgesi. */
    private void castBox(float left,float top,float right,float bottom,float tall){
        float l=sx(left),t=sy(top),r=sx(right),b=sy(bottom),dx=tall*sun.reach*tile,dy=tall*SUN_FALL*tile;
        float inX=(r-l)*.10f,inY=(b-t)*.22f,l2=l+dx+inX,r2=r+dx-inX,t2=t+dy+inY,b2=b+dy-inY*.5f; // çatı duvardan dardır
        shade(l,t,r,t,r,b,l,b);
        shade(r,t,r2,t2,r2,b2,r,b);
        shade(l,b,r,b,r2,b2,l2,b2);
        shade(l2,t2,r2,t2,r2,b2,l2,b2);
    }
    /** Görselin siluetini ayak çizgisinden başlayarak yere yatırır. Ölçüler kare cinsindendir; foot, ayak tabanının görseldeki oranıdır. */
    private void castSprite(TextureRegion r,float x,float y,float wide,float high,float foot,boolean mirror){
        float px=sx(x),py=sy(y),half=wide*tile*.5f,up=high*foot*tile,low=-high*(1f-foot)*tile;
        float u0=mirror?r.getU2():r.getU(),u1=mirror?r.getU():r.getU2();
        corner(0,px-half+low*sun.reach,py+low*SUN_FALL,u0,r.getV2());
        corner(1,px-half+up*sun.reach,py+up*SUN_FALL,u0,r.getV());
        corner(2,px+half+up*sun.reach,py+up*SUN_FALL,u1,r.getV());
        corner(3,px+half+low*sun.reach,py+low*SUN_FALL,u1,r.getV2());
        batch.draw(r.getTexture(),quad,0,20);
    }

    /** Görünür her şeyin güneş gölgesi. Üst üste binen gölgeler koyulaşmasın diye önce ayrı katmanda birleşir. */
    private void renderSunShadows(int left,int top,int endX,int endY){
        shadeLayer=layer(shadeLayer,Math.max(1,w/2),Math.max(1,h/2));
        openLayer(shadeLayer,0f,0f,0f,0f);
        Sites sites=g.sites;
        boolean small=tile>=16;
        if(small)for(int y=top;y<=endY;y++)for(int x=left;x<=endX;x++){
            byte k=g.world.getSurfaceResourceTypeAt(x,y);
            if(k!=0 && g.world.getTerrainAt(x,y)!=0)castSprite(art.goods[k],x+.5f,y+.74f,.7f,.5f,.95f,false);
        }
        for(int k=0;k<rCount;k++){
            int i=rA[k];
            switch(rKind[k]){
                case RK_CAVE_MINE -> {
                    int m=g.mines.getMineSlotAt(i,rB[k]);
                    if(m>=0)castBox(i-.9f,rB[k]-1.2f,i+2.9f,rB[k]+.95f,g.mines.isMineBuilt(m)?2.3f:.6f);
                }
                case RK_SITE -> {
                    float s=sites.side[i],l=sites.left(i),t=sites.top(i);
                    if(sites.type[i]==Sites.WALL){if(sites.built[i])castBox(l,t+.15f,l+1,t+1,.55f);}
                    else if(sites.type[i]==Sites.BARN)castBox(l+s*(1-BARN_WIDE)*.5f+.1f,t+s*(BARN_FOOT-.36f),l+s*(1+BARN_WIDE)*.5f-.1f,t+s*BARN_FOOT-.05f,sites.built[i]?s*.36f:.6f);
                    else if(sites.type[i]==Sites.TOWER)castBox(l+s*.10f,t+s*.62f,l+s*.90f,t+s*.98f,sites.built[i]?s*.85f:.6f); // gövdesi tabandan dardır
                    else castBox(l+s*.03f,t+s*.38f,l+s*.97f,t+s*.98f,sites.built[i]?s*.60f:.6f);
                }
                case RK_STORAGE -> {
                    float s=g.store.getSide(i),l=g.store.getLeft(i),t=g.store.getTop(i);
                    castBox(l+s*.03f,t+s*.38f,l+s*.97f,t+s*.98f,g.store.isStorageBuilt(i)?s*.58f:.6f);
                }
                case RK_ALTAR -> castBox(31.1f,31.6f,33.9f,32.75f,1.9f);
                case RK_FAUNA -> {
                    if(!small || rB[k]==1)break;
                    UnitAnimator.Track t=units.fauna;
                    int frame=t.walking(i)?t.frame(i):0,view=view(t.facing[i]);
                    boolean mirror=t.facing[i]==UnitAnimator.LEFT;
                    if(g.fauna.isBeast(i))castSprite(art.beasts[g.fauna.animalSpecies(i)-Fauna.SPECIES_BULL][view][frame],t.x[i],t.y[i]+.36f,BEAST_SCALE,BEAST_SCALE,Art.BEAST_BASELINE/(float)Art.BEAST_CELL,mirror);
                    else castSprite((g.fauna.animalSpecies(i)==Fauna.SPECIES_BEETLE?art.beetle:art.lizard)[view][frame],t.x[i],t.y[i]+.28f,ANIMAL_SCALE,ANIMAL_SCALE,Art.UNIT_BASELINE/(float)Art.UNIT_CELL,mirror);
                }
                case RK_MOUNT -> {
                    if(!small)break;
                    UnitAnimator.Track t=units.mounts;
                    float s=ANIMAL_SCALE*(.5f+.5f*g.fauna.grown(i));
                    castSprite((g.fauna.isPackAnimal(i)?art.lizard:art.beetle)[view(t.facing[i])][t.walking(i)?t.frame(i):0],t.x[i],t.y[i]+.28f,s,s,Art.UNIT_BASELINE/(float)Art.UNIT_CELL,t.facing[i]==UnitAnimator.LEFT);
                }
                case RK_YUGG -> {
                    if(!small || g.people.sleeping[i])break;
                    UnitAnimator.Track t=units.yuggs;
                    TextureRegion r=units.working[i]?art.yuggWork[units.workKind[i]][units.swingFrame(i)]:art.yugg[view(t.facing[i])][t.walking(i)?t.frame(i):1];
                    castSprite(r,t.x[i]+units.workShift[i],t.y[i]+.30f,YUGG_SCALE,YUGG_SCALE,Art.UNIT_BASELINE/(float)Art.UNIT_CELL,units.working[i]?t.lookLeft[i]:t.facing[i]==UnitAnimator.LEFT);
                }
                case RK_TRADER -> {
                    if(!small)break;
                    castSprite(art.lizard[0][0],traderX(i)+.45f,traderY(i)+.28f,1.05f,1.05f,Art.UNIT_BASELINE/(float)Art.UNIT_CELL,false);
                    castSprite(art.yugg[1][0],traderX(i)-.45f,traderY(i)+.30f,YUGG_SCALE,YUGG_SCALE,Art.UNIT_BASELINE/(float)Art.UNIT_CELL,false);
                }
                case RK_WAGON -> {if(small)castBox(units.wagons.x[i]-.45f,units.wagons.y[i],units.wagons.x[i]+.45f,units.wagons.y[i]+.32f,.45f);}
                case RK_MONSTER -> {
                    if(!small)break;
                    byte type=g.siege.typeOf(i);
                    float s=MONSTER_SCALE[type];
                    int hit=g.siege.strikeOf(i);
                    castSprite(art.monsters[type][hit>=0?1:0][hit>=0?Math.min(3,hit*4/(2*Siege.WINDUP)):0],monsterX[i],monsterY[i]+.45f,s,g.siege.isFallen(i)?s*.6f:s,Art.MONSTER_BASELINE/(float)Art.MONSTER_CELL,g.siege.facesLeft(i));
                }
            }
        }
        drawCrows(true);
        closeLayer(shadeLayer);
        batch.setColor(1f,1f,1f,sun.shadow);
        batch.draw(shadeLayer.getColorBufferTexture(),0,0,w,h,0f,0f,1f,1f);
    }

    /** Işık haritasına lamba ekler; gündüz silik, gece belirgindir. */
    private void lamp(float x,float y,float radius,int color,float strength){
        spot(x,y,radius,color,strength*(.18f+.82f*sun.night));
    }
    /** Havanın rengi, bulut gölgeleri ve lambalar tek haritada toplanır; sahne bu haritayla çarpılır (.5 değiştirmez). */
    private void renderLight(){
        lightLayer=layer(lightLayer,Math.max(1,w/3),Math.max(1,h/3));
        openLayer(lightLayer,sun.red,sun.green,sun.blue,1f);
        float drift=animTime*.35f,step=17f;
        int x0=(int)Math.floor((worldX(0)-drift)/step)-1,x1=(int)Math.ceil((worldX(w)-drift)/step)+1;
        int y0=(int)Math.floor(worldY(0)/step)-1,y1=(int)Math.ceil(worldY(h)/step)+1;
        for(int j=y0;j<=y1;j++)for(int i=x0;i<=x1;i++){
            int hash=terrainHash(i*7+3,j*11+5);
            if((hash&3)==0)continue;
            float size=(11f+(hash>>>4&7))*tile,x=i*step+drift+(hash>>>8&7),y=j*step+(hash>>>12&7);
            sprite(art.darkCloud,sx(x),sy(y),size,size*.7f,0x10142a,.20f*(1f-sun.night));
        }
        batch.setBlendFunction(GL20.GL_SRC_ALPHA,GL20.GL_ONE);
        for(int k=0;k<rCount;k++){
            int i=rA[k];
            switch(rKind[k]){
                case RK_CAVE_MINE -> {
                    int m=g.mines.getMineSlotAt(i,rB[k]);
                    if(m>=0 && g.mines.isMineBuilt(m))lamp(i+1f,rB[k]+.2f,3.6f*fireFlicker(animTime,m*17+3),0xff9a48,.62f);
                }
                case RK_SITE -> {
                    Sites s=g.sites;
                    if(!s.built[i] || s.type[i]==Sites.WALL)break;
                    float side=s.side[i],x=s.centerX(i),y=s.top(i)+side*.72f,flick=fireFlicker(animTime,i*31+7);
                    boolean busy=siteActivity[i]>0;
                    switch(s.type[i]){
                        case Sites.FOUNDRY -> {if(busy)lamp(x,y,side*1.35f*flick,0xff8438,.80f);}
                        case Sites.SHRINE -> lamp(x,y,side*1.25f,0xb48aff,.50f);
                        case Sites.STILL -> lamp(x,y,side*.95f*flick,s.product[i]==ITEM_FUEL?0xff9a48:0x9ad8a8,.50f);
                        case Sites.DUMP -> {}
                        default -> lamp(x,y,side*1.15f*flick,0xffa650,busy?.72f:.58f);
                    }
                }
                case RK_STORAGE -> {
                    float side=g.store.getSide(i);
                    if(g.store.isStorageBuilt(i))lamp(g.store.getLeft(i)+side*.5f,g.store.getTop(i)+side*.75f,side*1.05f,0xffa650,.52f);
                }
                case RK_ALTAR -> lamp(32.5f,31.2f,5.6f,g.isMiracleActive()?0xcfa0ff:0xffc870,.60f);
                case RK_TRADER -> lamp(traderX(i),traderY(i),1.8f,0xffb060,.35f);
            }
        }
        batch.flush();
        batch.setBlendFunction(GL20.GL_SRC_ALPHA,GL20.GL_ONE_MINUS_SRC_ALPHA);
        closeLayer(lightLayer);
        batch.setBlendFunction(GL20.GL_DST_COLOR,GL20.GL_SRC_COLOR);
        batch.setColor(1f,1f,1f,1f);
        batch.draw(lightLayer.getColorBufferTexture(),0,0,w,h,0f,0f,1f,1f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA,GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    void renderWorld(int placing){
        WorldGrid world=g.world;
        int left=(int)Math.floor(cx-w*.5/tile)-2, top=(int)Math.floor(cy-h*.5/tile)-2;
        int endX=left+(int)(w/tile)+5,endY=top+(int)(h/tile)+5;
        byte item=world.getSurfaceResourceTypeAt(tx,ty);
        inspection=switch(world.getTerrainAt(tx,ty)){
            case TERRAIN_STONE -> t("map.kayalik");
            case TERRAIN_DIRT -> t("map.toprak");
            default -> t("map.karaBulutlar");
        };
        details="";
        if(item!=0){
            inspection=getResourceDisplayName(item)+"  × "+world.getSurfaceResourceAmountAt(tx,ty);
            if(world.isRichVeinAt(tx,ty)){
                byte hz=world.getRichVeinHazardAt(tx,ty);
                byte bonus=world.getRichVeinBonusOreAt(tx,ty);
                inspection=t("map.zenginDamari", getResourceDisplayName(item), world.getSurfaceResourceAmountAt(tx,ty));
                details=t("map.bonusTiklaVeKaz", Game.VEIN_HAZARDS[hz], getResourceDisplayName(bonus));
            }
        }
        for(int y=top;y<=endY;y++)for(int x=left;x<=endX;x++){
            byte t=world.getTerrainAt(x,y);
            if(t==0)continue;
            int px=sx(x),py=sy(y),tw=sx(x+1)-px,th=sy(y+1)-py;
            boolean rock=t==TERRAIN_STONE;
            if(tile>=14) sprite((rock?art.stones:art.dirts)[(y&7)*8+(x&7)],px,py,tw,th,0xffffff,1); // 8 × 8 karelik tek doku, tekrar belli olmaz
            else box(px,py,tw,th,rock?0x5a4f48:0x43301f);
        }
        if(tile>=14){
            for(int y=top;y<=endY;y++)for(int x=left;x<=endX;x++){
                if(world.getTerrainAt(x,y)!=TERRAIN_STONE)continue;
                boolean n=world.getTerrainAt(x,y-1)==TERRAIN_DIRT;
                boolean e=world.getTerrainAt(x+1,y)==TERRAIN_DIRT;
                boolean s=world.getTerrainAt(x,y+1)==TERRAIN_DIRT;
                boolean wSide=world.getTerrainAt(x-1,y)==TERRAIN_DIRT;
                int mask=(n?1:0)|(e?2:0)|(s?4:0)|(wSide?8:0);
                int px=sx(x),py=sy(y),tw=sx(x+1)-px,th=sy(y+1)-py;
                float ox=tw*(8f/48f),oy=th*(8f/48f);
                if(mask!=0){
                    int v=(x*7+y*13)&1;
                    sprite(art.stoneEdges[v][mask],px-ox,py-oy,tw+ox*2f,th+oy*2f,0xffffff,1);
                }
                if(!s && !e && world.getTerrainAt(x+1,y+1)==TERRAIN_DIRT)
                    sprite(art.stoneInner[0],px-ox,py-oy,tw+ox*2f,th+oy*2f,0xffffff,1);
                if(!s && !wSide && world.getTerrainAt(x-1,y+1)==TERRAIN_DIRT)
                    sprite(art.stoneInner[1],px-ox,py-oy,tw+ox*2f,th+oy*2f,0xffffff,1);
                if(!n && !e && world.getTerrainAt(x+1,y-1)==TERRAIN_DIRT)
                    sprite(art.stoneInner[2],px-ox,py-oy,tw+ox*2f,th+oy*2f,0xffffff,1);
                if(!n && !wSide && world.getTerrainAt(x-1,y-1)==TERRAIN_DIRT)
                    sprite(art.stoneInner[3],px-ox,py-oy,tw+ox*2f,th+oy*2f,0xffffff,1);
            }
        }
        renderGardens(left,top,endX,endY);
        renderRoads(left,top,endX,endY);
        for(int y=top;y<=endY;y++)for(int x=left;x<=endX;x++){
            byte t=world.getTerrainAt(x,y);
            if(t==0)continue;
            if(grid && tile>=24){
                int px=sx(x),py=sy(y),tw=sx(x+1)-px,th=sy(y+1)-py;
                fill(px,py,tw,1,INK,.65f);
                fill(px,py,1,th,INK,.65f);
            }
            byte k=world.getSurfaceResourceTypeAt(x,y);
            if(k!=0 && (mode==0 || tile>24)){
                boolean rich=world.isRichVeinAt(x,y);
                if(rich){
                    byte hz=world.getRichVeinHazardAt(x,y);
                    float pulse=.5f+.5f*(float)Math.sin(animTime*4.2f+x*.7f+y*.5f);
                    int hc=hz==VEIN_HAZARD_GAS?0x68d468:(hz==VEIN_HAZARD_MAGMA?0xff6a28:0xff4448);
                    spot(x+.5f,y+.5f,1.05f+.22f*pulse,hc,.26f+.14f*pulse);
                    if(mode==3)spot(x+.5f,y+.5f,3.2f,TINT[3],.62f);
                }
                unit(art.goods[k],x+.5f,y+.5f,rich?.82f:.73f);
                if(rich)unit(art.richVeinOverlay,x+.5f,y+.5f,.96f);
            }
            else if(k==0 && mode==0 && tile>=16 && !world.hasFlagAt(x,y,FLAG_RESERVED))drawFoliage(world,x,y,t==TERRAIN_STONE);
        }
        renderCrops(left,top,endX,endY);
        if(mode!=0)fill(0,0,w,h,INK,.62f);

        rCount=0;
        Sites sites=g.sites;
        YuggColonyManager p=g.people;
        int slagLimit=Sites.slagLimit(g);
        boolean hasCrafters=p.getJobCount(JOB_CRAFTER)>0;
        boolean hasYuggs=p.getYuggCount()>0;
        boolean miracle=g.isMiracleActive();
        for(int i=0;i<sites.size;i++){
            byte act=0;
            if(sites.built[i] && !sites.paused[i]){
                switch(sites.type[i]){
                    case Sites.FOUNDRY -> {if(!sites.noFuel[i] && sites.slag[i]<slagLimit && hasCrafters)act=1;}
                    case Sites.CUTTER, Sites.STILL, Sites.WORKSHOP, Sites.WEAVER, Sites.SMITHY, Sites.ARMORY -> {if(hasCrafters)act=1;}
                    case Sites.SHRINE -> act=(byte)(miracle?2:1);
                    case Sites.HOME -> {if(hasYuggs)act=1;}
                    case Sites.DUMP -> {if(sites.waste>0)act=1;}
                    case Sites.BARN -> {if(g.fauna.herd(i)>0)act=1;}
                }
            }
            siteActivity[i]=act;
        }
        int mineCount=Math.min(g.mines.getMineCount(),MineManager.MAX_MINES);
        for(int m=0;m<mineCount;m++){
            if(!g.mines.isMineBuilt(m))mineActivity[m]=0;
            else if(g.hazard[m]!=0)mineActivity[m]=2;
            else if(g.mines.getTotalInsideWorkersInMine(m)>0)mineActivity[m]=1;
            else mineActivity[m]=0;
        }

        // Pass 1: Görünür varlıkları topla ve fare üstü bilgi metnini hesapla
        for(int y=top;y<=endY+Plot.SIDE+2;y++)for(int x=left-Plot.SIDE;x<=endX+Plot.SIDE;x++){ // Maden, kapısından yukarı uzanır
            if(!world.hasFlagAt(x,y,FLAG_CAVE_ENTRANCE))continue;
            int i=g.mines.getMineSlotAt(x,y);
            boolean mine=i>=0;
            boolean mineBuilt=mine && g.mines.isMineBuilt(i);
            pushRender(RK_CAVE_MINE,y+.5f,x+.5f,x,y);
            if(mine?g.mines.getMineSlotAt(tx,ty)==i && !world.hasFlagAt(tx,ty,FLAG_CAVE_ENTRANCE) || x==tx && y==ty:x==tx && y==ty)inspection=mine?(mineBuilt?t("map.madenSeviye", g.mines.getMineLevel(i)):t("map.madenSantiyesi", g.mines.buildProgressPercent(i))):t("map.magaraMadenKur");
        }
        for(int i=0;i<sites.size;i++){
            int x=sites.x[i],y=sites.y[i],kind=sites.type[i];
            if(sites.covers(i,tx,ty)){
                if(!sites.built[i])inspection=t("map.santiyesi", Sites.NAMES[kind], sites.buildProgressPercent(g,i));
                else inspection=kind==Sites.FOUNDRY
                        ?(t("map.s", Sites.NAMES[kind], sites.level[i], (sites.noFuel[i]?t("map.yakitYok"):"")))
                        :kind==Sites.BARN?t("map.ahir",sites.level[i],g.fauna.herd(i),Sites.herdCapacity(sites.level[i]),sites.getFeed(i)):Sites.NAMES[kind];
            }
            int x0=sites.left(i),y0=sites.top(i),side=sites.side[i];
            if(x0+side<left-1 || x0>endX+1 || y0+side<top || y0>endY+side/2+1)continue; // Çatı tabandan yukarı taşar
            if(kind==Sites.BARN){
                pushRender(RK_SITE,y0+side*BARN_FOOT-.2f,sites.centerX(i),i,0);
                pushRender(RK_FENCE,y0+side,sites.centerX(i),i,0);
            }else pushRender(RK_SITE,y0+side-.5f,sites.centerX(i),i,0);
        }
        for(int i=0;i<g.gardens.size;i++){
            int gx=g.gardens.x[i],gy=g.gardens.y[i]+g.gardens.h[i];
            if(gx<=endX && gx+g.gardens.w[i]>=left && gy>=top && gy<=endY+1)pushRender(RK_FENCE,gy,gx,i,1);
        }
        for(int i=0;i<g.store.getStorageCount();i++){
            int sxPos=g.store.getLeft(i),syPos=g.store.getTop(i),side=g.store.getSide(i);
            byte sLvl=g.store.getStorageLevel(i);
            if(tx>=sxPos && tx<sxPos+side && ty>=syPos && ty<syPos+side){
                if(!g.store.isStorageBuilt(i))inspection=t("map.depoSantiyesi", g.store.buildProgressPercent(i));
                else inspection=t("map.depoS", (i+1), sLvl, g.store.getTotalStoredInSlot(i), g.store.getCapacity(i));
            }
            if(sxPos+side<left-1 || sxPos>endX+1 || syPos+side<top || syPos>endY+side/2+1)continue;
            pushRender(RK_STORAGE,syPos+side-.5f,sxPos+side*.5f,i,0);
        }
        int pointedAnimal=animalUnderMouse();
        for(int i=0;i<g.fauna.size;i++)if(g.fauna.respawn[i]==0 || g.fauna.hasCarcass(i)){
            int x=g.fauna.x[i],y=g.fauna.y[i];
            boolean dead=g.fauna.respawn[i]!=0;
            if(dead && x==tx && y==ty)inspection=t("map.les",g.fauna.displayName(i),g.fauna.getCarcassMeat(i),g.fauna.getCarcassHide(i));
            if(i==pointedAnimal)inspection=g.fauna.displayName(i)+(g.fauna.order[i]==0?t(g.fauna.isBeast(i)?"map.yalnizcaAvlanir":"map.avlaVeyaEvcillestir"):(g.fauna.order[i]==Fauna.ORDER_TAME?t("map.evcillestiriliyor"):t("map.avlaniyor")));
            if(x<left-1 || x>endX+1 || y<top-1 || y>endY+1)continue;
            pushRender(RK_FAUNA,units.fauna.y[i]+.25f,units.fauna.x[i],i,dead?1:0);
        }
        // Keşif unsurları (Aşama 5.1): Kadim Harabeler & Fauna Yuvaları
        int cMinX=(left>>CHUNK_SHIFT)-1, cMaxX=(endX>>CHUNK_SHIFT)+1;
        int cMinY=(top>>CHUNK_SHIFT)-1, cMaxY=(endY>>CHUNK_SHIFT)+1;
        for(int cyPos=cMinY;cyPos<=cMaxY;cyPos++)for(int cxPos=cMinX;cxPos<=cMaxX;cxPos++){
            Chunk ch=world.getChunk(cxPos,cyPos);
            if(ch==null)continue;
            for(int r=0;r<ch.getRuinCount();r++){
                int cell=ch.getRuinTileIndex(r);
                int rx=(cxPos<<CHUNK_SHIFT)|(cell&CHUNK_MASK), ry=(cyPos<<CHUNK_SHIFT)|(cell>>CHUNK_SHIFT);
                if(tx==rx && ty==ry){
                    byte rk=ch.getRuinKind(r);
                    boolean done=ch.isRuinInspected(r);
                    inspection=Game.RUIN_NAMES[rk]+(done?t("map.incelendi"):t("map.inceleKadimBilgi"));
                    details=done?t("map.buHarabeninSirriCozuldu"):t("map.nadirCevherVeKalici");
                }
                if(rx<left-2 || rx>endX+2 || ry<top-2 || ry>endY+2)continue;
                pushRender(RK_RUIN,ry+.55f,rx+.5f,cxPos,cyPos*TILES_PER_CHUNK+(rx&CHUNK_MASK)+((ry&CHUNK_MASK)<<CHUNK_SHIFT));
            }
        }
        for(int l=0;l<g.fauna.lairCount;l++){
            if(g.fauna.lairState[l]==Fauna.LAIR_CLEARED)continue;
            int lx=g.fauna.lairX[l],ly=g.fauna.lairY[l];
            if(tx==lx && ty==ly){
                boolean pac=g.fauna.lairState[l]==Fauna.LAIR_PACIFIED;
                inspection=Fauna.lairName(g.fauna.lairKind[l])+(pac?t("map.yatistirildi"):t("map.aktifYuva"));
                details=pac?t("map.bolgeSakinlestiKorku2"):t("map.4KareInsaEngeli");
            }
            if(lx<left-2 || lx>endX+2 || ly<top-2 || ly>endY+2)continue;
            pushRender(RK_LAIR,ly+.55f,lx+.5f,l,0);
        }
        for(int m=0;m<g.fauna.mounts;m++){
            float mxPos=units.mounts.x[m],myPos=units.mounts.y[m];
            if(sx(mxPos)<-80 || sx(mxPos)>w+80 || sy(myPos)<-80 || sy(myPos)>h+80)continue;
            pushRender(RK_MOUNT,myPos+.25f,mxPos,m,0);
            if(Math.abs(sx(mxPos)-mx)<tile*.45 && Math.abs(sy(myPos)-my)<tile*.45){
                inspection=t("map.evcil", Fauna.speciesName(g.fauna.mountSpecies[m]), herdNote(m), packNote(m));
                details=t("map.yonetmekIcinTiklaVeya", Fauna.speciesTrait(g.fauna.mountSpecies[m]), settings.keyName(Settings.MOUNTS));
            }
        }
        for(int k=0;k<g.wagons.size;k++){
            float x=units.wagons.x[k],y=units.wagons.y[k];
            if(x>=left-1 && x<=endX+1 && y>=top-1 && y<=endY+1)pushRender(RK_WAGON,y+.06f,x,k,0);
            if((int)Math.floor(x)!=tx || (int)Math.floor(y)!=ty)continue;
            byte load=g.wagons.getItem(k);
            inspection=load==0?t("map.bosVagon"):t("map.doluVagon",g.wagons.getCargo(k),getResourceDisplayName(load));
            details=g.wagons.isDriven(g,k)?"":t("map.vagoncuBekliyor");
        }
        int market=g.trade.isHere()?Trade.market(g):-1;
        if(market>=0){
            float x=traderX(market),y=traderY(market);
            pushRender(RK_TRADER,y+.28f,x,market,0);
            if(Math.abs(sx(x)-mx)<tile*.8f && Math.abs(sy(y)-my)<tile*.6f){inspection=t("map.tuccar");details=t("map.tuccarNotu");}
        }
        followMonsters();
        for(int i=0;i<g.siege.size;i++)pushRender(RK_MONSTER,monsterY[i]+.3f,monsterX[i],i,0);
        for(int r=0;r<g.siege.rubble;r++){
            int x=g.siege.rubbleX[r],y=g.siege.rubbleY[r];
            if(x==tx && y==ty)inspection=t("map.yikinti");
            if(x>=left-1 && x<=endX+1 && y>=top-1 && y<=endY+1)pushRender(RK_RUBBLE,y+.1f,x+.5f,x,y);
        }
        if(tx==32 && ty==32)inspection=t("map.altinSunak");
        if(32>=left-3 && 32<=endX+3 && 32>=top-3 && 32<=endY+3){
            pushRender(RK_ALTAR,32.25f,32.5f,0,0);
        }
        for(int i=0;i<p.getYuggCount();i++){
            float x=units.yuggs.x[i],y=units.yuggs.y[i];
            if(p.isYuggInsideMine(i))continue;
            byte yRole=p.getJobRole(i), yState=p.getState(i);
            boolean ySleep=p.sleeping[i];
            if(yRole==JOB_CRAFTER && !ySleep){
                for(int s=0;s<sites.size;s++){
                    if(siteActivity[s]==1 && Sites.works(sites.type[s])){
                        float dx=x-(sites.x[s]+.5f), dy=y-(sites.y[s]+.5f);
                        if(dx*dx+dy*dy<1.5f)siteActivity[s]=2;
                    }
                }
            }else if(ySleep){
                for(int s=0;s<sites.size;s++){
                    if(sites.built[s] && !sites.paused[s] && sites.type[s]==Sites.HOME && siteActivity[s]<2){
                        float dx=x-(sites.x[s]+.5f), dy=y-(sites.y[s]+.5f);
                        if(dx*dx+dy*dy<1.8f)siteActivity[s]=2;
                    }
                }
            }else if(yState==YuggColonyManager.STATE_NEED_CALM){
                for(int s=0;s<sites.size;s++){
                    if(sites.built[s] && !sites.paused[s] && sites.type[s]==Sites.SHRINE && siteActivity[s]<2){
                        float dx=x-(sites.x[s]+.5f), dy=y-(sites.y[s]+.5f);
                        if(dx*dx+dy*dy<2.2f)siteActivity[s]=2;
                    }
                }
            }
            if(yState==YuggColonyManager.STATE_FEAST){ // Konuk içeridedir, evin ışıkları canlanır
                int s=sites.at((int)Math.floor(x),(int)Math.floor(y));
                if(s>=0)siteActivity[s]=2;
                continue;
            }
            if(ySleep && indoors(sites,x,y))continue;
            if(sx(x)<-80 || sx(x)>w+80 || sy(y)<-80 || sy(y)>h+80)continue;
            byte carried=p.getCarriedItemType(i);
            pushRender(RK_YUGG,y+.25f,x,i,0);
            if(Math.abs(sx(x)-mx)<tile*.33 && Math.abs(sy(y)-my)<tile*.33){
                String act=switch(p.getState(i)){
                    case YuggColonyManager.STATE_BUILD_PICKUP, YuggColonyManager.STATE_BUILD_DELIVER, YuggColonyManager.STATE_BUILD_WORK -> t("map.insaEdiyor");
                    case YuggColonyManager.STATE_SLAG_PICKUP, YuggColonyManager.STATE_SLAG_DROP -> t("map.curufTasiyor");
                    case YuggColonyManager.STATE_NEED_FOOD -> t("map.yemegeGidiyor");
                    case YuggColonyManager.STATE_NEED_SLEEP -> p.sleeping[i]?t("map.uyuyor"):t("map.konutaGidiyor");
                    case YuggColonyManager.STATE_NEED_CALM -> t("map.sakinlesmeyeGidiyor");
                    case YuggColonyManager.STATE_HUNT_WALK -> t("map.avlaniyor");
                    case YuggColonyManager.STATE_TAME_FEED_PICKUP, YuggColonyManager.STATE_TAME_WALK -> t("map.evcillestiriyor");
                    case YuggColonyManager.STATE_LAIR_FEED_PICKUP, YuggColonyManager.STATE_LAIR_WORK -> t("map.yuvayaGidiyor");
                    case YuggColonyManager.STATE_GARDEN_WORK -> t("map.bahcedeCalisiyor");
                    case YuggColonyManager.STATE_FEED_PICKUP, YuggColonyManager.STATE_FEED_DROP -> t("map.yemTasiyor");
                    case YuggColonyManager.STATE_SLAUGHTER -> t("map.kesimYapiyor");
                    case YuggColonyManager.STATE_HUNT_GEAR -> t("map.avTakimiAliyor");
                    case YuggColonyManager.STATE_CARCASS -> t("map.lesTasiyor");
                    case YuggColonyManager.STATE_FEAST_WALK -> t("map.senligeGidiyor");
                    case YuggColonyManager.STATE_WAGON_WALK, YuggColonyManager.STATE_WAGON_DRIVE -> t("map.vagonSuruyor");
                    case YuggColonyManager.STATE_DROVE_FETCH, YuggColonyManager.STATE_DROVE_RETURN -> t("map.hayvanGoturuyor");
                    case YuggColonyManager.STATE_DROVE_MINE, YuggColonyManager.STATE_DROVE_DEPOT, YuggColonyManager.STATE_DROVE_UNLOAD -> t("map.kervanCekiyor");
                    default -> "";
                };
                inspection=t("map.yugg", (i+1), MOODS[p.mood[i]], act, (carried==0?"":"  •  "+getResourceDisplayName(carried)+" × "+p.getCarriedItemAmount(i)));
                details=t("map.itaatKorkuTatminAclik", p.obedience[i], p.fear[i], p.satisfaction[i], p.hunger[i], p.energy[i]);
            }
        }

        // Pass 1.5: Zemin katmanı (temel pedleri, temas gölgeleri, zemin ışıkları)
        for(int k=0;k<rCount;k++){
            int idx=rOrder[k];
            if(rKind[idx]==RK_SITE){
                int i=rA[idx];
                if(sites.type[i]==Sites.WALL)continue;
                if(sites.type[i]!=Sites.BARN)drawPad(sites.left(i),sites.top(i),sites.side[i],sites.built[i]?.78f:.42f);
                else drawPen(sites.left(i),sites.top(i),sites.side[i],sites.dir[i]);
                if(sites.side[i]>1)drawDoorstep(sites.x[i],sites.y[i],sites.dir[i]);
            } else if(rKind[idx]==RK_STORAGE){
                int i=rA[idx];
                drawPad(g.store.getLeft(i),g.store.getTop(i),g.store.getSide(i),g.store.isStorageBuilt(i)?.78f:.42f);
                if(g.store.getSide(i)>1)drawDoorstep(g.store.getStorageWorldX(i),g.store.getStorageWorldY(i),g.store.getDir(i));
            }
        }
        if(mode==0)renderSunShadows(left,top,endX,endY);
        for(int k=0;k<rCount;k++){
            int idx=rOrder[k];
            switch(rKind[idx]){
                case RK_CAVE_MINE -> {
                    int x=rA[idx],y=rB[idx];
                    int i=g.mines.getMineSlotAt(x,y);
                    if(i>=0 && g.mines.isMineBuilt(i))drawShadow(x+1f,y+.7f,5.2f,1.9f,.80f);
                }
                case RK_SITE -> {
                    int i=rA[idx];
                    if(sites.type[i]==Sites.WALL)break;
                    if(!sites.built[i])break;
                    float s=sites.side[i];
                    if(sites.type[i]==Sites.BARN)drawShadow(sites.centerX(i),sites.top(i)+s*(BARN_FOOT-.03f),s*.8f,s*.26f,.8f);
                    else{
                        drawShadow(sites.centerX(i),sites.top(i)+s*.95f,s*1.25f,s*.34f,1f);
                        spot(sites.centerX(i),sites.top(i)+s*.98f,s*.85f,0xffa34a,.17f); // kapıdan vuran sıcak ışık
                    }
                }
                case RK_STORAGE -> {
                    int i=rA[idx];
                    if(g.store.isStorageBuilt(i))drawShadow(g.store.getLeft(i)+g.store.getSide(i)*.5f,g.store.getTop(i)+g.store.getSide(i)*.93f,g.store.getSide(i)*1.28f,g.store.getSide(i)*.46f,.88f);
                }
                case RK_MONSTER -> {
                    float s=MONSTER_SCALE[g.siege.typeOf(rA[idx])];
                    drawShadow(monsterX[rA[idx]],monsterY[rA[idx]]+.32f,s*.62f,s*.17f,.85f);
                    if(g.siege.isFallen(rA[idx])){
                        float r=Siege.QUAKE_RADIUS;
                        sprite(art.mysticRing,sx(monsterX[rA[idx]]-r),sy(monsterY[rA[idx]]-r),2*r*tile,2*r*tile,RED,.45f+.3f*(float)Math.sin(animTime*12f));
                    }
                }
                case RK_ALTAR -> drawShadow(32.5f,32.15f,3.6f,2.0f,.75f);
                case RK_FAUNA -> {
                    boolean big=g.fauna.isBeast(rA[idx]) && rB[idx]==0;
                    drawShadow(units.fauna.x[rA[idx]],units.fauna.y[rA[idx]]+(big?.33f:.27f),big?1.5f:.86f,big?.5f:.34f,.80f);
                }
                case RK_MOUNT -> {
                    float s=.5f+.5f*g.fauna.grown(rA[idx]);
                    drawShadow(units.mounts.x[rA[idx]],units.mounts.y[rA[idx]]+.27f,.86f*s,.34f*s,.80f);
                }
                case RK_TRADER -> {
                    drawShadow(traderX(rA[idx])-.45f,traderY(rA[idx])+.29f,.58f,.27f,.85f);
                    drawShadow(traderX(rA[idx])+.45f,traderY(rA[idx])+.27f,.86f,.34f,.80f);
                }
                case RK_WAGON -> drawShadow(units.wagons.x[rA[idx]],units.wagons.y[rA[idx]]+.30f,1.05f,.36f,.85f);
                case RK_YUGG -> {
                    int i=rA[idx];
                    float x=units.yuggs.x[i]+units.workShift[i],y=units.yuggs.y[i];
                    if(p.sleeping[i])drawShadow(x,y+.24f,.80f,.34f,.75f);
                    else drawShadow(x,y+.29f,.58f,.27f,.85f);
                }
            }
        }
        for(int k=0;k<rCount;k++){
            int idx=rOrder[k];
            switch(rKind[idx]){
                case RK_CAVE_MINE -> {
                    int x=rA[idx],y=rB[idx];
                    int i=g.mines.getMineSlotAt(x,y);
                    if(i>=0 && g.mines.isMineBuilt(i)){
                        if(mode==0){
                            byte act=mineActivity[i];
                            if(act==2){
                                float pulse=.5f+.5f*(float)Math.sin(animTime*6.2f+i*1.7f);
                                spot(x+1f,y-.5f,4.4f+.8f*pulse,0xff3a28,.36f+.20f*pulse);
                            }else if(act==1){
                                float flick=fireFlicker(animTime,i*17+3);
                                int inside=g.mines.getTotalInsideWorkersInMine(i);
                                spot(x+1f,y-.2f,(3.6f+Math.min(.8f,inside*.12f))*flick,0xff8c32,.34f+.08f*(flick-.82f)/.36f);
                                spot(x+1f,y+.6f,1.8f*flick,0xffcf6e,.26f+.08f*(flick-.82f)/.36f);
                            }
                        }
                        if(mode==3 && g.hazard[i]!=0)spot(x+.5f,y+.5f,8,TINT[3],1);
                        if(mode==4)spot(x+.5f,y+.5f,5,TINT[4],Math.min(1,g.mines.getTotalInsideWorkersInMine(i)/5f));
                    }
                }
                case RK_SITE -> {
                    int i=rA[idx],kind=sites.type[i];
                    float x=sites.centerX(i)-.5f,y=sites.centerY(i)-.5f+(sites.side[i]-1)*.22f,u=1f+(sites.side[i]-1)*.3f; // Işık yapıyla birlikte büyür
                    if(sites.built[i]){
                        byte act=siteActivity[i];
                        boolean stuck=sites.slag[i]>=slagLimit;
                        if(mode==0 && act>0){
                            float flick=fireFlicker(animTime,i*31+7);
                            float breathe=.5f+.5f*(float)Math.sin(animTime*2.1f+i*1.3f);
                            switch(kind){
                                case Sites.FOUNDRY -> {
                                    int lvl=Math.max(1,sites.level[i]);
                                    if(act==2){
                                        spot(x+.5f,y+.5f,u*((2.45f+lvl*.18f)*flick),0xff6a1e,.48f+.10f*(flick-.82f)/.36f);
                                        spot(x+.5f,y+.5f,u*1.25f*flick,0xffca5a,.34f+.10f*(flick-.82f)/.36f);
                                    }else{
                                        spot(x+.5f,y+.5f,u*((2.05f+lvl*.14f)*flick),0xff7626,.34f+.08f*(flick-.82f)/.36f);
                                        spot(x+.5f,y+.5f,u*.95f,0xffb84a,.20f+.08f*(flick-.82f)/.36f);
                                    }
                                }
                                case Sites.SHRINE -> {
                                    spot(x+.5f,y+.5f,u*(2.25f+.25f*breathe+(act==2?.45f:0f)),0xa66eff,.24f+.10f*breathe+(act==2?.12f:0f));
                                    haloRing(x+.5f,y+.5f,u*(1.2f+.12f*breathe),0xc996ff,.20f+.12f*breathe);
                                    spot(x+.5f,y+.5f,u*.85f,0xffe190,.20f+.08f*breathe);
                                }
                                case Sites.HOME -> {
                                    if(act==2)spot(x+.5f,y+.5f,u*1.65f*flick,0xff9642,.26f+.08f*(flick-.82f)/.36f);
                                    else spot(x+.5f,y+.5f,u*1.25f,0xe08036,.14f+.04f*breathe);
                                }
                                case Sites.STILL -> {
                                    int col=sites.product[i]==ITEM_FUEL?0xff9a38:0x5cd8a2;
                                    spot(x+.5f,y+.5f,u*1.5f*flick,col,act==2?.30f:.18f);
                                }
                                case Sites.WORKSHOP, Sites.WEAVER, Sites.SMITHY, Sites.ARMORY -> spot(x+.5f,y+.5f,u*1.45f*flick,0xffa04a,act==2?.28f:.15f);
                            }
                        }
                        if(kind==Sites.FOUNDRY && mode==1)spot(x+.5f,y+.5f,u*6,TINT[1],act>0?.85f:.28f);
                        if(mode==3 && stuck)spot(x+.5f,y+.5f,u*5,TINT[3],1);
                        if(mode==4 && Sites.works(kind) && !sites.paused[i] && !stuck && hasCrafters)
                            spot(x+.5f,y+.5f,u*4,TINT[4],.75f);
                    }
                }
                case RK_FAUNA -> {
                    int i=rA[idx];
                    if(mode==3)spot(units.fauna.x[i],units.fauna.y[i],2.5f,TINT[3],.7f);
                }
                case RK_RUIN -> {
                    int cxPos=rA[idx], packed=rB[idx];
                    int cyPos=Math.floorDiv(packed,TILES_PER_CHUNK);
                    int local=packed-cyPos*TILES_PER_CHUNK;
                    int lx=local&CHUNK_MASK, ly=local>>CHUNK_SHIFT;
                    Chunk ch=world.getChunk(cxPos,cyPos);
                    int slot=ch==null?-1:ch.getRuinSlot(lx,ly);
                    if(slot>=0 && !ch.isRuinInspected(slot)){
                        int rx=(cxPos<<CHUNK_SHIFT)|lx, ry=(cyPos<<CHUNK_SHIFT)|ly;
                        float breathe=.5f+.5f*(float)Math.sin(animTime*2.3f+rx*.3f);
                        spot(rx+.5f,ry+.5f,2.1f+.3f*breathe,0x64e2d0,.24f+.12f*breathe);
                        haloRing(rx+.5f,ry+.5f,1.25f+.15f*breathe,0xe8c482,.22f+.10f*breathe);
                    }
                }
                case RK_LAIR -> {
                    int l=rA[idx];
                    int lx=g.fauna.lairX[l], ly=g.fauna.lairY[l];
                    if(g.fauna.lairState[l]==Fauna.LAIR_ACTIVE){
                        float pulse=.5f+.5f*(float)Math.sin(animTime*3.4f+l*1.5f);
                        spot(lx+.5f,ly+.5f,mode==3?(float)Fauna.LAIR_RADIUS:(2.2f+.35f*pulse),0xff3a32,mode==3?.45f:(.22f+.12f*pulse));
                        if(mode==3)haloRing(lx+.5f,ly+.5f,(float)Fauna.LAIR_BUILD_BLOCK_RADIUS,0xff5042,.42f);
                    }else if(g.fauna.lairState[l]==Fauna.LAIR_PACIFIED){
                        spot(lx+.5f,ly+.5f,1.9f,MINT,.20f);
                    }
                }
                case RK_MOUNT -> {
                    int m=rA[idx];
                    if(!g.fauna.isPenned(m))spot(units.mounts.x[m],units.mounts.y[m],1.15f,MINT,.25f);
                }
                case RK_ALTAR -> {
                    if(mode==0){
                        float prog=g.demand.percent()/100f;
                        float breathe=.5f+.5f*(float)Math.sin(animTime*1.85f);
                        if(miracle){
                            spot(32.5f,31.35f,3.9f+.45f*breathe+.6f*prog,0xd088ff,.48f+.12f*breathe);
                            haloRing(32.5f,31.35f,2.25f+.18f*breathe,0xe0b2ff,.36f+.10f*breathe);
                            spot(32.5f,31.30f,1.85f+.2f*breathe,0xffe896,.28f+.10f*breathe);
                        }else{
                            spot(32.5f,31.35f,3.6f+.45f*breathe+.6f*prog,0xffb832,.36f+.10f*breathe);
                            haloRing(32.5f,31.35f,2.15f+.15f*breathe,0xffd66e,.20f+.10f*breathe);
                            spot(32.5f,31.30f,1.85f+.2f*breathe,0xffe48a,.24f+.10f*breathe);
                        }
                        if(g.demand.wrath>0){
                            float fastPulse=.5f+.5f*(float)Math.sin(animTime*5.4f);
                            spot(32.5f,31.35f,3.9f+.55f*fastPulse,0xff4e32,.22f+.20f*fastPulse);
                        }
                    }else{
                        spot(32.5f,31.4f,3.5f,0xffb62a,.4f);
                    }
                }
                case RK_YUGG -> {
                    int i=rA[idx];
                    byte carried=p.getCarriedItemType(i);
                    if(mode==1 || mode==2 && carried!=0 || mode==3 && p.mood[i]!=0 || mode==4 && p.getJobRole(i)!=0)
                        spot(units.yuggs.x[i],units.yuggs.y[i],2.6f,TINT[mode],mode==4?p.obedience[i]/100f:.7f);
                }
            }
        }

        // Pass 2: Tüm varlıkları Y ve X derinlik sırasına göre çiz
        sortRenderQueue();
        for(int k=0;k<rCount;k++){
            int idx=rOrder[k];
            switch(rKind[idx]){
                case RK_CAVE_MINE -> {
                    int x=rA[idx],y=rB[idx];
                    int i=g.mines.getMineSlotAt(x,y);
                    if(i>=0 && !g.mines.isMineBuilt(i)){
                        int percent=g.mines.buildProgressPercent(i);
                        unit(art.cave,x+.5f,y+.5f,1.6f);
                        drawBuilding(art.pitStages[BuildingArt.stage(percent)],x-1,y-3,Plot.SIDE,Plot.SOUTH,0xffffff,1f);
                        drawScaffoldFrame(x-1,y-3,Plot.SIDE,percent);
                    } else if(i>=0){
                        byte act=mineActivity[i];
                        int lvl=g.mines.getMineLevel(i);
                        if(act==2){
                            float jx=(float)Math.sin(animTime*26f+i*3.1f)*1.5f;
                            float jy=(float)Math.cos(animTime*19f+i*2.3f)*0.9f;
                            drawBuilding(art.pits[lvl],x-1,y-3,Plot.SIDE,Plot.SOUTH,1f,jx,jy,0xffd2cc,1f);
                            float pGlow=.5f+.5f*(float)Math.sin(animTime*6.2f+i*1.7f);
                            spot(x+1f,y+.2f,1.5f,0xff4638,.36f+.24f*pGlow);
                        }else if(act==1){
                            float beat=(float)Math.sin(workAnimTime*7.5f+i*2.1f);
                            float rumble=(beat>.72f)?(float)Math.sin(workAnimTime*36f+i)*.8f:0f;
                            drawBuilding(art.pits[lvl],x-1,y-3,Plot.SIDE,Plot.SOUTH,1f,rumble,0f,0xffffff,1f);
                            float flick=fireFlicker(animTime,i*17+3);
                            spot(x+1f,y+.2f,1.2f,0xffc966,.28f+.14f*(flick-.82f)/.36f);
                        }else{
                            drawBuilding(art.pits[lvl],x-1,y-3,Plot.SIDE,Plot.SOUTH,0xc8d0dc,1f);
                        }
                    } else {
                        unit(art.cave,x+.5f,y+.5f,1.6f);
                    }
                }
                case RK_SITE -> {
                    int i=rA[idx],kind=sites.type[i],x0=sites.left(i),y0=sites.top(i),side=sites.side[i],dir=sites.dir[i];
                    int percent=sites.buildProgressPercent(g,i),stage=BuildingArt.stage(percent);
                    byte act=siteActivity[i];
                    if(kind==Sites.WALL){
                        drawWall(x0,y0,sites.isWall(x0,y0-1),sites.isWall(x0,y0+1),sites.isWall(x0-1,y0),sites.isWall(x0+1,y0),sites.built[i]?0xffffff:0x9db4ff,sites.built[i]?1f:.45f);
                        break;
                    }
                    if(kind==Sites.BARN)drawBarn(sites.built[i]?art.barns[Math.clamp(sites.level[i],1,3)]:art.barnStages[stage],x0,y0,side,dir,!sites.built[i] || act>0?0xffffff:0xd4dae4);
                    else if(!sites.built[i])drawBuilding(art.siteStages[kind][stage],x0,y0,side,dir,0xffffff,1f);
                    else {
                        boolean halted=sites.paused[i] || sites.noFuel[i] || sites.slag[i]>=slagLimit;
                        drawBuilding(art.buildings[kind],x0,y0,side,dir,act>0?0xffffff:halted?0xb4bcc8:0xd4dae4,1f);
                        if(act>0)drawLivingParts(sites,i,act);
                    }
                    if(!sites.built[i])drawScaffoldFrame(x0,y0,side,percent);
                }
                case RK_FENCE -> {
                    int i=rA[idx];
                    if(tile<14)break;
                    if(rB[idx]==1){
                        Gardens f=g.gardens;
                        for(int part=0;part<f.w[i];part++)drawFence(part==f.w[i]/2?art.gate:art.fence,f.x[i]+part,f.y[i]+f.h[i]+.1f,GARDEN_FENCE);
                    }else drawPenFront(sites.left(i),sites.top(i),sites.side[i],sites.dir[i]);
                }
                case RK_STORAGE -> {
                    int i=rA[idx],x0=g.store.getLeft(i),y0=g.store.getTop(i),side=g.store.getSide(i),percent=g.store.buildProgressPercent(i);
                    boolean ready=g.store.isStorageBuilt(i);
                    drawBuilding(ready?art.depots[g.store.getStorageLevel(i)]:art.depotStages[BuildingArt.stage(percent)],x0,y0,side,g.store.getDir(i),0xffffff,1f);
                    if(!ready)drawScaffoldFrame(x0,y0,side,percent);
                }
                case RK_ALTAR -> {
                    unit(art.altar,32.5f,31.05f,4);
                    if(g.siege.altarHp<Siege.ALTAR_HP)healthBar(32.5f,29.1f,2.6f,g.siege.altarHp,Siege.ALTAR_HP);
                    float br=.5f+.5f*(float)Math.sin(animTime*2.1f);
                    spot(32.5f,30.55f,1.35f,miracle?0xdca2ff:0xffe28a,.16f+.12f*br);
                }
                case RK_FAUNA -> {
                    int i=rA[idx];
                    UnitAnimator.Track t=units.fauna;
                    if(rB[idx]==1)drawCarcass(i);
                    else if(g.fauna.isBeast(i))drawBeast(i);
                    else drawAnimal(g.fauna.animalSpecies(i)==Fauna.SPECIES_BEETLE,t.facing[i],t.walking(i),t.frame(i),i,t.x[i],t.y[i]+.28f);
                }
                case RK_RUIN -> {
                    int cxPos=rA[idx], packed=rB[idx];
                    int cyPos=Math.floorDiv(packed,TILES_PER_CHUNK);
                    int local=packed-cyPos*TILES_PER_CHUNK;
                    int lx=local&CHUNK_MASK, ly=local>>CHUNK_SHIFT;
                    Chunk ch=world.getChunk(cxPos,cyPos);
                    int slot=ch==null?-1:ch.getRuinSlot(lx,ly);
                    int rx=(cxPos<<CHUNK_SHIFT)|lx, ry=(cyPos<<CHUNK_SHIFT)|ly;
                    boolean done=slot>=0 && ch.isRuinInspected(slot);
                    drawShadow(rx+.5f,ry+.64f,1.35f,.82f,.72f);
                    unit(done?art.ancientRuinSpent:art.ancientRuin,rx+.5f,ry+.40f,1.38f);
                }
                case RK_LAIR -> {
                    int l=rA[idx];
                    int lx=g.fauna.lairX[l], ly=g.fauna.lairY[l];
                    boolean pac=g.fauna.lairState[l]==Fauna.LAIR_PACIFIED;
                    drawShadow(lx+.5f,ly+.64f,1.42f,.86f,.76f);
                    unit(pac?art.faunaLairPacified:art.faunaLair,lx+.5f,ly+.42f,1.38f);
                }
                case RK_MOUNT -> {
                    int m=rA[idx];
                    UnitAnimator.Track t=units.mounts;
                    boolean pack=g.fauna.isPackAnimal(m);
                    drawAnimal(!pack,t.facing[m],t.walking(m),t.frame(m),m,t.x[m],t.y[m]+.28f,g.fauna.grown(m));
                    if(pack)drawCarried(g.fauna.getCargoType(m),t.x[m],t.y[m]-.12f);
                    if(g.fauna.isRoped(m) && tile>=16)drawRope(m);
                }
                case RK_WAGON -> drawWagon(rA[idx]);
                case RK_TRADER -> drawTrader(rA[idx]);
                case RK_YUGG -> {
                    int i=rA[idx];
                    if(tile<16)box(sx(units.yuggs.x[i]),sy(units.yuggs.y[i]),3,3,TEXT);
                    else drawYugg(p,i);
                }
                case RK_MONSTER -> {
                    if(tile<16)box(sx(monsterX[rA[idx]])-4,sy(monsterY[rA[idx]])-4,9,9,RED);
                    else drawMonster(rA[idx]);
                }
                case RK_RUBBLE -> unit(art.rubble,rA[idx]+.5f,rB[idx]+.45f,1.15f);
            }
        }

        drawShots();
        if(mode==0){drawCrows(false);renderLight();}

        // Pass 2.5: Açılmamış Chunk'lar üzerindeki hareketli Kara Bulutlar ve açılma animasyonu
        renderDarkClouds(world,left,top,endX,endY);

        // Pass 3: Etiket ve durum göstergelerini tüm çatıların üstünde çiz
        for(int k=0;k<rCount;k++){
            int idx=rOrder[k];
            switch(rKind[idx]){
                case RK_CAVE_MINE -> {
                    int x=rA[idx],y=rB[idx];
                    int i=g.mines.getMineSlotAt(x,y);
                    boolean mine=i>=0;
                    boolean mineBuilt=mine && g.mines.isMineBuilt(i);
                    float head=roof(y-3,Plot.SIDE);
                    if(mine && !mineBuilt){
                        drawScaffoldTag(x+1f,head,g.mines.buildProgressPercent(i));
                    } else if(mine){
                        if(tile>18)tag(t("map.maden"),sx(x+1f),sy(head)-18,GOLD);
                        else box(sx(x+.5f)-3,sy(y+.5f)-3,7,7,GOLD);
                    } else {
                        if(tile>18)tag(t("map.magara"),sx(x+.5f),sy(y-.6f)-18,TEXT);
                        else box(sx(x+.5f)-3,sy(y+.5f)-3,7,7,GOLD);
                    }
                    if(mineBuilt && g.hazard[i]!=0) tag(Game.HAZARDS[g.hazard[i]],sx(x+1f),sy(y+1.2f),RED);
                }
                case RK_SITE -> {
                    int i=rA[idx],x=sites.x[i],y=sites.y[i],kind=sites.type[i];
                    float mid=sites.centerX(i),head=kind==Sites.WALL?y-.45f:kind==Sites.BARN?sites.top(i)-.1f*sites.side[i]:roof(sites.top(i),sites.side[i]);
                    damageBar(x,y,mid,head);
                    if(kind==Sites.WALL)break;
                    if(kind==Sites.TOWER && sites.built[i] && sites.inA[i]==0 && g.store.getTotalStoredAcrossAll(ITEM_CIDA)==0)tag(t("map.cidaYok"),sx(mid),sy(head)-34,RED);
                    if(!sites.built[i]){
                        drawScaffoldTag(mid,head,sites.buildProgressPercent(g,i));
                    } else {
                        boolean stuck=sites.slag[i]>=Sites.slagLimit(g);
                        if(stuck || sites.paused[i])tag(stuck?t("map.curuf"):t("map.ii"),sx(mid),sy(head)-20,RED);
                        else if(kind==Sites.BARN && siteActivity[i]>0 && sites.getFeed(i)==0)tag(t("map.yemYok"),sx(mid),sy(head)-18,RED);
                        else if(kind==Sites.FOUNDRY && sites.noFuel[i])tag(t("map.yakit"),sx(mid),sy(head)-20,GOLD);
                    }
                }
                case RK_STORAGE -> {
                    int i=rA[idx];
                    float mid=g.store.getLeft(i)+g.store.getSide(i)*.5f,head=roof(g.store.getTop(i),g.store.getSide(i));
                    damageBar(g.store.getStorageWorldX(i),g.store.getStorageWorldY(i),mid,head);
                    if(!g.store.isStorageBuilt(i))drawScaffoldTag(mid,head,g.store.buildProgressPercent(i));
                    else if(tile>20)tag(t("map.depoS2", g.store.getStorageLevel(i)),sx(mid),sy(head)-19,BLUE);
                }
                case RK_MONSTER -> {
                    int i=rA[idx],type=g.siege.typeOf(i);
                    float head=monsterY[i]+.2f-MONSTER_SCALE[type]*MONSTER_TALL[type];
                    if(!g.siege.isFallen(i))healthBar(monsterX[i],head,MONSTER_SCALE[type]*.36f,g.siege.hpOf(i),g.siege.fullHpOf(i));
                    if(tile>18)tag(Siege.NAMES[type],sx(monsterX[i]),sy(head)-26,RED);
                }
                case RK_FAUNA -> {
                    int i=rA[idx];
                    float x=units.fauna.x[i]-.5f,y=units.fauna.y[i]-.5f;
                    if(g.fauna.order[i]!=0 && tile>16)
                        tag(g.fauna.order[i]==Fauna.ORDER_TAME?t("map.evcil2"):t("map.av"),sx(x+.5f),sy(y-(g.fauna.isBeast(i)?.85f:.25f))-18,g.fauna.order[i]==Fauna.ORDER_TAME?MINT:RED);
                }
                case RK_RUIN -> {
                    int cxPos=rA[idx], packed=rB[idx];
                    int cyPos=Math.floorDiv(packed,TILES_PER_CHUNK);
                    int local=packed-cyPos*TILES_PER_CHUNK;
                    int lx=local&CHUNK_MASK, ly=local>>CHUNK_SHIFT;
                    Chunk ch=world.getChunk(cxPos,cyPos);
                    int slot=ch==null?-1:ch.getRuinSlot(lx,ly);
                    int rx=(cxPos<<CHUNK_SHIFT)|lx, ry=(cyPos<<CHUNK_SHIFT)|ly;
                    if(slot>=0 && !ch.isRuinInspected(slot)){
                        if(tile>18)tag(t("map.kadimHarabe"),sx(rx+.5f),sy(ry-.55f)-18,0x70ead6);
                        else box(sx(rx+.5f)-3,sy(ry+.5f)-3,7,7,0x70ead6);
                    }else if(tile>24){
                        tag(t("map.harabe"),sx(rx+.5f),sy(ry-.55f)-18,MUTED);
                    }
                }
                case RK_LAIR -> {
                    int l=rA[idx];
                    int lx=g.fauna.lairX[l], ly=g.fauna.lairY[l];
                    boolean pac=g.fauna.lairState[l]==Fauna.LAIR_PACIFIED;
                    if(tile>18){
                        String lbl=pac?t("map.sakinYuva"):switch(g.fauna.lairOrder[l]){
                            case Fauna.LAIR_ORDER_CLEAR -> t("map.temizleniyor");
                            case Fauna.LAIR_ORDER_PACIFY -> t("map.yatistiriliyor");
                            default -> t("map.faunaYuvasi");
                        };
                        tag(lbl,sx(lx+.5f),sy(ly-.55f)-18,pac?MINT:RED);
                    }else{
                        box(sx(lx+.5f)-3,sy(ly+.5f)-3,7,7,pac?MINT:RED);
                    }
                }
                case RK_MOUNT -> {
                    int m=rA[idx];
                    float mxPos=units.mounts.x[m],myPos=units.mounts.y[m];
                    if(tile>22 && !g.fauna.isPenned(m) && !g.fauna.isRoped(m))tag(t(g.fauna.isPackAnimal(m)?"map.yuk":"map.surude"),sx(mxPos),sy(myPos-.4f)-18,MINT);
                }
                case RK_YUGG -> {
                    int i=rA[idx];
                    float x=units.yuggs.x[i],y=units.yuggs.y[i];
                    if(tile>=16 && (p.mood[i]!=0 || p.sleeping[i]))
                        center(p.sleeping[i]?t("map.z"):"!",sx(x),sy(y-.7f),SMALL,p.sleeping[i]?BLUE:RED);
                }
            }
        }
        vfx.renderParticles(this);
        vfx.renderFloats(this);
        int fpx=sx(tx),fpy=sy(ty),ftw=sx(tx+1)-fpx,fth=sy(ty+1)-fpy;
        if(placing==PLACE_GARDEN) {
            int gx=gardenDrag?gardenLeft():tx,gy=gardenDrag?gardenTop():ty,gw=gardenDrag?gardenWide():1,gh=gardenDrag?gardenHigh():1;
            int x0=sx(gx),y0=sy(gy),bw=sx(gx+gw)-x0,bh=sy(gy+gh)-y0;
            int color=gardenDrag?(g.gardens.valid(g,gx,gy,gw,gh)?MINT:RED):MINT;
            fill(x0,y0,bw,bh,color,.22f);
            frame(x0,y0,bw,bh,color);
            if(gardenDrag)tag(gw+" × "+gh,x0+bw/2,y0+bh/2-10,color);
        } else if(placing==Sites.WALL) {
            int[] line=wallDrag?Sites.wallLine(wallX,wallY,tx,ty):new int[]{tx,ty};
            for(int k=0;k<line.length;k+=2){
                int x=line[k],y=line[k+1];
                boolean ok=g.sites.valid(g,Sites.WALL,x,y);
                drawWall(x,y,false,false,true,true,0xffffff,.6f);
                frame(sx(x),sy(y),sx(x+1)-sx(x),sy(y+1)-sy(y),ok?MINT:RED);
            }
            if(wallDrag)tag(t("map.surUzunlugu",line.length/2,line.length/2*g.siteBuildCost(Sites.WALL)),mx,my-34,GOLD);
        } else if(isRoadTool(placing)) {
            drawRoadTool(placing);
        } else if(placing>=0) {
            drawPlacement(placing);
        } else if(gardenOpen<0 && tile>18 && mx>0 && my>0 && g.mines.getMineSlotAt(tx,ty)<0)frame(fpx,fpy,ftw,fth,TEXT);
        if(placing<0)drawGrips();
        if(placing<0 && towerOpen>=0 && towerOpen<g.sites.size && g.sites.type[towerOpen]==Sites.TOWER)
            towerRange(g.sites.centerX(towerOpen),g.sites.centerY(towerOpen),.95f);
    }

    /** Kulenin vurabildiği alan: tam menzil sınırında beyaz çember, içi hafif aydınlık. */
    private void towerRange(float x,float y,float opacity){
        float r=Siege.TOWER_RANGE*tile,px=sx(x),py=sy(y);
        if(px+r<0 || px-r>w || py+r<0 || py-r>h)return;
        for(int row=Math.max(0,(int)Math.ceil(py-r));row<Math.min(h,py+r);row++){
            float dy=row+.5f-py,half=(float)Math.sqrt(Math.max(0,r*r-dy*dy));
            fill(px-half,row,2*half,1,0xffffff,.09f*opacity);
        }
        int parts=96;
        float length=(float)(2*Math.PI*r/parts)+1,thick=2.5f;
        batch.setColor(1,1,1,opacity);
        for(int k=0;k<parts;k++){
            double a=2*Math.PI*k/parts;
            batch.draw(art.white,px+(float)Math.cos(a)*r-length/2,h-py+(float)Math.sin(a)*r-thick/2,length/2,thick/2,length,thick,1,1,(float)Math.toDegrees(a)+90);
        }
    }

    /** Kurulacak yapının önizlemesi: engel olan kareler kırmızı, kapının önü altın çerçevelidir. */
    private void drawPlacement(int placing){
        int side=placeSide(placing),x=placeX(side),y=placeY(side),x0=Plot.left(x,side,placeDir),y0=Plot.top(y,side,placeDir);
        boolean depot=placing==PLACE_STORAGE,ok=depot?g.store.canBuildStorage(g,x,y,placeDir):g.sites.valid(g,placing,x,y,placeDir);
        if(placing==Sites.TOWER){
            for(int i=0;i<g.sites.size;i++)if(g.sites.type[i]==Sites.TOWER)towerRange(g.sites.centerX(i),g.sites.centerY(i),.45f);
            towerRange(x0+side*.5f,y0+side*.5f,.95f);
        }
        drawDoorstep(x,y,placeDir);
        if(placing==Sites.BARN){
            drawPen(x0,y0,side,placeDir);
            drawBarn(art.barns[1],x0,y0,side,placeDir,0xffffff);
            drawPenFront(x0,y0,side,placeDir);
        }else drawBuilding(depot?art.depots[1]:art.buildings[placing],x0,y0,side,placeDir,0xffffff,.88f);
        int behind=placing==Sites.BARN?1:0,fx=x+Plot.dx(placeDir),fy=y+Plot.dy(placeDir);
        for(int wy=y0-behind;wy<y0+side;wy++)for(int wx=x0;wx<x0+side;wx++)
            if(wy<y0?g.world.getSurfaceResourceTypeAt(wx,wy)!=0:g.sites.blocked(g,wx,wy))markBlocked(wx,wy);
        if(!Plot.frontOpen(g,x,y,placeDir))markBlocked(fx,fy);
        frame(sx(x0),sy(y0),sx(x0+side)-sx(x0),sy(y0+side)-sy(y0),ok?MINT:RED);
        frame(sx(fx),sy(fy),sx(fx+1)-sx(fx),sy(fy+1)-sy(fy),ok?GOLD:RED);
    }
    /** Önizleme alttaki kaynağı örtmesin: engel olan kare kırmızı, üstündeki kaynak görünür. */
    private void markBlocked(int wx,int wy){
        fill(sx(wx),sy(wy),sx(wx+1)-sx(wx),sy(wy+1)-sy(wy),RED,.45f);
        byte k=g.world.getSurfaceResourceTypeAt(wx,wy);
        if(k!=0)unit(art.goods[k],wx+.5f,wy+.5f,.73f);
    }

    /** Büyük konutta uyuyan Yugg içeridedir; kapının önünde üst üste yatmaz. */
    private static boolean indoors(Sites s,float x,float y){
        int i=s.at((int)Math.floor(x),(int)Math.floor(y));
        return i>=0 && s.side[i]>1 && s.type[i]==Sites.HOME;
    }

    private void renderDarkClouds(WorldGrid world,int left,int top,int endX,int endY){
        float modeMul=mode==0?1f:.74f;
        int cMinX=(left>>6)-1, cMaxX=(endX>>6)+1;
        int cMinY=(top>>6)-1, cMaxY=(endY>>6)+1;
        for(int cyPos=cMinY;cyPos<=cMaxY;cyPos++)for(int cxPos=cMinX;cxPos<=cMaxX;cxPos++){
            int wx=cxPos<<6, wy=cyPos<<6;
            int px0=sx(wx), py0=sy(wy), cw=sx(wx+64)-px0, ch=sy(wy+64)-py0;
            if(!world.isChunkUnlocked(cxPos,cyPos)){
                fill(px0,py0,cw,ch,0x080c15,.90f*modeMul);
            }else{
                int dIdx=dissolveIndex(cxPos,cyPos);
                if(dIdx>=0){
                    float t=clamp01(dissolveAge[dIdx]/DISSOLVE_DURATION);
                    float inv=1f-t;
                    float e=1f-inv*inv;
                    float va=(1f-e)*(1f-e)*.84f*modeMul;
                    if(va>.01f)fill(px0,py0,cw,ch,0x0a0f1b,va);
                }
            }
        }
        drawCloudLayer(world,left,top,endX,endY,10f,animTime*.45f,animTime*.16f,18f,24f,0x0d1320,0x161e30,.84f,art.darkCloud,false,modeMul);
        drawCloudLayer(world,left,top,endX,endY,7.5f,animTime*.92f,-animTime*.28f,12f,17f,0x222c42,0x323d56,.44f,art.darkCloudAlt,true,modeMul);
    }

    private void drawCloudLayer(WorldGrid world,int left,int top,int endX,int endY,float spacing,
                                float windX,float windY,float sizeMin,float sizeMax,
                                int colA,int colB,float baseAlpha,TextureRegion tex,boolean isUpper,float modeMul){
        int ix0=(int)Math.floor((left-12f-windX)/spacing);
        int ix1=(int)Math.ceil((endX+12f-windX)/spacing);
        int iy0=(int)Math.floor((top-12f-windY)/spacing);
        int iy1=(int)Math.ceil((endY+12f-windY)/spacing);
        for(int iy=iy0;iy<=iy1;iy++)for(int ix=ix0;ix<=ix1;ix++){
            int hash=terrainHash(ix*13+(isUpper?97:31),iy*19+(isUpper?53:17));
            float jx=(((hash&255)/255f)-.5f)*spacing*.62f;
            float jy=((((hash>>>8)&255)/255f)-.5f)*spacing*.62f;
            float phase=((hash>>>16)&255)*(float)(Math.PI*2.0/255.0);
            float px=ix*spacing+windX+jx+(float)Math.sin(animTime*(isUpper?.52f:.31f)+phase)*.65f;
            float py=iy*spacing+windY+jy+(float)Math.cos(animTime*(isUpper?.41f:.26f)+phase*.8f)*.55f;
            int wx=(int)Math.floor(px), wy=(int)Math.floor(py);
            int cX=wx>>6, cY=wy>>6;
            float size=sizeMin+((hash>>>24)&127)/127f*(sizeMax-sizeMin);
            float cov;
            if(!world.isChunkUnlocked(cX,cY)){
                cov=1f;
            }else{
                int dIdx=dissolveIndex(cX,cY);
                if(dIdx>=0){
                    float t=clamp01(dissolveAge[dIdx]/DISSOLVE_DURATION);
                    float rx=px-(cX*64f+32f), ry=py-(cY*64f+32f);
                    float d=(float)Math.hypot(rx,ry);
                    float dist=clamp01(d/45.3f);
                    float localT=clamp01(t*1.48f-dist*.48f);
                    if(localT>=1f)continue;
                    if(d>.01f){
                        float push=localT*localT*11f;
                        px+=rx/d*push;
                        py+=ry/d*push;
                    }
                    size*=1f+localT*.50f;
                    cov=(1f-localT)*(1f-localT);
                    if(localT>.08f && localT<.72f){
                        float rimT=(localT-.08f)/.64f;
                        float rimA=.18f*(float)Math.sin(rimT*Math.PI)*modeMul;
                        float rsz=size*tile*.78f;
                        float rsx=sx(px)-rsz*.5f, rsy=sy(py)-rsz*.5f;
                        if(rsx+rsz>=0 && rsx<=w && rsy+rsz>=0 && rsy<=h)
                            sprite(art.glow,rsx,rsy,rsz,rsz,0xdcb96e,rimA);
                    }
                }else{
                    float lx=px-cX*64f, ly=py-cY*64f;
                    float minEdge=99f;
                    if(lx<3f && !world.isChunkUnlocked(cX-1,cY))minEdge=Math.min(minEdge,lx);
                    if(64f-lx<3f && !world.isChunkUnlocked(cX+1,cY))minEdge=Math.min(minEdge,64f-lx);
                    if(ly<3f && !world.isChunkUnlocked(cX,cY-1))minEdge=Math.min(minEdge,ly);
                    if(64f-ly<3f && !world.isChunkUnlocked(cX,cY+1))minEdge=Math.min(minEdge,64f-ly);
                    if(minEdge>=3f)continue;
                    cov=(1f-minEdge/3f)*.52f;
                }
            }
            float sz=size*tile;
            float drawX=sx(px)-sz*.5f, drawY=sy(py)-sz*.5f;
            if(drawX+sz<0 || drawX>w || drawY+sz<0 || drawY>h)continue;
            int col=((hash&1)==0)?colA:colB;
            sprite(tex,drawX,drawY,sz,sz,col,baseAlpha*cov*modeMul);
        }
    }
}

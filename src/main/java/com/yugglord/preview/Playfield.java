package com.yugglord.preview;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.graphics.g2d.*;
import com.badlogic.gdx.math.Matrix4;
import com.yugglord.world.*;
import java.util.Arrays;
import static com.yugglord.world.TileConstants.*;
import static com.yugglord.preview.Art.*;

class Playfield extends ApplicationAdapter {
    static final int INK=0x161b23, NAVY=0x222832, RIM=0x7c5f3d, GOLD=0xe8c482,
            MINT=0x6fd4a8, TEXT=0xf0e8d8, MUTED=0xa3a9b3, RED=0xe67260, BLUE=0x92c0e6,
            BAR_GOLD=0xd29e62, RITUAL=0xd29ef5;
    static final int PLACE_STORAGE = 100;
    static final String[] MODES={"Doğal","Isı","Lojistik","Tehlike","Verim"};
    static final int[] TINT={0,0xff7427,0x24def9,0xff3450,0x43e99c};
    static final String[] MOODS={"Sakin","Panik","Kavga","Kriz"};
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
    private final Matrix4 matrix=new Matrix4();

    private static final float SITE_SCALE=1.06f, SITE_OFFSET_Y=0.44f,
            STORAGE_SCALE=1.14f, STORAGE_OFFSET_Y=0.44f;

    private static final byte RK_CAVE_MINE=0, RK_SITE=1, RK_STORAGE=2, RK_ALTAR=3,
            RK_FAUNA=4, RK_MOUNT=5, RK_YUGG=6;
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
        ui=Math.min(1,Math.min(width/1120f,height/720f));
        if(ui<=0) ui=1;
        w=Math.round(width/ui);
        h=Math.round(height/ui);
        batch.setProjectionMatrix(matrix.setToOrtho2D(0,0,w,h));
        float fx=Gdx.input.getX()/ui;
        float fy=Gdx.input.getY()/ui;
        mx=Math.round(fx);
        my=Math.round(fy);
        tx=(int)Math.floor(cx+(fx-w*.5f)/tile);
        ty=(int)Math.floor(cy+(fy-h*.5f)/tile);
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
        for(int i=0;i<s.length();i++)line+=art.advances[font][s.charAt(i)];
        return line;
    }
    void label(String s,int x,int y,int font,int color){
        labelAlpha(s,x+1,y+1,font,0x080a0e,0.78f);
        labelAlpha(s,x,y,font,color,1f);
    }
    void labelAlpha(String s,int x,int y,int font,int color,float alpha){
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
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
    void zoom(float next){
        float old=tile;
        tile=Math.clamp(next,5f,92f);
        cx+=(mx-w*.5f)*(1/old-1/tile);
        cy+=(my-h*.5f)*(1/old-1/tile);
    }
    void focus(int x,int y){cx=x+.5f;cy=y+.5f;tile=43;}

    void drawScaffoldBody(TextureRegion r, float cxTile, float cyTile, float scale, int tileX, int tileY, int progressPct) {
        int size = Math.max(4, Math.round(tile * scale));
        sprite(r, sx(cxTile) - size / 2f, sy(cyTile) - size / 2f, size, size, 0xd8a868, .44f);
        int px = sx(tileX), py = sy(tileY), tw = Math.max(4, (int) tile);
        frame(px, py, tw, tw, GOLD);
        if (tile >= 16) {
            int bw = Math.max(12, tw - 4);
            box(px + 2, py + tw - 6, bw, 4, INK);
            box(px + 2, py + tw - 6, bw * progressPct / 100, 4, MINT);
        }
    }

    void drawScaffoldTag(int tileX, int tileY, int progressPct) {
        if (tile > 18) {
            tag("ŞANTİYE %" + progressPct, sx(tileX + .5f), sy(tileY - .35f) - 18, GOLD);
        }
    }

    static int terrainHash(int x,int y){
        int h=x*374761393+y*668265263;
        h=(h^(h>>>13))*1274126177;
        return (h^(h>>>16))&0x7fffffff;
    }

    static int terrainVariant(int x,int y){
        int r=terrainHash(x,y)&255;
        double patch=Math.sin(x*.31+y*.19)+Math.cos(x*.17-y*.29);
        if(patch>.75 && r<155)return 2;
        if(patch<-.55 && r<170)return 1;
        return r<145?0:(r<208?1:2);
    }

    private void drawPad(int tileX,int tileY,float alpha){
        if(tile<14)return;
        float size=1.12f*tile;
        sprite(art.buildingPad,sx(tileX-.06f),sy(tileY-.06f),size,size,0xffffff,alpha);
    }

    private void drawShadow(float cxTile,float cyTile,float wTiles,float hTiles,float alpha){
        if(tile<14)return;
        float sw=wTiles*tile, sh=hTiles*tile;
        sprite(art.contactShadow,sx(cxTile)-sw*.5f,sy(cyTile)-sh*.5f,sw,sh,0xffffff,alpha);
    }

    private void drawFoliage(WorldGrid world,int x,int y,boolean rock){
        if(world.hasFlagAt(x,y,FLAG_HAS_BUILDING) || world.hasFlagAt(x,y,FLAG_CAVE_ENTRANCE)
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
        float scale=.50f+((h>>>19&7)*.016f);
        int size=Math.max(4,Math.round(tile*scale));
        sprite(art.foliage[kind],sx(x+.5f+jx)-size/2f,sy(y+.5f+jy)-size/2f,size,size,0xffffff,.93f);
    }

    void renderWorld(int placing){
        WorldGrid world=g.world;
        int left=(int)Math.floor(cx-w*.5/tile)-2, top=(int)Math.floor(cy-h*.5/tile)-2;
        int endX=left+(int)(w/tile)+5,endY=top+(int)(h/tile)+5;
        byte item=world.getSurfaceResourceTypeAt(tx,ty);
        inspection=switch(world.getTerrainAt(tx,ty)){
            case TERRAIN_STONE -> "Kayalık";
            case TERRAIN_DIRT -> "Toprak";
            default -> "Kara bulutlar";
        };
        details="";
        if(item!=0)inspection=getResourceDisplayName(item)+"  × "+world.getSurfaceResourceAmountAt(tx,ty);
        for(int y=top;y<=endY;y++)for(int x=left;x<=endX;x++){
            byte t=world.getTerrainAt(x,y);
            if(t==0)continue;
            int px=sx(x),py=sy(y),tw=sx(x+1)-px,th=sy(y+1)-py;
            boolean rock=t==TERRAIN_STONE;
            if(tile>=14) sprite((rock?art.stones:art.dirts)[terrainVariant(x,y)],px,py,tw,th,0xffffff,1);
            else box(px,py,tw,th,rock?0x323b4a:0x433025);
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
        for(int y=top;y<=endY;y++)for(int x=left;x<=endX;x++){
            byte t=world.getTerrainAt(x,y);
            if(t==0)continue;
            if(grid && tile>=24){
                int px=sx(x),py=sy(y),tw=sx(x+1)-px,th=sy(y+1)-py;
                fill(px,py,tw,1,INK,.65f);
                fill(px,py,1,th,INK,.65f);
            }
            byte k=world.getSurfaceResourceTypeAt(x,y);
            if(k!=0 && (mode==0 || tile>24))unit(art.goods[k],x+.5f,y+.5f,.73f);
            else if(k==0 && mode==0 && tile>=16)drawFoliage(world,x,y,t==TERRAIN_STONE);
        }
        if(mode!=0)fill(0,0,w,h,INK,.62f);

        rCount=0;
        Sites sites=g.sites;
        YuggColonyManager p=g.people;

        // Pass 1: Görünür varlıkları topla ve fare üstü bilgi metnini hesapla
        for(int y=top;y<=endY;y++)for(int x=left;x<=endX;x++){
            if(!world.hasFlagAt(x,y,FLAG_CAVE_ENTRANCE))continue;
            int i=g.mines.getMineSlotAt(x,y);
            boolean mine=i>=0;
            boolean mineBuilt=mine && g.mines.isMineBuilt(i);
            pushRender(RK_CAVE_MINE,y+.5f,x+.5f,x,y);
            if(x==tx && y==ty)inspection=mine?(mineBuilt?"Maden  •  Seviye "+g.mines.getMineLevel(i):"Maden şantiyesi  •  %"+g.mines.buildProgressPercent(i)):"Mağara  •  Maden kur";
        }
        for(int i=0;i<sites.size;i++){
            int x=sites.x[i],y=sites.y[i],kind=sites.type[i];
            if(x==tx && y==ty){
                if(!sites.built[i])inspection=Sites.NAMES[kind]+" şantiyesi  •  %"+sites.buildProgressPercent(i);
                else inspection=kind==Sites.FOUNDRY
                        ?(Sites.NAMES[kind]+" S"+sites.level[i]+(sites.noFuel[i]?"  •  Yakıt yok":""))
                        :Sites.NAMES[kind];
            }
            if(x<left-1 || x>endX+1 || y<top-1 || y>endY+1)continue;
            pushRender(RK_SITE,y+.5f,x+.5f,i,0);
        }
        for(int i=0;i<g.store.getStorageCount();i++){
            int sxPos=g.store.getStorageWorldX(i),syPos=g.store.getStorageWorldY(i);
            byte sLvl=g.store.getStorageLevel(i);
            if(tx==sxPos && ty==syPos){
                if(!g.store.isStorageBuilt(i))inspection="Depo şantiyesi  •  %"+g.store.buildProgressPercent(i);
                else inspection="Depo #"+(i+1)+" (S"+sLvl+")  •  "+g.store.getTotalStoredInSlot(i)+" / "+g.store.getCapacity(i);
            }
            if(sxPos<left-1 || sxPos>endX+1 || syPos<top-1 || syPos>endY+1)continue;
            pushRender(RK_STORAGE,syPos+.5f,sxPos+.5f,i,0);
        }
        for(int i=0;i<g.fauna.size;i++)if(g.fauna.respawn[i]==0){
            int x=g.fauna.x[i],y=g.fauna.y[i];
            if(tx==x && ty==y)inspection=Fauna.name(i)+(g.fauna.order[i]==0?"  •  Avla veya evcilleştir":(g.fauna.order[i]==Fauna.ORDER_TAME?"  •  Evcilleştiriliyor":"  •  Avlanıyor"));
            if(x<left-1 || x>endX+1 || y<top-1 || y>endY+1)continue;
            pushRender(RK_FAUNA,y+.75f,x+.5f,i,0);
        }
        for(int m=0;m<g.fauna.mounts;m++)if(!g.fauna.mountBoarded[m]){
            float mxPos=g.fauna.mountX[m],myPos=g.fauna.mountY[m];
            if(sx(mxPos)<-80 || sx(mxPos)>w+80 || sy(myPos)<-80 || sy(myPos)>h+80)continue;
            pushRender(RK_MOUNT,myPos+.25f,mxPos,m,0);
            if(Math.abs(sx(mxPos)-mx)<tile*.45 && Math.abs(sy(myPos)-my)<tile*.45){
                inspection="Evcil "+Fauna.speciesName(g.fauna.mountSpecies[m])+" #"+(m+1)+"  •  "+Fauna.POLICY_NAMES[g.fauna.mountPolicy[m]]
                        +(g.fauna.mountRider[m]>=0?" (Biniciye yürüyor)":" (Boşta)");
                details=Fauna.speciesTrait(g.fauna.mountSpecies[m])+"   •   Yönetmek için tıkla (veya P)";
            }
        }
        if(tx==32 && ty==32)inspection="Altın sunak";
        if(32>=left-3 && 32<=endX+3 && 32>=top-3 && 32<=endY+3){
            pushRender(RK_ALTAR,32.25f,32.5f,0,0);
        }
        for(int i=0;i<p.getYuggCount();i++){
            float x=p.getTilePosX(i),y=p.getTilePosY(i);
            if(p.isYuggInsideMine(i) || sx(x)<-80 || sx(x)>w+80 || sy(y)<-80 || sy(y)>h+80)continue;
            byte carried=p.getCarriedItemType(i);
            pushRender(RK_YUGG,y+.25f,x,i,0);
            if(Math.abs(sx(x)-mx)<tile*.33 && Math.abs(sy(y)-my)<tile*.33){
                String act=switch(p.getState(i)){
                    case YuggColonyManager.STATE_BUILD_PICKUP, YuggColonyManager.STATE_BUILD_DELIVER, YuggColonyManager.STATE_BUILD_WORK -> "  •  İnşa ediyor";
                    case YuggColonyManager.STATE_SLAG_PICKUP, YuggColonyManager.STATE_SLAG_DROP -> "  •  Cüruf taşıyor";
                    case YuggColonyManager.STATE_NEED_FOOD -> "  •  Yemeğe gidiyor";
                    case YuggColonyManager.STATE_NEED_SLEEP -> p.sleeping[i]?"  •  Uyuyor":"  •  Konuta gidiyor";
                    case YuggColonyManager.STATE_NEED_CALM -> "  •  Sakinleşmeye gidiyor";
                    case YuggColonyManager.STATE_HUNT_WALK -> "  •  Avlanıyor";
                    case YuggColonyManager.STATE_TAME_FEED_PICKUP, YuggColonyManager.STATE_TAME_WALK -> "  •  Evcilleştiriyor";
                    default -> "";
                };
                String mountNote=p.mounted[i]?("  •  "+(p.ridingBeetle[i]?"Taş böceği":"Kaya kertenkelesi")):"";
                inspection="Yugg "+(i+1)+"  •  "+MOODS[p.mood[i]]+mountNote+act+(carried==0?"":"  •  "+getResourceDisplayName(carried)+" × "+p.getCarriedItemAmount(i));
                details="İtaat "+p.obedience[i]+"   Korku "+p.fear[i]+"   Tatmin "+p.satisfaction[i]+"   Açlık "+p.hunger[i]+"   Enerji "+p.energy[i];
            }
        }

        // Pass 1.5: Zemin katmanı (temel pedleri, temas gölgeleri, zemin ışıkları)
        for(int k=0;k<rCount;k++){
            int idx=rOrder[k];
            if(rKind[idx]==RK_SITE){
                int i=rA[idx];
                drawPad(sites.x[i],sites.y[i],sites.built[i]?.78f:.42f);
            } else if(rKind[idx]==RK_STORAGE){
                int i=rA[idx];
                drawPad(g.store.getStorageWorldX(i),g.store.getStorageWorldY(i),g.store.isStorageBuilt(i)?.78f:.42f);
            }
        }
        for(int k=0;k<rCount;k++){
            int idx=rOrder[k];
            switch(rKind[idx]){
                case RK_CAVE_MINE -> {
                    int x=rA[idx],y=rB[idx];
                    int i=g.mines.getMineSlotAt(x,y);
                    if(i>=0 && g.mines.isMineBuilt(i))drawShadow(x+.5f,y+.62f,1.45f,.90f,.80f);
                }
                case RK_SITE -> {
                    int i=rA[idx];
                    if(sites.built[i])drawShadow(sites.x[i]+.5f,sites.y[i]+.62f,1.08f,.72f,.85f);
                }
                case RK_STORAGE -> {
                    int i=rA[idx];
                    if(g.store.isStorageBuilt(i))drawShadow(g.store.getStorageWorldX(i)+.5f,g.store.getStorageWorldY(i)+.64f,1.16f,.78f,.88f);
                }
                case RK_ALTAR -> drawShadow(32.5f,32.15f,3.6f,2.0f,.75f);
            }
        }
        for(int k=0;k<rCount;k++){
            int idx=rOrder[k];
            switch(rKind[idx]){
                case RK_CAVE_MINE -> {
                    int x=rA[idx],y=rB[idx];
                    int i=g.mines.getMineSlotAt(x,y);
                    if(i>=0 && g.mines.isMineBuilt(i)){
                        if(mode==3 && g.hazard[i]!=0)spot(x+.5f,y+.5f,8,TINT[3],1);
                        if(mode==4)spot(x+.5f,y+.5f,5,TINT[4],Math.min(1,g.mines.getTotalInsideWorkersInMine(i)/5f));
                    }
                }
                case RK_SITE -> {
                    int i=rA[idx],x=sites.x[i],y=sites.y[i],kind=sites.type[i];
                    if(sites.built[i]){
                        boolean stuck=sites.slag[i]>=Sites.SLAG_LIMIT;
                        if(kind==Sites.FOUNDRY && (mode==1 || mode==0))spot(x+.5f,y+.5f,mode==1?6:2,TINT[1],.85f);
                        if(mode==3 && stuck)spot(x+.5f,y+.5f,5,TINT[3],1);
                        if(mode==4 && Sites.works(kind) && !sites.paused[i] && !stuck && p.getJobCount(JOB_CRAFTER)>0)
                            spot(x+.5f,y+.5f,4,TINT[4],.75f);
                    }
                }
                case RK_FAUNA -> {
                    int i=rA[idx];
                    if(mode==3)spot(g.fauna.x[i]+.5f,g.fauna.y[i]+.5f,2.5f,TINT[3],.7f);
                }
                case RK_MOUNT -> {
                    int m=rA[idx];
                    spot(g.fauna.mountX[m],g.fauna.mountY[m],1.15f,MINT,.25f);
                }
                case RK_ALTAR -> spot(32.5f,31.4f,3.5f,0xffb62a,.4f);
                case RK_YUGG -> {
                    int i=rA[idx];
                    byte carried=p.getCarriedItemType(i);
                    if(mode==1 || mode==2 && carried!=0 || mode==3 && p.mood[i]!=0 || mode==4 && p.getJobRole(i)!=0)
                        spot(p.getTilePosX(i),p.getTilePosY(i),2.6f,TINT[mode],mode==4?p.obedience[i]/100f:.7f);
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
                        unit(art.cave,x+.5f,y+.5f,1.6f);
                        drawScaffoldBody(art.mines[1],x+.5f,y+.35f,1.5f,x,y,g.mines.buildProgressPercent(i));
                    } else if(i>=0){
                        unit(art.mines[g.mines.getMineLevel(i)],x+.5f,y+.35f,1.5f+(g.mines.getMineLevel(i)-1)/2*.25f);
                    } else {
                        unit(art.cave,x+.5f,y+.5f,1.6f);
                    }
                }
                case RK_SITE -> {
                    int i=rA[idx],x=sites.x[i],y=sites.y[i],kind=sites.type[i];
                    if(!sites.built[i])drawScaffoldBody(art.sites[kind],x+.5f,y+SITE_OFFSET_Y,SITE_SCALE,x,y,sites.buildProgressPercent(i));
                    else unit(art.sites[kind],x+.5f,y+SITE_OFFSET_Y,SITE_SCALE);
                }
                case RK_STORAGE -> {
                    int i=rA[idx],sxPos=g.store.getStorageWorldX(i),syPos=g.store.getStorageWorldY(i);
                    if(!g.store.isStorageBuilt(i))drawScaffoldBody(art.stores[1],sxPos+.5f,syPos+STORAGE_OFFSET_Y,STORAGE_SCALE,sxPos,syPos,g.store.buildProgressPercent(i));
                    else unit(art.stores[g.store.getStorageLevel(i)],sxPos+.5f,syPos+STORAGE_OFFSET_Y,STORAGE_SCALE);
                }
                case RK_ALTAR -> unit(art.altar,32.5f,31.05f,4);
                case RK_FAUNA -> {
                    int i=rA[idx],x=g.fauna.x[i],y=g.fauna.y[i];
                    unit(art.animals[(i%2)*2+(int)(g.time/6%2)],x+.5f,y+.5f,.85f);
                }
                case RK_MOUNT -> {
                    int m=rA[idx];
                    float mxPos=g.fauna.mountX[m],myPos=g.fauna.mountY[m];
                    boolean beetle=g.fauna.mountSpecies[m]==Fauna.SPECIES_BEETLE;
                    unit(art.animals[(beetle?0:2)+(int)(g.time/6%2)],mxPos,myPos,.88f);
                }
                case RK_YUGG -> {
                    int i=rA[idx];
                    float x=p.getTilePosX(i),y=p.getTilePosY(i);
                    byte carried=p.getCarriedItemType(i);
                    if(p.mounted[i])unit(art.animals[(p.ridingBeetle[i]?0:2)+(int)(g.time/6%2)],x,y+.15f,.85f);
                    if(tile<16)box(sx(x),sy(y),3,3,TEXT);
                    else {
                        unit(art.workers[p.sleeping[i]?0:(int)((g.time/4+i)%4)],x,y,.59f);
                        if(carried!=0)unit(art.goods[carried],x-.22f,y-.2f,.34f);
                    }
                }
            }
        }

        // Pass 3: Etiket ve durum göstergelerini tüm çatıların üstünde çiz
        for(int k=0;k<rCount;k++){
            int idx=rOrder[k];
            switch(rKind[idx]){
                case RK_CAVE_MINE -> {
                    int x=rA[idx],y=rB[idx];
                    int i=g.mines.getMineSlotAt(x,y);
                    boolean mine=i>=0;
                    boolean mineBuilt=mine && g.mines.isMineBuilt(i);
                    if(mine && !mineBuilt){
                        drawScaffoldTag(x,y,g.mines.buildProgressPercent(i));
                    } else if(mine){
                        if(tile>18)tag("MADEN",sx(x+.5f),sy(y-.6f)-18,GOLD);
                        else box(sx(x+.5f)-3,sy(y+.5f)-3,7,7,GOLD);
                    } else {
                        if(tile>18)tag("MAĞARA",sx(x+.5f),sy(y-.6f)-18,TEXT);
                        else box(sx(x+.5f)-3,sy(y+.5f)-3,7,7,GOLD);
                    }
                    if(mineBuilt && g.hazard[i]!=0) tag(Game.HAZARDS[g.hazard[i]],sx(x+.5f),sy(y+1.4f),RED);
                }
                case RK_SITE -> {
                    int i=rA[idx],x=sites.x[i],y=sites.y[i],kind=sites.type[i];
                    if(!sites.built[i]){
                        drawScaffoldTag(x,y,sites.buildProgressPercent(i));
                    } else {
                        boolean stuck=sites.slag[i]>=Sites.SLAG_LIMIT;
                        if(stuck || sites.paused[i])tag(stuck?"CÜRUF":"II",sx(x+.5f),sy(y)-20,RED);
                        else if(kind==Sites.FOUNDRY && sites.noFuel[i])tag("YAKIT",sx(x+.5f),sy(y)-20,GOLD);
                    }
                }
                case RK_STORAGE -> {
                    int i=rA[idx],sxPos=g.store.getStorageWorldX(i),syPos=g.store.getStorageWorldY(i);
                    if(!g.store.isStorageBuilt(i))drawScaffoldTag(sxPos,syPos,g.store.buildProgressPercent(i));
                    else if(tile>20)tag("DEPO S"+g.store.getStorageLevel(i),sx(sxPos+.5f),sy(syPos-.4f)-19,BLUE);
                }
                case RK_FAUNA -> {
                    int i=rA[idx],x=g.fauna.x[i],y=g.fauna.y[i];
                    if(g.fauna.order[i]!=0 && tile>16)
                        tag(g.fauna.order[i]==Fauna.ORDER_TAME?"EVCİL":"AV",sx(x+.5f),sy(y-.25f)-18,g.fauna.order[i]==Fauna.ORDER_TAME?MINT:RED);
                }
                case RK_MOUNT -> {
                    int m=rA[idx];
                    float mxPos=g.fauna.mountX[m],myPos=g.fauna.mountY[m];
                    if(tile>22)tag("BİNEK",sx(mxPos),sy(myPos-.4f)-18,g.fauna.mountPolicy[m]==Fauna.POLICY_PEN?GOLD:MINT);
                }
                case RK_YUGG -> {
                    int i=rA[idx];
                    float x=p.getTilePosX(i),y=p.getTilePosY(i);
                    if(tile>=16 && (p.mood[i]!=0 || p.sleeping[i]))
                        center(p.sleeping[i]?"z":"!",sx(x),sy(y-.7f),SMALL,p.sleeping[i]?BLUE:RED);
                }
            }
        }
        vfx.renderParticles(this);
        vfx.renderFloats(this);
        int fpx=sx(tx),fpy=sy(ty),ftw=sx(tx+1)-fpx,fth=sy(ty+1)-fpy;
        if(placing==PLACE_STORAGE){
            unit(art.stores[1],tx+.5f,ty+STORAGE_OFFSET_Y,STORAGE_SCALE);
            frame(fpx,fpy,ftw,fth,g.store.canBuildStorage(g,tx,ty)?MINT:RED);
        } else if(placing>=0) {
            unit(art.sites[placing],tx+.5f,ty+SITE_OFFSET_Y,SITE_SCALE);
            frame(fpx,fpy,ftw,fth,g.sites.valid(g,placing,tx,ty)?MINT:RED);
        } else if(tile>18 && mx>0 && my>0 && g.mines.getMineSlotAt(tx,ty)<0)frame(fpx,fpy,ftw,fth,TEXT);
    }
}

package com.yugglord.preview;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.graphics.g2d.*;
import com.badlogic.gdx.math.Matrix4;
import com.yugglord.world.*;
import static com.yugglord.world.TileConstants.*;
import static com.yugglord.preview.Art.*;

class Playfield extends ApplicationAdapter {
    static final int INK=0x161b23, NAVY=0x222832, RIM=0x7c5f3d, GOLD=0xe8c482,
            MINT=0x6fd4a8, TEXT=0xf0e8d8, MUTED=0xa3a9b3, RED=0xe67260, BLUE=0x92c0e6,
            BAR_GOLD=0xd29e62, RITUAL=0xd29ef5;
    static final int PLACE_STORAGE = 100, PLACE_CHANNEL = 101, PLACE_TRAIN = 102;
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

    void layout(){
        int width=Gdx.graphics.getWidth(),height=Gdx.graphics.getHeight();
        ui=Math.min(1,Math.min(width/1120f,height/720f));
        if(ui<=0) ui=1;
        w=Math.round(width/ui);
        h=Math.round(height/ui);
        batch.setProjectionMatrix(matrix.setToOrtho2D(0,0,w,h));
        mx=(int)(Gdx.input.getX()/ui);
        my=(int)(Gdx.input.getY()/ui);
        tx=(int)Math.floor(cx+(mx-w*.5f)/tile);
        ty=(int)Math.floor(cy+(my-h*.5f)/tile);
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

    void drawScaffold(TextureRegion r, float cxTile, float cyTile, float scale, int tileX, int tileY, int progressPct) {
        int size = Math.max(4, Math.round(tile * scale));
        sprite(r, sx(cxTile) - size / 2f, sy(cyTile) - size / 2f, size, size, 0xd8a868, .44f);
        int px = sx(tileX), py = sy(tileY), tw = Math.max(4, (int) tile);
        frame(px, py, tw, tw, GOLD);
        if (tile >= 16) {
            int bw = Math.max(12, tw - 4);
            box(px + 2, py + tw - 6, bw, 4, INK);
            box(px + 2, py + tw - 6, bw * progressPct / 100, 4, MINT);
        }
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

    private void drawFoliage(WorldGrid world,int x,int y,boolean rock){
        if(world.hasFlagAt(x,y,FLAG_HAS_BUILDING) || world.hasFlagAt(x,y,FLAG_CAVE_ENTRANCE)
                || (Math.abs(x-32)<=1 && y>=30 && y<=33) || g.routes.occupied(x,y))return;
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

        for(int y=top;y<=endY;y++)for(int x=left;x<=endX;x++){
            if(!world.hasFlagAt(x,y,FLAG_CAVE_ENTRANCE))continue;
            int i=g.mines.getMineSlotAt(x,y);
            boolean mine=i>=0;
            boolean mineBuilt=mine && g.mines.isMineBuilt(i);
            if(mode==3 && mineBuilt && g.hazard[i]!=0)spot(x+.5f,y+.5f,8,TINT[3],1);
            if(mode==4 && mineBuilt)spot(x+.5f,y+.5f,5,TINT[4],Math.min(1,g.mines.getTotalInsideWorkersInMine(i)/5f));
            if(mine && !mineBuilt){
                unit(art.cave,x+.5f,y+.5f,1.6f);
                drawScaffold(art.mines[1],x+.5f,y+.35f,1.5f,x,y,g.mines.buildProgressPercent(i));
            } else if(mine){
                unit(art.mines[g.mines.getMineLevel(i)],x+.5f,y+.35f,1.5f+(g.mines.getMineLevel(i)-1)/2*.25f);
                if(tile>18)tag("MADEN",sx(x+.5f),sy(y-.6f)-18,GOLD);
                else box(sx(x+.5f)-3,sy(y+.5f)-3,7,7,GOLD);
            } else {
                unit(art.cave,x+.5f,y+.5f,1.6f);
                if(tile>18)tag("MAĞARA",sx(x+.5f),sy(y-.6f)-18,TEXT);
                else box(sx(x+.5f)-3,sy(y+.5f)-3,7,7,GOLD);
            }
            if(mineBuilt && g.hazard[i]!=0) tag(Game.HAZARDS[g.hazard[i]],sx(x+.5f),sy(y+1.4f),RED);
            if(x==tx && y==ty)inspection=mine?(mineBuilt?"Maden  •  Seviye "+g.mines.getMineLevel(i):"Maden şantiyesi  •  %"+g.mines.buildProgressPercent(i)):"Mağara  •  Maden kur";
        }
        Sites sites=g.sites;
        for(int i=0;i<sites.size;i++){
            int x=sites.x[i],y=sites.y[i],kind=sites.type[i];
            if(!sites.built[i]){
                drawScaffold(art.sites[kind],x+.5f,y+.4f,1.35f,x,y,sites.buildProgressPercent(i));
                if(x==tx && y==ty)inspection=Sites.NAMES[kind]+" şantiyesi  •  %"+sites.buildProgressPercent(i);
                continue;
            }
            boolean stuck=sites.slag[i]>=Sites.SLAG_LIMIT;
            if(kind==Sites.FOUNDRY && (mode==1 || mode==0))spot(x+.5f,y+.5f,mode==1?6:2,TINT[1],.85f);
            if(mode==3 && stuck)spot(x+.5f,y+.5f,5,TINT[3],1);
            if(mode==4 && Sites.works(kind) && !sites.paused[i] && !stuck && g.people.getJobCount(JOB_CRAFTER)>0)
                spot(x+.5f,y+.5f,4,TINT[4],.75f);
            unit(art.sites[kind],x+.5f,y+.4f,1.35f);
            if(stuck || sites.paused[i])tag(stuck?"CÜRUF":"II",sx(x+.5f),sy(y)-20,RED);
            else if(kind==Sites.FOUNDRY && sites.noFuel[i])tag("YAKIT",sx(x+.5f),sy(y)-20,GOLD);
            if(x==tx && y==ty)inspection=kind==Sites.FOUNDRY
                    ?(Sites.NAMES[kind]+" S"+sites.level[i]+(sites.noFuel[i]?"  •  Yakıt yok":""))
                    :Sites.NAMES[kind];
        }
        for(int i=0;i<g.store.getStorageCount();i++){
            int sxPos=g.store.getStorageWorldX(i),syPos=g.store.getStorageWorldY(i);
            byte sLvl=g.store.getStorageLevel(i);
            if(!g.store.isStorageBuilt(i)){
                drawScaffold(art.stores[1],sxPos+.5f,syPos+.45f,1.5f,sxPos,syPos,g.store.buildProgressPercent(i));
                if(tx==sxPos && ty==syPos)
                    inspection="Depo şantiyesi  •  %"+g.store.buildProgressPercent(i);
                continue;
            }
            unit(art.stores[sLvl],sxPos+.5f,syPos+.45f,1.5f);
            if(tile>20)tag("DEPO S"+sLvl,sx(sxPos+.5f),sy(syPos-.4f)-19,BLUE);
            if(tx==sxPos && ty==syPos)
                inspection="Depo #"+(i+1)+" (S"+sLvl+")  •  "+g.store.getTotalStoredInSlot(i)+" / "+g.store.getCapacity(i);
        }
        for(int i=0;i<g.fauna.size;i++)if(g.fauna.respawn[i]==0){
            int x=g.fauna.x[i],y=g.fauna.y[i];
            unit(art.animals[(i%2)*2+(int)(g.time/6%2)],x+.5f,y+.5f,.85f);
            if(g.fauna.order[i]!=0 && tile>16)
                tag(g.fauna.order[i]==Fauna.ORDER_TAME?"EVCİL":"AV",sx(x+.5f),sy(y-.25f)-18,g.fauna.order[i]==Fauna.ORDER_TAME?MINT:RED);
            if(mode==3)spot(x+.5f,y+.5f,2.5f,TINT[3],.7f);
            if(tx==x && ty==y)inspection=Fauna.name(i)+(g.fauna.order[i]==0?"  •  Avla veya evcilleştir":(g.fauna.order[i]==Fauna.ORDER_TAME?"  •  Evcilleştiriliyor":"  •  Avlanıyor"));
        }
        for(int m=0;m<g.fauna.mounts;m++)if(!g.fauna.mountBoarded[m]){
            float mxPos=g.fauna.mountX[m],myPos=g.fauna.mountY[m];
            boolean beetle=g.fauna.mountSpecies[m]==Fauna.SPECIES_BEETLE;
            spot(mxPos,myPos,1.15f,MINT,.25f);
            unit(art.animals[(beetle?0:2)+(int)(g.time/6%2)],mxPos,myPos,.88f);
            if(tile>22)tag("BİNEK",sx(mxPos),sy(myPos-.4f)-18,g.fauna.mountPolicy[m]==Fauna.POLICY_PEN?GOLD:MINT);
            if(Math.abs(sx(mxPos)-mx)<tile*.45 && Math.abs(sy(myPos)-my)<tile*.45){
                inspection="Evcil "+Fauna.speciesName(g.fauna.mountSpecies[m])+" #"+(m+1)+"  •  "+Fauna.POLICY_NAMES[g.fauna.mountPolicy[m]]
                        +(g.fauna.mountRider[m]>=0?" (Biniciye yürüyor)":" (Boşta)");
                details=Fauna.speciesTrait(g.fauna.mountSpecies[m])+"   •   Yönetmek için tıkla (veya P)";
            }
        }
        drawRoutes();
        drawPeople(true);
        spot(32.5f,31.4f,3.5f,0xffb62a,.4f);
        unit(art.altar,32.5f,31.05f,4);
        if(tx==32 && ty==32)inspection="Altın sunak";
        drawPeople(false);
        vfx.renderParticles(this);
        vfx.renderFloats(this);
        if(placing==PLACE_STORAGE){
            unit(art.stores[1],tx+.5f,ty+.45f,1.5f);
            frame(sx(tx),sy(ty),(int)tile,(int)tile,g.store.canBuildStorage(g,tx,ty)?MINT:RED);
        } else if(placing==PLACE_CHANNEL || placing==PLACE_TRAIN){
            int kind=placing==PLACE_CHANNEL?Routes.CHANNEL:Routes.TRAIN;
            boolean ok=g.routes.isDrawing()
                    ?(g.routes.canExtendDraw(g,tx,ty)
                        || (tx==g.routes.draftTileX(g.routes.draftLength()-1)
                            && ty==g.routes.draftTileY(g.routes.draftLength()-1)))
                    :g.routes.canStartDraw(g,kind,tx,ty);
            frame(sx(tx),sy(ty),Math.max(4,(int)tile),Math.max(4,(int)tile),ok?MINT:RED);
        } else if(placing>=0) {
            unit(art.sites[placing],tx+.5f,ty+.4f,1.35f);
            frame(sx(tx),sy(ty),(int)tile,(int)tile,g.sites.valid(g,placing,tx,ty)?MINT:RED);
        } else if(tile>18 && mx>0 && my>0 && g.mines.getMineSlotAt(tx,ty)<0)frame(sx(tx),sy(ty),(int)tile,(int)tile,TEXT);
    }
    private void drawPeople(boolean behind){
        YuggColonyManager p=g.people;
        for(int i=0;i<p.getYuggCount();i++){
            float x=p.getTilePosX(i),y=p.getTilePosY(i);
            if(p.isYuggInsideMine(i) || (y<32)!=behind || sx(x)<-80 || sx(x)>w+80 || sy(y)<-80 || sy(y)>h+80)continue;
            byte item=p.getCarriedItemType(i);
            if(mode==1 || mode==2 && item!=0 || mode==3 && p.mood[i]!=0 || mode==4 && p.getJobRole(i)!=0)
                spot(x,y,2.6f,TINT[mode],mode==4?p.obedience[i]/100f:.7f);
            if(p.mounted[i])unit(art.animals[(p.ridingBeetle[i]?0:2)+(int)(g.time/6%2)],x,y+.15f,.85f);
            if(tile<16)box(sx(x),sy(y),3,3,TEXT);
            else {
                unit(art.workers[p.sleeping[i]?0:(int)((g.time/4+i)%4)],x,y,.59f);
                if(item!=0)unit(art.goods[item],x-.22f,y-.2f,.34f);
                if(p.mood[i]!=0 || p.sleeping[i])center(p.sleeping[i]?"z":"!",sx(x),sy(y-.7f),SMALL,p.sleeping[i]?BLUE:RED);
            }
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
                inspection="Yugg "+(i+1)+"  •  "+MOODS[p.mood[i]]+mountNote+act+(item==0?"":"  •  "+getResourceDisplayName(item)+" × "+p.getCarriedItemAmount(i));
                details="İtaat "+p.obedience[i]+"   Korku "+p.fear[i]+"   Tatmin "+p.satisfaction[i]+"   Açlık "+p.hunger[i]+"   Enerji "+p.energy[i];
            }
        }
    }

    private static int neighborMask(int ax, int ay, int bx, int by) {
        if (by == ay - 1) return 1;
        if (bx == ax + 1) return 2;
        if (by == ay + 1) return 4;
        if (bx == ax - 1) return 8;
        return 0;
    }

    private void drawRoutes(){
        Routes r=g.routes;
        for(int i=0;i<Routes.LIMIT;i++)if(r.mode[i]!=0 && r.length(i)>0){
            boolean rail=r.mode[i]==Routes.TRAIN;
            boolean builtLine=r.isBuilt(i);
            int lenTiles=r.length(i);
            TextureRegion[] sheet=rail?art.railTiles:art.channelTiles;
            boolean onTrack=false;
            for(int k=0;k<=lenTiles;k++){
                int ax=r.tileX(i,k),ay=r.tileY(i,k);
                if(tx==ax && ty==ay)onTrack=true;
                int m=0;
                if(k>0)m|=neighborMask(ax,ay,r.tileX(i,k-1),r.tileY(i,k-1));
                if(k<lenTiles)m|=neighborMask(ax,ay,r.tileX(i,k+1),r.tileY(i,k+1));
                int px=sx(ax),py=sy(ay),tw=sx(ax+1)-px,th=sy(ay+1)-py;
                boolean tileDone=r.isTileBuilt(i,k);
                if(tile>=10 && m>0){
                    if(tileDone) sprite(sheet[m],px,py,tw,th,0xffffff,1f);
                    else {
                        sprite(sheet[m],px,py,tw,th,0xe8b870,.42f);
                        if(tile>=20){
                            int st=Math.max(2,tw/12);
                            fill(px+2,py+2,st,st,GOLD,.75f);
                            fill(px+tw-st-2,py+2,st,st,GOLD,.75f);
                            fill(px+2,py+th-st-2,st,st,GOLD,.75f);
                            fill(px+tw-st-2,py+th-st-2,st,st,GOLD,.75f);
                        }
                    }
                }else{
                    fill(px,py,Math.max(2,tw),Math.max(2,th),tileDone?(rail?0x8e9db3:0xc98a4b):0xd8a868,tileDone?.95f:.45f);
                }
                if(mode==2 && k<lenTiles)spot(ax+.5f,ay+.5f,1.8f,TINT[2],r.amount[i]>0?.75f:.22f);
            }
            if(!builtLine){
                int fx=r.buildFrontierX(i),fy=r.buildFrontierY(i);
                int pct=r.buildProgressPercent(i);
                int bw=Math.max(18,Math.round(tile*.85f)),bx=sx(fx+.5f)-bw/2,by=sy(fy+.88f);
                if(tile>=16){
                    box(bx,by,bw,5,INK);
                    box(bx,by,bw*pct/100,5,GOLD);
                }
                if(tile>=18)tag("İNŞA %"+pct,sx(fx+.5f),sy(fy-.45f)-18,GOLD);
                if(onTrack && g.mines.getMineSlotAt(tx,ty)<0 && g.store.getStorageSlotAt(tx,ty)<0 && g.sites.at(tx,ty)<0){
                    inspection=(rail?"Ray hattı şantiyesi":"Döküm kanalı şantiyesi")+" #"+(i+1)+"  •  %"+pct;
                    details="Yugg'lar kare kare inşa ediyor   •   Tıkla: Detay / İptal";
                }
                continue;
            }
            float x=r.wx(i,r.position[i])+.5f,y=r.wy(i,r.position[i])+.5f;
            if(rail){
                unit(art.wagon,x,y,.88f);
                if(r.crewAssigned[i]>0)unit(art.workers[(int)((g.time/5+i)%4)],x+.18f,y-.26f,.36f);
                if(tile>=18){
                    int fp=r.fuelPercent(i);
                    int bw=Math.max(16,Math.round(tile*.7f)),bx=sx(x)-bw/2,by=sy(y+.46f);
                    box(bx,by,bw,4,INK);
                    box(bx,by,bw*fp/100,4,fp>35?MINT:(fp>10?GOLD:RED));
                }
                if(r.state[i]==Routes.STATE_WAIT_CREW && tile>=16)
                    tag("EKİP "+r.crewAssigned[i]+"/"+Routes.CREW,sx(x),sy(y-.65f)-18,RED);
                else if(r.state[i]==Routes.STATE_WAIT_FUEL && tile>=16)
                    tag("YAKIT YOK",sx(x),sy(y-.65f)-18,RED);
                else if(r.state[i]==Routes.STATE_RETURNING && tile>=22)
                    tag("DÖNÜŞ",sx(x),sy(y-.65f)-18,BLUE);
            }
            if(r.amount[i]>0)unit(art.goods[r.item[i]],x,y-(rail?.27f:0),.5f);
            if(Math.abs(sx(x)-mx)<tile*.5 || onTrack){
                if(Math.abs(sx(x)-mx)<tile*.5 && Math.abs(sy(y)-my)<tile*.5 || (onTrack && g.mines.getMineSlotAt(tx,ty)<0 && g.store.getStorageSlotAt(tx,ty)<0 && g.sites.at(tx,ty)<0)){
                    inspection=(rail?"Vagon":"Döküm kanalı")+" #"+(i+1)+"  •  "+(r.amount[i]==0?"Boş":getResourceDisplayName(r.item[i])+" × "+r.amount[i]);
                    details=(rail?(Routes.STATE_NAMES[r.state[i]]+"  •  Ekip "+r.crewAssigned[i]+"/"+Routes.CREW+"  •  Yakıt %"+r.fuelPercent(i)+" ("+r.fuelConsumed[i]+" harcandı)"):Routes.STATE_NAMES[r.state[i]])+"  •  Ulaşan "+r.delivered[i];
                }
            }
        }
        if(r.isDrawing()){
            boolean rail=r.draftKind()==Routes.TRAIN;
            int col=rail?GOLD:MINT;
            TextureRegion[] sheet=rail?art.railTiles:art.channelTiles;
            int n=r.draftLength();
            for(int k=0;k<n;k++){
                int ax=r.draftTileX(k),ay=r.draftTileY(k);
                int m=0;
                if(k>0)m|=neighborMask(ax,ay,r.draftTileX(k-1),r.draftTileY(k-1));
                if(k<n-1)m|=neighborMask(ax,ay,r.draftTileX(k+1),r.draftTileY(k+1));
                int px=sx(ax),py=sy(ay),tw=sx(ax+1)-px,th=sy(ay+1)-py;
                if(tile>=10 && m>0) sprite(sheet[m],px,py,tw,th,col,.82f);
                else fill(px,py,Math.max(3,tw),Math.max(3,th),col,.7f);
            }
            int hx=r.draftTileX(n-1),hy=r.draftTileY(n-1);
            int tw=Math.max(4,(int)tile);
            frame(sx(r.draftTileX(0)),sy(r.draftTileY(0)),tw,tw,GOLD);
            frame(sx(hx),sy(hy),tw,tw,col);
            if(r.canCommitDraw(g))tag("BAĞLA",sx(hx+.5f),sy(hy-.35f)-18,MINT);
        }
    }
}

package com.yugglord.preview;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.backends.lwjgl3.*;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.ScreenUtils;
import com.yugglord.core.SimulationEngine;
import com.yugglord.world.*;
import java.io.IOException;
import java.nio.file.*;
import static com.badlogic.gdx.Input.Keys.*;
import static com.yugglord.preview.Art.*;
import static com.yugglord.world.TileConstants.*;
import static com.yugglord.world.MineManager.*;

public final class MapPreviewApp extends Playfield {
    private static final Path SAVE=Path.of(System.getProperty("jpackage.app-path","YuggLord.exe"))
            .toAbsolutePath().getParent().resolve("saves/colony.dat");
    private static final int WORK=1, BUILD=2, STOCK=3, HELP=4, MINE=5, SITE=6, ANIMAL=7, CAVE=8, MOUNTS=9, ROUTE=10;
    private static final String[] JOBS={"Boşta","Bakır","Mermer","Bazalt","Mantar","Sunak taşıyıcısı",
            "Madenci","Maden taşıyıcısı","Üretim işçisi","Lokomotifçi","Avcı / Bakıcı"};
    private final SimulationEngine engine=new SimulationEngine();
    private int panel,placing=-1,selected,dropdown=-1,caveX,caveY;
    private int px=18,py=82,dragX,dragY;
    private boolean clicked,dragging,menu=true,win,overPanel;
    private String notice="";
    private float lifetime;
    private int capture=-1;
    private boolean checkIntro,introActive;
    private int introCapture;
    private IntroScreen intro;
    private boolean resume,muted;
    private final com.badlogic.gdx.audio.Sound[] sounds=new com.badlogic.gdx.audio.Sound[4];

    private void cue(int id){
        if(!muted && sounds[id]!=null)sounds[id].play(.32f);
    }


    public static void main(String[] args){
        Lwjgl3ApplicationConfiguration cfg=new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Yugg Lord");
        cfg.setWindowedMode(1280,760);
        cfg.setWindowSizeLimits(880,560,-1,-1);

        cfg.setForegroundFPS(60);
        cfg.setWindowIcon("assets/textures/altar_golden_128.png");
        MapPreviewApp app=new MapPreviewApp();
        if(args.length>0){
            switch(args[0]){
                case "--check" -> {app.capture=0;cfg.setInitialVisible(false);}
                case "--intro-check" -> {app.checkIntro=true;cfg.setInitialVisible(false);}
            }
        }
        new Lwjgl3Application(app,cfg);
    }

    @Override public void create(){
        try { art=new Art(); } catch(IOException ex){throw new IllegalStateException(ex);}
        batch=new SpriteBatch(8191);
        g=new Game(0);
        String[] names={"tap","stone","offering","ascent"};
        for(int i=0;i<names.length;i++) sounds[i]=Gdx.audio.newSound(Gdx.files.internal("assets/sound/"+names[i]+".wav"));
        muted=capture>=0 || checkIntro;
        engine.registerSystem(t->{
            if(win || g.gameOver)return;
            int n=g.demand.level();
            g.tick();
            if(g.gameOver){
                resume=false;
                open(0);
                cue(1);
                vfx.addShake(0.85f);
                return;
            }
            if(n!=g.demand.level()){
                win=g.demand.level()==DivineDemand.ASCENSION;
                cue(win?3:2);
            }
        });
        Gdx.input.setInputProcessor(new InputAdapter(){
            @Override public boolean scrolled(float x,float y){
                if(!introActive && !menu && !win && !g.gameOver && !g.demand.hasPendingBlessingChoice())zoom(tile*(float)Math.pow(1.18,-y));
                return true;
            }
        });
        if(capture<0){
            intro=new IntroScreen(art,batch,!checkIntro,new IntroScreen.Listener(){
                @Override public void onTap(){cue(0);}
                @Override public boolean isMuted(){return muted;}
                @Override public void setMuted(boolean m){muted=m;}
                @Override public boolean isGridEnabled(){return grid;}
                @Override public void setGridEnabled(boolean e){grid=e;}
            });
            introActive=true;
            intro.show();
        }
    }

    private void start(Game next){
        g=next;
        win=false;
        selected=0;
        notice="";
        lifetime=0;
        vfx.clear();
        shakePxX=0;
        shakePxY=0;
        focus(32,32);
        menu=false;
        resume=!next.gameOver;
        mode=0;
        open(0);
        engine.getClock().setPaused(false);
        engine.getClock().setSpeedMultiplier(1);
    }

    private static String formatTime(int seconds){
        return String.format("%d:%02d",seconds/60,seconds%60);
    }
    private void flash(String text){notice=text;lifetime=3;}
    private void save(){
        try{
            Files.createDirectories(SAVE.getParent());
            GameSave.write(g,SAVE);
            flash("Koloni kaydedildi");
        }catch(IOException e){flash("Kayıt yazılamadı");e.printStackTrace();}
    }

    private void load(){
        try{start(GameSave.read(SAVE));flash("Kayıt yüklendi");}
        catch(IOException | RuntimeException e){flash("Kayıt okunamadı");e.printStackTrace();}
    }

    @Override public void dispose(){
        if(intro!=null){
            intro.hide();
            intro.dispose();
            intro=null;
        }
        for(var sound:sounds)if(sound!=null)sound.dispose();
        batch.dispose();
        art.texture.dispose();
    }

    @Override public void resize(int width,int height){
        if(intro!=null)intro.resize(width,height);
    }

    @Override public void pause(){
        if(introActive && intro!=null)intro.pause();
    }

    @Override public void resume(){
        if(introActive && intro!=null)intro.resume();
    }

    private void leaveIntro(){
        if(!introActive)return;
        introActive=false;
        if(intro!=null)intro.hide();
        Gdx.gl.glViewport(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
    }

    private void returnToIntroMenu(){
        if(intro==null)return;
        introActive=true;
        intro.openAtMenu();
    }
    private boolean key(int code){return Gdx.input.isKeyJustPressed(code);}
    private boolean held(int code){return Gdx.input.isKeyPressed(code);}
    private boolean hover(int x,int y,int a,int b){return mx>=x && mx<x+a && my>=y && my<y+b;}
    private boolean hit(int x,int y,int a,int b){
        if(!clicked || !hover(x,y,a,b))return false;
        clicked=false;
        cue(0);
        return true;
    }
    private void card(int x,int y,int a,int b){
        fill(x+4,y+5,a,b,0x02040b,.5f);
        fill(x,y,a,b,INK,.975f);
        frame(x,y,a,b,RIM);
        box(x,y,30,2,GOLD);
        box(x+a-30,y,30,2,GOLD);
    }
    private boolean button(String text,int x,int y,int a,int b,int color){
        boolean hover=hover(x,y,a,b);
        box(x,y,a,b,hover?color:0x203045);
        frame(x,y,a,b,hover?TEXT:RIM);
        center(text,x+a/2,y+b/2-9,SMALL,hover?INK:color);
        return hit(x,y,a,b);
    }
    private void bar(int x,int y,int a,int value,int max,int color){
        box(x,y,a,5,RIM);
        box(x,y,a*Math.min(value,max)/Math.max(1,max),5,color);
    }
    private void open(int tab){
        if(g!=null)g.routes.cancelDraw();
        panel=tab;
        placing=dropdown=-1;
        px=18;
        py=82;
        dragging=false;
    }

    private void startRouteDraw(int kind,int startX,int startY){
        if(g.demand.level()<kind+1){
            flash((kind+1)+". sunu tamamlanmalı");
            return;
        }
        open(0);
        placing=kind==Routes.CHANNEL?PLACE_CHANNEL:PLACE_TRAIN;
        if(startX>=0 && !g.routes.beginDraw(g,kind,startX,startY)){
            flash("Bu yapıdan hat başlatılamıyor");
            placing=-1;
        }
    }

    private boolean stepDraftToward(int targetX,int targetY){
        if(!g.routes.isDrawing())return false;
        boolean moved=false;
        for(int step=0;step<64;step++){
            int len=g.routes.draftLength();
            int lx=g.routes.draftTileX(len-1),ly=g.routes.draftTileY(len-1);
            if(lx==targetX && ly==targetY)break;
            int dx=Integer.compare(targetX,lx),dy=Integer.compare(targetY,ly);
            boolean stepped=false;
            if(Math.abs(targetX-lx)>=Math.abs(targetY-ly)){
                if(dx!=0 && g.routes.extendDraw(g,lx+dx,ly))stepped=true;
                else if(dy!=0 && g.routes.extendDraw(g,lx,ly+dy))stepped=true;
            }else{
                if(dy!=0 && g.routes.extendDraw(g,lx,ly+dy))stepped=true;
                else if(dx!=0 && g.routes.extendDraw(g,lx+dx,ly))stepped=true;
            }
            if(!stepped)break;
            moved=true;
            if(g.routes.canCommitDraw(g))break;
        }
        return moved;
    }

    private void commitRouteDraw(){
        int kind=g.routes.draftKind();
        int slot=g.routes.commitDraw(g);
        if(slot>=0){
            cue(1);
            selected=slot;
            open(ROUTE);
            flash((kind==Routes.TRAIN?"Ray hattı":"Döküm kanalı")+" kuruldu");
        }else{
            flash("Yeterli bazalt ve bakır yok");
        }
    }

    private void layDemoRail(int sx,int sy,int dx,int dy){
        int maxCells=g.world.getLoadedChunkCount()*TILES_PER_CHUNK;
        int[] qx=new int[maxCells],qy=new int[maxCells],par=new int[maxCells];
        var seen=new java.util.HashSet<Long>();
        int[] dxs={1,-1,0,0},dys={0,0,1,-1};
        qx[0]=sx;qy[0]=sy;par[0]=-1;
        seen.add((((long)sx)<<32)|(sy&0xffffffffL));
        int tail=1,found=-1;
        for(int head=0;head<tail && found<0;head++){
            for(int d=0;d<4;d++){
                int nx=qx[head]+dxs[d],ny=qy[head]+dys[d];
                if(nx==dx && ny==dy){
                    qx[tail]=nx;qy[tail]=ny;par[tail]=head;found=tail++;break;
                }
                long key=(((long)nx)<<32)|(ny&0xffffffffL);
                if(seen.contains(key) || !g.routes.canLayIntermediate(g,nx,ny))continue;
                seen.add(key);
                qx[tail]=nx;qy[tail]=ny;par[tail++]=head;
            }
        }
        if(found<0)return;
        int n=0;
        for(int p=found;p>=0;p=par[p])n++;
        int[] pathX=new int[n],pathY=new int[n];
        for(int p=found;p>=0;p=par[p]){pathX[--n]=qx[p];pathY[n]=qy[p];}
        g.routes.buildPath(g,Routes.TRAIN,pathX,pathY);
    }

    private void keys(float dt){
        float speed=(held(SHIFT_LEFT)?910:440)*dt/tile;
        if(held(A)||held(LEFT))cx-=speed;
        if(held(D)||held(RIGHT))cx+=speed;
        if(held(W)||held(UP))cy-=speed;
        if(held(S)||held(DOWN))cy+=speed;
        if(key(SPACE))engine.getClock().setPaused(!engine.getClock().isPaused());
        if(key(F11))debug=!debug;
        if(key(G))grid=!grid;
        if(key(V)){muted=!muted;flash(muted?"Ses kapalı":"Ses açık");}
        if(key(M))tile=tile<18?43:9;
        if(key(H))mode=(mode+1)%MODES.length;
        if(key(HOME))focus(32,32);
        if(key(C))cave(0,0);
        if(key(N))cave(g.newestX,g.newestY);
        if(key(F5))save();
        if(key(TAB))open(panel==WORK?0:WORK);
        if(key(B))open(panel==BUILD?0:BUILD);
        if(key(I)){if(selected<0||selected>=g.store.getStorageCount())selected=0;open(panel==STOCK?0:STOCK);}
        if(key(P))open(panel==MOUNTS?0:MOUNTS);
        if(key(F1))open(panel==HELP?0:HELP);
        if(key(ESCAPE)){
            if(dropdown>=0)dropdown=-1;
            else if(placing>=0 || panel!=0)open(0);
            else menu=true;
        }
        if(key(BACKSPACE) && g.routes.isDrawing())g.routes.undoDrawStep();
        if(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT))open(0);
    }
    private void cave(int a,int b){
        int cell=g.world.getChunk(a,b).getCaveTileIndex(0);
        caveX=a*64+(cell&63);
        caveY=b*64+(cell>>6);
        focus(caveX,caveY);
        inspectCave();
    }
    private void inspectCave(){
        selected=g.mines.getMineSlotAt(caveX,caveY);
        open(selected<0?CAVE:MINE);
    }

    @Override public void render(){
        float dt=Math.min(.2f,Gdx.graphics.getDeltaTime());
        if(Gdx.graphics.getWidth()<1 || Gdx.graphics.getHeight()<1)return;
        if(introActive && intro!=null){
            if(checkIntro){
                float[] times={1.0f,5.8f,9.0f,15.0f};
                intro.renderAt(times[introCapture]);
                captureImage("intro"+introCapture+".png");
                if(++introCapture==times.length)Gdx.app.exit();
            }else{
                intro.render(dt);
                int act=intro.pollAction();
                if(act==IntroScreen.ACTION_NEW_GAME){
                    leaveIntro();
                    menu=true;
                }else if(act==IntroScreen.ACTION_CONTINUE){
                    leaveIntro();
                    if(resume)menu=false;
                    else if(Files.isRegularFile(SAVE))load();
                    else{menu=true;flash("Kayıt bulunamadı • Yeni oyun için bir Lord seç");}
                }
            }
            return;
        }
        lifetime-=dt;
        clicked=Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
        if(!menu && !win && !g.gameOver && !g.demand.hasPendingBlessingChoice()){
            keys(dt);
            if(!menu && capture<0)engine.update(dt);
        }
        layout();
        vfx.consumeEvents(g,capture<0 && !menu);
        int left=(int)Math.floor(cx-w*.5/tile)-2, top=(int)Math.floor(cy-h*.5/tile)-2;
        int endX=left+(int)(w/tile)+5, endY=top+(int)(h/tile)+5;
        boolean simRunning=!menu && !win && !g.gameOver && !g.demand.hasPendingBlessingChoice()
                && !engine.getClock().isPaused() && capture<0;
        if(capture<0 && !menu){
            vfx.update(g,dt,left,top,endX,endY,simRunning);
        }
        shakePxX=(menu || capture>=0)?0f:vfx.shakeX();
        shakePxY=(menu || capture>=0)?0f:vfx.shakeY();
        ScreenUtils.clear(.033f,.047f,.078f,1f);
        batch.begin();
        renderWorld(menu?-1:placing);
        if(menu)selection();
        else if(g.gameOver)defeat();
        else if(win)victory();
        else if(g.demand.hasPendingBlessingChoice()){
            hud();
            blessingSelection();
        }
        else hud();
        if(lifetime>0)tag(notice,w/2,h-126,GOLD);
        batch.end();
        if(capture>=0)captureFrame();
    }

    private void captureImage(String filename){
        Pixmap frame=Pixmap.createFromFrameBuffer(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
        PixmapIO.writePNG(Gdx.files.local("build/"+filename),frame,6,true);
        frame.dispose();
    }

    private void captureFrame(){
        captureImage("view"+capture+".png");
        switch(capture++){
            case 0 -> {start(new Game(1));open(WORK);}
            case 1 -> {open(BUILD);grid=true;}
            case 2 -> {cave(0,0);g.mines.constructMineOnCave(g.world,caveX,caveY,g.store);inspectCave();}
            case 3 -> {
                for(int j=0;j<3;j++)g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
                for(int j=0;j<260 && !g.mines.isMineBuilt(0);j++)g.tick();
                layDemoRail(g.mines.getMineWorldX(0),g.mines.getMineWorldY(0),g.store.getStorageWorldX(0),g.store.getStorageWorldY(0));
                g.store.deposit(0,ITEM_FUEL,5);
                for(int j=0;j<3;j++)g.people.assignIdleWorkerToJob(JOB_DRIVER);
                for(int j=0;j<4;j++)g.people.assignIdleWorkerToMineTunnel(g.mines,0,0);
                for(int j=0;j<850;j++)g.tick();
                focus(32,32);tile=13;mode=2;open(0);
            }
            case 4 -> {tile=43;grid=false;mode=0;open(HELP);}
            default -> Gdx.app.exit();
        }
    }

    private void selection(){
        fill(0,0,w,h,0x050914,.89f);
        int mid=w/2,top=h/2-306;
        sprite(art.glow,mid-600,top-230,1200,700,0x415979,.3f);
        center("YUGG LORD",mid,top,TITLE,GOLD);
        center("K A D İ M   L O R D U N U   S E Ç",mid,top+86,SMALL,MUTED);
        box(mid-225,top+95,94,1,RIM);
        box(mid+131,top+95,94,1,RIM);
        int[] color={RED,GOLD,0xd6a4ff};
        String[] notes={"Bakır ve savaş metalleri","Mermer ve bazalt bloklar","Mantar likörü ve kurbanlar"};
        for(int i=0;i<3;i++){
            int x=mid-471+i*322,y=top+126;
            boolean hot=hover(x,y,298,404);
            card(x,y,298,404);
            icon(art.lords[i],x+8,y+8,282);
            box(x+8,y+289,282,2,color[i]);
            center(DivineDemand.NAMES[i],x+149,y+299,HEADER,color[i]);
            center(DivineDemand.TITLES[i],x+149,y+330,BODY,TEXT);
            center(notes[i],x+149,y+355,SMALL,MUTED);
            center(DivineDemand.SHORT_TRAITS[i],x+149,y+377,SMALL,color[i]);
            if(hot)frame(x,y,298,404,color[i]);
            if(hit(x,y,298,404))start(new Game(i));
        }
        center("Altı sunuyu tamamla ve dağın hâkimi ol.",mid,top+543,BODY,TEXT);
        if(resume && (button("Oyuna dön",mid-88,top+584,176,37,GOLD)||key(ESCAPE)))menu=false;
        else if(!resume && intro!=null && (button("Ana menü",mid-88,top+584,176,37,MUTED)||key(ESCAPE)))returnToIntroMenu();
    }

    private void victory(){
        fill(0,0,w,h,INK,.82f);
        int x=w/2,y=h/2;
        card(x-255,y-196,510,392);
        icon(art.lords[g.demand.lord],x-90,y-168,180);
        center("Dağın hâkimi",x,y+32,HEADER,GOLD);
        center("Altı sunu tamamlandı. Yedi bölge senin.",x,y+79,BODY,TEXT);
        if(button("Koloniyi yönetmeye devam et",x-130,y+125,260,42,MINT))win=false;
    }

    private com.badlogic.gdx.graphics.g2d.TextureRegion blessingIcon(byte id){
        return switch(id){
            case Blessings.DEEP_DRILLS, Blessings.SEISMIC_SUPPORTS -> art.mines[2];
            case Blessings.BLAST_FURNACE, Blessings.CLEAN_SMELTING -> art.sites[Sites.FOUNDRY];
            case Blessings.STRONG_HAULERS -> art.workers[0];
            case Blessings.PREFAB_MASONRY -> art.sites[Sites.CUTTER];
            case Blessings.EXPRESS_ROUTES -> art.wagon;
            case Blessings.DEEP_VAULTS -> art.stores[2];
            case Blessings.BOUNTIFUL_SPORES -> art.sites[Sites.FARM];
            case Blessings.SANCTUARY_HYMN -> art.sites[Sites.SHRINE];
            case Blessings.LORD_FAVOR -> art.altar;
            default -> art.lords[g.demand.lord];
        };
    }

    private void blessingSelection(){
        fill(0,0,w,h,0x040712,.84f);
        int count=g.demand.getPendingChoiceCount();
        if(count<=0)return;
        int cw=266,ch=304,gap=16;
        int totalW=count*cw+(count-1)*gap;
        int mid=w/2,top=Math.max(24,h/2-218);
        int n=g.demand.level();
        String baseUnlock=n<DivineDemand.BASE_UNLOCKS.length?DivineDemand.BASE_UNLOCKS[n]:"";
        center("SUNU "+n+" TAMAMLANDI",mid,top,HEADER,GOLD);
        center("BİR LÜTUF / TEKNOLOJİ SEÇ   •   [1] [2] [3]",mid,top+36,BODY,TEXT);
        String sub="Yeni bölge ("+g.newestX+", "+g.newestY+") açıldı"+(baseUnlock.isEmpty()?"":("  •  "+baseUnlock));
        center(sub,mid,top+64,SMALL,MINT);
        int startX=mid-totalW/2,cardY=top+96;
        int[] pathColors={0xe67e45,GOLD,MINT};
        int[] keyCodes={NUM_1,NUM_2,NUM_3};
        for(int i=0;i<count;i++){
            byte id=g.demand.getPendingChoice(i);
            int path=Blessings.PATH[id];
            int accent=pathColors[Math.max(0,Math.min(2,path))];
            int x=startX+i*(cw+gap);
            boolean hot=hover(x,cardY,cw,ch);
            card(x,cardY,cw,ch);
            box(x,cardY,cw,3,accent);
            center(Blessings.PATH_NAMES[path],x+cw/2,cardY+14,SMALL,accent);
            icon(blessingIcon(id),x+cw/2-30,cardY+42,60);
            center(Blessings.NAME[id],x+cw/2,cardY+116,BODY,GOLD);
            center(Blessings.SHORT_EFFECT[id],x+cw/2,cardY+146,SMALL,accent);
            box(x+20,cardY+172,cw-40,1,RIM);
            center(Blessings.DESC1[id],x+cw/2,cardY+188,SMALL,TEXT);
            center(Blessings.DESC2[id],x+cw/2,cardY+212,SMALL,MUTED);
            if(hot)frame(x,cardY,cw,ch,accent);
            boolean pressed=button("SEÇ  ["+(i+1)+"]",x+28,cardY+250,cw-56,36,accent);
            if(pressed || hit(x,cardY,cw,ch) || (i<keyCodes.length && key(keyCodes[i]))){
                if(g.chooseBlessing(id)){
                    cue(2);
                    flash("Lütuf seçildi: "+Blessings.NAME[id]);
                    return;
                }
            }
        }
        clicked=false;
    }

    private void defeat(){
        fill(0,0,w,h,0x100408,.86f);
        int x=w/2,y=h/2;
        card(x-275,y-220,550,440);
        icon(art.lords[g.demand.lord],x-75,y-194,150);
        center("KOLONİ DAĞILDI",x,y-24,HEADER,RED);
        center(g.defeatSummary(),x,y+18,BODY,GOLD);
        center("Tamamlanan sunu: "+g.demand.level()+"  •  Süre: "+formatTime((int)(g.time/20))+"  •  Ölüm/Terk: "+(g.deaths+g.fled),x,y+58,SMALL,TEXT);
        boolean saved=Files.isRegularFile(SAVE);
        if(button("Yeni Oyun ("+DivineDemand.NAMES[g.demand.lord]+")",x-150,y+100,300,38,GOLD))
            start(new Game(g.demand.lord));
        if(button("Lord Seç",x-(saved?150:88),y+150,saved?144:176,36,MINT)){
            resume=false;
            menu=true;
        }
        if(saved && button("Son Kaydı Yükle",x+6,y+150,144,36,BLUE))load();
    }

    private void hud(){
        YuggColonyManager p=g.people;
        fill(0,0,w,57,INK,.98f);
        box(0,56,w,1,RIM);
        icon(art.workers[0],16,9,38);
        label("Yugg  "+p.getYuggCount()+" / "+g.beds(),58,7,BODY,TEXT);
        label("Boşta  "+p.getJobCount(JOB_IDLE)+"     Binek  "+g.fauna.getActiveMountedCount()+"/"+g.fauna.mounts,58,31,SMALL,g.fauna.mounts>0?MINT:MUTED);
        if(hit(120,27,92,24))open(panel==MOUNTS?0:MOUNTS);
        label("İtaat   %"+g.obedience,218,9,SMALL,GOLD);
        bar(218,34,100,g.obedience,100,g.obedience>45?MINT:RED);
        int col=348;
        for(byte i=1;i<=4;i++){
            int n=g.store.getTotalStoredAcrossAll(i);
            if(n<=0)continue;
            icon(art.goods[i],col,15,26);
            label(""+n,col+31,17,BODY,TEXT);
            col+=78;
        }
        label("Bölge   "+g.world.getLoadedChunkCount(),w-434,17,BODY,BLUE);
        var clock=engine.getClock();
        if(button(clock.isPaused()?"Sürdür":"Duraklat",w-330,11,82,34,GOLD))clock.setPaused(!clock.isPaused());
        int j=0;
        for(int v:new int[]{1,2,5}){
            if(button(v+"×",w-242+j++*43,11,38,34,clock.getSpeedMultiplier()==v?MINT:MUTED)){
                clock.setSpeedMultiplier(v);clock.setPaused(false);
            }
        }
        if(button("Kaydet",w-108,11,66,34,TEXT))save();
        if(button("?",w-37,11,28,34,BLUE))open(HELP);
        if(my<=57)clicked=false;
        demand();
        int x=w/2-376,y=h-63;
        card(x-8,y-8,768,56);
        String[] tabs={"İşçiler   TAB","İnşa   B","Depo   I","Mağara   C","Sunak","Makro   M",MODES[mode]+"   H"};
        for(int k=0;k<tabs.length;k++){
            if(button(tabs[k],x+108*k,y,103,40,k==panel-1 || k==6 && mode>0?GOLD:TEXT)){
                switch(k){
                    case 0,1 -> open(panel==k+1?0:k+1);
                    case 2 -> {if(selected<0||selected>=g.store.getStorageCount())selected=0;open(panel==STOCK?0:STOCK);}
                    case 3 -> cave(0,0);
                    case 4 -> {focus(32,32);open(0);}
                    case 5 -> tile=tile<18?43:9;
                    case 6 -> mode=(mode+1)%MODES.length;
                }
            }
        }
        if(hover(x-8,y-8,768,56))clicked=false;
        if(mode>0)tag(MODES[mode]+"   •   "+new String[]{"","Yugg ve ocaklar","Hareketli yükler","Kriz ve fauna","İtaat ve üretim"}[mode],w/2,102,TINT[mode]);
        overPanel=false;
        if(panel!=0)management();
        if(!overPanel && (placing==PLACE_CHANNEL || placing==PLACE_TRAIN) && g.routes.isDrawing()
                && Gdx.input.isButtonPressed(Input.Buttons.LEFT) && !clicked
                && my>57 && my<h-72 && mx<w-294){
            if(stepDraftToward(tx,ty) && g.routes.canCommitDraw(g))commitRouteDraw();
        }
        if(clicked)worldClick();
        if(g.collapseTicks>0)tag("İtaat çöküyor! Koloni dağılmak üzere",w/2,h-151,RED);
        else if(g.demand.wrath>0)tag("Lord öfkeli (%"+g.demand.wrath+")    •    Sunuyu acilen tamamla",w/2,h-151,RED);
        else if(g.store.getTotalRemainingSpaceAcrossAll()==0)tag("Depolar dolu    •    I ile yükselt veya yeni depo kur",w/2,h-151,RED);
        else if(g.danger>0)tag("İtaat düşüyor    •    Yiyecek ve tapınak gerekli",w/2,h-151,RED);
        if(placing==PLACE_CHANNEL || placing==PLACE_TRAIN){
            int kind=placing==PLACE_CHANNEL?Routes.CHANNEL:Routes.TRAIN;
            String name=kind==Routes.TRAIN?"Ray Hattı":"Döküm Kanalı";
            if(!g.routes.isDrawing()){
                tag(name+"   •   Başlangıç binası seç (Maden / Depo / Dökümhane)   /   Sağ tık iptal",w/2,75,MINT);
            }else{
                int steps=Math.max(0,g.routes.draftLength()-1);
                int bc=Routes.basaltCost(kind,steps),cc=Routes.copperCost(kind,steps);
                tag(name+" ("+steps+" kare • "+bc+" bazalt, "+cc+" bakır)   •   Hedef binaya bağla • Backspace geri al • Sağ tık iptal",w/2,75,kind==Routes.TRAIN?GOLD:MINT);
            }
        }else if(placing>=0)tag((placing==PLACE_STORAGE?"Depo":Sites.NAMES[placing])+"   •   Boş kare seç    /    Sağ tık iptal",w/2,75,MINT);
        else if(g.hasActiveLordEvent())lordEventCard();
        else if(g.time<g.newsUntil)tag(g.news,w/2,75,GOLD);
        if(!overPanel && my>58 && my<h-72 && mx<w-294){
            tag(inspection+"   •   "+tx+", "+ty,w/2,h-99,TEXT);
            if(!details.isEmpty())tag(details,w/2,h-122,BLUE);
        }
        if(debug)tag(Gdx.graphics.getFramesPerSecond()+" FPS    "+g.time+" tik    Bölge "+(tx>>6)+", "+(ty>>6),w/2,130,MINT);
    }

    private void lordEventCard(){
        int cw=520,ch=96;
        int x=w/2-cw/2,y=66;
        int accent=switch(g.eventTone){
            case Game.EVENT_TONE_RED -> RED;
            case Game.EVENT_TONE_RITUAL -> 0xd6a4ff;
            default -> GOLD;
        };
        card(x,y,cw,ch);
        frame(x,y,cw,ch,accent);
        box(x,y,4,ch,accent);
        icon(art.lords[g.demand.lord],x+14,y+14,68);
        label(g.eventTitle,x+96,y+12,BODY,accent);
        label(g.eventBody,x+96,y+39,SMALL,TEXT);
        if(!g.eventEffect.isEmpty())label(g.eventEffect,x+96,y+64,SMALL,MUTED);
        if(button("×",x+cw-34,y+8,26,24,accent))g.dismissLordEvent();
        else if(hit(x,y,cw,ch))g.dismissLordEvent();
        if(hover(x,y,cw,ch))clicked=false;
    }

    private void demand(){
        int x=w-286,y=78;
        DivineDemand d=g.demand;
        int n=d.level();
        CentralAltar altar=g.world.getCentralAltar();
        int rows=0;
        for(int q:d.quota)if(q>0)rows++;
        boolean showSacBtn=d.sacrifices>0 || d.lord==DivineDemand.LORD_MORYA;
        boolean showStruct=d.structureQuota>0;
        boolean showMiracle=g.isMiracleActive();
        int height=244+rows*46+(showStruct?42:0)+(showSacBtn?44:0)+(d.wrath>0?82:46)+(showMiracle?36:0);
        card(x,y,268,height);
        icon(art.lords[d.lord],x+14,y+16,60);
        label(DivineDemand.NAMES[d.lord],x+89,y+14,HEADER,GOLD);
        label("Sunu "+(n+1)+"     •     %"+d.percent(),x+89,y+47,SMALL,MUTED);
        label(DivineDemand.SHORT_TRAITS[d.lord],x+16,y+80,SMALL,d.lord==DivineDemand.LORD_MORYA?0xd6a4ff:(d.lord==DivineDemand.LORD_KORHAN?RED:GOLD));
        int a=y+106;
        boolean overdue=d.isOverdue();
        int pPct=d.patiencePercent();
        String pLabel=overdue?"SÜRE DOLDU":(showMiracle?("Sabır durdu  "+formatTime(d.patienceSecondsLeft())):("Sabır   "+formatTime(d.patienceSecondsLeft())));
        int pCol=overdue?RED:(showMiracle?0xd6a4ff:(pPct>30?MINT:GOLD));
        label(pLabel,x+16,a,SMALL,pCol);
        bar(x+16,a+23,236,overdue?100:pPct,100,pCol);
        a+=42;
        if(showMiracle){
            String mLabel=d.lord==DivineDemand.LORD_MORYA?"Kan Mucizesi":"Ayin Coşkusu";
            label(mLabel+"   "+g.miracleSecondsLeft()+" sn",x+16,a,SMALL,0xd6a4ff);
            bar(x+16,a+21,236,g.miracleTicks,Math.max(1,g.miracleDurationTicks),0xd6a4ff);
            a+=36;
        }
        if(d.wrath>0){
            label("Lord Öfkesi   %"+d.wrath,x+16,a,SMALL,RED);
            bar(x+16,a+21,236,d.wrath,DivineDemand.MAX_WRATH,RED);
            a+=36;
        }
        for(byte k=1;k<MAX_ITEM_TYPES;k++)if(d.quota[k]>0){
            icon(art.goods[k],x+15,a,26);
            label(getResourceDisplayName(k),x+48,a,SMALL,TEXT);
            label(altar.getCurrentOfferedAmount(k)+" / "+d.quota[k],x+184,a,SMALL,MINT);
            bar(x+48,a+23,198,altar.getCurrentOfferedAmount(k),d.quota[k],MINT);
            a+=46;
        }
        if(showStruct){
            int curStruct=Math.min(d.builtStructures,d.structureQuota);
            label("Anıt / Yapı Kotası",x+16,a,SMALL,GOLD);
            label(curStruct+" / "+d.structureQuota,x+190,a,SMALL,curStruct>=d.structureQuota?MINT:GOLD);
            bar(x+16,a+23,236,curStruct,d.structureQuota,curStruct>=d.structureQuota?MINT:GOLD);
            a+=42;
        }
        if(showSacBtn){
            String sacText=d.sacrifices>0
                    ?("Kurban sun    "+altar.getCurrentCycleSacrifices()+" / "+d.sacrifices)
                    :"Kan Mucizesi (1 Kurban)";
            int sacCol=d.sacrifices>0?RED:0xd6a4ff;
            if(button(sacText,x+16,a,236,32,sacCol)
                    && !g.sacrifice())flash("Kota dolu veya boşta Yugg yok");
            a+=44;
        }
        label("Sonraki lütuf",x+16,a,SMALL,MUTED);
        label(DivineDemand.nextRewardLabel(n),x+16,a+21,SMALL,GOLD);
        box(x+16,a+55,236,1,RIM);
        label("Doğum  "+g.births+"    Ölüm  "+g.deaths+"    Göç  +"+g.migrants,x+16,a+66,SMALL,TEXT);
        label("Panik  "+g.danger+"     Terk  "+g.fled+"     Kavga  "+g.raids,x+16,a+91,SMALL,MUTED);
        if(hover(x,y,268,height))clicked=false;
        int chosenCount=d.getChosenBlessingCount();
        if(chosenCount>0){
            int b=y+height+10;
            int rowsShown=Math.min(chosenCount,6);
            card(x,b,268,42+rowsShown*24);
            label("SEÇİLEN LÜTUFLAR",x+16,b+10,SMALL,GOLD);
            for(int i=0;i<rowsShown;i++){
                byte bid=d.getChosenBlessing(i);
                label("•   "+Blessings.NAME[bid],x+17,b+33+i*24,SMALL,MINT);
            }
            if(hover(x,b,268,42+rowsShown*24))clicked=false;
        }else if(n>0){
            int b=y+height+10;
            card(x,b,268,42+Math.min(n,6)*21);
            label("AÇILAN LÜTUFLAR",x+16,b+10,SMALL,GOLD);
            for(int i=1;i<=Math.min(n,6);i++)label("•   "+DivineDemand.GIFTS[i],x+17,b+33+(i-1)*21,SMALL,MINT);
            if(hover(x,b,268,42+Math.min(n,6)*21))clicked=false;
        }
    }

    private void worldClick(){
        if(placing==PLACE_CHANNEL || placing==PLACE_TRAIN){
            int kind=placing==PLACE_CHANNEL?Routes.CHANNEL:Routes.TRAIN;
            if(!g.routes.isDrawing()){
                if(g.routes.beginDraw(g,kind,tx,ty))cue(0);
                else flash("Başlangıç için tamamlanmış Maden, Depo veya Üretim yapısı seç");
            }else{
                int len=g.routes.draftLength();
                int lx=g.routes.draftTileX(len-1),ly=g.routes.draftTileY(len-1);
                if(tx==lx && ty==ly && g.routes.canCommitDraw(g))commitRouteDraw();
                else if(stepDraftToward(tx,ty)){
                    cue(0);
                    if(g.routes.canCommitDraw(g))commitRouteDraw();
                }else flash("Sadece bitişik ve boş karelere çizilebilir");
            }
            return;
        }
        if(placing==PLACE_STORAGE){
            int slot=g.store.buildStorage(g,tx,ty);
            if(slot>=0){
                cue(1);
                selected=slot;
                open(STOCK);
            }else flash("Boş araziyi ve inşa bedelini kontrol et");
            return;
        }
        if(placing>=0){
            if(g.sites.build(g,placing,tx,ty)){
                cue(1);
                selected=g.sites.size-1;
                open(SITE);
            }else flash("Boş araziyi ve inşa bedelini kontrol et");
            return;
        }
        int animal=g.fauna.at(tx,ty),tamed=g.fauna.tamedAt(tx,ty),site=g.sites.at(tx,ty),storeSlot=g.store.getStorageSlotAt(tx,ty),routeIdx=g.routes.lineAt(tx,ty);
        if(animal>=0){selected=animal;open(ANIMAL);}
        else if(tamed>=0){selected=tamed;open(MOUNTS);}
        else if(g.world.hasFlagAt(tx,ty,FLAG_CAVE_ENTRANCE)){
            caveX=tx;caveY=ty;inspectCave();
        }else if(site>=0){selected=site;open(SITE);}
        else if(storeSlot>=0){selected=storeSlot;open(STOCK);}
        else if(tx==32 && ty==32)open(WORK);
        else if(routeIdx>=0){selected=routeIdx;open(ROUTE);}
        else if(panel!=0)open(0);
        else {
            byte res=g.world.getSurfaceResourceTypeAt(tx,ty);
            int space=g.store.getTotalRemainingSpaceAcrossAll();
            if(res!=0 && space>0){
                Chunk c=g.world.getChunk(tx>>6,ty>>6);
                short amount=c.mineSurfaceResource(tx&63,ty&63,(short)Math.min(5,space));
                g.store.depositNearest(tx,ty,res,amount);
                g.events().push(WorldEvents.EVT_HARVEST,tx+.5f,ty+.5f,res,amount,1);
                flash("+"+amount+" "+getResourceDisplayName(res));
            }
        }
    }

    private void management(){
        String[] titles={"","İşçiler","İnşa","Depo","Rehber","Maden","Yapı","Fauna","Mağara","Binekler","Hat"};
        int height=switch(panel){
            case MINE -> 525-33*(8-g.mines.getUnlockedTunnelCount(selected));
            case STOCK -> 540;
            case BUILD -> 586;
            case WORK -> 479;
            case HELP -> 492;
            case SITE -> (selected>=0 && selected<g.sites.size && g.sites.built[selected] && g.sites.type[selected]==Sites.FOUNDRY)?470
                    :(selected>=0 && selected<g.sites.size && g.sites.built[selected] && Sites.works(g.sites.type[selected])?350:312);
            case ANIMAL -> 225;
            case MOUNTS -> 480;
            case ROUTE -> 344;
            default -> 181;
        };
        int width=384;
        if(!Gdx.input.isButtonPressed(Input.Buttons.LEFT))dragging=false;
        if(dragging){px=mx-dragX;py=my-dragY;}
        px=Math.clamp(px,5,w-width-302);
        py=Math.clamp(py,60,h-height-74);
        overPanel=hover(px,py,width,height);
        card(px,py,width,height);
        label(titles[panel],px+18,py+12,HEADER,GOLD);
        if(button("×",px+341,py+12,29,28,RED)){open(0);return;}
        if(hit(px,py,338,44)){dragging=true;dragX=mx-px;dragY=my-py;}
        int x=px+17,y=py+56;
        switch(panel){
            case WORK -> workers(x,y);
            case BUILD -> buildings(x,y);
            case STOCK -> storage(x,y);
            case HELP -> help(x,y);
            case MINE -> mine(x,y);
            case SITE -> site(x,y);
            case MOUNTS -> mountsPanel(x,y);
            case ROUTE -> routePanel(x,y);
            case ANIMAL -> {
                if(selected<0 || selected>=g.fauna.size || g.fauna.respawn[selected]!=0){open(0);break;}
                label(Fauna.name(selected)+"    •    Binekler  "+g.fauna.mounts,x,y,BODY,TEXT);
                if(g.fauna.mounts>0 && button("Binekler (P)",x+245,y-3,105,24,GOLD)){open(MOUNTS);break;}
                label("Avcı / Bakıcı Yugg: "+g.people.getJobCount(JOB_HUNTER),x,y+28,SMALL,BLUE);
                if(button("+ Avcı ata",x+230,y+23,120,28,MINT) && !g.people.assignIdleWorkerToJob(JOB_HUNTER))
                    flash("Boşta Yugg yok");
                if(g.fauna.order[selected]==Fauna.ORDER_NONE){
                    if(button("Avla    +12 et",x,y+66,165,40,RED)){
                        if(g.fauna.interact(g,selected,false))flash("Av emri verildi • Yugg yola çıkıyor");
                        else flash("Depolarda yer yok");
                    }
                    if(button("Evcilleştir    6 mantar",x+174,y+66,176,40,MINT)){
                        if(g.fauna.interact(g,selected,true))flash("Evcilleştirme emri verildi • 6 mantar taşınacak");
                        else flash("6 mantar gerekli");
                    }
                }else{
                    String ord=g.fauna.order[selected]==Fauna.ORDER_TAME?"Evcilleştirme sürüyor (6 mantar)":"Av emri sürüyor (+12 et taşınacak)";
                    label(ord,x,y+68,SMALL,GOLD);
                    if(button("Emri iptal et",x,y+96,350,34,RED))g.fauna.cancelOrder(g,selected);
                }
            }
            case CAVE -> {
                int mCost=g.mineBuildCost();
                label(mCost+" mermer  •  "+mCost+" bazalt  (Fiziksel şantiye)",x,y,BODY,TEXT);
                if(button("Maden şantiyesi kur",x,y+46,350,40,MINT)){
                    if(g.mines.getMineCount()<MAX_MINES && g.canAffordBlueprint(mCost,mCost)
                            && g.mines.constructMineOnCave(g.world,caveX,caveY,g.store)>=0)
                        inspectCave();
                    else flash("Maden sınırını ve serbest stokları kontrol et");
                }
            }
        }
        if(overPanel)clicked=false;
    }

    private void workers(int x,int y){
        YuggColonyManager p=g.people;
        label("Boşta   "+p.getJobCount(JOB_IDLE)+"     •     Madende   "+p.getJobCount(JOB_MINE_WORKER),x,y,BODY,BLUE);
        int j=0;
        for(byte role=1;role<TOTAL_JOB_TYPES;role++){
            if(role==JOB_MINE_WORKER)continue;
            int a=y+40+38*j++;
            byte item=YuggColonyManager.jobToResourceType(role);
            icon(item>0?art.goods[item]:switch(role){
                case JOB_HAUL_TO_ALTAR -> art.altar;
                case JOB_MINE_HAULER -> art.mines[1];
                case JOB_CRAFTER -> art.sites[2];
                case JOB_HUNTER -> art.animals[0];
                default -> art.wagon;
            },x,a,28);
            label(JOBS[role],x+37,a+4,BODY,role==JOB_HAUL_TO_ALTAR?GOLD:TEXT);
            if(button("–",x+224,a,36,30,RED))p.unassignWorkerFromJob(role);
            center(""+p.getJobCount(role),x+287,a+4,BODY,TEXT);
            if(button("+",x+314,a,36,30,MINT) && !p.assignIdleWorkerToJob(role))flash("Boşta Yugg yok");
        }
        label("Sunak taşıyıcıları kotayı otomatik izler.",x,y+388,SMALL,MUTED);
        if(g.fauna.mounts>0 && button("Binekler ("+g.fauna.mounts+")  P",x+232,y-4,118,28,GOLD))open(MOUNTS);
    }

    private void mountsPanel(int x,int y){
        Fauna f=g.fauna;
        label("Evcil: "+f.mounts+"   •   Aktif binilen: "+f.getActiveMountedCount()+"   (Kısayol: P)",x,y,SMALL,BLUE);
        if(f.mounts==0){
            label("Henüz evcilleştirilmiş binek yok.",x,y+44,BODY,TEXT);
            label("Mağara çevresindeki taş böceği veya kaya",x,y+80,SMALL,MUTED);
            label("kertenkelelerine tıklayıp 6 mantarla evcilleştir.",x,y+104,SMALL,MUTED);
            label("• Taş böceği: 4× yük kapasitesi (40 birim)",x,y+148,SMALL,GOLD);
            label("• Kaya kertenkelesi: 2.5× yük ve +%45 hız",x,y+174,SMALL,MINT);
            return;
        }
        int limit=Math.min(f.mounts,7);
        for(int m=0;m<limit;m++){
            int rowY=y+30+m*52;
            byte sp=f.mountSpecies[m];
            int r=f.mountRider[m];
            icon(art.animals[sp==Fauna.SPECIES_BEETLE?0:2],x,rowY+2,36);
            label(Fauna.speciesName(sp)+" #"+(m+1),x+44,rowY,SMALL,TEXT);
            String state=r<0?"Otlakta boşta":(f.mountBoarded[m]?("Binici: "+JOBS[g.people.getJobRole(r)]):"Biniciye yürüyor");
            label(state,x+44,rowY+20,SMALL,f.mountBoarded[m]?MINT:MUTED);
            byte pol=f.mountPolicy[m];
            if(button(Fauna.POLICY_NAMES[pol],x+202,rowY+4,74,28,pol==Fauna.POLICY_PEN?MUTED:GOLD))f.cycleMountPolicy(g,m);
            if(r>=0 && button("İn",x+280,rowY+4,34,28,RED))f.dismount(g,m);
            if(button("Git",x+318,rowY+4,32,28,BLUE))focus((int)f.mountX[m],(int)f.mountY[m]);
        }
        label("Rol düğmesiyle Oto / Lojistik / Toplayıcı / Dinlen seç.",x,y+398,SMALL,MUTED);
    }

    private void buildings(int x,int y){
        label("Bedel    •    Eşit miktarda mermer ve bazalt",x,y,SMALL,BLUE);
        int depY=y+28;
        int depCost=g.storageBuildCost();
        icon(art.stores[1],x,depY,42);
        label("Depo",x+55,depY+1,BODY,TEXT);
        int depCap=STORAGE_CAPACITY_LVL1*(g.demand.hasBlessing(Blessings.DEEP_VAULTS)?140:100)/100;
        label(depCap+" kapasite • En yakın lojistik",x+55,depY+23,SMALL,MUTED);
        if(button(depCost+" + "+depCost,x+276,depY+4,74,33,MINT)){
            if(!g.canAffordBlueprint(depCost,depCost))
                flash("Serbest mermer ve bazalt stoku yetersiz");
            else {open(0);placing=PLACE_STORAGE;return;}
        }
        for(int t=0;t<Sites.NAMES.length;t++){
            int a=y+82+t*56;
            boolean locked=t>=2 && g.demand.level()<1;
            int cost=g.siteBuildCost(t);
            icon(art.sites[t],x,a,42);
            label(Sites.NAMES[t],x+55,a+1,BODY,TEXT);
            label(Sites.INFO[t],x+55,a+23,SMALL,MUTED);
            if(button(locked?"1. sunu":cost+" + "+cost,x+276,a+4,74,33,locked?MUTED:MINT)){
                if(locked)flash("Önce ilk sunuyu tamamla");
                else if(!g.canAffordBlueprint(cost,cost))
                    flash("Serbest mermer ve bazalt stoku yetersiz");
                else {open(0);placing=t;return;}
            }
        }
        int ry=y+482;
        boolean chLock=g.demand.level()<Routes.CHANNEL+1,trLock=g.demand.level()<Routes.TRAIN+1;
        if(button(chLock?"2. sunu • Kanal":"Kanal çiz (Manuel)",x,ry,171,32,chLock?MUTED:MINT))
            startRouteDraw(Routes.CHANNEL,-1,-1);
        if(button(trLock?"3. sunu • Ray":"Ray çiz (Manuel)",x+179,ry,171,32,trLock?MUTED:GOLD))
            startRouteDraw(Routes.TRAIN,-1,-1);
    }

    private void storage(int x,int y){
        StorageManager s=g.store;
        if(s.getStorageCount()<=0)return;
        selected=Math.clamp(selected,0,s.getStorageCount()-1);
        int slot=selected;
        byte lvl=s.getStorageLevel(slot);
        boolean isBuilt=s.isStorageBuilt(slot);
        label("Depo #"+(slot+1)+"/"+s.getStorageCount()+"  •  "+(isBuilt?("S"+lvl+"  •  "+s.getTotalStoredInSlot(slot)+"/"+s.getCapacity(slot)):("Şantiye %"+s.buildProgressPercent(slot))),x,y,SMALL,BLUE);
        if(s.getStorageCount()>1){
            if(button("<",x+262,y-4,26,26,TEXT))selected=(slot+s.getStorageCount()-1)%s.getStorageCount();
            if(button(">",x+291,y-4,26,26,TEXT))selected=(slot+1)%s.getStorageCount();
            if(button("Git",x+320,y-4,30,26,GOLD))focus(s.getStorageWorldX(selected),s.getStorageWorldY(selected));
        }
        bar(x,y+25,350,isBuilt?s.getTotalStoredInSlot(slot):s.buildProgressPercent(slot),isBuilt?s.getCapacity(slot):100,isBuilt?MINT:GOLD);
        int rowY=y+38;
        if(!isBuilt){
            label("Yugg'lar malzeme taşıyor...",x,rowY+5,SMALL,GOLD);
        }else if(lvl<3){
            int upCost=s.getEffectiveUpgradeCost(lvl);
            if(button("S"+(lvl+1)+" Yükselt  •  "+upCost+" + "+upCost,x,rowY,214,29,MINT)){
                if(!s.upgradeStorage(slot))flash("Yükseltme için "+upCost+" mermer ve "+upCost+" bazalt gerekli");
                else {
                    float sxPos=s.getStorageWorldX(slot)+.5f,syPos=s.getStorageWorldY(slot)+.5f;
                    g.events().push(WorldEvents.EVT_SPEND,sxPos,syPos,RESOURCE_MARBLE,upCost,0);
                    g.events().push(WorldEvents.EVT_SPEND,sxPos,syPos,RESOURCE_BASALT,upCost,0);
                }
            }
        }else{
            label("Maksimum seviye (S3)",x,rowY+5,SMALL,GOLD);
        }
        if((!isBuilt || s.getBuiltStorageCount()>1) && button(isBuilt?"Yık (+%50)":"İptal et",x+224,rowY,126,29,RED)){
            if(s.demolishStorage(g,slot)){
                selected=Math.clamp(slot,0,s.getStorageCount()-1);
                flash(isBuilt?"Depo yıkıldı • Stoklar aktarıldı ve %50 iade edildi":"Depo şantiyesi iptal edildi");
                return;
            }
        }
        label("Koloni toplamı: "+s.getTotalStoredAcrossAll()+" / "+s.getTotalCapacityAcrossAll(),x,y+74,SMALL,MUTED);
        int j=0;
        for(byte i=1;i<MAX_ITEM_TYPES;i++){
            int n=s.getStoredAmount(slot,i);
            int all=s.getTotalStoredAcrossAll(i);
            if(all<=0)continue;
            int a=x+(j%2)*179,b=y+98+(j/2)*36;
            if(art.goods[i]!=null) icon(art.goods[i],a,b,24);
            label(getResourceDisplayName(i),a+28,b+3,SMALL,TEXT);
            String amount=s.getStorageCount()>1?(n+"/"+all):(""+n);
            label(amount,a+169-width(amount,SMALL),b+3,SMALL,n>0?GOLD:MUTED);
            if(n>0 && hit(a,b,170,27)){
                int taken=s.withdraw(slot,i,10);
                if(taken>0)g.events().push(WorldEvents.EVT_SPEND,s.getStorageWorldX(slot)+.5f,s.getStorageWorldY(slot)+.5f,i,taken,0);
                flash("Stok azaltıldı");
            }
            j++;
        }
        if(isBuilt){
            int sxPos=s.getStorageWorldX(slot),syPos=s.getStorageWorldY(slot);
            boolean chLock=g.demand.level()<Routes.CHANNEL+1,trLock=g.demand.level()<Routes.TRAIN+1;
            if(button(chLock?"2. sunu • Kanal":"Kanal çiz",x,y+404,171,29,chLock?MUTED:MINT))
                startRouteDraw(Routes.CHANNEL,sxPos,syPos);
            if(button(trLock?"3. sunu • Ray":"Ray çiz",x+179,y+404,171,29,trLock?MUTED:GOLD))
                startRouteDraw(Routes.TRAIN,sxPos,syPos);
        }
        label("Ürüne tıklayarak seçili depodan 10 birim atabilirsin",x,y+444,SMALL,MUTED);
    }

    private void site(int x,int y){
        Sites s=g.sites;
        if(selected<0 || selected>=s.size){open(0);return;}
        int t=s.type[selected];
        icon(art.sites[t],x,y,56);
        byte prod=s.product[selected];
        label(t==Sites.FOUNDRY?(Sites.NAMES[t]+"  S"+s.level[selected]):Sites.NAMES[t],x+69,y+2,BODY,TEXT);
        label(t==Sites.FOUNDRY?Sites.recipeSummary(t,prod):Sites.INFO[t],x+69,y+29,SMALL,MUTED);
        if(!s.built[selected]){
            int pct=s.buildProgressPercent(g,selected);
            label("Şantiye inşa ediliyor  •  %"+pct,x,y+78,BODY,GOLD);
            bar(x,y+110,350,pct,100,GOLD);
            label("Kalan malzeme: "+s.marbleNeed[selected]+" mermer, "+s.basaltNeed[selected]+" bazalt",x,y+132,SMALL,MUTED);
            if(button("Şantiyeyi iptal et",x,y+208,350,34,RED)){
                if(s.demolish(g,selected)){
                    flash(Sites.NAMES[t]+" şantiyesi iptal edildi");
                    open(0);
                }
            }
            return;
        }
        int demolishY=y+208;
        if(Sites.works(t)){
            if(button(s.paused[selected]?"Başlat":"Durdur",x+241,y+74,109,34,GOLD))s.paused[selected]=!s.paused[selected];
            label("Üretim işçisi    "+g.people.getJobCount(JOB_CRAFTER),x,y+78,BODY,BLUE);
            if(button("İşçi ata",x,y+119,100,32,MINT) && !g.people.assignIdleWorkerToJob(JOB_CRAFTER))flash("Boşta Yugg yok");
            if(t==Sites.FOUNDRY){
                byte lvl=s.level[selected];
                int slagMax=Sites.slagLimit(g);
                label("Cüruf  "+s.slag[selected]+" / "+slagMax,x+117,y+124,BODY,RED);
                if(s.slag[selected]>=slagMax)label("Üretim durdu. Atık sahası gerekli.",x,y+158,SMALL,RED);
                else if(s.noFuel[selected])label("Yakıt yok! Kömür veya Biyoyakıt gerekli.",x,y+158,SMALL,RED);
                else label("Tampon  A:"+s.inA[selected]+"  B:"+s.inB[selected]+"  Yakıt:"+s.fuelBuf[selected]+"  Çıktı:"+s.outBuf[selected],x,y+158,SMALL,GOLD);
                for(int r=0;r<Sites.FOUNDRY_RECIPES.length;r++){
                    byte rec=Sites.FOUNDRY_RECIPES[r];
                    int req=Sites.requiredLevel(t,rec);
                    boolean locked=lvl<req;
                    String text=getResourceDisplayName(rec)+(locked?(" (S"+req+")"):"");
                    int bx=x+(r%2)*178,by=y+184+(r/2)*36;
                    if(button(text,bx,by,172,30,rec==prod?GOLD:(locked?RED:MUTED))){
                        if(locked)flash("Bu reçete için Dökümhane S"+req+" gerekli");
                        else if(!s.setProduct(g,selected,rec))flash("Reçete değiştirilemedi");
                    }
                }
                if(lvl<Sites.FOUNDRY_MAX_LEVEL){
                    int mc=Sites.upgradeMarbleCost(lvl),bc=Sites.upgradeBasaltCost(lvl);
                    if(button("Dökümhaneyi S"+(lvl+1)+" yap   "+mc+" mermer / "+bc+" bazalt",x,y+268,350,32,GOLD)
                            && !s.upgrade(g,selected))flash("Yeterli mermer ve bazalt yok");
                }else{
                    label("Maksimum seviye (S"+Sites.FOUNDRY_MAX_LEVEL+")",x,y+272,SMALL,MINT);
                }
                boolean chLock=g.demand.level()<Routes.CHANNEL+1,trLock=g.demand.level()<Routes.TRAIN+1;
                if(button(chLock?"2. sunu • Kanal":"Kanal çiz",x,y+312,171,29,chLock?MUTED:MINT))
                    startRouteDraw(Routes.CHANNEL,s.x[selected],s.y[selected]);
                if(button(trLock?"3. sunu • Ray":"Ray çiz",x+179,y+312,171,29,trLock?MUTED:GOLD))
                    startRouteDraw(Routes.TRAIN,s.x[selected],s.y[selected]);
                demolishY=y+354;
            }else{
                label("Tampon  Girdi:"+s.inA[selected]+"  Çıktı:"+s.outBuf[selected],x+117,y+124,SMALL,GOLD);
                if(t==Sites.STILL){
                    int j=0;
                    for(byte k:Sites.POTIONS){
                        if(button(getResourceDisplayName(k),x+118*j++,y+165,112,32,k==prod?GOLD:MUTED))s.setProduct(g,selected,k);
                    }
                }
                boolean chLock=g.demand.level()<Routes.CHANNEL+1,trLock=g.demand.level()<Routes.TRAIN+1;
                if(button(chLock?"2. sunu • Kanal":"Kanal çiz",x,y+204,171,29,chLock?MUTED:MINT))
                    startRouteDraw(Routes.CHANNEL,s.x[selected],s.y[selected]);
                if(button(trLock?"3. sunu • Ray":"Ray çiz",x+179,y+204,171,29,trLock?MUTED:GOLD))
                    startRouteDraw(Routes.TRAIN,s.x[selected],s.y[selected]);
                demolishY=y+242;
            }
        }else if(t==Sites.DUMP)label("Toplam cüruf   "+s.waste,x,y+85,BODY,GOLD);
        else label(t==Sites.HOME?"Yatak   "+g.beds():"İtaat   %"+g.obedience,x,y+85,BODY,MINT);
        int refund=g.siteBuildCost(t)/2;
        if(button("Yapıyı yık   (+"+refund+" mermer / bazalt)",x,demolishY,350,34,RED)){
            if(s.demolish(g,selected)){
                flash(Sites.NAMES[t]+" yıkıldı • +"+refund+" mermer ve bazalt iade edildi");
                open(0);
            }
        }
    }

    private int dropdownTop(int y,byte level){
        return Math.min(y+71+dropdown*33,h-76-25*getAvailableResourceCountForLevel(level));
    }

    private void mine(int x,int y){
        MineManager m=g.mines;
        int i=selected,n=m.getUnlockedTunnelCount(i);
        byte level=m.getMineLevel(i);
        boolean mineBuilt=m.isMineBuilt(i);
        label(mineBuilt?("S"+level+"    •    "+m.getTotalInsideWorkersInMine(i)+" içeride"):("Şantiye %"+m.buildProgressPercent(i)),x+100,y-37,SMALL,mineBuilt?BLUE:GOLD);
        if(button("Yık",x+262,y-43,54,26,RED)){
            if(m.demolishMine(g,i)){
                flash("Maden yıkıldı • %50 malzeme iade edildi");
                inspectCave();
                return;
            }
        }
        if(dropdown>=0 && clicked){
            int a=dropdownTop(y,level);
            int k=(my-a)/25;
            if(hover(x+38,a,132,25*getAvailableResourceCountForLevel(level)))
                m.setTunnelResource(i,dropdown,getAvailableResourceAt(level,k));
            dropdown=-1;clicked=false;
        }
        if(level<6 && button("S"+(level+1)+"    "+m.getEffectiveUpgradeBasaltCost(level)+" bazalt  "+m.getEffectiveUpgradeCopperCost(level)+" bakır",x,y,173,30,GOLD)){
            int bc=m.getEffectiveUpgradeBasaltCost(level),cc=m.getEffectiveUpgradeCopperCost(level);
            if(!m.upgradeMineLevel(i,g.store))flash("Yeterli bazalt ve bakır yok");
            else {
                float mxp=m.getMineWorldX(i)+.5f,myp=m.getMineWorldY(i)+.5f;
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_BASALT,bc,0);
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_COPPER,cc,0);
            }
        }
        if(n<m.getMaxTunnelCount(i) && button("+ Tünel   "+m.getEffectiveUnlockTunnelCost(n)+" bakır / mermer",x+178,y,172,30,BLUE)){
            int tc=m.getEffectiveUnlockTunnelCost(n);
            if(!m.unlockNewTunnel(i,g.store))flash("Yeterli mermer ve bakır yok");
            else {
                float mxp=m.getMineWorldX(i)+.5f,myp=m.getMineWorldY(i)+.5f;
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_COPPER,tc,0);
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_MARBLE,tc,0);
            }
        }
        for(int j=0;j<n;j++){
            int a=y+42+j*33;
            label(""+(j+1),x+7,a+5,SMALL,MUTED);
            if(button(getResourceDisplayName(m.getTunnelResource(i,j))+"   v",x+38,a,132,28,TEXT))dropdown=j;
            if(button("–",x+184,a,32,28,RED))g.people.unassignWorkerFromMineTunnel(m,i,j);
            center(m.getTunnelAssignedWorkers(i,j)+" / "+m.getMaxWorkersPerTunnel(i),x+266,a+5,SMALL,TEXT);
            if(button("+",x+318,a,32,28,MINT) && !g.people.assignIdleWorkerToMineTunnel(m,i,j))flash("Tünel dolu veya boşta Yugg yok");
        }
        int j=0;
        int originalY=y;
        y-=33*(8-n);
        for(byte k=1;k<MAX_ITEM_TYPES;k++){
            int amount=m.getReserveAmount(i,k);
            if(amount<=0)continue;
            int a=x+j%4*88,b=y+312+j/4*25;
            if(art.goods[k]!=null) icon(art.goods[k],a,b,22);
            label(""+amount,a+25,b+2,SMALL,GOLD);
            j++;
        }
        int mxPos=m.getMineWorldX(i),myPos=m.getMineWorldY(i);
        int linked=g.routes.countLinesForEndpoint(mxPos,myPos);
        int movedTotal=g.routes.totalDeliveredForEndpoint(mxPos,myPos);
        boolean chLock=g.demand.level()<Routes.CHANNEL+1,trLock=g.demand.level()<Routes.TRAIN+1;
        if(button(chLock?"2. sunu • Kanal":"Kanal çiz",x,y+368,171,33,chLock?MUTED:MINT))
            startRouteDraw(Routes.CHANNEL,mxPos,myPos);
        if(button(trLock?"3. sunu • Ray":"Ray çiz",x+179,y+368,171,33,trLock?MUTED:GOLD))
            startRouteDraw(Routes.TRAIN,mxPos,myPos);
        if(g.hazard[i]!=0) label(Game.HAZARDS[g.hazard[i]]+"    "+(g.downtime[i]+19)/20+" sn",x,y+419,SMALL,RED);
        else label(linked==0?"Depoya taşımak için maden taşıyıcısı ata veya hat çiz.":"Bağlı hat: "+linked+"   •   Ulaşan yük: "+movedTotal,x,y+419,SMALL,BLUE);
        if(dropdown>=0){
            int a=dropdownTop(originalY,level);
            for(int k=0;k<getAvailableResourceCountForLevel(level);k++)
                button(getResourceDisplayName(getAvailableResourceAt(level,k)),x+38,a+k*25,132,25,GOLD);
        }
    }

    private void routePanel(int x,int y){
        Routes r=g.routes;
        if(selected<0 || selected>=Routes.LIMIT || r.mode[selected]==0){open(0);return;}
        int i=selected;
        boolean rail=r.mode[i]==Routes.TRAIN;
        int steps=r.length(i);
        label((rail?"Ray Hattı #":"Döküm Kanalı #")+(i+1)+"   •   "+steps+" kare",x,y,BODY,rail?GOLD:MINT);
        label(r.endpointLabel(g,r.startX(i),r.startY(i))+"  →  "+r.endpointLabel(g,r.endX(i),r.endY(i)),x,y+28,SMALL,TEXT);
        int st=r.state[i];
        int stCol=(st==Routes.STATE_WAIT_CREW || st==Routes.STATE_WAIT_FUEL)?RED:(st==Routes.STATE_RETURNING?BLUE:MINT);
        label("Durum: "+Routes.STATE_NAMES[st],x,y+58,SMALL,stCol);
        String cargo=r.amount[i]==0?"Boş":(getResourceDisplayName(r.item[i])+" × "+r.amount[i]);
        label("Yük: "+cargo+"   •   Ulaşan: "+r.delivered[i],x,y+84,SMALL,GOLD);
        int btnY=y+178;
        if(rail){
            label("Lokomotifçi: "+r.crewAssigned[i]+" / "+Routes.CREW+"  (Havuz: "+g.people.getJobCount(JOB_DRIVER)+")",x,y+118,SMALL,r.crewAssigned[i]<Routes.CREW?RED:BLUE);
            if(button("+ Lokomotifçi",x+232,y+112,118,28,MINT) && !g.people.assignIdleWorkerToJob(JOB_DRIVER))
                flash("Boşta Yugg yok");
            int fp=r.fuelPercent(i);
            label("Yakıt: %"+fp+"   •   Stok: "+g.store.getTotalStoredAcrossAll(ITEM_FUEL)+"   •   Harcanan: "+r.fuelConsumed[i],x,y+148,SMALL,fp<=10?RED:TEXT);
            bar(x,y+172,350,fp,100,fp>35?MINT:(fp>10?GOLD:RED));
            btnY=y+192;
        }else{
            boolean trLock=g.demand.level()<Routes.TRAIN+1;
            int ub=Routes.upgradeBasaltCost(steps),uc=Routes.upgradeCopperCost(steps);
            String upTxt=trLock?"3. sunu gerekli • Ray":"Raya yükselt ("+ub+" bazalt, "+uc+" bakır)";
            if(button(upTxt,x,y+128,350,34,trLock?MUTED:GOLD)){
                if(trLock)flash("Önce 3. sunuyu tamamla");
                else if(!r.upgradeLine(g,i))flash("Yeterli bazalt ve bakır yok");
                else flash("Hat raya yükseltildi");
            }
            btnY=y+178;
        }
        if(button("Hattı sök (+%50 iade)",x,btnY+32,350,34,RED)){
            if(r.demolishLine(g,i)){
                flash("Hat söküldü • Yük ve %50 malzeme iade edildi");
                open(0);
            }
        }
    }

    private void help(int x,int y){
        if(button(muted?"Ses kapalı   V":"Ses açık   V",x+186,y-43,114,28,BLUE))muted=!muted;
        String[] lines={"01    İlk sunu","İşçilerden bir sunak taşıyıcısı ata.",
                "Mantar topla. Açlık itaati düşürür.",
                "02    Üretim","İnşa menüsünden bir yapı seç ve boş kareye koy.",
                "Üretim işçileri tüm açık yapılara sırayla gider.",
                "Cüruf için atık sahası, likör ve yakıt için imbik kur.",
                "03    Derin madenler","C ile mağarayı bul. Tünele madenci ata.",
                "Kömür S2, kalay S3, demir S4, Bramit S5, Ramtin S6.",
                "Kanal/Ray kare kare çizilir; rayda 3 lokomotifçi ve canlı yakıt.",
                "04    Harita","WASD   Kamera     •     Tekerlek   Yakınlaştır",
                "M   Makro     H   Katman     G   Izgara     N   Yeni bölge",
                "Boşluk   Duraklat     F5   Kaydet     Esc   Menü"};
        for(int i=0;i<lines.length;i++){
            boolean header=lines[i].startsWith("0");
            label(lines[i],x,y+i*28,header?BODY:SMALL,header?GOLD:TEXT);
        }
    }
}

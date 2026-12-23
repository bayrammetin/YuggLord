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
    private static final int WORK=1, BUILD=2, STOCK=3, HELP=4, MINE=5, SITE=6, ANIMAL=7, CAVE=8, MOUNTS=9,
            RUIN=10, VEIN=11, LAIR=12;
    private static final String[] JOBS={"Boşta","Bakır","Mermer","Bazalt","Mantar","Sunak taşıyıcısı",
            "Madenci","Maden taşıyıcısı","Üretim işçisi","Avcı / Bakıcı"};
    private final SimulationEngine engine=new SimulationEngine();
    private int panel,placing=-1,selected,dropdown=-1,caveX,caveY,focusX,focusY;
    private int px=18,py=82,dragX,dragY;
    private boolean clicked,dragging,menu=true,win,overPanel;
    private String notice="";
    private float lifetime;
    private int capture=-1;
    private boolean checkIntro,checkBlessing,introActive;
    private int introCapture,blessingCapture;
    private IntroScreen intro;
    private boolean resume,audioPopup;
    private final SoundSystem audio=new SoundSystem();

    private void cue(int id){
        audio.playUi(id);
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
                case "--blessing-check" -> {app.checkBlessing=true;cfg.setInitialVisible(false);}
            }
        }
        new Lwjgl3Application(app,cfg);
    }

    @Override public void create(){
        try { art=new Art(); } catch(IOException ex){throw new IllegalStateException(ex);}
        skin=new UiSkin();
        batch=new SpriteBatch(8191);
        g=new Game(0);
        resetAtmosphere(g);
        audio.load(capture<0 && !checkIntro && !checkBlessing);
        engine.registerSystem(t->{
            if(win || g.gameOver)return;
            int n=g.demand.level();
            g.tick();
            if(g.gameOver){
                resume=false;
                open(0);
                audio.playUi(SoundSystem.SFX_HAZARD);
                vfx.addShake(0.85f);
                return;
            }
            if(n!=g.demand.level()){
                win=g.demand.level()==DivineDemand.ASCENSION;
                audio.playCycleComplete(win);
            }
        });
        Gdx.input.setInputProcessor(new InputAdapter(){
            @Override public boolean scrolled(float x,float y){
                if(!introActive && !menu && !win && !g.gameOver && !g.demand.hasPendingBlessingChoice())zoom(tile*(float)Math.pow(1.18,-y));
                return true;
            }
        });
        if(capture<0 && !checkBlessing){
            intro=new IntroScreen(art,skin,batch,!checkIntro,new IntroScreen.Listener(){
                @Override public void onTap(){audio.playUi(SoundSystem.SFX_TAP);}
                @Override public boolean isMuted(){return audio.isAllMuted();}
                @Override public void setMuted(boolean m){audio.setAllMuted(m);}
                @Override public float getAmbientLevel(){return audio.isAmbientMuted()?0f:audio.getAmbientLevel();}
                @Override public void setAmbientLevel(float level){audio.setAmbientLevel(level);}
                @Override public float getSfxLevel(){return audio.isSfxMuted()?0f:audio.getSfxLevel();}
                @Override public void setSfxLevel(float level){audio.setSfxLevel(level);}
                @Override public boolean isGridEnabled(){return grid;}
                @Override public void setGridEnabled(boolean e){grid=e;}
            });
            introActive=true;
            intro.show();
        }
        if(checkBlessing){
            start(new Game(1));
            g.world.getCentralAltar().completeCurrentCycle();
            g.demand.refresh();
            g.newestX=0;g.newestY=1;
            g.demand.pendingChoices[0]=Blessings.CLEAN_SMELTING;
            g.demand.pendingChoices[1]=Blessings.PREFAB_MASONRY;
            g.demand.pendingChoices[2]=Blessings.SANCTUARY_HYMN;
            g.demand.pendingChoiceCount=3;
        }
    }

    private void start(Game next){
        g=next;
        win=false;
        selected=0;
        notice="";
        lifetime=0;
        audioPopup=false;
        vfx.clear();
        audio.resetWorldState(next);
        resetAtmosphere(next);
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
        audio.dispose();
        batch.dispose();
        if(skin!=null)skin.dispose();
        art.texture.dispose();
    }

    @Override public void resize(int width,int height){
        if(introActive && intro!=null)intro.resize(width,height);
        else if(width>0 && height>0)Gdx.gl.glViewport(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
    }

    @Override public void pause(){
        if(introActive && intro!=null)intro.pause();
        else audio.pause();
    }

    @Override public void resume(){
        if(introActive && intro!=null)intro.resume();
        else audio.resume();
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
        skin.drawPanel(batch,h,x,y,a,b);
    }
    private boolean button(String text,int x,int y,int a,int b,int color){
        return button(text,x,y,a,b,color,false);
    }
    private boolean button(String text,int x,int y,int a,int b,int color,boolean active){
        boolean over=hover(x,y,a,b);
        skin.drawButton(batch,h,x,y,a,b,over,active,color);
        int textColor=(over||active)?0xfff5dc:((color==RED||color==MINT||color==MUTED||color==RITUAL)?color:TEXT);
        int txPos=x+a/2,tyPos=y+b/2-9;
        labelAlpha(text,txPos-width(text,SMALL)/2+1,tyPos+1,SMALL,0x06080b,0.85f);
        center(text,txPos,tyPos,SMALL,textColor);
        return hit(x,y,a,b);
    }
    private boolean menuButton(String text,int x,int y,int a,int b){
        boolean over=hover(x,y,a,b);
        skin.drawMenuButton(batch,h,x,y,a,b,over);
        int txPos=x+a/2,tyPos=y+b/2-11;
        labelAlpha(text,txPos-width(text,BODY)/2+1,tyPos+1,BODY,0x06080b,0.9f);
        center(text,txPos,tyPos,BODY,over?0xfff5dc:GOLD);
        return hit(x,y,a,b);
    }
    private void bar(int x,int y,int a,int value,int max,int color){
        skin.drawBar(batch,h,x,y,a,8,value,max,color);
    }
    private void open(int tab){
        panel=tab;
        placing=dropdown=-1;
        px=18;
        py=82;
        dragging=false;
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
        if(key(V)){audio.toggleAllMuted();flash(audio.isAllMuted()?"Ses kapalı":"Ses açık");}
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
            if(audioPopup)audioPopup=false;
            else if(dropdown>=0)dropdown=-1;
            else if(placing>=0 || panel!=0)open(0);
            else menu=true;
        }
        if(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)){audioPopup=false;open(0);}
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
            audio.update(g,dt,true,true,false,cx,cy,0,0,0,0);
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
        float halfW=(w*.5f)/tile, halfH=(h*.5f)/tile;
        audio.consumeEvents(g,capture<0 && !menu && !g.gameOver,cx,cy,halfW,halfH);
        vfx.consumeEvents(g,capture<0 && !menu);
        int left=(int)Math.floor(cx-w*.5/tile)-2, top=(int)Math.floor(cy-h*.5/tile)-2;
        int endX=left+(int)(w/tile)+5, endY=top+(int)(h/tile)+5;
        boolean simRunning=!menu && !win && !g.gameOver && !g.demand.hasPendingBlessingChoice()
                && !engine.getClock().isPaused() && capture<0;
        audio.update(g,dt,false,menu,simRunning,cx,cy,left,top,endX,endY);
        if(capture<0 && !menu){
            vfx.update(g,dt,left,top,endX,endY,simRunning);
        }
        if(capture>=0){
            animTime=2.4f;
            workAnimTime=1.6f;
        }else{
            float worldSpeed=simRunning?Math.min(2.5f,(float)engine.getClock().getSpeedMultiplier()):0f;
            boolean allowDissolve=!menu && !g.demand.hasPendingBlessingChoice();
            updateAtmosphere(g,dt,worldSpeed,allowDissolve,left,top,endX,endY);
        }
        shakePxX=(menu || capture>=0)?0f:vfx.shakeX();
        shakePxY=(menu || capture>=0)?0f:vfx.shakeY();
        Gdx.gl.glViewport(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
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
        if(checkBlessing){
            if(blessingCapture==0){
                captureImage("blessing0.png");
                g.demand.pendingChoices[0]=Blessings.SWIFT_MOUNTS;
                g.demand.pendingChoices[1]=Blessings.LORD_FAVOR;
                g.demand.pendingChoices[2]=Blessings.BLOOD_FRENZY;
                blessingCapture=1;
            }else{
                captureImage("blessing1.png");
                Gdx.app.exit();
            }
        }else if(capture>=0)captureFrame();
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
                g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
                for(int j=0;j<260 && !g.mines.isMineBuilt(0);j++)g.tick();
                g.sites.build(g,Sites.FOUNDRY,30,36);
                g.people.assignIdleWorkerToJob(JOB_CRAFTER);
                for(int j=0;j<4;j++)g.people.assignIdleWorkerToMineTunnel(g.mines,0,0);
                for(int j=0;j<500;j++)g.tick();
                focus(32,32);tile=16;mode=2;open(0);
            }
            case 4 -> {tile=43;grid=false;mode=0;open(HELP);}
            default -> Gdx.app.exit();
        }
    }

    private void selection(){
        fill(0,0,w,h,0x06080d,.90f);
        int mid=w/2,top=Math.max(16,h/2-332);
        sprite(art.glow,mid-560,top-200,1120,620,0x8a6534,.22f);
        sprite(skin.logo,mid-105+2,top+3,210,122,0x040508,.65f);
        sprite(skin.logo,mid-105,top,210,122,0xffffff,1f);
        center("K A D İ M   L O R D U N U   S E Ç",mid,top+132,SMALL,GOLD);
        box(mid-232,top+141,94,1,RIM);
        box(mid+138,top+141,94,1,RIM);
        int[] color={RED,GOLD,RITUAL};
        String[] notes={"Bakır ve savaş metalleri","Mermer ve bazalt bloklar","Mantar likörü ve kurbanlar"};
        for(int i=0;i<3;i++){
            int x=mid-471+i*322,y=top+162;
            boolean hot=hover(x,y,298,392);
            card(x,y,298,392);
            skin.drawPortraitFrame(batch,h,x+16,y+14,266,art.lords[i]);
            box(x+16,y+284,266,2,color[i]);
            center(DivineDemand.NAMES[i],x+149,y+292,HEADER,color[i]);
            center(DivineDemand.TITLES[i],x+149,y+322,BODY,TEXT);
            center(notes[i],x+149,y+346,SMALL,MUTED);
            center(DivineDemand.SHORT_TRAITS[i],x+149,y+367,SMALL,color[i]);
            if(hot)skin.drawPanelGlowFrame(batch,h,x,y,298,392,color[i]);
            if(hit(x,y,298,392))start(new Game(i));
        }
        center("Altı sunuyu tamamla ve dağın hâkimi ol.",mid,top+566,BODY,TEXT);
        if(resume && (menuButton("Oyuna dön",mid-105,top+598,210,44)||key(ESCAPE)))menu=false;
        else if(!resume && intro!=null && (menuButton("Ana menü",mid-105,top+598,210,44)||key(ESCAPE)))returnToIntroMenu();
    }

    private void victory(){
        fill(0,0,w,h,0x06080d,.84f);
        int x=w/2,y=h/2;
        card(x-260,y-202,520,404);
        skin.drawPortraitFrame(batch,h,x-86,y-174,172,art.lords[g.demand.lord]);
        skin.drawDivider(batch,h,x-210,y+14,420);
        center("Dağın hâkimi",x,y+28,HEADER,GOLD);
        center("Altı sunu tamamlandı. Yedi bölge senin.",x,y+72,BODY,TEXT);
        if(menuButton("Koloniyi yönetmeye devam et",x-140,y+122,280,44))win=false;
    }

    private com.badlogic.gdx.graphics.g2d.TextureRegion blessingIcon(byte id){
        return switch(id){
            case Blessings.DEEP_DRILLS, Blessings.SEISMIC_SUPPORTS -> art.mines[2];
            case Blessings.BLAST_FURNACE, Blessings.CLEAN_SMELTING -> art.sites[Sites.FOUNDRY];
            case Blessings.STRONG_HAULERS -> art.workers[0];
            case Blessings.PREFAB_MASONRY -> art.sites[Sites.CUTTER];
            case Blessings.SWIFT_MOUNTS -> art.animals[0];
            case Blessings.DEEP_VAULTS -> art.stores[2];
            case Blessings.BOUNTIFUL_SPORES -> art.sites[Sites.FARM];
            case Blessings.SANCTUARY_HYMN -> art.sites[Sites.SHRINE];
            case Blessings.LORD_FAVOR -> art.altar;
            default -> art.lords[g.demand.lord];
        };
    }

    private void blessingSelection(){
        fill(0,0,w,h,0x06080d,.88f);
        int count=g.demand.getPendingChoiceCount();
        if(count<=0)return;
        int cw=312,ch=356,gap=20;
        int totalW=count*cw+(count-1)*gap;
        int mid=w/2,top=Math.max(20,h/2-242);
        int n=g.demand.level();
        String baseUnlock=n<DivineDemand.BASE_UNLOCKS.length?DivineDemand.BASE_UNLOCKS[n]:"";
        skin.drawBolgeCrest(batch,h,mid-UiSkin.BOLGE_CREST_W/2,top-4);
        center("SUNU "+n,mid,top+7,BODY,GOLD);
        center("BİR LÜTUF / TEKNOLOJİ SEÇ   •   [1] [2] [3]",mid,top+44,BODY,TEXT);
        String sub="Yeni bölge ("+g.newestX+", "+g.newestY+") açıldı"+(baseUnlock.isEmpty()?"":("  •  "+baseUnlock));
        center(sub,mid,top+72,SMALL,MINT);
        int startX=mid-totalW/2,cardY=top+100;
        int[] pathColors={0xe67e45,GOLD,MINT};
        int[] keyCodes={NUM_1,NUM_2,NUM_3};
        int textMaxW=cw-36;
        for(int i=0;i<count;i++){
            byte id=g.demand.getPendingChoice(i);
            int path=Blessings.PATH[id];
            int accent=pathColors[Math.max(0,Math.min(2,path))];
            int x=startX+i*(cw+gap);
            boolean hot=hover(x,cardY,cw,ch);
            card(x,cardY,cw,ch);
            box(x+8,cardY+8,cw-16,3,accent);
            center(Blessings.PATH_NAMES[path],x+cw/2,cardY+18,SMALL,accent);
            skin.drawPortraitFrame(batch,h,x+cw/2-32,cardY+44,64,blessingIcon(id));
            center(Blessings.NAME[id],x+cw/2,cardY+120,BODY,GOLD);
            centerWrapped(Blessings.SHORT_EFFECT[id],x+cw/2,cardY+146,textMaxW,17,SMALL,accent);
            skin.drawDivider(batch,h,x+22,cardY+176,cw-44);
            int nextY=centerWrapped(Blessings.DESC1[id],x+cw/2,cardY+188,textMaxW,18,SMALL,TEXT);
            centerWrapped(Blessings.DESC2[id],x+cw/2,nextY+8,textMaxW,18,SMALL,MUTED);
            if(hot)skin.drawPanelGlowFrame(batch,h,x,cardY,cw,ch,accent);
            boolean pressed=button("SEÇ  ["+(i+1)+"]",x+28,cardY+ch-52,cw-56,36,accent,hot);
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
        fill(0,0,w,h,0x100508,.88f);
        int x=w/2,y=h/2;
        card(x-278,y-224,556,448);
        skin.drawPanelGlowFrame(batch,h,x-278,y-224,556,448,RED);
        skin.drawPortraitFrame(batch,h,x-73,y-196,146,art.lords[g.demand.lord]);
        center("KOLONİ DAĞILDI",x,y-28,HEADER,RED);
        center(g.defeatSummary(),x,y+16,BODY,GOLD);
        center("Tamamlanan sunu: "+g.demand.level()+"  •  Süre: "+formatTime((int)(g.time/20))+"  •  Ölüm/Terk: "+(g.deaths+g.fled),x,y+52,SMALL,TEXT);
        skin.drawDivider(batch,h,x-220,y+80,440);
        boolean saved=Files.isRegularFile(SAVE);
        if(button("Yeni Oyun ("+DivineDemand.NAMES[g.demand.lord]+")",x-150,y+98,300,40,GOLD))
            start(new Game(g.demand.lord));
        if(button("Lord Seç",x-(saved?150:88),y+150,saved?144:176,36,MINT)){
            resume=false;
            menu=true;
        }
        if(saved && button("Son Kaydı Yükle",x+6,y+150,144,36,BLUE))load();
    }

    private void hud(){
        YuggColonyManager p=g.people;
        skin.drawTopBar(batch,h,w,58);
        // Left Yugg compartment
        skin.drawInsetSlot(batch,h,8,6,200,44);
        icon(art.workers[0],16,10,36);
        label("Yugg  "+p.getYuggCount()+" / "+g.beds(),58,7,BODY,TEXT);
        label("Boşta "+p.getJobCount(JOB_IDLE)+"   Binek "+g.fauna.getActiveMountedCount()+"/"+g.fauna.mounts,58,30,SMALL,g.fauna.mounts>0?MINT:MUTED);
        if(hit(118,26,90,24))open(panel==MOUNTS?0:MOUNTS);
        // Obedience compartment
        skin.drawInsetSlot(batch,h,214,6,124,44);
        label("İtaat  %"+g.obedience,224,9,SMALL,GOLD);
        bar(224,33,104,g.obedience,100,g.obedience>45?BAR_GOLD:RED);
        // Resource compartment
        int resCount=0;
        for(byte i=1;i<=4;i++)if(g.store.getTotalStoredAcrossAll(i)>0)resCount++;
        if(resCount>0){
            skin.drawInsetSlot(batch,h,344,6,Math.max(76,resCount*70+12),44);
            int col=352;
            for(byte i=1;i<=4;i++){
                int n=g.store.getTotalStoredAcrossAll(i);
                if(n<=0)continue;
                icon(art.goods[i],col,15,26);
                label(""+n,col+30,17,BODY,TEXT);
                col+=70;
            }
        }
        // Ornate Region crest banner
        skin.drawBolgeCrest(batch,h,w-524,8);
        center("Bölge "+g.world.getLoadedChunkCount(),w-454,18,BODY,GOLD);
        // Time & utility buttons
        var clock=engine.getClock();
        if(button(clock.isPaused()?"Sürdür":"Duraklat",w-380,12,82,34,GOLD,clock.isPaused()))clock.setPaused(!clock.isPaused());
        int j=0;
        for(int v:new int[]{1,2,5}){
            boolean active=clock.getSpeedMultiplier()==v && !clock.isPaused();
            if(button(v+"×",w-294+j++*42,12,38,34,active?GOLD:TEXT,active)){
                clock.setSpeedMultiplier(v);clock.setPaused(false);
            }
        }
        if(button("Kaydet",w-168,12,70,34,TEXT))save();
        if(button(audio.isAllMuted()?"Ses×":"Ses",w-92,12,46,34,audio.isAllMuted()?RED:(audioPopup?GOLD:TEXT),audioPopup))audioPopup=!audioPopup;
        if(button("?",w-40,12,32,34,GOLD,panel==HELP))open(HELP);
        if(my<=58)clicked=false;
        demand();
        // Winged bottom dock
        int dockW=736,dockH=54,dockX=w/2-dockW/2,dockY=h-dockH;
        skin.drawBottomDock(batch,h,dockX,dockY,dockW,dockH);
        String[] tabs={"İşçiler","İnşa","Depo","Mağara","Sunak","Makro",MODES[mode]};
        boolean[] tabActive={panel==WORK,panel==BUILD,panel==STOCK,panel==CAVE||panel==MINE,false,tile<18,mode>0};
        for(int k=0;k<tabs.length;k++){
            if(button(tabs[k],dockX+14+102*k,dockY+11,96,36,tabActive[k]?GOLD:TEXT,tabActive[k])){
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
        if(hover(dockX-28,dockY,dockW+56,dockH))clicked=false;
        if(mode>0)tag(MODES[mode]+"   •   "+new String[]{"","Yugg ve ocaklar","Hareketli yükler","Kriz ve fauna","İtaat ve üretim"}[mode],w/2,102,TINT[mode]);
        overPanel=false;
        if(panel!=0)management();
        if(audioPopup)audioPopupCard();
        if(clicked)worldClick();
        if(g.collapseTicks>0)tag("İtaat çöküyor! Koloni dağılmak üzere",w/2,h-134,RED);
        else if(g.demand.wrath>0)tag("Lord öfkeli (%"+g.demand.wrath+")    •    Sunuyu acilen tamamla",w/2,h-134,RED);
        else if(g.store.getTotalRemainingSpaceAcrossAll()==0)tag("Depolar dolu    •    I ile yükselt veya yeni depo kur",w/2,h-134,RED);
        else if(g.danger>0)tag("İtaat düşüyor    •    Yiyecek ve tapınak gerekli",w/2,h-134,RED);
        if(placing>=0)tag((placing==PLACE_STORAGE?"Depo":Sites.NAMES[placing])+"   •   Boş kare seç    /    Sağ tık iptal",w/2,75,MINT);
        else if(g.time<g.newsUntil && !g.hasActiveLordEvent())tag(g.news,w/2,75,GOLD);
        if(g.hasActiveLordEvent() && placing<0)lordEventCard();
        if(!overPanel && my>58 && my<h-62 && mx<w-298){
            tag(inspection+"   •   "+tx+", "+ty,w/2,h-84,TEXT);
            if(!details.isEmpty())tag(details,w/2,h-108,BLUE);
        }
        if(debug)tag(Gdx.graphics.getFramesPerSecond()+" FPS    "+g.time+" tik    Bölge "+(tx>>6)+", "+(ty>>6),w/2,130,MINT);
    }

    private void audioPopupCard(){
        int aw=274,ah=186,ax=w-288,ay=64;
        card(ax,ay,aw,ah);
        label("SES KONTROLÜ",ax+14,ay+12,SMALL,GOLD);
        if(button("×",ax+aw-38,ay+8,24,24,RED)){audioPopup=false;overPanel=true;clicked=false;return;}
        skin.drawDivider(batch,h,ax+14,ay+36,aw-28);
        int ambPct=audio.ambientPercent();
        String ambText=ambPct==0?"Kapalı":"%"+ambPct;
        label("Ortam Sesi",ax+14,ay+44,SMALL,TEXT);
        label(ambText,ax+aw-14-width(ambText,SMALL),ay+44,SMALL,ambPct==0?RED:GOLD);
        if(button(audio.isAmbientMuted()||ambPct==0?"Aç":"Kapat",ax+14,ay+66,58,26,ambPct==0?MUTED:MINT,ambPct>0))
            audio.toggleAmbientMuted();
        if(button("–",ax+78,ay+66,28,26,TEXT))audio.stepAmbientLevel(-0.25f);
        bar(ax+112,ay+75,114,ambPct,100,BAR_GOLD);
        if(button("+",ax+232,ay+66,28,26,TEXT))audio.stepAmbientLevel(0.25f);

        int sfxPct=audio.sfxPercent();
        String sfxText=sfxPct==0?"Kapalı":"%"+sfxPct;
        label("Efekt Sesleri",ax+14,ay+98,SMALL,TEXT);
        label(sfxText,ax+aw-14-width(sfxText,SMALL),ay+98,SMALL,sfxPct==0?RED:MINT);
        if(button(audio.isSfxMuted()||sfxPct==0?"Aç":"Kapat",ax+14,ay+120,58,26,sfxPct==0?MUTED:MINT,sfxPct>0))
            audio.toggleSfxMuted();
        if(button("–",ax+78,ay+120,28,26,TEXT))audio.stepSfxLevel(-0.25f);
        bar(ax+112,ay+129,114,sfxPct,100,MINT);
        if(button("+",ax+232,ay+120,28,26,TEXT))audio.stepSfxLevel(0.25f);

        if(button(audio.isAllMuted()?"Tüm Sesleri Aç   (V)":"Tüm Sesleri Kapat   (V)",ax+14,ay+152,aw-28,26,audio.isAllMuted()?MINT:RED))
            audio.toggleAllMuted();
        if(hover(ax,ay,aw,ah)){overPanel=true;clicked=false;}
        else if(clicked){audioPopup=false;clicked=false;}
    }

    private void lordEventCard(){
        int leftBound=(panel!=0)?(px+392+12):14;
        int rightBound=w-288-12;
        int availW=Math.max(280,rightBound-leftBound);
        int cw=Math.min(548,availW);
        int x=leftBound+(availW-cw)/2,y=68;
        int textMaxW=Math.max(160,cw-140);
        String line1=g.eventBody,line2="";
        if(width(line1,SMALL)>textMaxW){
            int split=-1;
            for(int k=0;k<line1.length();k++){
                if(line1.charAt(k)==' ' && width(line1.substring(0,k),SMALL)<=textMaxW)split=k;
            }
            if(split>0){
                line2=line1.substring(split+1).trim();
                line1=line1.substring(0,split).trim();
            }
        }
        int ch=line2.isEmpty()?98:116;
        int accent=switch(g.eventTone){
            case Game.EVENT_TONE_RED -> RED;
            case Game.EVENT_TONE_RITUAL -> RITUAL;
            default -> GOLD;
        };
        card(x,y,cw,ch);
        skin.drawPanelGlowFrame(batch,h,x,y,cw,ch,accent);
        skin.drawPortraitFrame(batch,h,x+16,y+(ch-68)/2,68,art.lords[g.demand.lord]);
        label(g.eventTitle,x+98,y+12,BODY,accent);
        if(line2.isEmpty()){
            label(line1,x+98,y+39,SMALL,TEXT);
            if(!g.eventEffect.isEmpty())label(g.eventEffect,x+98,y+64,SMALL,MUTED);
        }else{
            label(line1,x+98,y+36,SMALL,TEXT);
            label(line2,x+98,y+55,SMALL,TEXT);
            if(!g.eventEffect.isEmpty())label(g.eventEffect,x+98,y+80,SMALL,MUTED);
        }
        if(button("×",x+cw-42,y+12,26,26,accent))g.dismissLordEvent();
        else if(hit(x,y,cw,ch))g.dismissLordEvent();
        if(hover(x,y,cw,ch))clicked=false;
    }

    private void demand(){
        int width=274,x=w-288,y=72;
        DivineDemand d=g.demand;
        int n=d.level();
        CentralAltar altar=g.world.getCentralAltar();
        int rows=0;
        for(int q:d.quota)if(q>0)rows++;
        boolean showSacBtn=d.sacrifices>0 || d.lord==DivineDemand.LORD_MORYA;
        boolean showStruct=d.structureQuota>0;
        boolean showMiracle=g.isMiracleActive();
        int height=114+40+(showMiracle?36:0)+(d.wrath>0?36:0)+rows*48+(showStruct?42:0)+(showSacBtn?44:0)+106;
        card(x,y,width,height);
        skin.drawPortraitFrame(batch,h,x+16,y+16,60,art.lords[d.lord]);
        label(DivineDemand.NAMES[d.lord],x+88,y+14,HEADER,GOLD);
        label("Sunu "+(n+1)+"   •   %"+d.percent(),x+88,y+45,SMALL,TEXT);
        int traitCol=d.lord==DivineDemand.LORD_MORYA?RITUAL:(d.lord==DivineDemand.LORD_KORHAN?RED:GOLD);
        label(DivineDemand.SHORT_TRAITS[d.lord],x+16,y+82,SMALL,traitCol);
        skin.drawDivider(batch,h,x+16,y+104,width-32);
        int a=y+114;
        boolean overdue=d.isOverdue();
        int pPct=d.patiencePercent();
        String pLabel=overdue?"SÜRE DOLDU":(showMiracle?("Sabır durdu  "+formatTime(d.patienceSecondsLeft())):("Sabır   "+formatTime(d.patienceSecondsLeft())));
        int pCol=overdue?RED:(showMiracle?RITUAL:(pPct>30?BAR_GOLD:GOLD));
        label(pLabel,x+16,a,SMALL,pCol);
        bar(x+16,a+22,width-32,overdue?100:pPct,100,pCol);
        a+=40;
        if(showMiracle){
            String mLabel=d.lord==DivineDemand.LORD_MORYA?"Kan Mucizesi":"Ayin Coşkusu";
            label(mLabel+"   "+g.miracleSecondsLeft()+" sn",x+16,a,SMALL,RITUAL);
            bar(x+16,a+20,width-32,g.miracleTicks,Math.max(1,g.miracleDurationTicks),RITUAL);
            a+=36;
        }
        if(d.wrath>0){
            label("Lord Öfkesi   %"+d.wrath,x+16,a,SMALL,RED);
            bar(x+16,a+20,width-32,d.wrath,DivineDemand.MAX_WRATH,RED);
            a+=36;
        }
        for(byte k=1;k<MAX_ITEM_TYPES;k++)if(d.quota[k]>0){
            skin.drawInsetSlot(batch,h,x+14,a-2,width-28,42);
            icon(art.goods[k],x+21,a+5,26);
            label(getResourceDisplayName(k),x+53,a+1,SMALL,TEXT);
            String amt=altar.getCurrentOfferedAmount(k)+" / "+d.quota[k];
            label(amt,x+width-22-width(amt,SMALL),a+1,SMALL,MINT);
            bar(x+53,a+24,width-75,altar.getCurrentOfferedAmount(k),d.quota[k],MINT);
            a+=48;
        }
        if(showStruct){
            int curStruct=Math.min(d.builtStructures,d.structureQuota);
            label("Anıt / Yapı Kotası",x+16,a,SMALL,GOLD);
            String st=curStruct+" / "+d.structureQuota;
            label(st,x+width-18-width(st,SMALL),a,SMALL,curStruct>=d.structureQuota?MINT:GOLD);
            bar(x+16,a+22,width-32,curStruct,d.structureQuota,curStruct>=d.structureQuota?MINT:GOLD);
            a+=42;
        }
        if(showSacBtn){
            String sacText=d.sacrifices>0
                    ?("Kurban sun    "+altar.getCurrentCycleSacrifices()+" / "+d.sacrifices)
                    :"Kan Mucizesi (1 Kurban)";
            int sacCol=d.sacrifices>0?RED:RITUAL;
            if(button(sacText,x+16,a,width-32,32,sacCol)
                    && !g.sacrifice())flash("Kota dolu veya boşta Yugg yok");
            a+=44;
        }
        label("Sonraki lütuf",x+16,a,SMALL,MUTED);
        label(DivineDemand.nextRewardLabel(n),x+16,a+20,SMALL,GOLD);
        skin.drawDivider(batch,h,x+16,a+46,width-32);
        label("Doğum  "+g.births+"    Ölüm  "+g.deaths+"    Göç  +"+g.migrants,x+16,a+56,SMALL,TEXT);
        label("Panik  "+g.danger+"     Terk  "+g.fled+"     Kavga  "+g.raids,x+16,a+79,SMALL,MUTED);
        if(hover(x,y,width,height))clicked=false;
        int chosenCount=d.getChosenBlessingCount();
        if(chosenCount>0){
            int b=y+height+10;
            int rowsShown=Math.min(chosenCount,6);
            int bh=46+rowsShown*24;
            card(x,b,width,bh);
            label("SEÇİLEN LÜTUFLAR",x+16,b+12,SMALL,GOLD);
            skin.drawDivider(batch,h,x+16,b+32,width-32);
            for(int i=0;i<rowsShown;i++){
                byte bid=d.getChosenBlessing(i);
                label("•   "+Blessings.NAME[bid],x+17,b+39+i*24,SMALL,MINT);
            }
            if(hover(x,b,width,bh))clicked=false;
        }else if(n>0){
            int b=y+height+10;
            int bh=46+Math.min(n,6)*21;
            card(x,b,width,bh);
            label("AÇILAN LÜTUFLAR",x+16,b+12,SMALL,GOLD);
            skin.drawDivider(batch,h,x+16,b+32,width-32);
            for(int i=1;i<=Math.min(n,6);i++)label("•   "+DivineDemand.GIFTS[i],x+17,b+39+(i-1)*21,SMALL,MINT);
            if(hover(x,b,width,bh))clicked=false;
        }
    }

    private void worldClick(){
        if(placing==PLACE_STORAGE){
            int slot=g.store.buildStorage(g,tx,ty);
            if(slot>=0){
                audio.playUi(SoundSystem.SFX_BUILD);
                selected=slot;
                open(STOCK);
            }else flash("Boş araziyi ve inşa bedelini kontrol et");
            return;
        }
        if(placing>=0){
            if(g.sites.build(g,placing,tx,ty)){
                audio.playUi(SoundSystem.SFX_BUILD);
                selected=g.sites.size-1;
                open(SITE);
            }else flash("Boş araziyi ve inşa bedelini kontrol et");
            return;
        }
        int animal=g.fauna.at(tx,ty),tamed=g.fauna.tamedAt(tx,ty),site=g.sites.at(tx,ty),storeSlot=g.store.getStorageSlotAt(tx,ty);
        int lair=g.fauna.lairAt(tx,ty),ruinSlot=g.world.getRuinSlotAt(tx,ty);
        if(animal>=0){selected=animal;open(ANIMAL);}
        else if(tamed>=0){selected=tamed;open(MOUNTS);}
        else if(lair>=0){selected=lair;focusX=tx;focusY=ty;open(LAIR);}
        else if(ruinSlot>=0){selected=ruinSlot;focusX=tx;focusY=ty;open(RUIN);}
        else if(g.world.hasFlagAt(tx,ty,FLAG_CAVE_ENTRANCE)){
            caveX=tx;caveY=ty;inspectCave();
        }else if(site>=0){selected=site;open(SITE);}
        else if(storeSlot>=0){selected=storeSlot;open(STOCK);}
        else if(tx==32 && ty==32)open(WORK);
        else if(g.world.isRichVeinAt(tx,ty)){focusX=tx;focusY=ty;open(VEIN);}
        else if(panel!=0)open(0);
        else {
            byte res=g.world.getSurfaceResourceTypeAt(tx,ty);
            if(res!=0){
                int amount=g.handMineTile(tx,ty);
                if(amount>0)flash("+"+amount+" "+getResourceDisplayName(res));
            }
        }
    }

    private void management(){
        String[] titles={"","İşçiler","İnşa","Depo","Rehber","Maden","Yapı","Fauna","Mağara","Binekler","Kadim Harabe","Zengin Damar","Fauna Yuvası"};
        int height=switch(panel){
            case MINE -> 244+33*g.mines.getUnlockedTunnelCount(selected);
            case STOCK -> 496;
            case BUILD -> 522;
            case WORK -> 442;
            case HELP -> 498;
            case SITE -> (selected>=0 && selected<g.sites.size && g.sites.built[selected] && g.sites.type[selected]==Sites.FOUNDRY)?432
                    :(selected>=0 && selected<g.sites.size && g.sites.built[selected] && Sites.works(g.sites.type[selected])?318:322);
            case ANIMAL -> 228;
            case MOUNTS -> 492;
            case RUIN -> 266;
            case VEIN -> 252;
            case LAIR -> 256;
            default -> 180;
        };
        int width=392;
        if(!Gdx.input.isButtonPressed(Input.Buttons.LEFT))dragging=false;
        if(dragging){px=mx-dragX;py=my-dragY;}
        px=Math.clamp(px,6,w-width-304);
        py=Math.clamp(py,64,h-height-62);
        overPanel=hover(px,py,width,height);
        card(px,py,width,height);
        skin.drawPanelHeader(batch,h,px,py,width,titles[panel],art);
        if(button("×",px+width-46,py+16,26,26,RED)){open(0);return;}
        if(hit(px+10,py+8,width-60,44)){dragging=true;dragX=mx-px;dragY=my-py;}
        int x=px+20,y=py+62;
        switch(panel){
            case WORK -> workers(x,y);
            case BUILD -> buildings(x,y);
            case STOCK -> storage(x,y);
            case HELP -> help(x,y);
            case MINE -> mine(x,y);
            case SITE -> site(x,y);
            case MOUNTS -> mountsPanel(x,y);
            case ANIMAL -> {
                if(selected<0 || selected>=g.fauna.size || g.fauna.respawn[selected]!=0){open(0);break;}
                label(g.fauna.displayName(selected)+"    •    Binekler  "+g.fauna.mounts,x,y,BODY,TEXT);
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
                            && g.mines.constructMineOnCave(g.world,caveX,caveY,g.store)>=0){
                        audio.playUi(SoundSystem.SFX_BUILD);
                        inspectCave();
                    }else flash("Maden sınırını ve serbest stokları kontrol et");
                }
            }
            case RUIN -> {
                Chunk ch=g.world.getChunk(WorldGrid.toChunkCoord(focusX),WorldGrid.toChunkCoord(focusY));
                int slot=ch==null?-1:ch.getRuinSlot(WorldGrid.toLocalCoord(focusX),WorldGrid.toLocalCoord(focusY));
                if(slot<0){open(0);break;}
                byte rk=ch.getRuinKind(slot);
                boolean done=ch.isRuinInspected(slot);
                byte rOre=ch.getRuinRewardOre(slot);
                int rAmt=ch.getRuinRewardAmount(slot);
                label(Game.RUIN_NAMES[rk],x,y,BODY,0x70ead6);
                labelWrapped(Game.RUIN_LORE[rk],x,y+28,350,19,SMALL,MUTED);
                label("Ödül: +"+rAmt+" "+getResourceDisplayName(rOre)+" • +1 Kadim Bilgi",x,y+86,SMALL,GOLD);
                label("Toplam Kadim Bilgi: "+g.ancientLoreCount+" (+%"+Math.min(25,g.ancientLoreCount*5)+" maden hızı)",x,y+112,SMALL,BLUE);
                if(!done){
                    if(button("Harabeyi İncele",x,y+146,350,40,MINT)){
                        if(g.inspectRuin(focusX,focusY)){
                            flash(Game.RUIN_NAMES[rk]+" incelendi!");
                        }
                    }
                }else{
                    label("Bu harabe incelendi; sırrı açığa çıkarıldı.",x,y+154,SMALL,MINT);
                }
            }
            case VEIN -> {
                byte res=g.world.getSurfaceResourceTypeAt(focusX,focusY);
                if(res==RESOURCE_NONE || !g.world.isRichVeinAt(focusX,focusY)){open(0);break;}
                byte hz=g.world.getRichVeinHazardAt(focusX,focusY);
                byte bonus=g.world.getRichVeinBonusOreAt(focusX,focusY);
                short rem=g.world.getSurfaceResourceAmountAt(focusX,focusY);
                label("Zengin "+getResourceDisplayName(res)+" Damarı",x,y,BODY,GOLD);
                label("Kalan rezerv: "+rem+"   •   Bonus: "+getResourceDisplayName(bonus),x,y+28,SMALL,MINT);
                label("Tehlike: "+Game.VEIN_HAZARDS[hz],x,y+52,SMALL,RED);
                label("Kazı sırasında işçilerde korku ve yorgunluk artar.",x,y+76,SMALL,MUTED);
                if(button("Elle Kaz (+10 & Bonus)",x,y+110,174,38,GOLD)){
                    int mined=g.handMineTile(focusX,focusY);
                    if(mined<=0)flash("Depolarda yer yok");
                }
                byte gatherRole=switch(res){
                    case RESOURCE_MARBLE -> JOB_GATHER_MARBLE;
                    case RESOURCE_BASALT -> JOB_GATHER_BASALT;
                    default -> JOB_GATHER_COPPER;
                };
                if(button("+ Toplayıcı ata",x+182,y+110,168,38,MINT) && !g.people.assignIdleWorkerToJob(gatherRole)){
                    flash("Boşta Yugg yok");
                }
            }
            case LAIR -> {
                if(selected<0 || selected>=g.fauna.lairCount || g.fauna.lairState[selected]==Fauna.LAIR_CLEARED){open(0);break;}
                boolean pac=g.fauna.lairState[selected]==Fauna.LAIR_PACIFIED;
                label(Fauna.lairName(g.fauna.lairKind[selected]),x,y,BODY,pac?MINT:RED);
                if(pac){
                    label("Bu yuva yatıştırıldı. Yakındaki Yugg'lar sakinleşir.",x,y+30,SMALL,MINT);
                    if(button("Binekleri Aç (P)",x,y+80,350,36,GOLD))open(MOUNTS);
                    break;
                }
                label("Etki: 4 kare inşa engeli • 8 kare korku ve yavaşlama",x,y+28,SMALL,RED);
                label("Avcı / Bakıcı Yugg: "+g.people.getJobCount(JOB_HUNTER),x,y+54,SMALL,BLUE);
                if(button("+ Avcı ata",x+230,y+49,120,26,MINT) && !g.people.assignIdleWorkerToJob(JOB_HUNTER))
                    flash("Boşta Yugg yok");
                if(g.fauna.lairOrder[selected]==Fauna.LAIR_ORDER_NONE){
                    if(button("Temizle (+"+Fauna.LAIR_CLEAR_MEAT_REWARD+" et)",x,y+96,170,40,RED)){
                        if(g.fauna.orderLair(g,selected,false))flash("Yuva temizleme emri verildi");
                        else flash("Depolarda "+Fauna.LAIR_CLEAR_MEAT_REWARD+" birim yer yok");
                    }
                    if(button("Yatıştır ("+Fauna.LAIR_PACIFY_MUSHROOM_COST+" mantar)",x+178,y+96,172,40,MINT)){
                        if(g.fauna.orderLair(g,selected,true))flash("Yatıştırma emri verildi • +1 binek");
                        else flash(Fauna.LAIR_PACIFY_MUSHROOM_COST+" mantar gerekli");
                    }
                    label("Yatıştırmak kalıcı sakinleştirme aurası sağlar.",x,y+148,SMALL,MUTED);
                }else{
                    String ord=g.fauna.lairOrder[selected]==Fauna.LAIR_ORDER_PACIFY?"Yatıştırma sürüyor (10 mantar taşınacak)":"Temizleme sürüyor (Yugg yola çıkıyor)";
                    label(ord,x,y+98,SMALL,GOLD);
                    if(button("Emri iptal et",x,y+128,350,34,RED))g.fauna.cancelLairOrder(g,selected);
                }
            }
        }
        if(overPanel)clicked=false;
    }

    private void workers(int x,int y){
        YuggColonyManager p=g.people;
        label("Boşta  "+p.getJobCount(JOB_IDLE)+"    •    Madende  "+p.getJobCount(JOB_MINE_WORKER),x,y,BODY,GOLD);
        if(g.fauna.mounts>0 && button("Binekler ("+g.fauna.mounts+")",x+232,y-4,120,26,GOLD))open(MOUNTS);
        skin.drawDivider(batch,h,x,y+28,352);
        int j=0;
        for(byte role=1;role<TOTAL_JOB_TYPES;role++){
            if(role==JOB_MINE_WORKER)continue;
            int a=y+38+37*j++;
            byte item=YuggColonyManager.jobToResourceType(role);
            icon(item>0?art.goods[item]:switch(role){
                case JOB_HAUL_TO_ALTAR -> art.altar;
                case JOB_MINE_HAULER -> art.mines[1];
                case JOB_CRAFTER -> art.sites[2];
                default -> art.animals[0];
            },x,a,28);
            label(JOBS[role],x+38,a+4,BODY,role==JOB_HAUL_TO_ALTAR?GOLD:TEXT);
            if(button("–",x+226,a,32,28,TEXT))p.unassignWorkerFromJob(role);
            skin.drawCounterWell(batch,h,x+260,a,58,28);
            center(""+p.getJobCount(role),x+289,a+4,BODY,TEXT);
            if(button("+",x+320,a,32,28,TEXT) && !p.assignIdleWorkerToJob(role))flash("Boşta Yugg yok");
        }
        label("Sunak taşıyıcıları kotayı otomatik izler.",x,y+337,SMALL,MUTED);
    }

    private void mountsPanel(int x,int y){
        Fauna f=g.fauna;
        label("Evcil: "+f.mounts+"   •   Aktif binilen: "+f.getActiveMountedCount()+"   (Kısayol: P)",x,y,SMALL,BLUE);
        skin.drawDivider(batch,h,x,y+22,352);
        if(f.mounts==0){
            label("Henüz evcilleştirilmiş binek yok.",x,y+42,BODY,TEXT);
            label("Mağara çevresindeki taş böceği veya kaya",x,y+78,SMALL,MUTED);
            label("kertenkelelerine tıklayıp 6 mantarla evcilleştir.",x,y+102,SMALL,MUTED);
            label("• Taş böceği: 4× yük kapasitesi (40 birim)",x,y+146,SMALL,GOLD);
            label("• Kaya kertenkelesi: 2.5× yük ve +%45 hız",x,y+172,SMALL,MINT);
            return;
        }
        int limit=Math.min(f.mounts,7);
        for(int m=0;m<limit;m++){
            int rowY=y+30+m*52;
            skin.drawInsetSlot(batch,h,x-4,rowY-2,360,46);
            byte sp=f.mountSpecies[m];
            int r=f.mountRider[m];
            icon(art.animals[sp==Fauna.SPECIES_BEETLE?0:2],x+2,rowY+2,36);
            label(Fauna.speciesName(sp)+" #"+(m+1),x+46,rowY,SMALL,TEXT);
            String state=r<0?"Otlakta boşta":(f.mountBoarded[m]?("Binici: "+JOBS[g.people.getJobRole(r)]):"Biniciye yürüyor");
            label(state,x+46,rowY+20,SMALL,f.mountBoarded[m]?MINT:MUTED);
            byte pol=f.mountPolicy[m];
            if(button(Fauna.POLICY_NAMES[pol],x+202,rowY+6,74,28,pol==Fauna.POLICY_PEN?MUTED:GOLD))f.cycleMountPolicy(g,m);
            if(r>=0 && button("İn",x+280,rowY+6,34,28,RED))f.dismount(g,m);
            if(button("Git",x+318,rowY+6,32,28,BLUE))focus((int)f.mountX[m],(int)f.mountY[m]);
        }
        label("Rol düğmesiyle Oto / Lojistik / Toplayıcı / Dinlen seç.",x,y+398,SMALL,MUTED);
    }

    private void buildings(int x,int y){
        label("Bedel   •   Eşit miktarda mermer ve bazalt",x,y,SMALL,GOLD);
        int depY=y+26;
        int depCost=g.storageBuildCost();
        skin.drawInsetSlot(batch,h,x-4,depY-3,360,48);
        icon(art.stores[1],x+2,depY,42);
        label("Depo",x+54,depY+1,BODY,TEXT);
        int depCap=STORAGE_CAPACITY_LVL1*(g.demand.hasBlessing(Blessings.DEEP_VAULTS)?140:100)/100;
        label(depCap+" kapasite • En yakın lojistik",x+54,depY+23,SMALL,MUTED);
        if(button(depCost+" + "+depCost,x+274,depY+5,76,32,MINT)){
            if(!g.canAffordBlueprint(depCost,depCost))
                flash("Serbest mermer ve bazalt stoku yetersiz");
            else {open(0);placing=PLACE_STORAGE;return;}
        }
        for(int t=0;t<Sites.NAMES.length;t++){
            int a=y+78+t*54;
            boolean locked=t>=2 && g.demand.level()<1;
            int cost=g.siteBuildCost(t);
            skin.drawInsetSlot(batch,h,x-4,a-3,360,48);
            icon(art.sites[t],x+2,a,42);
            label(Sites.NAMES[t],x+54,a+1,BODY,TEXT);
            String info=t==Sites.FOUNDRY?"Cevher + yakıt → alaşım + cüruf":Sites.INFO[t];
            label(info,x+54,a+23,SMALL,MUTED);
            if(button(locked?"1. sunu":cost+" + "+cost,x+274,a+5,76,32,locked?MUTED:MINT)){
                if(locked)flash("Önce ilk sunuyu tamamla");
                else if(!g.canAffordBlueprint(cost,cost))
                    flash("Serbest mermer ve bazalt stoku yetersiz");
                else {open(0);placing=t;return;}
            }
        }
    }

    private void storage(int x,int y){
        StorageManager s=g.store;
        if(s.getStorageCount()<=0)return;
        selected=Math.clamp(selected,0,s.getStorageCount()-1);
        int slot=selected;
        byte lvl=s.getStorageLevel(slot);
        boolean isBuilt=s.isStorageBuilt(slot);
        label("Depo #"+(slot+1)+"/"+s.getStorageCount()+"  •  "+(isBuilt?("S"+lvl+"  •  "+s.getTotalStoredInSlot(slot)+"/"+s.getCapacity(slot)):("Şantiye %"+s.buildProgressPercent(slot))),x,y,SMALL,GOLD);
        if(s.getStorageCount()>1){
            if(button("<",x+262,y-4,26,26,TEXT))selected=(slot+s.getStorageCount()-1)%s.getStorageCount();
            if(button(">",x+291,y-4,26,26,TEXT))selected=(slot+1)%s.getStorageCount();
            if(button("Git",x+320,y-4,32,26,GOLD))focus(s.getStorageWorldX(selected),s.getStorageWorldY(selected));
        }
        bar(x,y+25,352,isBuilt?s.getTotalStoredInSlot(slot):s.buildProgressPercent(slot),isBuilt?s.getCapacity(slot):100,isBuilt?MINT:GOLD);
        int rowY=y+40;
        if(!isBuilt){
            label("Yugg'lar malzeme taşıyor...",x,rowY+5,SMALL,GOLD);
        }else if(lvl<3){
            int upCost=s.getEffectiveUpgradeCost(lvl);
            if(button("S"+(lvl+1)+" Yükselt  •  "+upCost+" + "+upCost,x,rowY,214,29,MINT)){
                if(!s.upgradeStorage(slot))flash("Yükseltme için "+upCost+" mermer ve "+upCost+" bazalt gerekli");
                else {
                    audio.playUi(SoundSystem.SFX_BUILD);
                    float sxPos=s.getStorageWorldX(slot)+.5f,syPos=s.getStorageWorldY(slot)+.5f;
                    g.events().push(WorldEvents.EVT_SPEND,sxPos,syPos,RESOURCE_MARBLE,upCost,0);
                    g.events().push(WorldEvents.EVT_SPEND,sxPos,syPos,RESOURCE_BASALT,upCost,0);
                }
            }
        }else{
            label("Maksimum seviye (S3)",x,rowY+5,SMALL,GOLD);
        }
        if((!isBuilt || s.getBuiltStorageCount()>1) && button(isBuilt?"Yık (+%50)":"İptal et",x+224,rowY,128,29,RED)){
            if(s.demolishStorage(g,slot)){
                audio.playUi(SoundSystem.SFX_STONE);
                selected=Math.clamp(slot,0,s.getStorageCount()-1);
                flash(isBuilt?"Depo yıkıldı • Stoklar aktarıldı ve %50 iade edildi":"Depo şantiyesi iptal edildi");
                return;
            }
        }
        label("Koloni toplamı: "+s.getTotalStoredAcrossAll()+" / "+s.getTotalCapacityAcrossAll(),x,y+76,SMALL,MUTED);
        skin.drawDivider(batch,h,x,y+94,352);
        int j=0;
        for(byte i=1;i<MAX_ITEM_TYPES;i++){
            int n=s.getStoredAmount(slot,i);
            int all=s.getTotalStoredAcrossAll(i);
            if(all<=0)continue;
            int a=x+(j%2)*179,b=y+102+(j/2)*35;
            skin.drawInsetSlot(batch,h,a-2,b-2,172,30);
            if(art.goods[i]!=null) icon(art.goods[i],a+2,b+1,24);
            label(getResourceDisplayName(i),a+30,b+4,SMALL,TEXT);
            String amount=s.getStorageCount()>1?(n+"/"+all):(""+n);
            label(amount,a+164-width(amount,SMALL),b+4,SMALL,n>0?GOLD:MUTED);
            if(n>0 && hit(a,b,170,27)){
                int taken=s.withdraw(slot,i,10);
                if(taken>0)g.events().push(WorldEvents.EVT_SPEND,s.getStorageWorldX(slot)+.5f,s.getStorageWorldY(slot)+.5f,i,taken,0);
                flash("Stok azaltıldı");
            }
            j++;
        }
        label("Ürüne tıklayarak seçili depodan 10 birim atabilirsin",x,y+402,SMALL,MUTED);
    }

    private void site(int x,int y){
        Sites s=g.sites;
        if(selected<0 || selected>=s.size){open(0);return;}
        int t=s.type[selected];
        skin.drawPortraitFrame(batch,h,x+4,y+4,56,art.sites[t]);
        byte prod=s.product[selected];
        label(t==Sites.FOUNDRY?(Sites.NAMES[t]+"  S"+s.level[selected]):Sites.NAMES[t],x+74,y+4,BODY,GOLD);
        label(t==Sites.FOUNDRY?Sites.recipeSummary(t,prod):Sites.INFO[t],x+74,y+30,SMALL,MUTED);
        skin.drawDivider(batch,h,x,y+68,352);
        if(!s.built[selected]){
            int pct=s.buildProgressPercent(g,selected);
            label("Şantiye inşa ediliyor  •  %"+pct,x,y+78,BODY,GOLD);
            bar(x,y+110,352,pct,100,GOLD);
            label("Kalan malzeme: "+s.marbleNeed[selected]+" mermer, "+s.basaltNeed[selected]+" bazalt",x,y+132,SMALL,MUTED);
            if(button("Şantiyeyi iptal et",x,y+208,352,34,RED)){
                if(s.demolish(g,selected)){
                    audio.playUi(SoundSystem.SFX_STONE);
                    flash(Sites.NAMES[t]+" şantiyesi iptal edildi");
                    open(0);
                }
            }
            return;
        }
        int demolishY=y+208;
        if(Sites.works(t)){
            if(button(s.paused[selected]?"Başlat":"Durdur",x+243,y+76,109,32,GOLD,s.paused[selected]))s.paused[selected]=!s.paused[selected];
            label("Üretim işçisi    "+g.people.getJobCount(JOB_CRAFTER),x,y+80,BODY,BLUE);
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
                    int bx=x+(r%2)*179,by=y+184+(r/2)*36;
                    if(button(text,bx,by,173,30,rec==prod?GOLD:(locked?RED:MUTED),rec==prod)){
                        if(locked)flash("Bu reçete için Dökümhane S"+req+" gerekli");
                        else if(!s.setProduct(g,selected,rec))flash("Reçete değiştirilemedi");
                    }
                }
                if(lvl<Sites.FOUNDRY_MAX_LEVEL){
                    int mc=Sites.upgradeMarbleCost(lvl),bc=Sites.upgradeBasaltCost(lvl);
                    if(button("Dökümhaneyi S"+(lvl+1)+" yap   "+mc+" mermer / "+bc+" bazalt",x,y+268,352,32,GOLD)){
                        if(!s.upgrade(g,selected))flash("Yeterli mermer ve bazalt yok");
                        else audio.playUi(SoundSystem.SFX_BUILD);
                    }
                }else{
                    label("Maksimum seviye (S"+Sites.FOUNDRY_MAX_LEVEL+")",x,y+272,SMALL,MINT);
                }
                demolishY=y+312;
            }else{
                label("Tampon  Girdi:"+s.inA[selected]+"  Çıktı:"+s.outBuf[selected],x+117,y+124,SMALL,GOLD);
                if(t==Sites.STILL){
                    int j=0;
                    for(byte k:Sites.POTIONS){
                        if(button(getResourceDisplayName(k),x+119*j++,y+165,113,32,k==prod?GOLD:MUTED,k==prod))s.setProduct(g,selected,k);
                    }
                }
                demolishY=y+204;
            }
        }else if(t==Sites.DUMP)label("Toplam cüruf   "+s.waste,x,y+85,BODY,GOLD);
        else label(t==Sites.HOME?"Yatak   "+g.beds():"İtaat   %"+g.obedience,x,y+85,BODY,MINT);
        int refund=g.siteBuildCost(t)/2;
        if(button("Yapıyı yık   (+"+refund+" mermer / bazalt)",x,demolishY,352,34,RED)){
            if(s.demolish(g,selected)){
                audio.playUi(SoundSystem.SFX_STONE);
                flash(Sites.NAMES[t]+" yıkıldı • +"+refund+" mermer ve bazalt iade edildi");
                open(0);
            }
        }
    }

    private int dropdownTop(int y,byte level){
        return Math.min(y+105+dropdown*33,h-70-25*getAvailableResourceCountForLevel(level));
    }

    private void mine(int x,int y){
        MineManager m=g.mines;
        int i=selected,n=m.getUnlockedTunnelCount(i);
        byte level=m.getMineLevel(i);
        boolean mineBuilt=m.isMineBuilt(i);
        label(mineBuilt?("Seviye "+level+"    •    "+m.getTotalInsideWorkersInMine(i)+" içeride"):("Şantiye  %"+m.buildProgressPercent(i)),x,y+2,SMALL,mineBuilt?GOLD:MINT);
        if(button("Yık",x+284,y-2,68,26,RED)){
            if(m.demolishMine(g,i)){
                audio.playUi(SoundSystem.SFX_STONE);
                flash("Maden yıkıldı • %50 malzeme iade edildi");
                inspectCave();
                return;
            }
        }
        skin.drawDivider(batch,h,x,y+30,352);
        if(dropdown>=0 && clicked){
            int a=dropdownTop(y,level);
            int k=(my-a)/25;
            if(hover(x+32,a,136,25*getAvailableResourceCountForLevel(level)))
                m.setTunnelResource(i,dropdown,getAvailableResourceAt(level,k));
            dropdown=-1;clicked=false;
        }
        if(level<6 && button("S"+(level+1)+"   "+m.getEffectiveUpgradeBasaltCost(level)+" bazalt  "+m.getEffectiveUpgradeCopperCost(level)+" bakır",x,y+38,174,30,GOLD)){
            int bc=m.getEffectiveUpgradeBasaltCost(level),cc=m.getEffectiveUpgradeCopperCost(level);
            if(!m.upgradeMineLevel(i,g.store))flash("Yeterli bazalt ve bakır yok");
            else {
                audio.playUi(SoundSystem.SFX_BUILD);
                float mxp=m.getMineWorldX(i)+.5f,myp=m.getMineWorldY(i)+.5f;
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_BASALT,bc,0);
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_COPPER,cc,0);
            }
        }
        if(n<m.getMaxTunnelCount(i) && button("+ Tünel  "+m.getEffectiveUnlockTunnelCost(n)+" bakır / mermer",x+178,y+38,174,30,BLUE)){
            int tc=m.getEffectiveUnlockTunnelCost(n);
            if(!m.unlockNewTunnel(i,g.store))flash("Yeterli mermer ve bakır yok");
            else {
                audio.playUi(SoundSystem.SFX_BUILD);
                float mxp=m.getMineWorldX(i)+.5f,myp=m.getMineWorldY(i)+.5f;
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_COPPER,tc,0);
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_MARBLE,tc,0);
            }
        }
        for(int j=0;j<n;j++){
            int a=y+76+j*33;
            label(""+(j+1),x+6,a+5,SMALL,GOLD);
            if(button(getResourceDisplayName(m.getTunnelResource(i,j))+"   v",x+32,a,136,28,TEXT))dropdown=j;
            if(button("–",x+182,a,32,28,TEXT))g.people.unassignWorkerFromMineTunnel(m,i,j);
            skin.drawCounterWell(batch,h,x+217,a,100,28);
            center(m.getTunnelAssignedWorkers(i,j)+" / "+m.getMaxWorkersPerTunnel(i),x+267,a+5,SMALL,TEXT);
            if(button("+",x+320,a,32,28,TEXT) && !g.people.assignIdleWorkerToMineTunnel(m,i,j))flash("Tünel dolu veya boşta Yugg yok");
        }
        int j=0;
        int resBaseY=y+86+n*33;
        for(byte k=1;k<MAX_ITEM_TYPES;k++){
            int amount=m.getReserveAmount(i,k);
            if(amount<=0)continue;
            int a=x+(j%4)*88,b=resBaseY+(j/4)*25;
            if(art.goods[k]!=null) icon(art.goods[k],a,b,22);
            label(""+amount,a+25,b+2,SMALL,GOLD);
            j++;
        }
        int infoY=y+144+n*33;
        if(g.hazard[i]!=0) label(Game.HAZARDS[g.hazard[i]]+"    "+(g.downtime[i]+19)/20+" sn",x,infoY,SMALL,RED);
        else label("Depoya taşımak için maden taşıyıcısı ata.",x,infoY,SMALL,BLUE);
        if(dropdown>=0){
            int a=dropdownTop(y,level);
            int cnt=getAvailableResourceCountForLevel(level);
            skin.drawInsetSlot(batch,h,x+30,a-2,140,cnt*25+4);
            for(int k=0;k<cnt;k++)
                button(getResourceDisplayName(getAvailableResourceAt(level,k)),x+32,a+k*25,136,25,GOLD);
        }
    }

    private void help(int x,int y){
        label("Kontroller ve oyun rehberi",x,y+3,SMALL,MUTED);
        if(button(audio.isAllMuted()?"Ses kapalı   V":"Ses açık   V",x+228,y-2,124,26,GOLD,!audio.isAllMuted()))audio.toggleAllMuted();
        skin.drawDivider(batch,h,x,y+30,352);
        String[] lines={"01    İlk sunu","İşçilerden bir sunak taşıyıcısı ata.",
                "Mantar topla. Açlık itaati düşürür.",
                "02    Üretim","İnşa menüsünden bir yapı seç ve boş kareye koy.",
                "Üretim işçileri tüm açık yapılara sırayla gider.",
                "Cüruf için atık sahası, likör ve yakıt için imbik kur.",
                "03    Derin madenler","C ile mağarayı bul. Tünele madenci ata.",
                "Kömür S2, kalay S3, demir S4, Bramit S5, Ramtin S6.",
                "Depoya taşımak için maden taşıyıcısı ve evcil binekler kullan.",
                "04    Harita","WASD   Kamera     •     Tekerlek   Yakınlaştır",
                "M   Makro     H   Katman     G   Izgara     N   Yeni bölge",
                "Boşluk   Duraklat     F5   Kaydet     Esc   Menü"};
        for(int i=0;i<lines.length;i++){
            boolean header=lines[i].startsWith("0");
            label(lines[i],x,y+40+i*26,header?BODY:SMALL,header?GOLD:TEXT);
        }
    }
}

package com.yugglord.preview;

import static com.yugglord.core.Lang.t;
import com.yugglord.core.Lang;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.backends.lwjgl3.*;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.ScreenUtils;
import com.yugglord.core.HudLayout;
import com.yugglord.core.SimulationEngine;
import com.yugglord.world.*;
import java.io.IOException;
import java.nio.file.*;
import static com.badlogic.gdx.Input.Keys.*;
import static com.yugglord.preview.Art.*;
import static com.yugglord.world.TileConstants.*;
import static com.yugglord.world.MineManager.*;

public final class MapPreviewApp extends Playfield {
    private static boolean isMacOs() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows");
    }

    static Path resolveSavePath() {
        String appPath = System.getProperty("jpackage.app-path");
        if (isMacOs() && appPath != null && !appPath.isBlank()) {
            return Path.of(System.getProperty("user.home"), "Library", "Application Support", "YuggLord", "saves", "colony.dat");
        }
        // Kayıtlar oyun klasöründe dursaydı yeni sürümü başka klasöre çıkaran oyuncu onları bulamazdı
        String appData = System.getenv("APPDATA");
        if (isWindows() && appPath != null && !appPath.isBlank() && appData != null && !appData.isBlank()) {
            return Path.of(appData, "YuggLord", "saves", "colony.dat");
        }
        return besideGame();
    }

    /** Kaynaktan çalışırken ve v0.5.4'e kadarki Windows paketlerinde kayıt yeri. */
    private static Path besideGame() {
        String appPath = System.getProperty("jpackage.app-path");
        return Path.of(appPath == null || appPath.isBlank() ? "YuggLord.exe" : appPath)
                .toAbsolutePath().getParent().resolve("saves/colony.dat");
    }

    private static final Path SAVE = resolveSavePath();
    private static final int WORK=1, BUILD=2, STOCK=3, HELP=4, MINE=5, SITE=6, ANIMAL=7, CAVE=8, MOUNTS=9,
            RUIN=10, VEIN=11, LAIR=12, GARDEN=13, DEV=14;
    private static final String[] JOBS = Lang.list("hud.bosta","hud.bakir","hud.mermer","hud.bazalt","hud.mantar","hud.sunakTasiyicisi",
            "hud.madenci","hud.madenTasiyicisi","hud.uretimIscisi","hud.avciBakici","hud.bahcivan","hud.kervanci","hud.asker","hud.vagoncu");
    private final SimulationEngine engine=new SimulationEngine();
    private final Guide.Hints guideHints=new Guide.Hints();
    private Guide.Hint openingHint, contextualHint, focusedHint;
    private int panel,placing=-1,selected,dropdown=-1,caveX,caveY,focusX,focusY;
    private int px=18,py=68,dragX,dragY;
    private boolean clicked,dragging,menu=true,win,overPanel;
    private static final int LAYER_NONE=0, LAYER_PANEL=1, LAYER_AUDIO=2, LAYER_EVENT=3;
    private static final int AUDIO_W=274, AUDIO_H=186, AUDIO_Y=64;
    private boolean escUsed;
    private int eventX,eventW,eventH;
    private final int eventY=68;
    private String[] eventBodyLines={},eventEffectLines={};
    private boolean minimapCollapsed,minimapDragging,logExpanded=true;
    private int lastSeenLogSerial,stockTab,stockPage,mountPage;
    private byte chainItem=ITEM_RUNE_CORE;
    private int chainRow;
    private final int[] minimapBounds=new int[4];
    private final String[] bottleneckMsgs=new String[6];
    private final byte[] bottleneckTones=new byte[6];
    private final byte[] ecoOrder=new byte[MAX_ITEM_TYPES];
    private String notice="";
    private float lifetime;
    private int capture=-1;
    private PackageCheck packageGraphics;
    private int packageGraphicsFrame;
    private long packageGraphicsDeadline;
    private boolean packageGraphicsReady;
    private final UpdateCheck updates=new UpdateCheck();
    /** --scenario ile açılan hazır koloninin lordu; olağan açılışta -1. */
    private int scenario=-1;
    private boolean checkIntro,checkBlessing,introActive;
    private int introCapture,blessingCapture;
    private IntroScreen intro;
    private boolean resume,audioPopup;
    SaveSlots slots=new SaveSlots(SAVE);
    /** Oynanan koloninin yuvası; yeni oyunda ve otomatik kayıttan açılınca SaveSlots.NONE. */
    int currentSlot=SaveSlots.NONE;
    private long savedTick;
    private boolean touched,offeringDone,quitting,checkMenu;
    private int menuCapture;
    private final GameMenu overlay=new GameMenu(this);
    final SoundSystem audio=new SoundSystem();
    private float settingsAge;

    private void cue(int id){
        audio.playUi(id);
    }


    public static void main(String[] args) throws IOException {
        boolean graphicsCheck=args.length>0 && args[0].equals("--package-graphics-check");
        boolean packageCheck=graphicsCheck || args.length>0 && args[0].equals("--package-check");
        if(isMacOs() || packageCheck){
            System.setProperty("java.awt.headless","true");
        }
        if(packageCheck && args.length!=2)throw new IllegalArgumentException("A package check needs an output directory");
        PackageCheck check=packageCheck?new PackageCheck(Path.of(args[1])):null;
        try {
            if(check!=null)check.verify();
            if(!packageCheck || graphicsCheck)launch(args,check);
        } catch(IOException | RuntimeException | LinkageError ex) {
            if(check!=null)check.recordFailure(ex);
            throw ex;
        }
    }

    private static void launch(String[] args,PackageCheck graphicsCheck){
        Lwjgl3ApplicationConfiguration cfg=new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Yugg Lord");
        cfg.setWindowedMode(1280,760);
        cfg.setWindowSizeLimits(880,560,-1,-1);

        cfg.setForegroundFPS(60);
        if(!isMacOs()){
            cfg.setWindowIcon("assets/textures/altar_golden_128.png");
        }
        MapPreviewApp app=new MapPreviewApp();
        app.packageGraphics=graphicsCheck;
        if(graphicsCheck!=null)cfg.setInitialVisible(false);
        if(args.length>0){
            switch(args[0]){
                case "--scenario" -> {
                    app.scenario=args.length>1?Math.clamp(Integer.parseInt(args[1])-1,0,2):0;
                    app.slots=new SaveSlots(SAVE.resolveSibling("senaryo").resolve("colony.dat")); // Oyuncunun kayıtları yerinde kalsın
                }
                case "--check" -> {app.capture=0;cfg.setInitialVisible(false);}
                case "--road-check" -> {app.capture=ROAD_CAPTURE;cfg.setInitialVisible(false);}
                case "--war-check" -> {app.capture=WAR_CAPTURE;cfg.setInitialVisible(false);}
                case "--light-check" -> {app.capture=LIGHT_CAPTURE;cfg.setInitialVisible(false);}
                case "--life-check" -> {app.capture=LIFE_CAPTURE;cfg.setInitialVisible(false);}
                case "--work-check" -> {app.capture=WORK_CAPTURE;cfg.setInitialVisible(false);}
                case "--intro-check" -> {app.checkIntro=true;cfg.setInitialVisible(false);}
                case "--menu-check" -> {app.checkMenu=true;cfg.setInitialVisible(false);}
                case "--blessing-check" -> {app.checkBlessing=true;cfg.setInitialVisible(false);}
            }
        }
        cfg.setWindowListener(new Lwjgl3WindowAdapter(){
            @Override public boolean closeRequested(){return app.closeAllowed();}
        });
        new Lwjgl3Application(app,cfg);
    }

    @Override public void create(){
        try { art=new Art(); } catch(IOException ex){throw new IllegalStateException(ex);}
        skin=new UiSkin();
        batch=new SpriteBatch(8191);
        if(interactive() && isWindows()){
            try{SaveSlots.importFrom(besideGame().getParent(),SAVE.getParent());}
            catch(IOException e){e.printStackTrace();} // Eski kayıtlar yerinde durur; oyun yine açılır
        }
        Path file=SAVE.resolveSibling("settings.properties");
        settings=interactive()?Settings.load(file):new Settings(file);
        Lang.use(settings.language);
        g=new Game(0);
        resetAtmosphere(g);
        audio.load(interactive());
        applySettings();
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
                offeringDone=true;
                win=g.demand.finished();
                audio.playCycleComplete(win);
            }
        });
        Gdx.input.setInputProcessor(new InputAdapter(){
            @Override public boolean keyDown(int code){
                if(!editingWorldCode())return false;
                if(code==V && (held(CONTROL_LEFT) || held(CONTROL_RIGHT) || held(SYM))){
                    String pasted=Gdx.app.getClipboard().getContents();
                    if(pasted!=null){
                        String value=pasted.strip();
                        setWorldCode(value.substring(0,Math.min(value.length(),WORLD_CODE_LENGTH+1)));
                    }
                    return true;
                }
                return false;
            }
            @Override public boolean keyTyped(char c){
                if(!editingWorldCode())return false;
                if(c=='\b' && !worldCode.isEmpty())setWorldCode(worldCode.substring(0,worldCode.length()-1));
                else if(worldCode.length()<WORLD_CODE_LENGTH && (c>='0' && c<='9' || worldCode.isEmpty() && (c=='-' || c=='+')))
                    setWorldCode(worldCode+c);
                return true;
            }
            @Override public boolean scrolled(float x,float y){
                if(overlay.isOpen())overlay.scroll(y);
                else if(!introActive && !halted() && !win && !g.gameOver && !g.demand.hasPendingBlessingChoice())zoom(tile*(float)Math.pow(1.18,-y));
                return true;
            }
        });
        if(capture<0 && !checkBlessing && !checkMenu){
            intro=new IntroScreen(art,skin,batch,!checkIntro,new IntroScreen.Listener(){
                @Override public void onTap(){audio.playUi(SoundSystem.SFX_TAP);}
                @Override public String button(int i){
                    if(i==3){
                        String v=checkIntro?UpdateCheck.VERSION:updates.newer();
                        return v==null?null:t("menu.yeniSurum",v);
                    }
                    return t(i==0?"menu.yeniOyun":i==1?"menu.devamEt":"menu.ayarlar");
                }
                @Override public void onUpdate(){Gdx.net.openURI(UpdateCheck.LATEST);}
                @Override public boolean isMuted(){return audio.isAllMuted();}
                @Override public float getAmbientLevel(){return audio.isAmbientMuted()?0f:audio.getAmbientLevel();}
            });
            if(scenario>=0)start(Scenario.afterThirdOffering(scenario));
            else{
                introActive=true;
                intro.show();
            }
            if(interactive())updates.start();
        }
        if(checkMenu)prepareMenuCheck();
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

    private void applySettings(){
        audio.setAmbientLevel(settings.ambient/100f);
        audio.setSfxLevel(settings.sfx/100f);
        if(settings.ambientMuted)audio.setAmbientMuted(true);
        if(settings.sfxMuted)audio.setSfxMuted(true);
        grid=settings.grid;
        palette(settings.colorBlind);
        if(interactive() && settings.fullscreen)showFullscreen(true);
        else if(settings.textScale>100)fitWindow();
    }

    /** Ses ve ızgara oyunun her yerinden değişebilir; ayar dosyası son durumu yarım saniye sonra yazar. */
    private void syncSettings(float dt){
        if(!interactive())return;
        settings.ambient=Math.round(audio.getAmbientLevel()*100f);
        settings.sfx=Math.round(audio.getSfxLevel()*100f);
        settings.ambientMuted=audio.isAmbientMuted();
        settings.sfxMuted=audio.isSfxMuted();
        settings.grid=grid;
        settingsAge=settings.changed()?settingsAge+dt:0f;
        if(settingsAge>.5f)saveSettings();
    }
    private void saveSettings(){
        settingsAge=-10f; // Yazılamayan klasörde her kare yeniden denenmesin
        try{settings.save();}
        catch(IOException e){flash(t("hud.ayarlarYazilamadi"));e.printStackTrace();}
    }

    void showFullscreen(boolean on){
        settings.fullscreen=on;
        // Pencere boyutu değişince hemen yeni kare çizilir; süren çizimin ortasında yapılamaz
        Gdx.app.postRunnable(()->{
            if(on)Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
            else if(Gdx.graphics.isFullscreen())Gdx.graphics.setWindowedMode(1280,760);
        });
        if(!on)fitWindow();
    }
    /** Büyük yazının sığması için pencereyi ekran elverdiğince büyütür. */
    void fitWindow(){
        Gdx.app.postRunnable(this::growWindow);
    }
    private void growWindow(){
        if(!interactive() || Gdx.graphics.isFullscreen())return;
        var screen=Gdx.graphics.getDisplayMode();
        int a=Math.min(screen.width,HudLayout.MIN_VIRTUAL_W*settings.textScale/100);
        int b=Math.min(screen.height-90,HudLayout.MIN_VIRTUAL_H*settings.textScale/100);
        int ww=Gdx.graphics.getWidth(),wh=Gdx.graphics.getHeight();
        if(ww<a || wh<b)Gdx.graphics.setWindowedMode(Math.max(ww,a),Math.max(wh,b));
    }
    void replayIntro(){
        introActive=true;
        intro.show();
    }

    /** Pencerede gerçekten oynanıyor; doğrulama kipleri değil. */
    private boolean interactive(){return capture<0 && !checkIntro && !checkBlessing && !checkMenu && packageGraphics==null;}
    /** Lord seçimi veya üstte açılan bir ekran varken koloni durur. */
    private boolean halted(){return menu || overlay.isOpen();}

    private void start(Game next){
        overlay.close();
        currentSlot=SaveSlots.NONE;
        offeringDone=false;
        slots.beginSession();
        g=next;
        Guide.advance(next);
        guideHints.reset();
        openingHint=contextualHint=focusedHint=null;
        discardProgress();
        win=false;
        selected=0;
        notice="";
        lifetime=0;
        audioPopup=false;
        minimapDragging=false;
        stockTab=0;
        lastSeenLogSerial=next.getLogSerial();
        engine.resetTelemetry();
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

    static String formatTime(int seconds){
        return String.format("%d:%02d",seconds/60,seconds%60);
    }
    /** Malzeme depolara sığmıyorsa oyuncuya söyler; işlem yapılmaz, hiçbir şey kaybolmaz. */
    private boolean noRoom(int needed,int space){
        if(needed<=space)return false;
        flash(t("hud.yerAcmakGerek", needed, Math.max(0,space)));
        return true;
    }
    private boolean noRoom(int needed){return noRoom(needed,g.store.getTotalRemainingSpaceAcrossAll());}
    private void flash(String text){notice=text;lifetime=3;}
    /** Şu anki durumu kayıtlı sayar: bundan sonrası için kayıt sorusu sorulmaz. */
    void discardProgress(){savedTick=g.time;touched=false;}
    /** Kayıttan sonra hiçbir şeye dokunulmadıysa ilk 5 saniye için soru sorulmaz. */
    boolean hasUnsavedProgress(){return resume && !g.gameOver && (touched || g.time-savedTick>100);}
    int unsavedSeconds(){return (int)((g.time-savedTick)/20);}

    boolean saveTo(int slot){
        try{
            slots.save(g,slot);
            currentSlot=slot;
            discardProgress();
            flash(t("hud.koloniKaydedildi", GameMenu.slotName(slot)));
            return true;
        }catch(IOException e){
            flash(t("hud.kayitYazilamadi"));
            e.printStackTrace();
            return false;
        }
    }

    private void quickSave(){
        if(currentSlot==SaveSlots.NONE)overlay.openSave(GameMenu.CLOSED);
        else saveTo(currentSlot);
    }

    private void autosave(){
        try{
            slots.autosave(g);
            flash(t("hud.otomatikKaydedildi"));
        }catch(IOException e){flash(t("hud.otomatikKayitYazilamadi"));e.printStackTrace();}
    }

    void load(int slot){
        try{
            start(slots.load(slot));
            if(slot<SaveSlots.MANUAL_COUNT)currentSlot=slot;
            flash(t("hud.kayitYuklendi"));
        }catch(IOException e){flash(t("hud.kayitOkunamadi"));e.printStackTrace();}
    }

    void openLordSelection(){
        menu=true;
        worldCodeFocused=false;
        setWorldCode("");
    }
    void leaveToMainMenu(){
        resume=false;
        menu=true;
        returnToIntroMenu();
    }
    void quit(){
        quitting=true;
        Gdx.app.exit();
    }
    /** Pencere kapatılırken çağrılır; soru gerekiyorsa kapanmayı durdurur. */
    private boolean closeAllowed(){
        if(quitting || introActive || !interactive() || !hasUnsavedProgress())return true;
        overlay.guard(this::quit);
        return false;
    }

    private void prepareMenuCheck(){
        slots=new SaveSlots(Path.of("build/menu-check/colony.dat"));
        try{
            for(int i=0;i<2;i++){
                Game sample=new Game(i==0?0:2);
                for(int t=0;t<2600*(i+1);t++)sample.tick();
                slots.save(sample,i==0?0:SaveSlots.AUTO);
            }
            Files.write(slots.file(1),new byte[]{1,2,3});
        }catch(IOException e){throw new IllegalStateException(e);}
        start(new Game(1));
        for(int t=0;t<1500;t++)g.tick();
        currentSlot=0;
        overlay.openPause();
    }

    @Override public void dispose(){
        if(interactive() && settings.changed())saveSettings();
        if(intro!=null){
            intro.hide();
            intro.dispose();
            intro=null;
        }
        audio.dispose();
        batch.dispose();
        disposeLight();
        if(skin!=null)skin.dispose();
        art.texture.dispose();
        art.buildingTexture.dispose();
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

    void returnToIntroMenu(){
        if(intro==null)return;
        introActive=true;
        intro.openAtMenu();
    }
    boolean act(int action){return key(settings.keys[action]);}
    boolean key(int code){return Gdx.input.isKeyJustPressed(code);}
    /** Menüyü açan Esc basışı aynı karede menüyü geri kapatmasın. */
    boolean escUsed(){return escUsed;}
    boolean escape(){return !escUsed && key(ESCAPE);}
    private boolean held(int code){return Gdx.input.isKeyPressed(code);}
    boolean hover(int x,int y,int a,int b){return mx>=x && mx<x+a && my>=y && my<y+b;}
    boolean hit(int x,int y,int a,int b){
        if(!clicked || !hover(x,y,a,b))return false;
        clicked=false;
        cue(0);
        return true;
    }
    void card(int x,int y,int a,int b){
        skin.drawPanel(batch,h,x,y,a,b);
    }
    boolean button(String text,int x,int y,int a,int b,int color){
        return button(text,x,y,a,b,color,false);
    }
    boolean button(String text,int x,int y,int a,int b,int color,boolean active){
        boolean over=hover(x,y,a,b);
        skin.drawButton(batch,h,x,y,a,b,over,active,color);
        int textColor=(over||active)?0xfff5dc:((color==RED||color==MINT||color==MUTED||color==RITUAL)?color:TEXT);
        int txPos=x+a/2,tyPos=y+b/2-9;
        labelAlpha(text,txPos-width(text,SMALL)/2+1,tyPos+1,SMALL,0x06080b,0.85f);
        center(text,txPos,tyPos,SMALL,textColor);
        return hit(x,y,a,b);
    }
    boolean menuButton(String text,int x,int y,int a,int b){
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
        focusedHint=null;
        gardenDrag=wallDrag=false;
        gardenGrip=0;
        int panelW=tab==STOCK?416:392;
        px=HudLayout.defaultPanelX(Math.max(HudLayout.MIN_VIRTUAL_W,w),panelW,logExpanded || Guide.active(g));
        py=68;
        dragging=false;
    }

    private void keys(float dt){
        float speed=(held(SHIFT_LEFT)?910:440)*dt/tile;
        if(held(settings.keys[Settings.LEFT])||held(LEFT))cx-=speed;
        if(held(settings.keys[Settings.RIGHT])||held(RIGHT))cx+=speed;
        if(held(settings.keys[Settings.UP])||held(UP))cy-=speed;
        if(held(settings.keys[Settings.DOWN])||held(DOWN))cy+=speed;
        if(act(Settings.PAUSE))engine.getClock().setPaused(!engine.getClock().isPaused());
        if(key(F11))debug=!debug;
        if(act(Settings.GRID))grid=!grid;
        if(act(Settings.LOG))logExpanded=!logExpanded;
        if(act(Settings.MUTE)){audio.toggleAllMuted();flash(audio.isAllMuted()?t("hud.sesKapali"):t("hud.sesAcik"));}
        if(act(Settings.MACRO))tile=tile<18?43:9;
        if(act(Settings.LAYER))mode=(mode+1)%MODES.length;
        if(act(Settings.HOME))focus(32,32);
        if(act(Settings.CAVE))cave(0,0);
        if(act(Settings.NEW_CAVE))cave(g.newestX,g.newestY);
        if(act(Settings.SAVE))quickSave();
        if(act(Settings.WORKERS))open(panel==WORK?0:WORK);
        if(act(Settings.BUILD))open(panel==BUILD?0:BUILD);
        if(act(Settings.STOCK)){if(selected<0||selected>=g.store.getStorageCount())selected=0;open(panel==STOCK?0:STOCK);}
        if(act(Settings.MOUNTS))open(panel==MOUNTS?0:MOUNTS);
        if(placing>=0 && placing!=PLACE_GARDEN && placing!=Sites.WALL && !isRoadTool(placing)){
            if(key(R))placeDir=(byte)((placeDir+1)&3); // Yerleştirirken R yapıyı döndürür
        }else if(act(Settings.ARMY))selectArmy();
        if(act(Settings.CODEX)){overlay.openCodex(GameMenu.CLOSED);escUsed=true;}
        if(act(Settings.HELP))open(panel==HELP?0:HELP);
        if(key(ESCAPE)){
            if(audioPopup)audioPopup=false;
            else if(dropdown>=0)dropdown=-1;
            else if(placing>=0 || panel!=0)open(0);
            else if(g.army.selectedCount()>0)g.army.clearSelection();
            else {overlay.openPause();escUsed=true;}
        }
        if(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)){
            if(placing<0 && onWorld() && g.army.selectedCount()>0){
                if(!attack()){ordering=true;orderX=tx;orderY=ty;}
            }else{audioPopup=false;open(0);}
        }
    }
    /** Fare panellerin değil haritanın üstünde. */
    private boolean onWorld(){return !overPanel && my>58 && my<h-HudLayout.DOCK_H && mx<w-298;}
    private void selectArmy(){
        if(g.army.selectedCount()>0){g.army.clearSelection();return;}
        g.army.selectAll(g);
        if(g.army.selectedCount()==0)flash(t("hud.askerYok",Sites.NAMES[Sites.BARRACKS]));
    }
    /** Fare canavarın üstündeyse seçili askerler ona saldırır. */
    private boolean attack(){
        int beast=monsterUnderMouse();
        if(beast<=0 || !g.army.charge(g,beast))return false;
        cue(0);
        touched=true;
        g.events().push(WorldEvents.EVT_ORDER,worldX(mx),worldY(my),RESOURCE_NONE,0,1);
        return true;
    }
    /** Sağ tuş basılıyken duracakları yerlere çarpı çizilir; bırakınca yürürler ve çarpılar silinir. */
    private boolean ordering;
    private int orderX,orderY;
    private Army.Formation marks;
    private float markFade;
    private static final float MARK_FADE=.45f;
    private void orderPreview(float dt){
        if(ordering && (g.army.selectedCount()==0 || Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)))ordering=false;
        if(ordering){
            marks=g.army.formation(g,orderX,orderY,tx,ty);
            markFade=MARK_FADE;
            if(!Gdx.input.isButtonPressed(Input.Buttons.RIGHT)){
                ordering=false;
                if(g.army.march(g,marks)){
                    cue(0);
                    touched=true;
                    g.events().push(WorldEvents.EVT_ORDER,tx+.5f,ty+.5f,RESOURCE_NONE,0,0);
                }
            }
        }else markFade-=dt;
        if(marks==null || markFade<=0){marks=null;return;}
        float alpha=ordering?1f:markFade/MARK_FADE;
        for(int n=0;n<marks.size;n++)cross(sx(marks.x[n]+.5f),sy(marks.y[n]+.5f),alpha);
    }
    private void cross(int x,int y,float alpha){
        int dot=Math.max(2,Math.round(tile/13f));
        for(int pass=0;pass<2;pass++)for(int k=-3;k<=3;k++){
            int grow=pass==0?1:0,color=pass==0?0x0b0e14:MINT;
            fill(x+k*dot-grow,y+k*dot-grow,dot+2*grow,dot+2*grow,color,alpha);
            fill(x+k*dot-grow,y-k*dot-grow,dot+2*grow,dot+2*grow,color,alpha);
        }
    }
    private static final int DRAG_MIN=7;
    private boolean pressing;
    private int pressX,pressY;
    /** Basılı tutulup sürüklenen alandaki askerleri seçer; sürüklenmediyse olağan tıklamadır. */
    private void boxSelect(){
        boolean dragged=Math.max(Math.abs(mx-pressX),Math.abs(my-pressY))>=DRAG_MIN;
        int x0=Math.min(mx,pressX),y0=Math.min(my,pressY),a=Math.abs(mx-pressX),b=Math.abs(my-pressY);
        if(Gdx.input.isButtonPressed(Input.Buttons.LEFT)){
            if(dragged){fill(x0,y0,a,b,MINT,.12f);frame(x0,y0,a,b,MINT);}
            return;
        }
        pressing=false;
        if(!dragged && g.army.selectedCount()>0 && attack())return;
        if(!held(SHIFT_LEFT))g.army.clearSelection();
        if(dragged){
            g.army.selectArea(g,worldX(x0),worldY(y0),worldX(x0+a),worldY(y0+b+tile*.4f));
            return;
        }
        int i=soldierUnderMouse();
        if(i>=0)g.army.select(g,i);
        else tapWorld();
    }
    /** Saldırı sürerken canavarların ve sunağın canı, öncesinde kalan süre. */
    private void threatBar(){
        Siege s=g.siege;
        int top=eventW>0?184:124; // Lordun sözü açıkken onun altına iner
        if(s.size==0){
            int ticks=s.ticksToAttack(g);
            if(ticks>0)tag(t("hud.canavarSuresi",formatTime(ticks/20)),w/2,top+4,RED);
            else if(s.waitingForArmy(g))tag(t("hud.orduBekleniyor",g.army.count(g,0),Army.READY_SIZE),w/2,top+4,GOLD);
            return;
        }
        int hp=0,full=0,a=400,x=w/2-a/2,y=top;
        for(int i=0;i<s.size;i++){
            hp+=s.hpOf(i);
            full+=s.fullHpOf(i);
        }
        card(x,y,a,54);
        label(Siege.NAMES[s.typeOf(0)],x+16,y+8,SMALL,RED);
        bar(x+16,y+32,176,hp,full,RED);
        label(t("hud.sunakCani"),x+208,y+8,SMALL,GOLD);
        bar(x+208,y+32,176,s.altarHp,Siege.ALTAR_HP,s.altarHp*3<Siege.ALTAR_HP?RED:BAR_GOLD);
        if(hover(x,y,a,54)){
            overPanel=true;
            if(clicked)focus(Math.round(s.xOf(0)),Math.round(s.yOf(0)));
            clicked=false;
        }
    }
    /** Asker seçiliyken emir paneli. */
    private void armyBar(){
        if(g.army.selectedCount()==0)return;
        String text=t("hud.seciliAsker",g.army.selectedCount(Army.GUARD),g.army.selectedCount(Army.THROWER));
        String[] orders={t("hud.emirSavunma"),t("hud.emirSaldiri"),t("hud.emirSabit")};
        int bw=116;
        for(String o:orders)bw=Math.max(bw,width(o,SMALL)+24);
        int a=Math.max(3*bw+40,width(text,SMALL)+134),x=w/2-a/2,y=h-226,stance=g.army.selectedStance();
        card(x,y,a,74);
        label(text,x+16,y+9,SMALL,TEXT);
        if(button(t("hud.terhis"),x+a-104,y+5,92,26,RED)){flash(t("hud.terhisEdildi",g.army.dismiss(g)));touched=true;}
        int bx=x+(a-3*bw-16)/2;
        for(byte s=Army.DEFEND;s<=Army.HOLD;s++)if(button(orders[s],bx+s*(bw+8),y+38,bw,28,stance==s?GOLD:TEXT,stance==s)){g.army.setStance(g,s);touched=true;}
        if(hover(x,y,a,74)){overPanel=true;clicked=false;}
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
        syncSettings(dt);
        if(introActive && intro!=null){
            if(packageGraphics!=null){
                openPackageCheckColony();
                return;
            }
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
                    openLordSelection();
                }else if(act==IntroScreen.ACTION_SETTINGS){
                    leaveIntro();
                    menu=true;
                    overlay.openSettings(GameMenu.INTRO);
                }else if(act==IntroScreen.ACTION_CONTINUE){
                    leaveIntro();
                    menu=true;
                    if(slots.hasAny())overlay.openLoad(GameMenu.INTRO);
                    else{flash(t("hud.kayitBulunamadiYeniOyun"));}
                }
            }
            return;
        }
        lifetime-=dt;
        escUsed=false;
        clicked=Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
        if(!halted() && !win && !g.gameOver && !g.demand.hasPendingBlessingChoice()){
            keys(dt);
            if(!halted() && capture<0){
                engine.update(dt);
                boolean due=slots.autosaveDue(engine.getClock().isPaused()?0f:dt,offeringDone);
                offeringDone=false;
                if(due && interactive() && !g.gameOver)autosave();
            }
        }else if(!halted() && !g.gameOver && escape()){
            overlay.openPause();
            escUsed=true;
        }
        if(clicked && !halted())touched=true;
        if(Guide.active(g) && !halted() && Guide.advance(g)){
            cue(2);
            if(!Guide.active(g))flash(t("hud.rehberTamamlandi"));
        }
        Guide.Hint visibleHint=guideHints.update(g);
        openingHint=Guide.active(g)?visibleHint:null;
        contextualHint=Guide.active(g)?null:visibleHint;
        if(focusedHint!=null && !focusedHint.equals(openingHint) && !focusedHint.equals(contextualHint))focusedHint=null;
        layout();
        float halfW=(w*.5f)/tile, halfH=(h*.5f)/tile;
        audio.consumeEvents(g,capture<0 && !halted() && !g.gameOver,cx,cy,halfW,halfH);
        vfx.consumeEvents(g,capture<0 && !halted());
        int left=(int)Math.floor(cx-w*.5/tile)-2, top=(int)Math.floor(cy-h*.5/tile)-2;
        int endX=left+(int)(w/tile)+5, endY=top+(int)(h/tile)+5;
        boolean simRunning=!halted() && !win && !g.gameOver && !g.demand.hasPendingBlessingChoice()
                && !engine.getClock().isPaused() && capture<0;
        audio.update(g,dt,false,halted(),simRunning,cx,cy,left,top,endX,endY);
        if(capture<0 && !halted()){
            vfx.update(g,dt,left,top,endX,endY,simRunning);
        }
        if(capture>LIFE_CAPTURE){ // Saniyede 10 karelik kısa film: rüzgâr, kargalar, koloni
            animTime+=.1f;
            workAnimTime+=.1f;
            calmTick();
            calmTick();
            units.update(g,.1f,1f);
            crows.update(.1f,true,worldX(0),worldY(0),worldX(w),worldY(h));
            vfx.update(g,.1f,left,top,endX,endY,true);
        }else if(capture>=0){
            animTime=2.4f;
            workAnimTime=1.6f;
            units.reset();
            units.update(g,0f,0f);
        }else{
            float worldSpeed=simRunning?Math.min(2.5f,(float)engine.getClock().getSpeedMultiplier()):0f;
            boolean allowDissolve=!halted() && !g.demand.hasPendingBlessingChoice();
            updateAtmosphere(g,dt,worldSpeed,allowDissolve,left,top,endX,endY);
            units.update(g,dt,simRunning?engine.getClock().getSpeedMultiplier():0f);
            if(simRunning){
                audio.impacts(units,cx,cy,halfW,halfH);
                vfx.impacts(units,left,top,endX,endY);
            }
        }
        shakePxX=(menu || capture>=0)?0f:vfx.shakeX();
        shakePxY=(menu || capture>=0)?0f:vfx.shakeY();
        Gdx.gl.glViewport(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
        ScreenUtils.clear(.033f,.047f,.078f,1f);
        batch.begin();
        gardenOpen=!halted() && panel==GARDEN?selected:-1;
        towerOpen=!halted() && panel==SITE?selected:-1;
        sun.set(capture>=0?checkPhase:Daylight.phase(g.time));
        renderWorld(halted()?-1:placing);
        boolean overlayOpen=overlay.isOpen(),overlayClick=clicked;
        if(overlayOpen)clicked=false; // Üstteki ekran açıkken alttaki arayüz tıklama ve tuş almaz
        if(menu)selection();
        else if(g.gameOver)defeat();
        else if(win)victory();
        else if(g.demand.hasPendingBlessingChoice()){
            boolean pick=clicked;
            clicked=false; // Kart seçimi açıkken tıklama arkadaki arayüze ve haritaya geçmesin
            hud();
            clicked=pick;
            blessingSelection();
        }
        else hud();
        if(overlayOpen){
            clicked=overlayClick;
            overlay.draw();
        }
        if(lifetime>0)tag(notice,w/2,h-126,GOLD);
        batch.end();
        if(packageGraphics!=null)finishPackageCheckFrame();
        else if(checkBlessing){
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
        }else if(checkMenu)captureMenus();
        else if(capture>=0)captureFrame();
    }

    private void captureImage(String filename){
        captureImage(Gdx.files.local("build/"+filename));
    }

    private void captureImage(com.badlogic.gdx.files.FileHandle file){
        Pixmap frame=Pixmap.createFromFrameBuffer(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
        try {
            PixmapIO.writePNG(file,frame,capture>LIFE_CAPTURE?1:6,true);
        } finally {
            frame.dispose();
        }
    }

    private void openPackageCheckColony(){
        try {
            Lang.use("tr");
            intro.renderAt(15f);
            captureImage(Gdx.files.absolute(packageGraphics.file("installed-menu.png").toString()));
            leaveIntro();
            start(packageGraphics.loadColony("tr"));
            engine.getClock().setPaused(true);
        } catch(IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    private void finishPackageCheckFrame(){
        try {
            // GLFW, boyut değişikliği sırasında render'ı yeniden çağırabilir.
            switch(packageGraphicsFrame){
                case 0 -> {
                    packageGraphicsFrame=1;
                    switchPackageFullscreen(true);
                }
                case 1 -> {
                    if(!packageGraphicsReady || !Gdx.graphics.isFullscreen()){
                        PackageCheck.require(System.nanoTime()<packageGraphicsDeadline,"Could not enter fullscreen");
                        return;
                    }
                    packageGraphicsFrame=2;
                    captureImage(Gdx.files.absolute(packageGraphics.file("fullscreen-tr.png").toString()));
                    Lang.use("en");
                    start(packageGraphics.loadColony("en"));
                    engine.getClock().setPaused(true);
                    switchPackageFullscreen(false);
                }
                case 2 -> {
                    if(!packageGraphicsReady || Gdx.graphics.isFullscreen()){
                        PackageCheck.require(System.nanoTime()<packageGraphicsDeadline,"Could not return to windowed mode");
                        return;
                    }
                    packageGraphicsFrame=3;
                    captureImage(Gdx.files.absolute(packageGraphics.file("windowed-en.png").toString()));
                    packageGraphics.finishGraphics();
                    Gdx.app.exit();
                }
            }
        } catch(IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    private void switchPackageFullscreen(boolean on){
        packageGraphicsReady=false;
        packageGraphicsDeadline=System.nanoTime()+10_000_000_000L;
        showFullscreen(on);
        Gdx.app.postRunnable(()->packageGraphicsReady=true);
    }

    private void captureMenus(){
        captureImage("menu"+menuCapture+".png");
        switch(menuCapture++){
            case 0 -> overlay.openSave(GameMenu.PAUSE);
            case 1 -> overlay.openLoad(GameMenu.PAUSE);
            case 2 -> overlay.guard(()->{});
            case 3 -> {overlay.close();overlay.openSettings(GameMenu.PAUSE);}
            case 4 -> {settings.developer=true;overlay.openKeys();}
            case 5 -> {
                overlay.close();
                menu=false;
                open(DEV);
            }
            case 6,7,8,9,10,11 -> {
                if(menuCapture==7)overlay.openCodex(GameMenu.CLOSED);
                overlay.codexPage(menuCapture-7,new int[]{1,0,2,18,3,3}[menuCapture-7]);
            }
            default -> Gdx.app.exit();
        }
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
                buildNear(Sites.FOUNDRY,30,38);
                g.people.assignIdleWorkerToJob(JOB_CRAFTER);
                for(int j=0;j<4;j++)g.people.assignIdleWorkerToMineTunnel(g.mines,0,0);
                for(int j=0;j<500;j++)g.tick();
                focus(32,32);tile=16;mode=2;open(0);
            }
            case 4 -> {tile=43;grid=false;mode=0;open(HELP);}
            case 5 -> {selected=0;stockTab=2;open(STOCK);}
            case 6 -> {
                g.mines.setTunnelResource(0,0,RESOURCE_MARBLE);
                for(int j=0;j<3;j++)g.fauna.spawnTamedMount((byte)(j%2==0?1:0),31.5f+j,35.5f);
                for(int j=0;j<2;j++)g.people.assignIdleWorkerToJob(JOB_DROVER);
                for(int j=0;j<900 && (j<60 || g.fauna.getCargoAmount(0)==0);j++)g.tick();
                for(int j=0;j<40;j++)g.tick();
                focus((int)g.fauna.mountX[0]-4,(int)g.fauna.mountY[0]);
                open(MOUNTS);
            }
            case 7 -> {
                g.store.deposit(0,ITEM_BRONZE,20);
                for(int j=0;j<3;j++)g.people.assignIdleWorkerToJob(JOB_CRAFTER);
                int shop=buildNear(Sites.WORKSHOP,34,37);
                for(int j=0;j<500;j++)g.tick();
                selected=shop;
                g.sites.setTarget(selected,50);
                g.sites.cyclePriority(selected);
                open(SITE);
            }
            case 8 -> {selected=0;stockTab=3;open(STOCK);}
            case 9 -> open(BUILD);
            case 10 -> {
                int row=0;
                for(byte crop:Gardens.CROPS){
                    int n=g.gardens.create(g,26,37+4*row++,6,3,crop);
                    for(int j=0;j<3;j++)g.people.assignFarmer(g,n);
                }
                for(int j=0;j<700;j++)g.tick();
                buildNear(Sites.WEAVER,37,40);
                focus(31,40);
                selected=0;
                open(GARDEN);
            }
            case 11 -> {
                for(byte k=1;k<=LAST_ITEM;k++)g.store.withdrawAcrossAll(k,g.store.getTotalStoredAcrossAll(k));
                g.store.deposit(0,ITEM_PULP,60);
                g.store.deposit(0,ITEM_CLOTH,20);
                g.store.deposit(0,ITEM_CHITIN,20);
                g.store.deposit(0,RESOURCE_MARBLE,180);
                g.store.deposit(0,RESOURCE_BASALT,180);
                for(int k=0;k<2;k++)g.people.assignIdleWorkerToJob(JOB_HUNTER);
                int made=0;
                for(int yy=38;yy<56 && made<3;yy++)for(int xx=8;xx<56 && made<3;xx++){
                    if(!g.sites.build(g,Sites.BARN,xx,yy))continue;
                    if(made++==0){focusX=xx;focusY=yy;}
                }
                for(int j=0;j<2600;j++)g.tick();
                int b=g.sites.at(focusX,focusY);
                for(int k=0;k<7;k++)g.fauna.spawnTamedMount((byte)0,focusX+.5f,focusY+1.5f);
                for(int k=0;k<2;k++)g.sites.upgrade(g,b);
                for(int j=0;j<900;j++)g.tick();
                focus(focusX+3,focusY-1);
                selected=b;
                open(SITE);
                px=20;
            }
            case 12 -> {
                int bull=0;
                while(g.fauna.animalSpecies(bull)!=Fauna.SPECIES_BULL)bull++;
                int bear=bull+1;
                g.fauna.x[bear]=g.fauna.x[bull]+3;
                g.fauna.y[bear]=g.fauna.y[bull]+1;
                g.fauna.interact(g,bear,false);
                focus(g.fauna.x[bull],g.fauna.y[bull]);
                selected=bull;
                open(ANIMAL);
                px=20;
                py=300;
            }
            case 13 -> {
                int bear=0;
                while(g.fauna.animalSpecies(bear)!=Fauna.SPECIES_BEAR)bear++;
                for(int j=0;j<4000 && !g.fauna.hasCarcass(bear);j++)g.tick();
                focus(g.fauna.x[bear],g.fauna.y[bear]);
                open(0);
            }
            case 14 -> {open(0);placing=PLACE_GARDEN;gardenDrag=true;gardenX=36;gardenY=40;mx=0;}
            case 15 -> {
                open(0);
                placing=Sites.BARN;
                for(int yy=36;yy<60 && focusX>=0;yy++)for(int xx=8;xx<56 && focusX>=0;xx++){
                    int hits=0;
                    for(int j=-7;j<=0;j++)for(int i=-3;i<=4;i++)if(g.world.getSurfaceResourceTypeAt(xx+i,yy+j)!=0)hits++;
                    if(hits<3 || g.world.getSurfaceResourceTypeAt(xx,yy-8)==0)continue;
                    focus(xx,yy);
                    focusX=-1;
                }
                Gdx.input.setCursorPosition(640,350);
            }
            case 16 -> {
                selected=0;
                open(GARDEN);
                px=20;
                focus(g.gardens.x[0]+3,g.gardens.y[0]+2);
                Gdx.input.setCursorPosition(640,380);
            }
            case 17 -> {
                gardenGrip=GRIP_LEFT|GRIP_TOP; // Fare basılı olmadığı için aynı karede bırakılır
                Gdx.input.setCursorPosition(576,314);
            }
            case 18 -> {
                start(new Game(DivineDemand.LORD_KORHAN));
                Guide.skip(g);
                g.demand.patienceTicks=Game.IMPATIENCE_TICKS+1;
                g.tick();
            }
            case 19 -> {
                for(int j=0;j<Siege.ARMY_CYCLE;j++)g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
                g.tick();
            }
            case 20 -> { // Dört yöne bakan konut, kule ve ahırlar; imleçte doğuya dönük atölye
                start(new Game(0,Game.DEFAULT_SEED,Game.PEACEFUL));
                Guide.skip(g);
                for(int j=0;j<3;j++)g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
                g.store.deposit(0,RESOURCE_MARBLE,150);
                g.store.deposit(0,RESOURCE_BASALT,150);
                for(int yy=18;yy<62;yy++)for(int xx=4;xx<60;xx++)g.world.setSurfaceResourceAt(xx,yy,RESOURCE_NONE,(short)0);
                for(byte d=0;d<4;d++){
                    g.sites.build(g,Sites.HOME,Plot.doorX(16+d*6,4,d),Plot.doorY(38,4,d),d);
                    g.sites.build(g,Sites.TOWER,Plot.doorX(16+d*6,4,d),Plot.doorY(45,4,d),d);
                    if(d!=0)g.sites.build(g,Sites.BARN,Plot.doorX(4+d*10,8,d),Plot.doorY(51,8,d),d);
                }
                for(int j=0;j<2400;j++)g.tick();
                open(0);
                focus(30,50);
                tile=20;
                placing=Sites.WORKSHOP;
                placeDir=Plot.EAST;
                Gdx.input.setCursorPosition(880,560);
            }
            case ROAD_CAPTURE -> { // Kapıların önünden geçen patikalar ve çizim önizlemesi
                start(new Game(0,Game.DEFAULT_SEED,Game.PEACEFUL));
                Guide.skip(g);
                for(int j=0;j<3;j++)g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
                g.store.deposit(0,RESOURCE_MARBLE,120);
                g.store.deposit(0,RESOURCE_BASALT,250);
                for(int yy=34;yy<62;yy++)for(int xx=4;xx<60;xx++)g.world.setSurfaceResourceAt(xx,yy,RESOURCE_NONE,(short)0);
                g.sites.build(g,Sites.HOME,22,42);
                g.sites.build(g,Sites.WORKSHOP,28,42);
                g.sites.build(g,Sites.STILL,34,42);
                g.roads.lay(g,Roads.PATH,18,43,42,43);
                g.roads.lay(g,Roads.PATH,30,43,30,49);
                g.roads.lay(g,Roads.PATH,31,49,37,49);
                for(int j=0;j<2600;j++)g.tick();
                g.roads.lay(g,Roads.PATH,38,49,41,49);
                open(0);
                focus(30,43);
                placing=PLACE_PATH;
                wallX=24;wallY=46;wallDrag=true;
                Gdx.input.setCursorPosition(640,470);
            }
            case ROAD_CAPTURE+1 -> {buildTab=2;open(BUILD);}
            case ROAD_CAPTURE+2 -> { // Madenden dökümhaneye ve depoya giden ray
                railColony();
            }
            case ROAD_CAPTURE+3 -> inspectCave();
            case ROAD_CAPTURE+4 -> open(WORK);
            case ROAD_CAPTURE+5 -> { // Dört yöne bakan şenlik evi ve pazarlar, gelen tüccar
                start(new Game(0,Game.DEFAULT_SEED,Game.PEACEFUL));
                Guide.skip(g);
                for(int j=0;j<4;j++)g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
                Cheats.stock(g,150);
                for(int yy=34;yy<62;yy++)for(int xx=4;xx<60;xx++)g.world.setSurfaceResourceAt(xx,yy,RESOURCE_NONE,(short)0);
                for(byte d=0;d<4;d++){
                    g.sites.build(g,Sites.MARKET,Plot.doorX(18+d*7,4,d),Plot.doorY(39,4,d),d);
                    g.sites.build(g,Sites.TAVERN,Plot.doorX(18+d*7,4,d),Plot.doorY(47,4,d),d);
                }
                Cheats.finishBuildings(g);
                Cheats.stock(g,150);
                for(int j=0;j<460;j++)calmTick();
                open(0);
                focus(30,46);
                tile=30;
            }
            case ROAD_CAPTURE+6 -> {tile=43;focus(22,43);selected=Trade.market(g);open(SITE);px=560;}
            case ROAD_CAPTURE+7 -> {
                selected++;
                open(SITE);
                px=560;
            }
            case ROAD_CAPTURE+8 -> {buildTab=2;open(BUILD);}
            case ROAD_CAPTURE+9,ROAD_CAPTURE+10,ROAD_CAPTURE+11,ROAD_CAPTURE+12 -> {
                overlay.openCodex(GameMenu.CLOSED);
                String title=t(new String[]{"map.patika","codex.rayVagon","codex.eglence","codex.ticaret"}[capture-ROAD_CAPTURE-10]);
                int entry=0;
                while(!Codex.entries(g,Codex.BASICS).get(entry).title().equals(title))entry++;
                overlay.codexPage(Codex.BASICS,entry);
            }
            case WAR_CAPTURE -> {
                start(new Game(0,Game.DEFAULT_SEED,Game.NORMAL));
                Guide.skip(g);
                g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
                g.store.deposit(0,RESOURCE_MARBLE,120);
                g.store.deposit(0,RESOURCE_BASALT,120);
                buildNear(Sites.SMITHY,28,38);
                buildNear(Sites.ARMORY,22,38);
                int camp=buildNear(Sites.BARRACKS,34,40);
                for(int j=0;j<700;j++)g.tick();
                for(byte k=ITEM_WAR_AXE;k<=ITEM_PLATE_ARMOR;k++)g.store.deposit(0,k,8);
                while(g.people.getYuggCount()<24)g.people.spawnYugg(32,35,JOB_IDLE);
                g.army.enqueue(g,Army.GUARD,5);
                g.army.enqueue(g,Army.THROWER,5);
                for(int j=0;j<2400;j++)g.tick();
                g.army.selectAll(g);
                selected=camp;
                open(SITE);
            }
            case WAR_CAPTURE+1 -> {buildTab=1;open(BUILD);}
            case WAR_CAPTURE+2 -> {selected=0;stockTab=2;open(STOCK);}
            case WAR_CAPTURE+3 -> {stockTab=3;chainItem=ITEM_PLATE_ARMOR;open(STOCK);}
            case WAR_CAPTURE+4,WAR_CAPTURE+5,WAR_CAPTURE+6 -> {
                open(0);
                g.army.clearSelection();
                g.siege.preview(g,capture-WAR_CAPTURE-5);
                for(int j=0;j<(capture==WAR_CAPTURE+7?150:75);j++)g.tick();
                focus(32,37);
            }
            case WAR_CAPTURE+7 -> {
                g.siege.preview(g,0);
                g.siege.clearPreview();
                g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
                g.store.deposit(0,RESOURCE_BASALT,200);
                g.sites.buildWall(g,28,41,36,41);
                g.sites.buildWall(g,36,42,38,45);
                for(int j=0;j<1200;j++)g.tick();
                g.sites.buildWall(g,24,41,27,41);
                buildNear(Sites.TOWER,31,46);
                for(int j=0;j<60;j++)g.tick();
                placing=Sites.WALL;
                focus(32,40);
            }
            case WAR_CAPTURE+8 -> {buildTab=1;open(BUILD);}
            case LIGHT_CAPTURE -> { // Aynı koloni sabah, öğle, gün batımı ve gece
                quietColony();
                checkPhase=.04f;
            }
            case LIGHT_CAPTURE+1 -> checkPhase=Daylight.NOON;
            case LIGHT_CAPTURE+2 -> checkPhase=.66f;
            case LIGHT_CAPTURE+3 -> checkPhase=.87f;
            case LIFE_CAPTURE -> {
                quietColony();
                crows=new Crows(LIFE_SEED);
                for(int j=0;j<4;j++)crows.update(j==0?Crows.FIRST:1f,true,worldX(0),worldY(0),worldX(w),worldY(h));
            }
            case WORK_CAPTURE -> { // Çalışan dökümhane ve maden: ateş, duman, toz
                start(new Game(0,Game.DEFAULT_SEED,Game.PEACEFUL));
                Guide.skip(g);
                for(int j=0;j<3;j++)g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
                Cheats.stock(g,150);
                railColony();
                for(int j=0;j<3;j++)g.people.assignIdleWorkerToJob(JOB_CRAFTER);
                for(int j=0;j<40;j++)calmTick();
                cx+=2;
                cy-=3;
                tile=54;
            }
            default -> {if(capture<=LIFE_CAPTURE || (capture-1)%100>=LIFE_FRAMES)Gdx.app.exit();}
        }
    }
    private void railColony(){
        cave(0,0);
        g.store.deposit(0,ITEM_BASALT_BLOCK,70);
        g.store.deposit(0,ITEM_REFINED_COPPER,90);
        g.store.deposit(0,ITEM_BRONZE,20);
        int m=g.mines.constructMineOnCave(g.world,caveX,caveY,g.store);
        int fx=g.mines.getMineWorldX(m),fy=g.mines.getMineWorldY(m)+1;
        for(int yy=fy-1;yy<fy+12;yy++)for(int xx=fx-10;xx<fx+20;xx++)if(!g.world.hasFlagAt(xx,yy,FLAG_CAVE_ENTRANCE))g.world.setSurfaceResourceAt(xx,yy,RESOURCE_NONE,(short)0);
        for(int j=0;j<1500 && !g.mines.isMineBuilt(m);j++)calmTick();
        g.sites.build(g,Sites.FOUNDRY,fx+6,fy-1);
        g.store.buildStorage(g,fx-6,fy-1,Plot.SOUTH);
        g.roads.lay(g,Roads.RAIL,fx-8,fy,fx+8,fy);
        g.roads.lay(g,Roads.RAIL,fx+8,fy,fx+8,fy+4);
        for(int j=0;j<2600;j++)calmTick();
        for(int j=0;j<2;j++){g.wagons.buy(g,m);g.people.assignIdleWorkerToJob(JOB_WAGONEER);}
        for(int j=0;j<4;j++)g.people.assignIdleWorkerToMineTunnel(g.mines,m,0);
        g.mines.setTunnelResource(m,0,RESOURCE_COPPER);
        for(int j=0;j<4000 && (j<900 || g.wagons.getCargo(0)==0);j++)calmTick();
        for(int j=0;j<70;j++)calmTick();
        open(0);
        focus(fx,fy);
    }
    private void quietColony(){
        start(new Game(0,Game.DEFAULT_SEED,Game.PEACEFUL));
        Guide.skip(g);
        for(int j=0;j<4;j++)g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        Cheats.stock(g,150);
        int[] kinds={Sites.HOME,Sites.SMITHY,Sites.TOWER,Sites.STILL,Sites.FOUNDRY,Sites.SHRINE},at={24,38,30,38,36,38,24,45,30,45,36,45};
        for(int k=0;k<kinds.length;k++){buildNear(kinds[k],at[2*k],at[2*k+1]);Cheats.stock(g,150);}
        Cheats.finishBuildings(g);
        for(int j=0;j<3;j++)g.people.assignIdleWorkerToJob(JOB_CRAFTER);
        for(int j=0;j<460;j++)calmTick();
        open(0);
        focus(30,38);
        tile=36;
    }
    /** Uzun sahnelerde koloni acıkıp dağılmasın. */
    private void calmTick(){if(g.time%100==0)Cheats.heal(g);g.tick();}
    /** Kontrol sahneleri için: verilen kareye en yakın uygun yere kurar, yapının sırasını döner. */
    private int buildNear(int type,int x,int y){
        for(int r=0;r<20;r++)for(int j=-r;j<=r;j++)for(int i=-r;i<=r;i++)
            if(Math.max(Math.abs(i),Math.abs(j))==r && g.sites.build(g,type,x+i,y+j))return g.sites.size-1;
        return 0;
    }
    private static final int WAR_CAPTURE=100,ROAD_CAPTURE=200,LIGHT_CAPTURE=300,LIFE_CAPTURE=400,LIFE_FRAMES=60,LIFE_SEED=8,WORK_CAPTURE=500;
    /** Kontrol görüntülerinin saati; günün saati oyunda simülasyonu izler. */
    private float checkPhase=Daylight.NOON;

    private static final byte[] DIFFICULTY_ORDER={Game.PEACEFUL,Game.NORMAL,Game.HARD};
    private static final String[] DIFFICULTY_NOTES=Lang.list("hud.normalNotu","hud.bariscilNotu","hud.zorNotu");
    private static final int WORLD_CODE_LENGTH=20;
    private byte difficulty=Game.NORMAL;
    private boolean worldCodeFocused;
    private String worldCode="",worldCodeError="";

    private void selection(){
        fill(0,0,w,h,0x06080d,.90f);
        int mid=w/2,top=Math.max(16,h/2-340);
        sprite(art.glow,mid-560,top-200,1120,620,0x8a6534,.22f);
        sprite(skin.logo,mid-88+2,top+3,176,102,0x040508,.65f);
        sprite(skin.logo,mid-88,top,176,102,0xffffff,1f);
        center(t("hud.kADI"),mid,top+106,SMALL,GOLD);
        box(mid-232,top+115,94,1,RIM);
        box(mid+138,top+115,94,1,RIM);
        drawWorldCode(mid,top+565);
        int[] color={RED,GOLD,RITUAL};
        for(int i=0;i<3;i++){
            int x=mid-471+i*322,y=top+126;
            boolean hot=hover(x,y,298,366);
            card(x,y,298,366);
            skin.drawPortraitFrame(batch,h,x+27,y+12,244,art.lords[i]);
            box(x+27,y+260,244,2,color[i]);
            center(DivineDemand.NAMES[i],x+149,y+267,HEADER,color[i]);
            center(DivineDemand.TITLES[i],x+149,y+297,BODY,TEXT);
            center(DivineDemand.BONUSES[i],x+149,y+321,SMALL,MUTED);
            center(DivineDemand.SHORT_TRAITS[i],x+149,y+342,SMALL,color[i]);
            if(hot)skin.drawPanelGlowFrame(batch,h,x,y,298,366,color[i]);
            if(hit(x,y,298,366))startSelectedWorld(i);
        }
        for(int k=0;k<DIFFICULTY_ORDER.length;k++){
            byte d=DIFFICULTY_ORDER[k];
            int tone=d==Game.PEACEFUL?MINT:d==Game.HARD?RED:GOLD;
            if(button(Game.DIFFICULTIES[d],mid-246+k*166,top+501,160,30,d==difficulty?tone:MUTED,d==difficulty))difficulty=d;
        }
        center(DIFFICULTY_NOTES[difficulty],mid,top+538,SMALL,TEXT);
        if(!worldCodeError.isEmpty())center(worldCodeError,mid,top+603,SMALL,RED);
        boolean esc=!overlay.isOpen() && escape();
        if(worldCodeFocused && (esc || key(ENTER) || key(NUMPAD_ENTER))){
            worldCodeFocused=false;
            esc=false;
        }
        if(resume && (menuButton(t("hud.oyunaDon"),mid-105,top+630,210,40)||esc))menu=false;
        else if(!resume && intro!=null && (menuButton(t("hud.anaMenu"),mid-105,top+630,210,40)||esc))returnToIntroMenu();
    }

    private boolean editingWorldCode(){return worldCodeFocused && menu && !introActive && !overlay.isOpen();}

    private void setWorldCode(String value){
        worldCode=value;
        worldCodeError="";
    }

    private void drawWorldCode(int mid,int y){
        int x=mid-290,field=x+110,fieldW=234;
        if(clicked && !hover(field,y,fieldW,32))worldCodeFocused=false;
        if(hit(field,y,fieldW,32))worldCodeFocused=true;
        label(t("menu.dunyaKodu"),x,y+7,SMALL,GOLD);
        skin.drawInsetSlot(batch,h,field,y,fieldW,32);
        if(worldCodeFocused)frame(field,y,fieldW,32,GOLD);
        String shown=truncateToWidth(worldCode.isEmpty()?t("menu.kodGir"):worldCode,SMALL,fieldW-22);
        label(shown,field+10,y+7,SMALL,worldCode.isEmpty()?MUTED:TEXT);
        if(worldCodeFocused && (int)(animTime*2)%2==0){
            int caret=worldCode.isEmpty()?field+8:field+11+width(shown,SMALL);
            box(caret,y+7,1,18,GOLD);
        }
        String classic=Long.toString(Game.DEFAULT_SEED);
        if(button(t("menu.klasikHarita"),x+352,y,106,32,GOLD,classic.equals(worldCode)))setWorldCode(classic);
        if(button(t("menu.rastgeleHarita"),x+466,y,114,32,GOLD,worldCode.isEmpty()))setWorldCode("");
    }

    private void startSelectedWorld(int lord){
        byte mode=difficulty;
        if(worldCode.isEmpty()){
            overlay.guard(()->start(Game.random(lord,mode)));
            return;
        }
        long code;
        try{
            if(!worldCode.matches("[+-]?[0-9]{1,19}"))throw new NumberFormatException();
            code=Long.parseLong(worldCode);
        }catch(NumberFormatException e){
            worldCodeError=t("menu.dunyaKoduGecersiz");
            return;
        }
        Game next=Game.withWorldCode(lord,code,mode);
        if(next==null)worldCodeError=t("menu.dunyaKoduKaynakYok");
        else overlay.guard(()->start(next));
    }

    private void victory(){
        fill(0,0,w,h,0x06080d,.84f);
        int x=w/2,y=h/2;
        card(x-260,y-202,520,404);
        skin.drawPortraitFrame(batch,h,x-86,y-174,172,art.lords[g.demand.lord]);
        skin.drawDivider(batch,h,x-210,y+14,420);
        center(t("hud.daginHakimi"),x,y+28,HEADER,GOLD);
        center(t("hud.dokuzSunuTamamlandi"),x,y+72,BODY,TEXT);
        if(menuButton(t("hud.koloniyiYonetmeyeDevamEt"),x-140,y+122,280,44))win=false;
    }

    private com.badlogic.gdx.graphics.g2d.TextureRegion blessingIcon(byte id){
        return switch(id){
            case Blessings.DEEP_DRILLS, Blessings.SEISMIC_SUPPORTS -> art.mines[2];
            case Blessings.BLAST_FURNACE, Blessings.CLEAN_SMELTING -> art.sites[Sites.FOUNDRY];
            case Blessings.STRONG_HAULERS -> art.yuggIcon;
            case Blessings.PREFAB_MASONRY -> art.sites[Sites.CUTTER];
            case Blessings.SWIFT_MOUNTS -> art.lizard[0][0];
            case Blessings.DEEP_VAULTS -> art.stores[2];
            case Blessings.BOUNTIFUL_SPORES -> art.crops[0][2];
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
        center(t("hud.sunu", n),mid,top+7,BODY,GOLD);
        center(t("hud.birLutufTeknolojiSec"),mid,top+44,BODY,TEXT);
        String sub=t("hud.yeniBolgeAcildi", g.newestX, g.newestY, (baseUnlock.isEmpty()?"":("  •  "+baseUnlock)));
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
            if(guideAt(Guide.PICK_BLESSING))guideGlow(x+28,cardY+ch-52,cw-56,36);
            boolean pressed=button(t("hud.sec", (i+1)),x+28,cardY+ch-52,cw-56,36,accent,hot);
            if(pressed || hit(x,cardY,cw,ch) || (!overlay.isOpen() && i<keyCodes.length && key(keyCodes[i]))){
                if(g.chooseBlessing(id)){
                    touched=true;
                    cue(2);
                    flash(t("hud.lutufSecildi", Blessings.NAME[id]));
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
        center(t("hud.koloniDagildi"),x,y-28,HEADER,RED);
        center(g.defeatSummary(),x,y+16,BODY,GOLD);
        center(t("hud.tamamlananSunuSureOlum", g.demand.level(), formatTime((int)(g.time/20)), (g.deaths+g.fled)),x,y+52,SMALL,TEXT);
        skin.drawDivider(batch,h,x-220,y+80,440);
        if(button(t("hud.yeniOyun", DivineDemand.NAMES[g.demand.lord]),x-150,y+98,300,40,GOLD))
            start(Game.random(g.demand.lord,g.difficulty));
        if(button(t("hud.lordSec"),x-150,y+150,144,36,MINT)){
            resume=false;
            openLordSelection();
        }
        if(button(t("hud.kayitYukle"),x+6,y+150,144,36,BLUE))overlay.openLoad(GameMenu.CLOSED);
    }

    private void hud(){
        YuggColonyManager p=g.people;
        skin.drawTopBar(batch,h,w,58);
        // Left Yugg compartment
        skin.drawInsetSlot(batch,h,8,6,200,44);
        icon(art.yuggIcon,16,10,36);
        label(t("hud.yugg", p.getYuggCount(), g.beds()),58,7,BODY,TEXT);
        label(t("hud.bostaBinek", p.getJobCount(JOB_IDLE), g.fauna.mounts),58,30,SMALL,g.fauna.mounts>0?MINT:MUTED);
        if(hit(118,26,90,24))open(panel==MOUNTS?0:MOUNTS);
        // Obedience compartment
        skin.drawInsetSlot(batch,h,214,6,124,44);
        label(t("hud.itaat", g.obedience),224,9,SMALL,GOLD);
        bar(224,33,104,g.obedience,100,g.obedience>45?BAR_GOLD:RED);
        // Resource compartment
        int resCount=0;
        for(byte i=1;i<=4;i++)if(g.store.getTotalStoredAcrossAll(i)>0)resCount++;
        if(resCount>0){
            int resStep=HudLayout.topResStep(w,resCount);
            int resBoxW=HudLayout.topResBoxWidth(w,resCount);
            skin.drawInsetSlot(batch,h,HudLayout.TOP_RES_X,6,resBoxW,44);
            int col=HudLayout.TOP_RES_X+8;
            for(byte i=1;i<=4;i++){
                int n=g.store.getTotalStoredAcrossAll(i);
                if(n<=0)continue;
                int iconSz=resStep<56?20:26;
                icon(art.goods[i],col,resStep<56?18:15,iconSz);
                label(""+n,col+iconSz+(resStep<56?2:4),resStep<56?19:17,resStep<56?SMALL:BODY,TEXT);
                col+=resStep;
            }
        }
        // Ornate Region crest banner
        skin.drawBolgeCrest(batch,h,HudLayout.topCrestX(w),8);
        center(t("hud.bolge", g.world.getLoadedChunkCount()),w-454,18,BODY,GOLD);
        // Time & utility buttons
        var clock=engine.getClock();
        if(button(clock.isPaused()?t("hud.surdur"):t("hud.duraklat"),w-380,12,82,34,GOLD,clock.isPaused()))clock.setPaused(!clock.isPaused());
        int j=0;
        for(int v:new int[]{1,2,5}){
            boolean active=clock.getSpeedMultiplier()==v && !clock.isPaused();
            if(button(v+"×",w-294+j++*42,12,38,34,active?GOLD:TEXT,active)){
                clock.setSpeedMultiplier(v);clock.setPaused(false);
            }
        }
        if(button(t("hud.kaydet"),w-168,12,70,34,TEXT))quickSave();
        if(button(audio.isAllMuted()?t("hud.ses"):t("hud.ses2"),w-92,12,46,34,audio.isAllMuted()?RED:(audioPopup?GOLD:TEXT),audioPopup))audioPopup=!audioPopup;
        if(button("?",w-40,12,32,34,GOLD,panel==HELP))open(HELP);
        if(my<=58)clicked=false;
        // Tıklama üstte çizilen katmana aittir; alttaki bileşenler onu tüketemez.
        layoutLordEvent();
        int layer=clicked?topLayerUnderMouse():LAYER_NONE;
        if(layer!=LAYER_NONE)clicked=false;
        if(!g.demand.finished())demand();
        // Winged bottom dock
        int dockW=HudLayout.dockWidth(w),dockH=HudLayout.DOCK_H,dockX=HudLayout.dockX(w),dockY=HudLayout.dockY(h);
        int dockBtnW=HudLayout.dockButtonWidth(w),dockBtnStep=HudLayout.dockButtonStep(w);
        skin.drawBottomDock(batch,h,dockX,dockY,dockW,dockH);
        String[] tabs={t("hud.isciler"),t("hud.insa"),t("hud.depo"),t("hud.magara"),t("hud.sunak"),t("hud.makro"),MODES[mode]};
        boolean[] tabActive={panel==WORK,panel==BUILD,panel==STOCK,panel==CAVE||panel==MINE,false,tile<18,mode>0};
        for(int k=0;k<tabs.length;k++){
            if(button(tabs[k],dockX+14+dockBtnStep*k,dockY+11,dockBtnW,36,tabActive[k]?GOLD:TEXT,tabActive[k])){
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
        int suggestedPanel=openingHint==null?0:hintPanel(openingHint);
        if(suggestedPanel==WORK && panel!=WORK && placing<0)
            guideGlow(dockX+14,dockY+11,dockBtnW,36);
        if(suggestedPanel==BUILD && panel!=BUILD && placing<0)
            guideGlow(dockX+14+dockBtnStep,dockY+11,dockBtnW,36);
        if(hover(dockX-28,dockY,dockW+56,dockH))clicked=false;
        if(mode>0)tag(MODES[mode]+"   •   "+new String[]{"",t("hud.yuggVeOcaklar"),t("hud.hareketliYukler"),t("hud.krizVeFauna"),t("hud.itaatVeUretim")}[mode],w/2,102,TINT[mode]);
        overPanel=false;
        eventLogWidget();
        minimapWidget();
        if(settings.developer){
            int dy=HudLayout.minimapY(h,minimapCollapsed)-38;
            if(button(t("dev.baslik"),HudLayout.MINIMAP_X,dy,HudLayout.MINIMAP_W,30,RITUAL,panel==DEV))open(panel==DEV?0:DEV);
            if(hover(HudLayout.MINIMAP_X,dy,HudLayout.MINIMAP_W,30)){overPanel=true;clicked=false;}
        }
        if(Guide.active(g))guideCard();
        armyBar();
        threatBar();
        if(layer==LAYER_PANEL)clicked=true;
        if(panel!=0)management();
        if(layer==LAYER_AUDIO)clicked=true;
        if(audioPopup)audioPopupCard();
        if(clicked)worldClick();
        if(pressing)boxSelect();
        orderPreview(Gdx.graphics.getDeltaTime());
        if(gardenDrag && !Gdx.input.isButtonPressed(Input.Buttons.LEFT))layGarden();
        if(wallDrag && !Gdx.input.isButtonPressed(Input.Buttons.LEFT)){if(isRoadTool(placing))layRoad();else layWall();}
        if(gardenGrip!=0 && !Gdx.input.isButtonPressed(Input.Buttons.LEFT))resizeGarden();
        if(g.collapseTicks>0)tag(t("hud.itaatCokuyorKoloniDagilmak"),w/2,h-134,RED);
        else if(g.demand.wrath>0)tag(t("hud.lordOfkeliSunuyuAcilen", g.demand.wrath),w/2,h-134,RED);
        else if(g.store.getTotalRemainingSpaceAcrossAll()==0)tag(t("hud.depolarDoluIleYukselt", settings.keyName(Settings.STOCK)),w/2,h-134,RED);
        else if(g.danger>0)tag(t("hud.itaatDusuyorYiyecekVe"),w/2,h-134,RED);
        if(placing==PLACE_GARDEN)tag(t("hud.bahceCiz",Gardens.MIN_SIDE,Gardens.MAX_SIDE),w/2,75,MINT);
        else if(placing==Sites.WALL)tag(t("hud.surCiz"),w/2,75,MINT);
        else if(isRoadTool(placing))tag(t(placing==PLACE_CLEAR?"hud.yolSok":placing==PLACE_RAIL?"hud.rayCiz":"hud.patikaCiz"),w/2,75,MINT);
        else if(placing>=0)tag(t("hud.bosKareSecSag", placing==PLACE_STORAGE?t("hud.depo"):Sites.NAMES[placing],
                placing==Sites.BARN?Plot.BARN_SIDE:Plot.SIDE),w/2,75,MINT);
        else if(g.time<g.newsUntil && !g.hasActiveLordEvent())tag(g.news,w/2,75,GOLD);
        layoutLordEvent();
        if(eventW>0)lordEventCard();
        if(layer==LAYER_EVENT){cue(0);g.dismissLordEvent();}
        if(!overPanel && my>58 && my<h-62 && mx<w-298){
            tag(inspection+"   •   "+tx+", "+ty,w/2,h-84,TEXT);
            if(!details.isEmpty())tag(details,w/2,h-108,BLUE);
        }
        if(debug){
            float mTps=engine.getMeasuredTps();
            float tgtTps=clock.getEffectiveTargetTps();
            String dbg=String.format(java.util.Locale.ROOT,
                    t("hud.dFps1f0f"),
                    Gdx.graphics.getFramesPerSecond(),mTps,tgtTps,
                    engine.getAvgTickMillis(),engine.getMaxTickMillis(),
                    p.getYuggCount(),tx>>6,ty>>6);
            tag(dbg,w/2,130,MINT);
        }
    }

    private int toneColor(byte tone){
        return switch(tone){
            case Game.EVENT_TONE_RED -> RED;
            case Game.EVENT_TONE_RITUAL -> RITUAL;
            case Game.EVENT_TONE_MINT -> MINT;
            case Game.EVENT_TONE_GOLD -> GOLD;
            default -> TEXT;
        };
    }

    String truncateToWidth(String s,int font,int maxW){
        if(s==null || s.isEmpty() || width(s,font)<=maxW)return s==null?"":s;
        int dots=width("...",font);
        int end=s.length();
        while(end>0 && width(s.substring(0,end),font)+dots>maxW)end--;
        return end<=0?"...":(s.substring(0,end).trim()+"...");
    }

    private void eventLogWidget(){
        int lx=HudLayout.LOG_X,ly=HudLayout.LOG_Y;
        int lw=HudLayout.logWidth(logExpanded),lh=HudLayout.logHeight(logExpanded);
        int count=g.getLogCount();
        boolean hasUnread=g.getLogSerial()!=lastSeenLogSerial;
        if(logExpanded)lastSeenLogSerial=g.getLogSerial();
        card(lx,ly,lw,lh);
        if(!logExpanded){
            int hdrColor=hasUnread?GOLD:TEXT;
            if(hasUnread)box(lx+10,ly+11,7,7,GOLD);
            label(t("hud.olaylar", count),lx+(hasUnread?22:12),ly+6,SMALL,hdrColor);
            if(button("+",lx+lw-28,ly+4,22,22,GOLD)){
                logExpanded=true;
                lastSeenLogSerial=g.getLogSerial();
                overPanel=true;
                return;
            }
            if(hover(lx,ly,lw,lh)){
                overPanel=true;
                if(clicked){
                    clicked=false;
                    cue(0);
                    logExpanded=true;
                    lastSeenLogSerial=g.getLogSerial();
                }
            }
            return;
        }
        label(t("hud.olayGunlugu", settings.keyName(Settings.LOG)),lx+12,ly+6,SMALL,GOLD);
        if(button("–",lx+lw-28,ly+4,22,22,GOLD)){
            logExpanded=false;
            overPanel=true;
            return;
        }
        skin.drawDivider(batch,h,lx+10,ly+29,lw-20);
        int shown=Math.min(count,5);
        if(shown==0){
            label(t("hud.henuzKayitliOlayYok"),lx+12,ly+46,SMALL,MUTED);
        }else{
            for(int i=0;i<shown;i++){
                int ry=ly+36+i*28;
                boolean hasLoc=g.hasLogLocation(i);
                boolean rowHover=hover(lx+6,ry-1,lw-12,25);
                if(rowHover)fill(lx+8,ry,lw-16,24,0x2c3648,.65f);
                int col=toneColor(g.getLogTone(i));
                box(lx+10,ry+7,5,5,col);
                String ts="["+formatTime((int)(g.getLogTick(i)/20))+"] ";
                int tsW=width(ts,SMALL);
                label(ts,lx+18,ry+2,SMALL,MUTED);
                String msg=truncateToWidth(g.getLogText(i),SMALL,lw-28-tsW);
                label(msg,lx+18+tsW,ry+2,SMALL,hasLoc && rowHover?0xfff5dc:col);
                if(hasLoc && rowHover && clicked){
                    clicked=false;
                    cue(0);
                    cx=g.getLogWorldX(i)+0.5f;
                    cy=g.getLogWorldY(i)+0.5f;
                }
            }
        }
        if(hover(lx,ly,lw,lh)){
            overPanel=true;
            clicked=false;
        }
    }

    private boolean guideAt(byte step){return g.guideStep==step;}

    private int hintPanel(Guide.Hint hint){
        return switch(hint.issue()){
            case WORKSHOP, SLAG, MONUMENT, STORAGE -> BUILD;
            case BUILD_MATERIALS, CRAFTER, HAULER, INPUT, SECOND_GATHERER, FREE_WORKER -> WORK;
            case RESUME, RECIPE, FUEL -> SITE;
            case SACRIFICE -> 0;
        };
    }

    private String hintButton(Guide.Hint hint){
        return switch(hintPanel(hint)){
            case BUILD -> t("guide.insayiAc", settings.keyName(Settings.BUILD));
            case WORK -> t("guide.iscileriAc", settings.keyName(Settings.WORKERS));
            case SITE -> t("guide.atolyeyiGoster");
            default -> t("guide.kurbanDugmesiniGoster");
        };
    }

    private boolean showHintButton(Guide.Hint hint){
        return hint!=null && placing<0 && !(panel==WORK && hintPanel(hint)==WORK);
    }

    private void followHint(Guide.Hint hint){
        Guide.Hint current=Guide.active(g)?Guide.openingHint(g):Guide.contextualHint(g);
        if(placing>=0 || gardenDrag || gardenGrip!=0 || !hint.equals(current))return;
        int tab=hintPanel(hint);
        if(tab==SITE){
            int site=g.sites.at(hint.x(),hint.y());
            if(site<0)return;
            selected=site;
        }
        if(tab==BUILD)buildTab=0;
        open(tab);
        focusedHint=hint;
    }

    private boolean highlighting(Guide.Issue issue){
        return focusedHint!=null && focusedHint.issue()==issue;
    }

    /** Rehberin gösterdiği düğmenin çevresinde yavaşça yanıp sönen çerçeve. */
    private void guideGlow(int x,int y,int a,int b){
        float pulse=.45f+.55f*(.5f+.5f*(float)Math.sin(animTime*5f));
        fill(x,y,a,b,0xffe9a8,pulse*.10f);
        for(int i=1;i<=3;i++){
            float alpha=pulse*(1.1f-i*.25f);
            fill(x-i,y-i,a+2*i,1,0xffe9a8,alpha);
            fill(x-i,y+b+i-1,a+2*i,1,0xffe9a8,alpha);
            fill(x-i,y-i+1,1,b+2*i-2,0xffe9a8,alpha);
            fill(x+a+i-1,y-i+1,1,b+2*i-2,0xffe9a8,alpha);
        }
    }

    private void guideCard(){
        int x=HudLayout.LOG_X,y=HudLayout.LOG_Y+HudLayout.logHeight(logExpanded)+10,cw=HudLayout.LOG_W_EXPANDED;
        Guide.Hint hint=openingHint;
        String[] lines=wrapLines(Guide.text(g,settings.keyName(Settings.WORKERS),hint),cw-28);
        boolean action=showHintButton(hint);
        int ch=70+lines.length*19+(action?36:0);
        card(x,y,cw,ch);
        label(t("hud.rehber", (g.guideStep+1), Guide.DONE),x+14,y+10,SMALL,MUTED);
        if(button(t("hud.atla"),x+cw-66,y+8,54,24,MUTED)){
            Guide.skip(g);
            openingHint=focusedHint=null;
            flash(t("hud.rehberKapatildiIleKontrollere", settings.keyName(Settings.HELP)));
        }else{
            label(Guide.TITLES[g.guideStep],x+14,y+33,BODY,GOLD);
            for(int i=0;i<lines.length;i++)label(lines[i],x+14,y+58+i*19,SMALL,TEXT);
            if(action && button(hintButton(hint),x+14,y+62+lines.length*19,cw-28,30,GOLD))followHint(hint);
        }
        if(hover(x,y,cw,ch)){overPanel=true;clicked=false;}
    }

    private void minimapWidget(){
        int mx0=HudLayout.MINIMAP_X;
        int mh=HudLayout.minimapHeight(minimapCollapsed);
        int my0=HudLayout.minimapY(h,minimapCollapsed);
        int mw=HudLayout.MINIMAP_W;
        card(mx0,my0,mw,mh);
        label(t("hud.harita"),mx0+10,my0+6,SMALL,GOLD);
        if(!minimapCollapsed && button(t("hud.s"),mx0+mw-52,my0+4,22,22,GOLD)){
            cx=32.5f;
            cy=32.0f;
            overPanel=true;
            return;
        }
        if(button(minimapCollapsed?"+":"–",mx0+mw-28,my0+4,22,22,GOLD)){
            minimapCollapsed=!minimapCollapsed;
            minimapDragging=false;
            overPanel=true;
            return;
        }
        if(minimapCollapsed){
            if(hover(mx0,my0,mw,mh)){overPanel=true;clicked=false;}
            return;
        }
        int mapX=HudLayout.minimapMapX(),mapY=HudLayout.minimapMapY(h);
        int mapW=HudLayout.MINIMAP_MAP_W,mapH=HudLayout.MINIMAP_MAP_H;
        box(mapX-1,mapY-1,mapW+2,mapH+2,RIM);
        box(mapX,mapY,mapW,mapH,0x090e18);

        g.world.getUnlockedChunkBounds(minimapBounds);
        int minCx=minimapBounds[0],minCy=minimapBounds[1],maxCx=minimapBounds[2],maxCy=minimapBounds[3];
        float scale=HudLayout.minimapScale(minCx,maxCx,minCy,maxCy,mapW,mapH);
        int slotCap=g.world.getLoadedChunkSlotCapacity();
        for(int s=0;s<slotCap;s++){
            Chunk ch=g.world.getLoadedChunkAtSlot(s);
            if(ch==null)continue;
            float cx0=HudLayout.worldToMinimapX(ch.chunkX*64f,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
            float cy0=HudLayout.worldToMinimapY(ch.chunkY*64f,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
            float cw=64f*scale;
            box(Math.round(cx0),Math.round(cy0),Math.max(1,Math.round(cw)),Math.max(1,Math.round(cw)),0x252d3a);
            float tileStep=cw/8f;
            for(int syIdx=0;syIdx<8;syIdx++)for(int sxIdx=0;sxIdx<8;sxIdx++){
                byte terr=ch.getTerrain(sxIdx*8+4,syIdx*8+4);
                int tc=terr==TERRAIN_STONE?0x5a5049:(terr==TERRAIN_DIRT?0x3e2a1f:0x1b2230);
                fill(cx0+sxIdx*tileStep,cy0+syIdx*tileStep,tileStep+0.5f,tileStep+0.5f,tc,1f);
            }
            boolean isNewest=(ch.chunkX==g.newestX && ch.chunkY==g.newestY && g.world.getLoadedChunkCount()>1);
            frame(Math.round(cx0),Math.round(cy0),Math.max(2,Math.round(cw)),Math.max(2,Math.round(cw)),isNewest?GOLD:0x3e4b5f);

            for(int r=0;r<ch.getRuinCount();r++){
                int cell=ch.getRuinTileIndex(r);
                float rx=HudLayout.worldToMinimapX(ch.chunkX*64+(cell&CHUNK_MASK)+0.5f,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
                float ry=HudLayout.worldToMinimapY(ch.chunkY*64+(cell>>CHUNK_SHIFT)+0.5f,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
                box(Math.round(rx)-2,Math.round(ry)-2,4,4,ch.isRuinInspected(r)?MUTED:0x64e2d0);
            }
            for(int v=0;v<ch.getRichVeinCount();v++){
                int cell=ch.getRichVeinTileIndex(v);
                int lx=cell&CHUNK_MASK,ly=cell>>CHUNK_SHIFT;
                if(!ch.isRichVein(lx,ly))continue;
                float vx=HudLayout.worldToMinimapX(ch.chunkX*64+lx+0.5f,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
                float vy=HudLayout.worldToMinimapY(ch.chunkY*64+ly+0.5f,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
                box(Math.round(vx)-1,Math.round(vy)-1,3,3,0xff8a30);
            }
            for(int cIdx=0;cIdx<ch.getCaveCount();cIdx++){
                int cell=ch.getCaveTileIndex(cIdx);
                int wx=ch.chunkX*64+(cell&CHUNK_MASK),wy=ch.chunkY*64+(cell>>CHUNK_SHIFT);
                int mSlot=g.mines.getMineSlotAt(wx,wy);
                int cc=(mSlot<0)?0xd0d8e4:(g.hazard[mSlot]!=0?RED:GOLD);
                float fx=HudLayout.worldToMinimapX(wx+0.5f,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
                float fy=HudLayout.worldToMinimapY(wy+0.5f,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
                box(Math.round(fx)-2,Math.round(fy)-2,5,5,cc);
            }
        }
        // Yapılar
        for(int i=0;i<g.sites.size;i++){
            float fx=HudLayout.worldToMinimapX(g.sites.x[i]+0.5f,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
            float fy=HudLayout.worldToMinimapY(g.sites.y[i]+0.5f,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
            box(Math.round(fx)-1,Math.round(fy)-1,3,3,BAR_GOLD);
        }
        // Depolar
        for(int i=0;i<g.store.getStorageCount();i++){
            float fx=HudLayout.worldToMinimapX(g.store.getStorageWorldX(i)+0.5f,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
            float fy=HudLayout.worldToMinimapY(g.store.getStorageWorldY(i)+0.5f,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
            box(Math.round(fx)-2,Math.round(fy)-2,4,4,BLUE);
        }
        // Fauna yuvaları
        for(int l=0;l<g.fauna.lairCount;l++){
            if(g.fauna.lairState[l]==Fauna.LAIR_CLEARED)continue;
            float fx=HudLayout.worldToMinimapX(g.fauna.lairX[l]+0.5f,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
            float fy=HudLayout.worldToMinimapY(g.fauna.lairY[l]+0.5f,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
            box(Math.round(fx)-2,Math.round(fy)-2,4,4,g.fauna.lairState[l]==Fauna.LAIR_PACIFIED?MINT:RED);
        }
        // Yugg'lar (dışarıdakiler)
        YuggColonyManager p=g.people;
        for(int i=0;i<p.getYuggCount();i++){
            if(p.isYuggInsideMine(i))continue;
            float fx=HudLayout.worldToMinimapX(p.getTilePosX(i),minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
            float fy=HudLayout.worldToMinimapY(p.getTilePosY(i),minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
            box(Math.round(fx)-1,Math.round(fy)-1,2,2,p.mood[i]!=0?RED:TEXT);
        }
        // Harabeler ve canavarlar
        for(int r=0;r<g.siege.rubble;r++){
            float fx=HudLayout.worldToMinimapX(g.siege.rubbleX[r]+0.5f,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
            float fy=HudLayout.worldToMinimapY(g.siege.rubbleY[r]+0.5f,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
            box(Math.round(fx)-1,Math.round(fy)-1,2,2,MUTED);
        }
        for(int i=0;i<g.siege.size;i++){
            float fx=HudLayout.worldToMinimapX(g.siege.xOf(i),minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
            float fy=HudLayout.worldToMinimapY(g.siege.yOf(i),minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
            int big=animTime%.8f<.4f?9:7;
            box(Math.round(fx)-big/2,Math.round(fy)-big/2,big,big,RED);
        }
        // Merkezi Sunak
        float ax=HudLayout.worldToMinimapX(32.5f,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
        float ay=HudLayout.worldToMinimapY(32.0f,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
        box(Math.round(ax)-3,Math.round(ay)-3,6,6,GOLD);

        // Kamera görüş dikdörtgeni
        float halfW=(w*0.5f)/tile,halfH=(h*0.5f)/tile;
        float vx0=HudLayout.worldToMinimapX(cx-halfW,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
        float vy0=HudLayout.worldToMinimapY(cy-halfH,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
        float vx1=HudLayout.worldToMinimapX(cx+halfW,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
        float vy1=HudLayout.worldToMinimapY(cy+halfH,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
        int rx0=Math.clamp(Math.round(vx0),mapX,mapX+mapW-2);
        int ry0=Math.clamp(Math.round(vy0),mapY,mapY+mapH-2);
        int rx1=Math.clamp(Math.round(vx1),rx0+2,mapX+mapW);
        int ry1=Math.clamp(Math.round(vy1),ry0+2,mapY+mapH);
        frame(rx0,ry0,rx1-rx0,ry1-ry0,0xfff5dc);

        if(!Gdx.input.isButtonPressed(Input.Buttons.LEFT))minimapDragging=false;
        boolean inMap=hover(mapX,mapY,mapW,mapH);
        if(inMap && clicked){
            minimapDragging=true;
            clicked=false;
        }
        if(minimapDragging){
            cx=HudLayout.minimapToWorldX(mx,minCx,maxCx,minCy,maxCy,mapX,mapW,mapH);
            cy=HudLayout.minimapToWorldY(my,minCx,maxCx,minCy,maxCy,mapY,mapW,mapH);
        }
        if(hover(mx0,my0,mw,mh) || minimapDragging){
            overPanel=true;
            clicked=false;
        }
    }

    private void audioPopupCard(){
        int aw=AUDIO_W,ah=AUDIO_H,ax=HudLayout.demandX(w),ay=AUDIO_Y;
        card(ax,ay,aw,ah);
        label(t("hud.sesKontrolu"),ax+14,ay+12,SMALL,GOLD);
        if(button("×",ax+aw-38,ay+8,24,24,RED)){audioPopup=false;overPanel=true;clicked=false;return;}
        skin.drawDivider(batch,h,ax+14,ay+36,aw-28);
        int ambPct=audio.ambientPercent();
        String ambText=ambPct==0?t("hud.kapali"):t("hud.text", ambPct);
        label(t("hud.ortamSesi"),ax+14,ay+44,SMALL,TEXT);
        label(ambText,ax+aw-14-width(ambText,SMALL),ay+44,SMALL,ambPct==0?RED:GOLD);
        if(button(audio.isAmbientMuted()||ambPct==0?t("hud.ac"):t("hud.kapat"),ax+14,ay+66,58,26,ambPct==0?MUTED:MINT,ambPct>0))
            audio.toggleAmbientMuted();
        if(button("–",ax+78,ay+66,28,26,TEXT))audio.stepAmbientLevel(-0.25f);
        bar(ax+112,ay+75,114,ambPct,100,BAR_GOLD);
        if(button("+",ax+232,ay+66,28,26,TEXT))audio.stepAmbientLevel(0.25f);

        int sfxPct=audio.sfxPercent();
        String sfxText=sfxPct==0?t("hud.kapali"):t("hud.text", sfxPct);
        label(t("hud.efektSesleri"),ax+14,ay+98,SMALL,TEXT);
        label(sfxText,ax+aw-14-width(sfxText,SMALL),ay+98,SMALL,sfxPct==0?RED:MINT);
        if(button(audio.isSfxMuted()||sfxPct==0?t("hud.ac"):t("hud.kapat"),ax+14,ay+120,58,26,sfxPct==0?MUTED:MINT,sfxPct>0))
            audio.toggleSfxMuted();
        if(button("–",ax+78,ay+120,28,26,TEXT))audio.stepSfxLevel(-0.25f);
        bar(ax+112,ay+129,114,sfxPct,100,MINT);
        if(button("+",ax+232,ay+120,28,26,TEXT))audio.stepSfxLevel(0.25f);

        if(button((audio.isAllMuted()?t("hud.tumSesleriAc"):t("hud.tumSesleriKapat"))+"   ("+settings.keyName(Settings.MUTE)+")",ax+14,ay+152,aw-28,26,audio.isAllMuted()?MINT:RED))
            audio.toggleAllMuted();
        if(hover(ax,ay,aw,ah)){overPanel=true;clicked=false;}
        else if(clicked){audioPopup=false;clicked=false;}
    }

    String[] wrapLines(String s,int maxW){
        java.util.ArrayList<String> lines=new java.util.ArrayList<>();
        StringBuilder line=new StringBuilder();
        for(String word:s.split(" ")){
            if(line.length()>0 && width(line+" "+word,SMALL)>maxW){
                lines.add(line.toString());
                line.setLength(0);
            }
            if(line.length()>0)line.append(' ');
            line.append(word);
        }
        if(line.length()>0)lines.add(line.toString());
        return lines.toArray(new String[0]);
    }

    /** Kartı açık panel ile sunu paneli arasına sığdırır; yer yoksa çizmez (olay günlükte kalır). */
    private void layoutLordEvent(){
        eventW=0;
        if(!g.hasActiveLordEvent() || placing>=0)return;
        int leftBound=panel!=0?(HudLayout.clampPanelX(px,w,panelWidth())+panelWidth()+12)
                :(logExpanded?HudLayout.LOG_X+HudLayout.logWidth(true)+12:14);
        int availW=HudLayout.demandX(w)-12-leftBound;
        if(availW<280)return;
        eventW=Math.min(548,availW);
        eventX=leftBound+(availW-eventW)/2;
        eventBodyLines=wrapLines(g.eventBody,eventW-116);
        eventEffectLines=wrapLines(g.eventEffect,eventW-116);
        eventH=Math.max(98,39+eventBodyLines.length*19+(eventEffectLines.length>0?6+eventEffectLines.length*19:0)+14);
    }

    private void lordEventCard(){
        int x=eventX,y=eventY;
        int accent=switch(g.eventTone){
            case Game.EVENT_TONE_RED -> RED;
            case Game.EVENT_TONE_RITUAL -> RITUAL;
            default -> GOLD;
        };
        card(x,y,eventW,eventH);
        skin.drawPanelGlowFrame(batch,h,x,y,eventW,eventH,accent);
        skin.drawPortraitFrame(batch,h,x+16,y+(eventH-68)/2,68,art.lords[g.demand.lord]);
        label(truncateToWidth(g.eventTitle,BODY,eventW-146),x+98,y+12,BODY,accent);
        int ty0=y+39;
        for(String line:eventBodyLines){label(line,x+98,ty0,SMALL,TEXT);ty0+=19;}
        ty0+=6;
        for(String line:eventEffectLines){label(line,x+98,ty0,SMALL,MUTED);ty0+=19;}
        button("×",x+eventW-42,y+12,26,26,accent);
    }

    private void demand(){
        int width=HudLayout.DEMAND_W,x=HudLayout.demandX(w),y=HudLayout.DEMAND_Y;
        DivineDemand d=g.demand;
        int n=d.level();
        CentralAltar altar=g.world.getCentralAltar();
        int rows=0;
        for(int q:d.quota)if(q>0)rows++;
        boolean showSacBtn=d.sacrifices>0;
        boolean showStruct=d.structureQuota>0;
        boolean showMiracle=g.isMiracleActive();
        int chosenCount=d.getChosenBlessingCount();
        int blessingRows=chosenCount>0?Math.min(chosenCount,8):Math.min(n,6);
        Guide.Hint hint=contextualHint;
        String[] hintLines=hint==null?null:wrapLines(hint.text(),width-44);
        boolean hintAction=showHintButton(hint);
        int hintHeight=hintLines==null?0:(hintAction?52:20)+19*hintLines.length;
        boolean compact=HudLayout.useCompactDemand(h,rows,showMiracle,d.wrath>0,showStruct,showSacBtn,blessingRows,hintHeight);
        int height=compact
                ?HudLayout.demandCompactHeight(rows,showMiracle,d.wrath>0,showStruct,showSacBtn)
                :HudLayout.demandNormalHeight(rows,showMiracle,d.wrath>0,showStruct,showSacBtn);
        height+=hintHeight;
        card(x,y,width,height);
        if(guideAt(Guide.FIRST_OFFERING))guideGlow(x,y,width,height);
        int portSize=compact?46:60;
        skin.drawPortraitFrame(batch,h,x+16,y+(compact?12:16),portSize,art.lords[d.lord]);
        label(DivineDemand.NAMES[d.lord],x+(compact?72:88),y+(compact?10:14),compact?BODY:HEADER,GOLD);
        label(t("hud.sunu2", (n+1), d.percent()),x+(compact?72:88),y+(compact?36:45),SMALL,TEXT);
        int traitCol=d.lord==DivineDemand.LORD_MORYA?RITUAL:(d.lord==DivineDemand.LORD_KORHAN?RED:GOLD);
        label(n>0?d.bonusLabel():DivineDemand.SHORT_TRAITS[d.lord],x+16,y+(compact?64:82),SMALL,traitCol);
        String level=Game.DIFFICULTIES[g.difficulty];
        label(level,x+width-16-width(level,SMALL),y+(compact?36:45),SMALL,g.difficulty==Game.PEACEFUL?MINT:g.difficulty==Game.HARD?RED:MUTED);
        skin.drawDivider(batch,h,x+16,y+(compact?84:104),width-32);
        int a=y+(compact?92:114);
        drawPatience(x,a,width,compact,showMiracle);
        a+=compact?30:40;
        if(showMiracle){
            label(t("hud.sn", t("hud.ayinCoskusu"), g.miracleSecondsLeft()),x+16,a,SMALL,RITUAL);
            bar(x+16,a+(compact?16:20),width-32,g.miracleTicks,Math.max(1,g.miracleDurationTicks),RITUAL);
            a+=compact?28:36;
        }
        if(d.wrath>0){
            label(t("hud.lordOfkesi", d.wrath),x+16,a,SMALL,RED);
            bar(x+16,a+(compact?16:20),width-32,d.wrath,DivineDemand.MAX_WRATH,RED);
            a+=compact?28:36;
        }
        for(byte k=1;k<MAX_ITEM_TYPES;k++)if(d.quota[k]>0){
            if(compact){
                skin.drawInsetSlot(batch,h,x+14,a-2,width-28,30);
                icon(art.goods[k],x+19,a+2,22);
                label(getResourceDisplayName(k),x+46,a,SMALL,TEXT);
                String amt=altar.getCurrentOfferedAmount(k)+" / "+d.quota[k];
                label(amt,x+width-22-width(amt,SMALL),a,SMALL,MINT);
                bar(x+46,a+19,width-68,altar.getCurrentOfferedAmount(k),d.quota[k],MINT);
                a+=34;
            }else{
                skin.drawInsetSlot(batch,h,x+14,a-2,width-28,42);
                icon(art.goods[k],x+21,a+5,26);
                label(getResourceDisplayName(k),x+53,a+1,SMALL,TEXT);
                String amt=altar.getCurrentOfferedAmount(k)+" / "+d.quota[k];
                label(amt,x+width-22-width(amt,SMALL),a+1,SMALL,MINT);
                bar(x+53,a+24,width-75,altar.getCurrentOfferedAmount(k),d.quota[k],MINT);
                a+=48;
            }
        }
        if(showStruct){
            int curStruct=Math.min(d.builtStructures,d.structureQuota);
            label(t("hud.anitYapiKotasi"),x+16,a,SMALL,GOLD);
            String st=curStruct+" / "+d.structureQuota;
            label(st,x+width-18-width(st,SMALL),a,SMALL,curStruct>=d.structureQuota?MINT:GOLD);
            bar(x+16,a+(compact?18:22),width-32,curStruct,d.structureQuota,curStruct>=d.structureQuota?MINT:GOLD);
            a+=compact?30:42;
        }
        if(showSacBtn){
            if(highlighting(Guide.Issue.SACRIFICE))guideGlow(x+16,a,width-32,compact?26:32);
            if(button(t("hud.kurbanSun", altar.getCurrentCycleSacrifices(), d.sacrifices),x+16,a,width-32,compact?26:32,RED)
                    && !g.sacrifice())flash(t("hud.kotaDoluVeyaBosta"));
            a+=compact?34:44;
        }
        if(hintLines!=null){
            skin.drawInsetSlot(batch,h,x+14,a+1,width-28,hintHeight-8);
            for(int line=0;line<hintLines.length;line++)label(hintLines[line],x+22,a+6+19*line,SMALL,GOLD);
            if(hintAction && button(hintButton(hint),x+22,a+10+19*hintLines.length,width-44,28,GOLD))
                followHint(hint);
            a+=hintHeight;
        }
        if(compact){
            label(t("hud.lutuf", truncateToWidth(DivineDemand.nextRewardLabel(n),SMALL,width-76)),x+16,a,SMALL,GOLD);
            skin.drawDivider(batch,h,x+16,a+22,width-32);
            label(t("hud.dOG", g.births, g.deaths, g.migrants),x+16,a+30,SMALL,TEXT);
            label(t("hud.pTK", g.danger, g.fled, g.raids),x+16,a+49,SMALL,MUTED);
        }else{
            label(t("hud.sonrakiLutuf"),x+16,a,SMALL,MUTED);
            label(DivineDemand.nextRewardLabel(n),x+16,a+20,SMALL,GOLD);
            skin.drawDivider(batch,h,x+16,a+46,width-32);
            label(t("hud.dogumOlumGoc", g.births, g.deaths, g.migrants),x+16,a+56,SMALL,TEXT);
            label(t("hud.panikTerkKavga", g.danger, g.fled, g.raids),x+16,a+79,SMALL,MUTED);
        }
        if(hover(x,y,width,height))clicked=false;
        if(chosenCount>0){
            int b=y+height+10;
            int bh=HudLayout.blessingsCardHeight(chosenCount,compact);
            card(x,b,width,bh);
            label(t("hud.secilenLutuflar"),x+16,b+(compact?8:12),SMALL,GOLD);
            skin.drawDivider(batch,h,x+16,b+(compact?26:32),width-32);
            for(int i=0;i<Math.min(chosenCount,8);i++){
                byte bid=d.getChosenBlessing(i);
                if(compact){
                    int col=i%2,row=i/2;
                    label("• "+truncateToWidth(Blessings.NAME[bid],SMALL,112),x+12+col*126,b+32+row*20,SMALL,MINT);
                }else{
                    label("•   "+Blessings.NAME[bid],x+17,b+39+i*24,SMALL,MINT);
                }
            }
            if(hover(x,b,width,bh))clicked=false;
        }else if(n>0){
            int b=y+height+10;
            int bh=compact?HudLayout.blessingsCardHeight(n,true):(46+Math.min(n,6)*21);
            card(x,b,width,bh);
            label(t("hud.acilanLutuflar"),x+16,b+(compact?8:12),SMALL,GOLD);
            skin.drawDivider(batch,h,x+16,b+(compact?26:32),width-32);
            for(int i=1;i<=Math.min(n,6);i++){
                if(compact){
                    int idx=i-1,col=idx%2,row=idx/2;
                    label("• "+truncateToWidth(DivineDemand.GIFTS[i],SMALL,112),x+12+col*126,b+32+row*20,SMALL,MINT);
                }else{
                    label("•   "+DivineDemand.GIFTS[i],x+17,b+39+(i-1)*21,SMALL,MINT);
                }
            }
            if(hover(x,b,width,bh))clicked=false;
        }
    }

    private void drawPatience(int x,int y,int width,boolean compact,boolean miracle){
        if(g.difficulty==Game.PEACEFUL){
            label(t("hud.sureYok"),x+16,y,SMALL,MUTED);
            return;
        }
        DivineDemand demand=g.demand;
        boolean running=g.patienceRuns();
        boolean overdue=demand.isOverdue();
        boolean urgent=running && demand.patienceTicks<=Game.IMPATIENCE_TICKS;
        String time=formatTime(demand.patienceSecondsLeft());
        int barY=y+(compact?18:22),percent=demand.patiencePercent();
        if(urgent){
            fill(x+11,y-4,width-22,barY-y+16,RED,.15f);
            box(x+11,y-4,3,barY-y+16,RED);
            label(t(overdue?"hud.sureDoldu":"hud.sabirKritik"),x+21,y,SMALL,TEXT);
            label(time,x+width-19-width(time,SMALL),y,SMALL,TEXT);
            bar(x+21,barY,width-40,overdue?100:Math.max(1,percent),100,RED);
        }else if(!running){
            label(t(g.underAttack()?"hud.sabirKusatma":"hud.sabirOrdu"),x+16,y,SMALL,MUTED);
            label(time,x+width-16-width(time,SMALL),y,SMALL,MUTED);
            bar(x+16,barY,width-32,percent,100,MUTED);
        }else{
            int color=miracle?RITUAL:percent>30?BAR_GOLD:GOLD;
            label(t(miracle?"hud.sabirYavas":"hud.sabir",time),x+16,y,SMALL,color);
            bar(x+16,barY,width-32,percent,100,color);
        }
    }

    /** Fare bırakılınca çizilen dikdörtgeni bahçeye çevirir. */
    private void layGarden(){
        gardenDrag=false;
        int x0=gardenLeft(),y0=gardenTop();
        int made=g.gardens.create(g,x0,y0,gardenWide(),gardenHigh(),RESOURCE_WILD_MUSHROOM);
        if(made<0){
            flash(g.gardens.size>=Gardens.LIMIT?t("hud.bahceSiniri",Gardens.LIMIT):t("hud.bahceOlmaz",Gardens.MIN_SIDE));
            return;
        }
        audio.playUi(SoundSystem.SFX_BUILD);
        selected=made;
        open(GARDEN);
    }

    /** Fare bırakılınca çizilen hatta sur kurar; sağ tıklanana dek yeni hat çizilebilir. */
    private void layWall(){
        wallDrag=false;
        if(g.sites.buildWall(g,wallX,wallY,tx,ty)>0){
            audio.playUi(SoundSystem.SFX_BUILD);
            touched=true;
        }else flash(t("hud.surOlmaz"));
    }

    /** Fare bırakılınca çizilen hattı döşenecekler sırasına alır veya söker. */
    private void layRoad(){
        wallDrag=false;
        if(placing==PLACE_CLEAR){
            int gone=g.roads.remove(g,wallX,wallY,tx,ty);
            if(gone>0)audio.playUi(SoundSystem.SFX_STONE);
            else flash(t(gone<0?"hud.depolardaYerYok":"hud.sokulecekYok"));
            return;
        }
        byte kind=roadKind(placing);
        if(g.roads.lay(g,kind,wallX,wallY,tx,ty)>0){
            audio.playUi(SoundSystem.SFX_BUILD);
            touched=true;
            return;
        }
        boolean open=false;
        for(byte state:g.roads.plan(g,kind,Roads.line(wallX,wallY,tx,ty)))open|=state==Roads.FREE;
        flash(t(!open?(kind==Roads.RAIL?"hud.rayOlmaz":"hud.patikaOlmaz"):g.roads.waitingCount()>=Roads.QUEUE?"hud.yolSirasiDolu":"hud.yolMalzemesiYok"));
    }

    /** Fare bırakılınca bahçeyi sürüklenen kenara kadar genişletir veya daraltır. */
    private void resizeGarden(){
        int[] a=gripArea();
        gardenGrip=0;
        Gardens f=g.gardens;
        if(a[0]==f.x[selected] && a[1]==f.y[selected] && a[2]==f.w[selected] && a[3]==f.h[selected])return;
        if(f.resize(g,selected,a[0],a[1],a[2],a[3]))audio.playUi(SoundSystem.SFX_BUILD);
        else flash(t("hud.bahceBuyumez"));
    }

    private void worldClick(){
        if(gardenOpen>=0 && (gardenGrip=gripAt(gardenOpen))!=0)return;
        if(placing==PLACE_GARDEN){
            gardenDrag=true;
            gardenX=tx;
            gardenY=ty;
            return;
        }
        if(placing==PLACE_STORAGE){
            int slot=g.store.buildStorage(g,placeX(Plot.SIDE),placeY(Plot.SIDE),placeDir);
            if(slot>=0){
                audio.playUi(SoundSystem.SFX_BUILD);
                selected=slot;
                open(STOCK);
            }else flash(t("hud.bosAraziyiVeInsa"));
            return;
        }
        if(placing==Sites.WALL || isRoadTool(placing)){
            wallDrag=true;
            wallX=tx;
            wallY=ty;
            return;
        }
        if(placing>=0){
            int side=placeSide(placing),doorX=placeX(side),doorY=placeY(side);
            if(g.sites.build(g,placing,doorX,doorY,placeDir)){
                audio.playUi(SoundSystem.SFX_BUILD);
                selected=g.sites.size-1;
                open(SITE);
            }else flash(t(placing==Sites.BARN && !g.sites.valid(g,placing,doorX,doorY,placeDir)?"hud.ahirOlmaz":"hud.bosAraziyiVeInsa"));
            return;
        }
        if(g.people.getJobCount(JOB_SOLDIER)>0){
            pressing=true;
            pressX=mx;
            pressY=my;
        }else tapWorld();
    }

    private void tapWorld(){
        int animal=animalUnderMouse(),tamed=g.fauna.tamedAt(tx,ty),site=g.sites.at(tx,ty),storeSlot=g.store.getStorageSlotAt(tx,ty);
        int lair=g.fauna.lairAt(tx,ty),ruinSlot=g.world.getRuinSlotAt(tx,ty);
        if(animal>=0){selected=animal;open(ANIMAL);}
        else if(tamed>=0 && !g.fauna.isPenned(tamed)){selected=tamed;open(MOUNTS);}
        else if(lair>=0){selected=lair;focusX=tx;focusY=ty;open(LAIR);}
        else if(ruinSlot>=0){selected=ruinSlot;focusX=tx;focusY=ty;open(RUIN);}
        else if(g.world.hasFlagAt(tx,ty,FLAG_CAVE_ENTRANCE)){
            caveX=tx;caveY=ty;inspectCave();
        }else if(site>=0){selected=site;open(SITE);}
        else if(storeSlot>=0){selected=storeSlot;open(STOCK);}
        else if(g.mines.getMineSlotAt(tx,ty)>=0){
            int mine=g.mines.getMineSlotAt(tx,ty);
            caveX=g.mines.getMineWorldX(mine);caveY=g.mines.getMineWorldY(mine);inspectCave();
        }
        else if(g.gardens.at(tx,ty)>=0){selected=g.gardens.at(tx,ty);open(GARDEN);}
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

    private int panelWidth(){return panel==STOCK?416:392;}
    private int panelHeight(){
        return switch(panel){
            case MINE -> 244+33*g.mines.getUnlockedTunnelCount(selected)+(g.demand.level()<Roads.RAIL_CYCLE?0:74);
            case STOCK -> stockTab==2?580:516;
            case BUILD -> 98+BUILD_STEP*(buildTab==0?BUILD_ORDER.length+2:buildTab==1?WAR_ORDER.length:3+LIFE_ORDER.length);
            case WORK -> 442+111;
            case GARDEN -> 362;
            case HELP -> 580;
            case DEV -> 440;
            case SITE -> selected>=0 && selected<g.sites.size && g.sites.built[selected] && g.sites.type[selected]==Sites.BARN?412:(selected>=0 && selected<g.sites.size && g.sites.built[selected] && g.sites.type[selected]==Sites.FOUNDRY)?472
                    :(selected>=0 && selected<g.sites.size && g.sites.built[selected] && g.sites.type[selected]==Sites.WORKSHOP?476:selected>=0 && selected<g.sites.size && g.sites.built[selected] && g.sites.type[selected]==Sites.WEAVER?382
                    :selected>=0 && selected<g.sites.size && g.sites.built[selected] && Sites.works(g.sites.type[selected])?358:selected>=0 && selected<g.sites.size && g.sites.built[selected] && g.sites.type[selected]==Sites.BARRACKS?376:selected>=0 && selected<g.sites.size && g.sites.built[selected] && g.sites.type[selected]==Sites.MARKET?348:322);
            case ANIMAL -> 228;
            case MOUNTS -> 492;
            case RUIN -> 266;
            case VEIN -> 252;
            case LAIR -> 256;
            default -> 180;
        };
    }

    private int topLayerUnderMouse(){
        if(audioPopup && hover(HudLayout.demandX(w),AUDIO_Y,AUDIO_W,AUDIO_H))return LAYER_AUDIO;
        if(eventW>0 && hover(eventX,eventY,eventW,eventH))return LAYER_EVENT;
        if(panel==0)return LAYER_NONE;
        int pw=panelWidth(),ph=panelHeight();
        int x=HudLayout.clampPanelX(px,w,pw),y=HudLayout.clampPanelY(py,h,ph);
        if(hover(x,y,pw,ph))return LAYER_PANEL;
        if(panel==MINE && dropdown>=0){
            byte level=g.mines.getMineLevel(selected);
            if(hover(x+50,dropdownTop(y+62,level)-2,140,25*getAvailableResourceCountForLevel(level)+4))return LAYER_PANEL;
        }
        return LAYER_NONE;
    }

    private void management(){
        String[] titles={"",t("hud.isciler"),t("hud.insa"),t("hud.depoEkonomi"),t("hud.rehber2"),t("hud.maden"),t("hud.yapi"),t("hud.fauna"),t("hud.magara"),t("hud.binekler"),t("hud.kadimHarabe"),t("hud.zenginDamar"),t("hud.faunaYuvasi"),t("hud.mantarBahcesi"),t("dev.baslik")};
        int height=panelHeight(),width=panelWidth();
        if(!Gdx.input.isButtonPressed(Input.Buttons.LEFT))dragging=false;
        if(dragging){px=mx-dragX;py=my-dragY;}
        px=HudLayout.clampPanelX(px,w,width);
        py=HudLayout.clampPanelY(py,h,height);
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
            case GARDEN -> garden(x,y);
            case DEV -> developer(x,y);
            case ANIMAL -> {
                if(selected<0 || selected>=g.fauna.size || g.fauna.respawn[selected]!=0){open(0);break;}
                if(g.fauna.isBeast(selected)){beastPanel(x,y);break;}
                label(t("hud.binekler2", g.fauna.displayName(selected), g.fauna.mounts),x,y,BODY,TEXT);
                if(g.fauna.mounts>0 && button(t("hud.binekler3", settings.keyName(Settings.MOUNTS)),x+245,y-3,105,24,GOLD)){open(MOUNTS);break;}
                label(t("hud.avciBakiciYugg", g.people.getJobCount(JOB_HUNTER)),x,y+28,SMALL,BLUE);
                if(button(t("hud.avciAta"),x+230,y+23,120,28,MINT) && !g.people.assignIdleWorkerToJob(JOB_HUNTER))
                    flash(t("hud.bostaYuggYok"));
                if(g.fauna.order[selected]==Fauna.ORDER_NONE){
                    if(button(t("hud.avla12Et"),x,y+66,165,40,RED)){
                        if(g.fauna.interact(g,selected,false))flash(t("hud.avEmriVerildiYugg"));
                        else flash(t("hud.depolardaYerYok"));
                    }
                    if(button(t("hud.evcillestir6Mantar"),x+174,y+66,176,40,MINT)){
                        if(g.fauna.interact(g,selected,true))flash(t("hud.evcillestirmeEmriVerildi6"));
                        else flash(t("hud.6MantarGerekli"));
                    }
                }else{
                    String ord=g.fauna.order[selected]==Fauna.ORDER_TAME?t("hud.evcillestirmeSuruyor6Mantar"):t("hud.avEmriSuruyor12");
                    label(ord,x,y+68,SMALL,GOLD);
                    if(button(t("hud.emriIptalEt"),x,y+96,350,34,RED))g.fauna.cancelOrder(g,selected);
                }
            }
            case CAVE -> {
                int mCost=g.mineBuildCost();
                label(t("hud.mermerBazaltFizikselSantiye", mCost, mCost),x,y,BODY,TEXT);
                if(button(t("hud.madenSantiyesiKur"),x,y+46,350,40,MINT)){
                    if(g.mines.getMineCount()<MAX_MINES && g.canAffordBlueprint(mCost,mCost)
                            && g.mines.constructMineOnCave(g.world,caveX,caveY,g.store)>=0){
                        audio.playUi(SoundSystem.SFX_BUILD);
                        inspectCave();
                    }else flash(t("hud.madenSiniriniVeSerbest"));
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
                label(t("hud.odul1KadimBilgi", rAmt, getResourceDisplayName(rOre)),x,y+86,SMALL,GOLD);
                label(t("hud.toplamKadimBilgiMaden", g.ancientLoreCount, Math.min(25,g.ancientLoreCount*5)),x,y+112,SMALL,BLUE);
                if(!done){
                    if(button(t("hud.harabeyiIncele"),x,y+146,350,40,MINT)){
                        if(!noRoom(Game.ruinSpaceNeeded(ch,slot)) && g.inspectRuin(focusX,focusY)){
                            flash(t("hud.incelendi", Game.RUIN_NAMES[rk]));
                        }
                    }
                }else{
                    label(t("hud.buHarabeIncelendiSirri"),x,y+154,SMALL,MINT);
                }
            }
            case VEIN -> {
                byte res=g.world.getSurfaceResourceTypeAt(focusX,focusY);
                if(res==RESOURCE_NONE || !g.world.isRichVeinAt(focusX,focusY)){open(0);break;}
                byte hz=g.world.getRichVeinHazardAt(focusX,focusY);
                byte bonus=g.world.getRichVeinBonusOreAt(focusX,focusY);
                short rem=g.world.getSurfaceResourceAmountAt(focusX,focusY);
                label(t("hud.zenginDamari", getResourceDisplayName(res)),x,y,BODY,GOLD);
                label(t("hud.kalanRezervBonus", rem, getResourceDisplayName(bonus)),x,y+28,SMALL,MINT);
                label(t("hud.tehlike", Game.VEIN_HAZARDS[hz]),x,y+52,SMALL,RED);
                label(t("hud.kaziSirasindaIscilerdeKorku"),x,y+76,SMALL,MUTED);
                if(button(t("hud.elleKaz10Bonus"),x,y+110,174,38,GOLD)){
                    int mined=g.handMineTile(focusX,focusY);
                    if(mined<=0)flash(t("hud.depolardaYerYok"));
                }
                byte gatherRole=switch(res){
                    case RESOURCE_MARBLE -> JOB_GATHER_MARBLE;
                    case RESOURCE_BASALT -> JOB_GATHER_BASALT;
                    default -> JOB_GATHER_COPPER;
                };
                if(button(t("hud.toplayiciAta"),x+182,y+110,168,38,MINT) && !g.people.assignIdleWorkerToJob(gatherRole)){
                    flash(t("hud.bostaYuggYok"));
                }
            }
            case LAIR -> {
                if(selected<0 || selected>=g.fauna.lairCount || g.fauna.lairState[selected]==Fauna.LAIR_CLEARED){open(0);break;}
                boolean pac=g.fauna.lairState[selected]==Fauna.LAIR_PACIFIED;
                label(Fauna.lairName(g.fauna.lairKind[selected]),x,y,BODY,pac?MINT:RED);
                if(pac){
                    label(t("hud.buYuvaYatistirildiYakindaki"),x,y+30,SMALL,MINT);
                    if(button(t("hud.binekleriAc", settings.keyName(Settings.MOUNTS)),x,y+80,350,36,GOLD))open(MOUNTS);
                    break;
                }
                label(t("hud.etki4KareInsa"),x,y+28,SMALL,RED);
                label(t("hud.avciBakiciYugg", g.people.getJobCount(JOB_HUNTER)),x,y+54,SMALL,BLUE);
                if(button(t("hud.avciAta"),x+230,y+49,120,26,MINT) && !g.people.assignIdleWorkerToJob(JOB_HUNTER))
                    flash(t("hud.bostaYuggYok"));
                if(g.fauna.lairOrder[selected]==Fauna.LAIR_ORDER_NONE){
                    if(button(t("hud.temizleEt", Fauna.LAIR_CLEAR_MEAT_REWARD),x,y+96,170,40,RED)){
                        if(g.fauna.orderLair(g,selected,false))flash(t("hud.yuvaTemizlemeEmriVerildi"));
                        else flash(t("hud.depolardaBirimYerYok", Fauna.LAIR_CLEAR_MEAT_REWARD));
                    }
                    if(button(t("hud.yatistirMantar", Fauna.LAIR_PACIFY_MUSHROOM_COST),x+178,y+96,172,40,MINT)){
                        if(g.fauna.orderLair(g,selected,true))flash(t("hud.yatistirmaEmriVerildi1"));
                        else flash(t("hud.mantarGerekli", Fauna.LAIR_PACIFY_MUSHROOM_COST));
                    }
                    label(t("hud.yatistirmakKaliciSakinlestirmeAurasi"),x,y+148,SMALL,MUTED);
                }else{
                    String ord=g.fauna.lairOrder[selected]==Fauna.LAIR_ORDER_PACIFY?t("hud.yatistirmaSuruyor10Mantar"):t("hud.temizlemeSuruyorYuggYola");
                    label(ord,x,y+98,SMALL,GOLD);
                    if(button(t("hud.emriIptalEt"),x,y+128,350,34,RED))g.fauna.cancelLairOrder(g,selected);
                }
            }
        }
        if(overPanel)clicked=false;
    }

    private void workers(int x,int y){
        YuggColonyManager p=g.people;
        Guide.Hint marked=openingHint!=null?openingHint:contextualHint;
        byte recommended=marked==null?JOB_IDLE:marked.workerRole();
        boolean freeWorker=marked!=null && marked.issue()==Guide.Issue.FREE_WORKER;
        label(t("hud.bostaMadende", p.getJobCount(JOB_IDLE), p.getJobCount(JOB_MINE_WORKER)),x,y,BODY,GOLD);
        if(g.fauna.mounts>0 && button(t("hud.binekler3", g.fauna.mounts),x+232,y-4,120,26,GOLD))open(MOUNTS);
        skin.drawDivider(batch,h,x,y+28,352);
        int j=0;
        for(byte role=1;role<TOTAL_JOB_TYPES;role++){
            if(role==JOB_MINE_WORKER || role==JOB_SOLDIER)continue;
            int a=y+38+37*j++;
            byte item=YuggColonyManager.jobToResourceType(role);
            if(role==recommended)fill(x-4,a-3,360,34,GOLD,.12f);
            icon(item>0?art.goods[item]:switch(role){
                case JOB_HAUL_TO_ALTAR -> art.altar;
                case JOB_MINE_HAULER -> art.mines[1];
                case JOB_CRAFTER -> art.sites[2];
                case JOB_FARMER -> art.crops[0][2];
                case JOB_DROVER -> art.lizard[0][0];
                case JOB_WAGONEER -> art.wagon[0];
                default -> art.beetle[0][0];
            },x,a,28);
            boolean accent=role==recommended || (recommended==JOB_IDLE && role==JOB_HAUL_TO_ALTAR);
            label(JOBS[role],x+38,a+4,BODY,accent?GOLD:TEXT);
            if(freeWorker && p.getJobCount(role)>0)guideGlow(x+226,a,32,28);
            if(button("–",x+226,a,32,28,TEXT))p.unassignWorkerFromJob(role);
            skin.drawCounterWell(batch,h,x+260,a,58,28);
            center(""+p.getJobCount(role),x+289,a+4,BODY,TEXT);
            if(button("+",x+320,a,32,28,TEXT) && !p.assignIdleWorkerToJob(role))flash(t("hud.bostaYuggYok"));
            if(role==recommended)guideGlow(x+320,a,32,28);
        }
        label(t("hud.sunakTasiyicilariKotayiOtomatik"),x,y+337+111,SMALL,MUTED);
    }

    private void mountsPanel(int x,int y){
        Fauna f=g.fauna;
        label(t("hud.evcilAktifBinilenKisayol", f.mounts-f.getPackAnimalCount(), f.getPackAnimalCount(), f.homeless(), settings.keyName(Settings.MOUNTS)),x,y,SMALL,BLUE);
        skin.drawDivider(batch,h,x,y+22,352);
        if(f.mounts==0){
            label(t("hud.henuzEvcillestirilmisBinekYok"),x,y+42,BODY,TEXT);
            label(t("hud.magaraCevresindekiTasBocegi"),x,y+78,SMALL,MUTED);
            label(t("hud.kertenkelelerineTiklayip6Mantarla"),x,y+102,SMALL,MUTED);
            label(t("hud.tasBocegi4Yuk"),x,y+146,SMALL,GOLD);
            label(t("hud.kayaKertenkelesi25"),x,y+172,SMALL,MINT);
            return;
        }
        int pages=(f.mounts+6)/7;
        mountPage=Math.min(mountPage,pages-1);
        for(int m=mountPage*7;m<Math.min(f.mounts,mountPage*7+7);m++){
            int rowY=y+30+m%7*52;
            skin.drawInsetSlot(batch,h,x-4,rowY-2,360,46);
            byte sp=f.mountSpecies[m];
            icon((sp==Fauna.SPECIES_BEETLE?art.beetle:art.lizard)[0][0],x+2,rowY+2,36);
            label(Fauna.speciesName(sp)+" #"+f.tagOf(m)+(f.isHarnessed(m)?" +":""),x+46,rowY,SMALL,f.isHarnessed(m)?GOLD:TEXT);
            boolean busy=f.getCargoAmount(m)>0;
            String state=busy?t("hud.tasiyor",f.getCargoAmount(m),getResourceDisplayName(f.getCargoType(m))):herdNote(m);
            label(truncateToWidth(state,SMALL,266),x+46,rowY+20,SMALL,busy?MINT:MUTED);
            if(button(t("hud.git"),x+318,rowY+6,32,28,BLUE))focus((int)f.mountX[m],(int)f.mountY[m]);
        }
        label(t("hud.kervanci"),x,y+398,SMALL,BLUE);
        if(button("–",x+76,y+393,28,26,TEXT))g.people.unassignWorkerFromJob(JOB_DROVER);
        center(""+g.people.getJobCount(JOB_DROVER),x+122,y+398,SMALL,TEXT);
        if(button("+",x+140,y+393,28,26,TEXT) && !g.people.assignIdleWorkerToJob(JOB_DROVER))flash(t("hud.bostaYuggYok"));
        if(pages>1){
            if(button("<",x+258,y+394,26,26,TEXT))mountPage=(mountPage+pages-1)%pages;
            center((mountPage+1)+" / "+pages,x+305,y+398,SMALL,GOLD);
            if(button(">",x+326,y+394,26,26,TEXT))mountPage=(mountPage+1)%pages;
        }
    }

    private void buildings(int x,int y){
        for(int k=0;k<3;k++)if(button(t(k==0?"hud.koloniYapilari":k==1?"hud.askeriYapilar":"hud.ulasim"),x-4+k*88,y-5,k==2?184:84,26,buildTab==k?GOLD:TEXT,buildTab==k))buildTab=k;
        int depY=y+26;
        if(buildTab==1){buildRows(x,depY,WAR_ORDER);return;}
        if(buildTab==2){transport(x,depY);return;}
        int depCost=g.storageBuildCost();
        skin.drawInsetSlot(batch,h,x-4,depY-3,360,BUILD_STEP-4);
        icon(art.stores[1],x+4,depY,36);
        label(t("hud.depo"),x+54,depY-2,BODY,TEXT);
        int depCap=STORAGE_CAPACITY_LVL1*(g.demand.hasBlessing(Blessings.DEEP_VAULTS)?140:100)/100;
        label(t("hud.kapasiteEnYakinLojistik", depCap),x+54,depY+18,SMALL,MUTED);
        Guide.Hint marked=focusedHint==null?openingHint:focusedHint;
        if(marked!=null && marked.issue()==Guide.Issue.STORAGE)guideGlow(x+252,depY+3,PRICE_W,30);
        if(priceButton(depCost,depCost,x+252,depY+3,MINT)){
            if(!g.canAffordBlueprint(depCost,depCost))
                flash(t("hud.serbestMermerVeBazalt"));
            else {open(0);placing=PLACE_STORAGE;return;}
        }
        int gardenY=depY+BUILD_STEP;
        skin.drawInsetSlot(batch,h,x-4,gardenY-3,360,BUILD_STEP-4);
        icon(art.crops[0][2],x+4,gardenY,36);
        label(t("hud.mantarBahcesi"),x+54,gardenY-2,BODY,TEXT);
        label(t("hud.bahceBilgi"),x+54,gardenY+18,SMALL,MUTED);
        if(button(t("hud.ciz"),x+252,gardenY+3,PRICE_W,30,MINT)){open(0);placing=PLACE_GARDEN;return;}
        buildRows(x,depY+2*BUILD_STEP,BUILD_ORDER);
    }

    private void transport(int x,int y){
        buildRows(x,y+3*BUILD_STEP,LIFE_ORDER);
        if(placing>=0)return;
        for(int row=0;row<3;row++){
            int tool=PLACE_PATH+row,a=y+BUILD_STEP*row,links=Art.WALL_LEFT|Art.WALL_RIGHT;
            boolean clear=tool==PLACE_CLEAR,locked=tool==PLACE_RAIL && g.demand.level()<Roads.RAIL_CYCLE;
            skin.drawInsetSlot(batch,h,x-4,a-3,360,BUILD_STEP-4);
            icon(clear?art.rubble:(tool==PLACE_RAIL?art.rails:art.paths)[links],x+4,a,36);
            label(t(clear?"hud.sok":tool==PLACE_RAIL?"map.ray":"map.patika"),x+54,a-2,BODY,TEXT);
            if(!clear)for(int k=0,at=x+60+width(t(tool==PLACE_RAIL?"map.ray":"map.patika"),BODY),cost[]=Roads.cost(roadKind(tool));k<cost.length;k+=2,at+=36){
                label(""+cost[k+1],at,a+1,SMALL,GOLD);
                sprite(art.glow,at+5,a-6,30,30,0xa9bcd8,.45f);
                icon(art.goods[cost[k]],at+10,a-1,20);
            }
            label(t(clear?"hud.sokBilgi":tool==PLACE_RAIL?"hud.rayBilgi":"hud.patikaBilgi"),x+54,a+18,SMALL,MUTED);
            if(!button(locked?t("hud.nSunu",Roads.RAIL_CYCLE):t(clear?"hud.yolSec":"hud.ciz"),x+252,a+3,PRICE_W,30,locked?MUTED:clear?RED:MINT))continue;
            if(locked)flash(t("hud.onceNSunu",Roads.RAIL_CYCLE));
            else {open(0);placing=tool;return;}
        }
    }

    private void buildRows(int x,int y,int[] order){
        Guide.Hint marked=focusedHint==null?openingHint:focusedHint;
        for(int row=0;row<order.length;row++){
            int t=order[row],a=y+BUILD_STEP*row;
            int need=Sites.requiredCycle(t),cost=g.siteBuildCost(t),marble=t==Sites.WALL?0:cost;
            boolean locked=g.demand.level()<need;
            skin.drawInsetSlot(batch,h,x-4,a-3,360,BUILD_STEP-4);
            icon(art.sites[t],x+4,a,36);
            label(Sites.NAMES[t],x+54,a-2,BODY,TEXT);
            String info=t==Sites.FOUNDRY?t("hud.cevherYakitAlasimCuruf"):Sites.INFO[t];
            label(info,x+54,a+18,SMALL,MUTED);
            if(marked!=null && hintPanel(marked)==BUILD && marked.issue()!=Guide.Issue.STORAGE && t==marked.target())
                guideGlow(x+252,a+3,PRICE_W,30);
            if(locked?button(t("hud.nSunu",need),x+252,a+3,PRICE_W,30,MUTED):priceButton(marble,cost,x+252,a+3,MINT)){
                if(locked)flash(need==1?t("hud.onceIlkSunuyuTamamla"):t("hud.onceNSunu",need));
                else if(!g.canAffordBlueprint(marble,cost))
                    flash(t("hud.serbestMermerVeBazalt"));
                else {open(0);placing=t;return;}
            }
        }
    }

    private static final int PRICE_W=98,PRICE_ICON=20;
    /** Bedeli simgeleriyle yazan inşa düğmesi: 15 (mermer) + 15 (bazalt). Mermer 0 ise yalnızca bazalt yazılır. */
    private boolean priceButton(int marble,int basalt,int x,int y,int color){
        boolean pressed=button("",x,y,PRICE_W,30,color);
        int tone=hover(x,y,PRICE_W,30)?0xfff5dc:color;
        String first=marble>0?""+marble:"",second=(marble>0?"+ ":"")+basalt;
        int wide=width(second,SMALL)+PRICE_ICON+1+(marble>0?width(first,SMALL)+PRICE_ICON+4:0),at=x+(PRICE_W-wide)/2;
        if(marble>0){
            label(first,at,y+6,SMALL,tone);
            at+=width(first,SMALL)+1;
            icon(art.goods[RESOURCE_MARBLE],at,y+5,PRICE_ICON);
            at+=PRICE_ICON+3;
        }
        label(second,at,y+6,SMALL,tone);
        at+=width(second,SMALL)+1;
        sprite(art.glow,at-6,y-1,PRICE_ICON+12,PRICE_ICON+12,0xa9bcd8,.55f); // Koyu bazalt koyu düğmede kaybolmasın
        icon(art.goods[RESOURCE_BASALT],at,y+5,PRICE_ICON);
        return pressed;
    }

    private int buildTab;
    private static final int BUILD_STEP=45;
    private static final int[] BUILD_ORDER={Sites.HOME,Sites.SHRINE,Sites.FOUNDRY,Sites.CUTTER,Sites.DUMP,Sites.STILL,Sites.WORKSHOP,Sites.WEAVER,Sites.BARN},
            LIFE_ORDER={Sites.TAVERN,Sites.MARKET},WAR_ORDER={Sites.SMITHY,Sites.ARMORY,Sites.BARRACKS,Sites.WALL,Sites.TOWER};

    private void garden(int x,int y){
        Gardens f=g.gardens;
        if(selected<0 || selected>=f.size){open(0);return;}
        int i=selected,plots=f.w[i]*f.h[i]-f.count(i,Gardens.ROCK);
        label(t("hud.bahceBoyut",f.w[i],f.h[i],plots),x,y,BODY,GOLD);
        label(t("hud.bahceDurum",f.count(i,Gardens.GROWING),f.count(i,Gardens.RIPE),f.count(i,Gardens.EMPTY)),x,y+26,SMALL,MINT);
        skin.drawDivider(batch,h,x,y+50,352);
        for(int k=0;k<Gardens.CROPS.length;k++){
            byte crop=Gardens.CROPS[k];
            boolean on=f.crop[i]==crop;
            int a=y+60+k*38;
            skin.drawInsetSlot(batch,h,x-4,a-2,360,35);
            icon(art.goods[crop],x+2,a+2,26);
            label(getResourceDisplayName(crop),x+38,a-2,SMALL,on?GOLD:TEXT);
            label(t("hud.bahceVerim",Gardens.yieldOf(crop,g),Gardens.growTicks(crop)/20,Gardens.CROP_INFO[k]),x+38,a+14,SMALL,MUTED);
            if(button(on?t("hud.ekiliyor"):t("hud.ek"),x+270,a+1,80,28,on?GOLD:MINT,on))f.setCrop(i,crop);
        }
        label(t("hud.bahcivan"),x,y+184,BODY,BLUE);
        if(button("–",x+226,y+180,32,28,TEXT))g.people.unassignFarmer(i);
        skin.drawCounterWell(batch,h,x+260,y+180,58,28);
        center(""+g.people.getFarmerCount(i),x+289,y+184,BODY,TEXT);
        if(button("+",x+320,y+180,32,28,TEXT) && !g.people.assignFarmer(g,i))flash(t("hud.bostaYuggYok"));
        label(t("hud.bahceBoyutla"),x,y+220,SMALL,MUTED);
        if(button(t("hud.bahceyiKaldir"),x,y+248,352,32,RED) && f.remove(g,i)){
            audio.playUi(SoundSystem.SFX_STONE);
            open(0);
        }
    }

    private static String fmtRate(int val,boolean signed){
        if(val==0)return t("hud.0Dk");
        if(val>0)return t("hud.dk", (signed?"+":""), val);
        return t("hud.dk2", val);
    }

    private void storage(int x,int y){
        StorageManager s=g.store;
        if(s.getStorageCount()<=0)return;
        selected=Math.clamp(selected,0,s.getStorageCount()-1);
        int innerW=376;
        int bnCount=g.collectBottlenecks(bottleneckMsgs,bottleneckTones);
        String ecoTabLabel=bnCount>0?(t("hud.ekonomi", bnCount)):t("hud.ekonomiKisa");
        int ecoTabColor=bnCount>0?(bottleneckTones[0]==Game.EVENT_TONE_RED?RED:GOLD):MINT;
        if(button(t("hud.stok"),x,y,80,28,stockTab==0?GOLD:TEXT,stockTab==0))stockTab=0;
        if(button(t("hud.filtre"),x+86,y,80,28,stockTab==2?GOLD:TEXT,stockTab==2))stockTab=2;
        if(button(t("hud.zincir"),x+172,y,80,28,stockTab==3?GOLD:TEXT,stockTab==3))stockTab=3;
        if(button(ecoTabLabel,x+258,y,118,28,stockTab==1?ecoTabColor:(bnCount>0?ecoTabColor:TEXT),stockTab==1))stockTab=1;
        int ty0=y+36;
        if(stockTab==3){chain(x,ty0+4);return;}

        if(stockTab==1){
            label(t("hud.dakikalikAkisSon60"),x,ty0,SMALL,GOLD);
            skin.drawDivider(batch,h,x,ty0+20,innerW);
            label(t("hud.kaynak"),x+4,ty0+26,SMALL,MUTED);
            label(t("hud.stok"),x+140,ty0+26,SMALL,MUTED);
            label(t("hud.uretim"),x+194,ty0+26,SMALL,MUTED);
            label(t("hud.tuketim"),x+254,ty0+26,SMALL,MUTED);
            label(t("hud.net"),x+324,ty0+26,SMALL,MUTED);

            int ecoCount=0;
            for(byte k=1;k<MAX_ITEM_TYPES;k++){
                int st=s.getTotalStoredAcrossAll(k);
                int pr=s.getProducedPerMinute(k);
                int cs=s.getConsumedPerMinute(k);
                int rm=g.demand.remaining(k);
                if(rm>0 || pr>0 || cs>0 || st>0)ecoOrder[ecoCount++]=k;
            }
            for(int i=0;i<ecoCount-1;i++){
                for(int j=i+1;j<ecoCount;j++){
                    byte a=ecoOrder[i],b=ecoOrder[j];
                    int sa=(g.demand.remaining(a)>0?10000:0)+((s.getProducedPerMinute(a)+s.getConsumedPerMinute(a))*10)+Math.min(9,s.getTotalStoredAcrossAll(a));
                    int sb=(g.demand.remaining(b)>0?10000:0)+((s.getProducedPerMinute(b)+s.getConsumedPerMinute(b))*10)+Math.min(9,s.getTotalStoredAcrossAll(b));
                    if(sb>sa){ecoOrder[i]=b;ecoOrder[j]=a;}
                }
            }
            int shown=Math.min(ecoCount,7);
            for(int i=0;i<shown;i++){
                byte k=ecoOrder[i];
                int ry=ty0+48+i*27;
                skin.drawInsetSlot(batch,h,x-2,ry-2,innerW+4,24);
                if(art.goods[k]!=null)icon(art.goods[k],x+2,ry,20);
                label(truncateToWidth(getResourceDisplayName(k),SMALL,108),x+25,ry+1,SMALL,g.demand.remaining(k)>0?GOLD:TEXT);
                label(""+s.getTotalStoredAcrossAll(k),x+140,ry+1,SMALL,TEXT);
                int prod=s.getProducedPerMinute(k);
                int cons=s.getConsumedPerMinute(k);
                int net=prod-cons;
                label(prod>0?(t("hud.dk3", prod)):t("hud.0Dk"),x+194,ry+1,SMALL,prod>0?MINT:MUTED);
                label(cons>0?(t("hud.dk4", cons)):t("hud.0Dk"),x+254,ry+1,SMALL,cons>0?RED:MUTED);
                label(fmtRate(net,true),x+324,ry+1,SMALL,net>0?MINT:(net<0?RED:MUTED));
            }
            if(shown==0)label(t("hud.henuzAktifKaynakAkisi"),x,ty0+56,SMALL,MUTED);

            int bnY=ty0+246;
            label(t("hud.darbogazlar", bnCount),x,bnY,SMALL,bnCount>0?RED:MINT);
            skin.drawDivider(batch,h,x,bnY+20,innerW);
            if(bnCount==0){
                skin.drawInsetSlot(batch,h,x-2,bnY+28,innerW+4,32);
                box(x+8,bnY+41,6,6,MINT);
                label(t("hud.aktifDarbogazYokKoloni"),x+22,bnY+34,SMALL,MINT);
            }else{
                int bnShown=Math.min(bnCount,5);
                for(int i=0;i<bnShown;i++){
                    int ry=bnY+28+i*27;
                    int col=toneColor(bottleneckTones[i]);
                    skin.drawInsetSlot(batch,h,x-2,ry-2,innerW+4,24);
                    box(x+8,ry+7,6,6,col);
                    label(truncateToWidth(bottleneckMsgs[i],SMALL,innerW-26),x+20,ry+1,SMALL,col);
                }
            }
            return;
        }

        int slot=selected;
        byte lvl=s.getStorageLevel(slot);
        boolean isBuilt=s.isStorageBuilt(slot);
        label(t("hud.depo2", (slot+1), s.getStorageCount(), (isBuilt?(t("hud.s2", lvl, s.getTotalStoredInSlot(slot), s.getCapacity(slot))):(t("hud.santiye", s.buildProgressPercent(slot))))),x,ty0,SMALL,GOLD);
        if(s.getStorageCount()>1){
            if(button("<",x+286,ty0-4,26,26,TEXT))selected=(slot+s.getStorageCount()-1)%s.getStorageCount();
            if(button(">",x+315,ty0-4,26,26,TEXT))selected=(slot+1)%s.getStorageCount();
            if(button(t("hud.git"),x+344,ty0-4,32,26,GOLD))focus(s.getStorageWorldX(selected),s.getStorageWorldY(selected));
        }
        if(stockTab==2){storageFilter(x,ty0+32,selected);return;}
        bar(x,ty0+25,innerW,isBuilt?s.getTotalStoredInSlot(slot):s.buildProgressPercent(slot),isBuilt?s.getCapacity(slot):100,isBuilt?MINT:GOLD);
        int rowY=ty0+40;
        if(!isBuilt){
            label(t("hud.yuggLarMalzemeTasiyor"),x,rowY+5,SMALL,GOLD);
        }else if(lvl<3){
            int upCost=s.getEffectiveUpgradeCost(lvl);
            if(button(t("hud.sYukselt", (lvl+1), upCost, upCost)+beams(StorageManager.getUpgradeBeamCost(lvl)),x,rowY,236,29,MINT)){
                if(!s.upgradeStorage(slot))flash(t("hud.yukseltmeIcinMermerVe", upCost, upCost)+beams(StorageManager.getUpgradeBeamCost(lvl)));
                else {
                    audio.playUi(SoundSystem.SFX_BUILD);
                    float sxPos=s.getStorageWorldX(slot)+.5f,syPos=s.getStorageWorldY(slot)+.5f;
                    g.events().push(WorldEvents.EVT_SPEND,sxPos,syPos,RESOURCE_MARBLE,upCost,0);
                    g.events().push(WorldEvents.EVT_SPEND,sxPos,syPos,RESOURCE_BASALT,upCost,0);
                }
            }
        }else{
            label(t("hud.maksimumSeviyeS3"),x,rowY+5,SMALL,GOLD);
        }
        if((!isBuilt || s.getBuiltStorageCount()>1) && button(isBuilt?t("hud.yik50"):t("hud.iptalEt"),x+246,rowY,130,29,RED)){
            if(!noRoom(s.demolishSpaceNeeded(slot),s.demolishSpaceAvailable(slot)) && s.demolishStorage(g,slot)){
                audio.playUi(SoundSystem.SFX_STONE);
                selected=Math.clamp(slot,0,s.getStorageCount()-1);
                flash(isBuilt?t("hud.depoYikildiStoklarAktarildi"):t("hud.depoSantiyesiIptalEdildi"));
                return;
            }
        }
        label(t("hud.koloniToplami", s.getTotalStoredAcrossAll(), s.getTotalCapacityAcrossAll()),x,ty0+76,SMALL,MUTED);
        if(isBuilt && button(t(s.allowsCaravan(slot)?"hud.kervanAcik":"hud.kervanKapali"),x+256,ty0+71,120,23,s.allowsCaravan(slot)?MINT:MUTED))s.toggleCaravan(slot);
        int sumY=ty0+96;
        skin.drawInsetSlot(batch,h,x-2,sumY,innerW+4,24);
        if(bnCount>0){
            int bCol=toneColor(bottleneckTones[0]);
            box(x+6,sumY+9,6,6,bCol);
            label(truncateToWidth(bottleneckMsgs[0],SMALL,innerW-22),x+18,sumY+2,SMALL,bCol);
        }else{
            box(x+6,sumY+9,6,6,MINT);
            label(t("hud.darbogazYokAkisDengeli"),x+18,sumY+2,SMALL,MINT);
        }
        if(hit(x-2,sumY,innerW+4,24)){stockTab=1;return;}
        int kinds=0;
        for(byte i=1;i<=LAST_ITEM;i++)if(s.getTotalStoredAcrossAll(i)>0)kinds++;
        int pages=Math.max(1,(kinds+STOCK_PAGE-1)/STOCK_PAGE);
        stockPage=Math.min(stockPage,pages-1);
        int j=0,skip=stockPage*STOCK_PAGE;
        for(byte i=1;i<=LAST_ITEM && j<STOCK_PAGE;i++){
            int n=s.getStoredAmount(slot,i);
            int all=s.getTotalStoredAcrossAll(i);
            if(all<=0 || skip-->0)continue;
            int a=x+(j%2)*191,b=ty0+128+(j/2)*40;
            skin.drawInsetSlot(batch,h,a-2,b-2,185,35);
            if(art.goods[i]!=null) icon(art.goods[i],a+2,b+4,24);
            label(truncateToWidth(getResourceDisplayName(i),SMALL,94),a+30,b-1,SMALL,TEXT);
            String amount=s.getStorageCount()>1?(n+"/"+all):(""+n);
            label(amount,a+178-width(amount,SMALL),b-1,SMALL,n>0?GOLD:MUTED);
            int net=s.getNetPerMinute(i);
            String rate=fmtRate(net,true);
            label(rate,a+178-width(rate,SMALL),b+15,SMALL,net>0?MINT:(net<0?RED:MUTED));
            if(n>0 && hit(a,b,183,33)){
                int taken=s.withdraw(slot,i,10);
                if(taken>0)g.events().push(WorldEvents.EVT_SPEND,s.getStorageWorldX(slot)+.5f,s.getStorageWorldY(slot)+.5f,i,taken,0);
                flash(t("hud.stokAzaltildi"));
            }
            j++;
        }
        if(pages>1){
            if(button("<",x+innerW-94,ty0+376,26,26,TEXT))stockPage=(stockPage+pages-1)%pages;
            center((stockPage+1)+" / "+pages,x+innerW-47,ty0+380,SMALL,GOLD);
            if(button(">",x+innerW-26,ty0+376,26,26,TEXT))stockPage=(stockPage+1)%pages;
        }
        label(truncateToWidth(t("hud.uruneTiklayarakSeciliDepodan"),SMALL,pages>1?innerW-104:innerW),x,ty0+382,SMALL,MUTED);
    }
    private static final int STOCK_PAGE=12;
    private static final String[] PRESETS=Lang.list("hud.filtreHepsi","hud.filtreCevher","hud.filtreYiyecek","hud.filtreMamul");

    /** Bir ürünün neyden yapıldığı ve zincirin nerede tıkandığı. */
    private void chain(int x,int y){
        for(int i=0;i<Sites.CRAFTED.length;i++){
            byte k=Sites.CRAFTED[i];
            int a=x+(i%11)*34,b=y+(i/11)*36;
            boolean on=k==chainItem;
            skin.drawInsetSlot(batch,h,a,b,32,33);
            if(on)box(a+3,b+29,26,2,GOLD);
            icon(art.goods[k],a+4,b+3,24);
            if(hit(a,b,32,33))chainItem=k;
        }
        label(getResourceDisplayName(chainItem),x,y+86,BODY,GOLD);
        chainRow=0;
        chainLine(chainItem,0,0,x,y+114);
        String hint=t("hud.zincirAciklama");
        label(hint,x+376-width(hint,SMALL),y+90,SMALL,MUTED);
    }

    private void chainLine(byte item,int need,int depth,int x,int y){
        int rowY=y+chainRow++*29,a=x+depth*20;
        int maker=Sites.producerOf(item);
        byte state=maker<0?Sites.RUNNING:g.sites.chainState(g,item);
        boolean stocked=g.store.getTotalStoredAcrossAll(item)>0;
        String note;
        int color;
        if(maker<0){
            boolean flowing=g.isProduced(item);
            note=flowing?t("hud.zincirGeliyor"):stocked?t("hud.zincirStoktan"):t("hud.zincirKaynakYok");
            color=flowing?MINT:stocked?GOLD:RED;
        }else{
            note=state==Sites.NO_BUILDING?t("hud.zincirYapi",Sites.NAMES[maker]):Sites.STATE_NAMES[state];
            color=state==Sites.RUNNING?MINT:state==Sites.TARGET_MET?BLUE:stocked?GOLD:RED;
        }
        skin.drawInsetSlot(batch,h,a,rowY-3,376-depth*20,26);
        icon(art.goods[item],a+3,rowY-1,22);
        String name=(need>0?need+"× ":"")+getResourceDisplayName(item)+" ("+g.store.getTotalStoredAcrossAll(item)+")";
        label(truncateToWidth(name,SMALL,176-depth*8),a+30,rowY,SMALL,TEXT);
        String right=truncateToWidth(note,SMALL,146-depth*4);
        label(right,x+370-width(right,SMALL),rowY,SMALL,color);
        if(maker<0)return;
        byte ia=Sites.inputA(maker,item),ib=Sites.inputB(maker,item);
        if(ia!=RESOURCE_NONE)chainLine(ia,Sites.inputACount(maker,item),depth+1,x,y);
        if(ib!=RESOURCE_NONE)chainLine(ib,Sites.inputBCount(maker,item),depth+1,x,y);
    }

    /** Seçili deponun hangi ürünleri kabul edeceği. */
    private void storageFilter(int x,int y,int slot){
        StorageManager s=g.store;
        for(int p=0;p<StorageManager.PRESET_COUNT;p++){
            boolean on=s.matchesPreset(slot,p);
            if(button(PRESETS[p],x+p*95,y,91,28,on?GOLD:TEXT,on)){
                int kept=s.applyPreset(slot,p);
                if(kept>0)flash(t("hud.filtreAcikKaldi",kept));
            }
        }
        int j=0;
        for(byte k=1;k<=LAST_ITEM;k++){
            if(!StorageManager.isStorable(k))continue;
            int a=x+(j%2)*191,b=y+36+(j/2)*FILTER_STEP;
            j++;
            boolean open=s.accepts(slot,k);
            skin.drawInsetSlot(batch,h,a-2,b-1,185,FILTER_STEP-1);
            box(a+4,b+5,11,11,open?MINT:MUTED);
            if(!open)box(a+6,b+7,7,7,0x14181f);
            if(art.goods[k]!=null)icon(art.goods[k],a+22,b,18);
            int n=s.getStoredAmount(slot,k);
            String amount=n>0?""+n:"";
            label(truncateToWidth(getResourceDisplayName(k),SMALL,96),a+46,b,SMALL,open?TEXT:MUTED);
            label(amount,a+178-width(amount,SMALL),b,SMALL,open?GOLD:RED);
            if(hit(a-2,b-1,185,FILTER_STEP-1) && !s.setAccepts(slot,k,!open))flash(t("hud.filtreSonDepo",getResourceDisplayName(k)));
        }
        label(t("hud.filtreAciklama"),x,y+36+((j+1)/2)*FILTER_STEP+3,SMALL,MUTED);
    }
    private static final int FILTER_STEP=19;

    /** Geliştirici modu kapanınca paneli de kapanır, hız normale döner. */
    void setDeveloper(boolean on){
        settings.developer=on;
        if(on)return;
        if(panel==DEV)open(0);
        if(engine.getClock().getSpeedMultiplier()>5)engine.getClock().setSpeedMultiplier(1);
    }
    private static final int DEV_SPEED=15;
    private static final int[] DEV_SKIPS={30,120,300};
    /** Deneme kısayolları: zaman, malzeme, sunu ve savaş. */
    private void developer(int x,int y){
        var clock=engine.getClock();
        label(t("dev.zaman"),x,y,SMALL,GOLD);
        boolean fast=clock.getSpeedMultiplier()==DEV_SPEED && !clock.isPaused();
        if(button(DEV_SPEED+"×",x,y+20,82,30,fast?GOLD:TEXT,fast)){clock.setSpeedMultiplier(fast?1:DEV_SPEED);clock.setPaused(false);}
        for(int i=0;i<3;i++)if(button(t("dev.atla",formatTime(DEV_SKIPS[i])),x+90+i*90,y+20,82,30,TEXT)){
            int done=Cheats.skip(g,DEV_SKIPS[i]*20);
            g.events().clear(); // Atlanan sürenin sesleri ve parıltıları bir anda patlamasın
            flash(t("dev.atlandi",formatTime(done/20)));
        }
        label(t("dev.koloni"),x,y+62,SMALL,GOLD);
        if(button(t("dev.depo"),x,y+82,172,30,TEXT))Cheats.stock(g,100);
        if(button(t("dev.insaat"),x+180,y+82,172,30,TEXT))Cheats.finishBuildings(g);
        if(button(t("dev.yugg"),x,y+118,172,30,TEXT))Cheats.addYuggs(g,5);
        if(button(t("dev.iyilestir"),x+180,y+118,172,30,TEXT))Cheats.heal(g);
        label(t("dev.sunu"),x,y+160,SMALL,GOLD);
        if(button(t("dev.sunuTamam"),x,y+180,172,30,MINT))Cheats.finishOffering(g);
        if(button(t("dev.sureBitir"),x+180,y+180,172,30,RED))Cheats.endPatience(g);
        label(t("dev.savas"),x,y+222,SMALL,GOLD);
        for(byte k=Army.GUARD;k<=Army.THROWER;k++)if(button("+5 "+Army.NAMES[k],x+(k-1)*180,y+242,172,30,TEXT))Cheats.addSoldiers(g,k,5);
        for(byte k=0;k<3;k++)if(button(Siege.NAMES[k],x+k*120,y+278,112,30,RED))Cheats.summon(g,k);
        if(button(t("dev.canavarYen"),x,y+314,352,30,MINT))Cheats.slay(g);
    }

    private static String beams(int n){return n==0?"":t("hud.kiris",n);}

    /** Üretim hedefi ve yapının önceliği. */
    private void siteRules(int x,int y,int i){
        Sites s=g.sites;
        int target=s.getTarget(i),pri=s.getPriority(i);
        label(t("hud.hedef"),x,y+6,SMALL,MUTED);
        if(button("-",x+52,y,28,30,TEXT))s.setTarget(i,target-10);
        center(target==0?t("hud.hedefYok"):""+target,x+108,y+6,SMALL,target==0?MUTED:GOLD);
        if(button("+",x+136,y,28,30,TEXT))s.setTarget(i,target+10);
        if(button(t("hud.oncelik",PRIORITIES[pri+1]),x+179,y,173,30,pri>0?GOLD:pri<0?MUTED:TEXT))s.cyclePriority(i);
    }
    private static final String[] PRIORITIES=Lang.list("hud.oncelikSon","hud.oncelikOlagan","hud.oncelikYuksek");

    private void site(int x,int y){
        Sites s=g.sites;
        if(selected<0 || selected>=s.size){open(0);return;}
        int t=s.type[selected];
        skin.drawPortraitFrame(batch,h,x+4,y+4,56,t==Sites.BARN?art.barn[Math.clamp(s.level[selected],1,3)]:art.sites[t]);
        byte prod=s.product[selected];
        label(t==Sites.FOUNDRY || t==Sites.SHRINE || t==Sites.HOME || t==Sites.BARN?(t("hud.s3", Sites.NAMES[t], s.level[selected])):Sites.NAMES[t],x+74,y+4,BODY,GOLD);
        String[] recipe=wrapLines(Sites.recipeSummary(g,t,prod),278);
        for(int line=0;line<recipe.length;line++)label(recipe[line],x+74,y+28+17*line,SMALL,MUTED);
        skin.drawDivider(batch,h,x,y+68,352);
        if(!s.built[selected]){
            int pct=s.buildProgressPercent(g,selected);
            label(t("hud.santiyeInsaEdiliyor", pct),x,y+78,BODY,GOLD);
            bar(x,y+110,352,pct,100,GOLD);
            label(t("hud.kalanMalzemeMermerBazalt", s.marbleNeed[selected], s.basaltNeed[selected]),x,y+132,SMALL,MUTED);
            if(button(t("hud.santiyeyiIptalEt"),x,y+208,352,34,RED)){
                if(!noRoom(s.demolishSpaceNeeded(g,selected)) && s.demolish(g,selected)){
                    audio.playUi(SoundSystem.SFX_STONE);
                    flash(t("hud.santiyesiIptalEdildi", Sites.NAMES[t]));
                    open(0);
                }
            }
            return;
        }
        if(t==Sites.BARN){barn(x,y);return;}
        int demolishY=y+208;
        if(Sites.works(t)){
            if(highlighting(Guide.Issue.RESUME))guideGlow(x+243,y+76,109,32);
            if(button(s.paused[selected]?t("hud.baslat"):t("hud.durdur"),x+243,y+76,109,32,GOLD,s.paused[selected]))s.paused[selected]=!s.paused[selected];
            label(t("hud.uretimIscisi2", g.people.getJobCount(JOB_CRAFTER)),x,y+80,BODY,BLUE);
            if(button(t("hud.isciAta"),x,y+119,100,32,MINT) && !g.people.assignIdleWorkerToJob(JOB_CRAFTER))flash(t("hud.bostaYuggYok"));
            if(t==Sites.FOUNDRY){
                byte lvl=s.level[selected];
                int slagMax=Sites.slagLimit(g);
                label(t("hud.curuf", s.slag[selected], slagMax),x+117,y+124,BODY,RED);
                if(s.slag[selected]>=slagMax)label(t("hud.uretimDurduAtikSahasi"),x,y+158,SMALL,RED);
                else if(s.noFuel[selected]){
                    if(highlighting(Guide.Issue.FUEL))guideGlow(x,y+153,352,24);
                    label(t("hud.yakitYokKomurVeya"),x,y+158,SMALL,RED);
                }
                else label(t("hud.tamponABYakit", s.inA[selected], s.inB[selected], s.fuelBuf[selected], s.outBuf[selected]),x,y+158,SMALL,GOLD);
                for(int r=0;r<Sites.FOUNDRY_RECIPES.length;r++){
                    byte rec=Sites.FOUNDRY_RECIPES[r];
                    int req=Sites.requiredLevel(t,rec);
                    boolean locked=lvl<req;
                    String text=getResourceDisplayName(rec)+(locked?(t("hud.s4", req)):"");
                    int bx=x+(r%2)*179,by=y+184+(r/2)*36;
                    if(highlighting(Guide.Issue.RECIPE) && focusedHint.target()==rec)guideGlow(bx,by,173,30);
                    if(button(text,bx,by,173,30,rec==prod?GOLD:(locked?RED:MUTED),rec==prod)){
                        if(locked)flash(t("hud.buReceteIcinDokumhane", req));
                        else if(rec!=prod && !noRoom(s.productSpaceNeeded(selected)) && !s.setProduct(g,selected,rec))flash(t("hud.receteDegistirilemedi"));
                    }
                }
                if(lvl<Sites.FOUNDRY_MAX_LEVEL){
                    int mc=Sites.upgradeMarbleCost(lvl),bc=Sites.upgradeBasaltCost(lvl);
                    if(button(t("hud.dokumhaneyiSYapMermer", (lvl+1), mc, bc),x,y+268,352,32,GOLD)){
                        if(!s.upgrade(g,selected))flash(t("hud.yeterliMermerVeBazalt"));
                        else audio.playUi(SoundSystem.SFX_BUILD);
                    }
                }else{
                    label(t("hud.maksimumSeviyeS", Sites.FOUNDRY_MAX_LEVEL),x,y+272,SMALL,MINT);
                }
                demolishY=y+312;
            }else{
                if(t==Sites.WORKSHOP || Sites.isMilitary(t))label(t("hud.tamponAB", s.inA[selected], s.inB[selected], s.outBuf[selected]),x+117,y+124,SMALL,GOLD);
                else label(t("hud.tamponGirdiCikti", s.inA[selected], s.outBuf[selected]),x+117,y+124,SMALL,GOLD);
                if(t==Sites.WORKSHOP)for(int r=0;r<Sites.WORKSHOP_RECIPES.length;r++){
                    byte rec=Sites.WORKSHOP_RECIPES[r];
                    if(button(getResourceDisplayName(rec),x+(r%2)*179,y+165+(r/2)*36,173,30,rec==prod?GOLD:MUTED,rec==prod)
                            && rec!=prod && !noRoom(s.productSpaceNeeded(selected)))s.setProduct(g,selected,rec);
                }
                if(t==Sites.WEAVER){
                    for(int r=0;r<Sites.WEAVER_RECIPES.length;r++){
                        byte rec=Sites.WEAVER_RECIPES[r];
                        if(button(getResourceDisplayName(rec),x+r*179,y+165,173,30,rec==prod?GOLD:MUTED,rec==prod)
                                && rec!=prod && !noRoom(s.productSpaceNeeded(selected)))s.setProduct(g,selected,rec);
                    }
                    label(t("hud.posaBirikti",s.pulpAt(selected)),x,y+202,SMALL,MUTED);
                }
                if(Sites.isMilitary(t)){
                    byte[] recipes=t==Sites.SMITHY?Sites.SMITHY_RECIPES:Sites.ARMORY_RECIPES;
                    for(int r=0;r<recipes.length;r++)if(button(getResourceDisplayName(recipes[r]),x+r*179,y+165,173,30,recipes[r]==prod?GOLD:MUTED,recipes[r]==prod)
                            && recipes[r]!=prod && !noRoom(s.productSpaceNeeded(selected)))s.setProduct(g,selected,recipes[r]);
                }
                if(t==Sites.STILL){
                    int j=0;
                    for(byte k:Sites.POTIONS){
                        int bx=x+119*j++;
                        if(highlighting(Guide.Issue.RECIPE) && focusedHint.target()==k)guideGlow(bx,y+165,113,32);
                        if(button(getResourceDisplayName(k),bx,y+165,113,32,k==prod?GOLD:MUTED,k==prod)
                                && k!=prod && !noRoom(s.productSpaceNeeded(selected)))s.setProduct(g,selected,k);
                    }
                }
                demolishY=y+(t==Sites.WORKSHOP?314:t==Sites.WEAVER?228:204);
            }
            siteRules(x,demolishY,selected);
            demolishY+=42;
        }else if(t==Sites.BARRACKS){
            barracks(x,y);
            demolishY=y+262;
        }else if(t==Sites.WALL || t==Sites.TOWER){
            int full=Siege.buildingHp(g,s.x[selected],s.y[selected]);
            label(t("hud.dayaniklilik",full-g.siege.damageAt(g,s.x[selected],s.y[selected]),full),x,y+85,BODY,MINT);
            if(t==Sites.TOWER){
                int left=s.inA[selected],stock=g.store.getTotalStoredAcrossAll(ITEM_CIDA);
                label(t("hud.kuleCida",left,stock),x,y+112,SMALL,left+stock==0?RED:TEXT);
            }
        }else if(t==Sites.TAVERN)tavern(x,y);
        else if(t==Sites.MARKET){
            market(x,y);
            demolishY=y+234;
        }else if(t==Sites.DUMP)label(t("hud.toplamCuruf", s.waste),x,y+85,BODY,GOLD);
        else label(t==Sites.HOME?t("hud.yatak", g.beds()):t("hud.itaat2", g.obedience),x,y+85,BODY,MINT);
        if(t==Sites.SHRINE){
            byte lvl=s.level[selected];
            if(lvl<Sites.FOUNDRY_MAX_LEVEL){
                int stones=Sites.upgradeStoneCost(lvl);
                if(button(t("hud.tapinakYukselt",lvl+1,stones),x,y+124,352,32,GOLD)){
                    if(s.upgrade(g,selected))audio.playUi(SoundSystem.SFX_BUILD);
                    else flash(t("hud.anitTasiGerekli",stones));
                }
            }else label(t("hud.maksimumSeviyeS", Sites.FOUNDRY_MAX_LEVEL),x,y+130,SMALL,MINT);
        }
        if(t==Sites.HOME){
            upgradeButton(x,y+124);
            int birth=Growth.birthRate(g),migration=Growth.migrationRate(g);
            label(t("hud.dogumHizi",perMinute(birth),Growth.yuggsPerBirth(g),Growth.variety(g)),x,y+164,SMALL,birth>0?MINT:MUTED);
            label(t("hud.gocHizi",perMinute(migration),Growth.MIGRATION_OBEDIENCE),x,y+184,SMALL,migration>0?MINT:MUTED);
        }
        demolishButton(x,demolishY);
    }

    private static String perMinute(int percent){return percent%100==0?""+percent/100:percent/100+(Lang.code().equals("tr")?",":".")+percent%100/10;}

    /** Kumaş ve kitin isteyen yükseltmeler: bedeli yapının kendisi söyler. */
    private void upgradeButton(int x,int y){
        Sites s=g.sites;
        int[] cost=Sites.upgradeItems(s.type[selected],s.level[selected]);
        if(cost.length==0){label(t("hud.maksimumSeviyeS", Sites.FOUNDRY_MAX_LEVEL),x,y+6,SMALL,MINT);return;}
        StringBuilder need=new StringBuilder();
        boolean enough=true;
        for(int k=0;k<cost.length;k+=2){
            if(k>0)need.append(", ");
            need.append(cost[k+1]).append(' ').append(getResourceDisplayName((byte)cost[k]));
            enough&=g.store.hasEnoughAcrossAll((byte)cost[k],cost[k+1]);
        }
        if(button(t("hud.yukseltBedel",s.level[selected]+1,need),x,y,352,32,enough?GOLD:MUTED)){
            if(s.upgrade(g,selected))audio.playUi(SoundSystem.SFX_BUILD);
            else flash(t("hud.gerekli",need));
        }
    }

    /** Neşeli Yugglar ve bütün koloniye birden verilen şölen. */
    private void tavern(int x,int y){
        label(t("hud.neseli",g.people.joyfulCount(),g.people.getYuggCount()),x,y+78,BODY,MINT);
        int liquor=Tavern.liquor(g),rest=Tavern.restTicks(g);
        label(t("hud.senlikLikor",liquor),x,y+104,SMALL,liquor>0?TEXT:RED);
        boolean ready=rest==0 && Tavern.canAfford(g);
        if(button(rest>0?t("hud.solenBekle",formatTime(rest/20)):t("hud.solenVer",Tavern.FESTIVAL_FOOD,Tavern.FESTIVAL_LIQUOR),x,y+130,352,34,ready?GOLD:MUTED)){
            if(Tavern.festival(g)){
                audio.playUi(SoundSystem.SFX_OFFERING);
                flash(t("hud.solenVerildi"));
            }else flash(t(rest>0?"hud.solenBeklemeli":g.underAttack()?"hud.solenSaldiri":"hud.solenMalzeme"));
        }
        label(t("hud.solenBilgi"),x,y+174,SMALL,MUTED);
    }

    private void market(int x,int y){
        Trade d=g.trade;
        String time=formatTime(d.ticksLeft()/20);
        label(t(d.isHere()?"hud.tuccarGider":"hud.tuccarGelir",time),x,y+76,SMALL,d.isHere()?MINT:MUTED);
        for(int k=0;k<Trade.OFFERS;k++){
            int a=y+100+k*42;
            skin.drawInsetSlot(batch,h,x-4,a-2,360,39);
            if(!d.isOpen(k)){label(t(d.isHere()?"hud.takasYapildi":"hud.takasYok"),x+8,a+9,SMALL,MUTED);continue;}
            byte give=d.giveItem(k),get=d.getItem(k);
            boolean enough=d.canAfford(g,k);
            icon(art.goods[give],x+2,a+6,24);
            label(d.giveAmount(k)+" "+truncateToWidth(getResourceDisplayName(give),SMALL,82),x+30,a+1,SMALL,enough?TEXT:RED);
            label(t("hud.takasElde",g.store.getTotalStoredAcrossAll(give)),x+30,a+17,SMALL,MUTED);
            label("→",x+141,a+8,BODY,GOLD);
            icon(art.goods[get],x+160,a+6,24);
            label(d.getAmount(k)+" "+truncateToWidth(getResourceDisplayName(get),SMALL,70),x+188,a+1,SMALL,MINT);
            label(t("hud.takasElde",g.store.getTotalStoredAcrossAll(get)),x+188,a+17,SMALL,MUTED);
            if(button(t("hud.takasEt"),x+286,a+4,64,28,enough?GOLD:MUTED)){
                if(!enough)flash(t("hud.yolMalzemesiYok"));
                else if(!d.accept(g,k))flash(t("hud.depolardaYerYok"));
                else audio.playUi(SoundSystem.SFX_BUILD);
            }
        }
    }

    private void barracks(int x,int y){
        Army a=g.army;
        label(t("hud.orduDurumu",a.count(g,Army.GUARD),a.count(g,Army.THROWER),a.trainees(g,0)),x,y+78,SMALL,BLUE);
        for(byte k=Army.GUARD;k<=Army.THROWER;k++){
            int b=y+102+(k-1)*60,weapon=g.store.getTotalStoredAcrossAll(Army.WEAPON[k]),armor=g.store.getTotalStoredAcrossAll(Army.ARMOR[k]);
            skin.drawInsetSlot(batch,h,x-4,b-3,360,54);
            icon(art.soldiers[k-1][1][1],x-14,b-21,70);
            label(Army.NAMES[k],x+50,b,BODY,TEXT);
            icon(art.goods[Army.WEAPON[k]],x+50,b+24,22);
            label(""+weapon,x+75,b+26,SMALL,weapon>0?MINT:RED);
            icon(art.goods[Army.ARMOR[k]],x+106,b+24,22);
            label(""+armor,x+131,b+26,SMALL,armor>0?MINT:RED);
            label(t("hud.saniye",Army.TRAINING_TICKS[k]/20),x+164,b+26,SMALL,MUTED);
            if(button("–",x+222,b+10,32,28,TEXT))a.enqueue(g,k,-1);
            skin.drawCounterWell(batch,h,x+256,b+10,58,28);
            center(""+a.queued(k),x+285,b+14,BODY,TEXT);
            if(button("+",x+316,b+10,32,28,TEXT)){
                if(!a.enqueue(g,k,1) && a.queued(k)<Army.QUEUE_MAX)flash(t("hud.donanimGerekli",getResourceDisplayName(Army.WEAPON[k]),getResourceDisplayName(Army.ARMOR[k])));
                else if(g.people.getJobCount(JOB_IDLE)==0)flash(t("hud.bostaYuggYok"));
            }
        }
        if(button(t("hud.orduyuSec",keyHint(Settings.ARMY)),x,y+224,352,30,MINT)){g.army.clearSelection();selectArmy();}
    }

    private void barn(int x,int y){
        Sites s=g.sites;
        Fauna f=g.fauna;
        int b=selected,herd=f.herd(b),cap=Sites.herdCapacity(s.level[b]),feedCap=Sites.feedCapacity(s.level[b]),young=0;
        for(int m=0;m<f.mounts;m++)if(f.barnOf(m)==b && !f.isAdult(m))young++;
        label(t("hud.suru",herd,cap,herd-young,young),x,y+78,BODY,TEXT);
        label(t("hud.yem",s.getFeed(b),feedCap),x,y+106,SMALL,s.getFeed(b)>0?MINT:RED);
        bar(x+110,y+112,242,s.getFeed(b),feedCap,s.getFeed(b)*4>feedCap?MINT:RED);
        label(t("hud.yemBilgi"),x,y+126,SMALL,MUTED);
        for(byte k=0;k<2;k++){
            boolean on=s.barnSpecies(b)==k;
            if(button(Fauna.speciesName(k),x+k*179,y+150,173,30,on?GOLD:MUTED,on) && !on && !s.setBarnSpecies(g,b,k))flash(t("hud.ahirDolu"));
        }
        if(s.barnSpecies(b)==Fauna.SPECIES_BEETLE){
            int at=s.getTarget(b);
            label(t(s.isCulling(b)?"hud.kesiliyor":"hud.kesimEsigi"),x,y+194,SMALL,s.isCulling(b)?RED:TEXT);
            if(button("–",x+226,y+188,32,28,TEXT))s.setCullAt(b,at==0?0:at-1);
            skin.drawCounterWell(batch,h,x+260,y+188,58,28);
            center(at==0?t("hud.hedefYok"):""+at,x+289,y+193,SMALL,at==0?MUTED:GOLD);
            if(button("+",x+320,y+188,32,28,TEXT))s.setCullAt(b,at==0?Fauna.KEEP+1:at+1);
        }else label(t("hud.yukAhiri"),x,y+194,SMALL,MUTED);
        label(t("hud.avciBakiciYugg", g.people.getJobCount(JOB_HUNTER)),x,y+230,SMALL,BLUE);
        if(button(t("hud.bakiciAta"),x+226,y+224,126,28,MINT) && !g.people.assignIdleWorkerToJob(JOB_HUNTER))flash(t("hud.bostaYuggYok"));
        upgradeButton(x,y+260);
        demolishButton(x,y+298);
    }

    private void beastPanel(int x,int y){
        Fauna f=g.fauna;
        int gear=g.store.getTotalStoredAcrossAll(ITEM_HUNT_GEAR);
        label(f.displayName(selected),x,y,BODY,TEXT);
        String gain=t("hud.iriAvKazanc",f.beastMeat(g,selected),f.beastHide(selected));
        label(gain,x+352-width(gain,SMALL),y+3,SMALL,GOLD);
        label(t("hud.avciBakiciYugg", g.people.getJobCount(JOB_HUNTER)),x,y+28,SMALL,BLUE);
        if(button(t("hud.avciAta"),x+230,y+23,120,28,MINT) && !g.people.assignIdleWorkerToJob(JOB_HUNTER))flash(t("hud.bostaYuggYok"));
        label(gear>0?t("hud.avTakimiVar",gear):t("hud.avTakimiYok"),x,y+58,SMALL,gear>0?MINT:RED);
        if(f.order[selected]==Fauna.ORDER_NONE){
            if(button(t("hud.iriAvla"),x,y+88,350,40,RED))flash(t(f.interact(g,selected,false)?"hud.avEmriVerildiYugg":"hud.depolardaYerYok"));
        }else if(button(t("hud.emriIptalEt"),x,y+88,350,40,RED))f.cancelOrder(g,selected);
    }

    private void demolishButton(int x,int demolishY){
        Sites s=g.sites;
        int t=s.type[selected],refund=s.demolishRefund(g,selected);
        boolean wall=t==Sites.WALL;
        if(button(t(wall?"hud.suruYik":"hud.yapiyiYikMermerBazalt", refund),x,demolishY,352,34,RED)){
            if(!noRoom(s.demolishSpaceNeeded(g,selected)) && s.demolish(g,selected)){
                audio.playUi(SoundSystem.SFX_STONE);
                flash(t(wall?"hud.surYikildi":"hud.yikildiMermerVeBazalt", Sites.NAMES[t], refund));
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
        label(mineBuilt?(t("hud.seviyeIceride", level, m.getTotalInsideWorkersInMine(i))):(t("hud.santiye2", m.buildProgressPercent(i))),x,y+2,SMALL,mineBuilt?GOLD:MINT);
        if(button(mineBuilt?t("hud.yik"):t("hud.iptalEt"),x+266,y-2,86,26,RED)){
            if(!noRoom(m.demolishSpaceNeeded(i)+g.wagons.refundSpace(i)) && m.demolishMine(g,i)){
                audio.playUi(SoundSystem.SFX_STONE);
                flash(mineBuilt?t("hud.madenYikildi50Malzeme"):t("hud.madenSantiyesiIptalEdildi"));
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
        if(MineManager.getUpgradeBeamCost(level)>0)label(t("hud.madenKiris",level+1,MineManager.getUpgradeBeamCost(level)),x+150,y+2,SMALL,MINT);
        if(level<6 && button(t("hud.sBazaltBakir", (level+1), m.getEffectiveUpgradeBasaltCost(level), m.getEffectiveUpgradeCopperCost(level)),x,y+38,174,30,GOLD)){
            int bc=m.getEffectiveUpgradeBasaltCost(level),cc=m.getEffectiveUpgradeCopperCost(level);
            if(!m.upgradeMineLevel(i,g.store))flash(MineManager.getUpgradeBeamCost(level)>0?t("hud.kirisGerekli",MineManager.getUpgradeBeamCost(level)):t("hud.yeterliBazaltVeBakir"));
            else {
                audio.playUi(SoundSystem.SFX_BUILD);
                float mxp=m.getMineWorldX(i)+.5f,myp=m.getMineWorldY(i)+.5f;
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_BASALT,bc,0);
                g.events().push(WorldEvents.EVT_SPEND,mxp,myp,RESOURCE_COPPER,cc,0);
            }
        }
        if(n<m.getMaxTunnelCount(i) && button(t("hud.tunelBakirMermer", m.getEffectiveUnlockTunnelCost(n)),x+178,y+38,174,30,BLUE)){
            int tc=m.getEffectiveUnlockTunnelCost(n);
            if(!m.unlockNewTunnel(i,g.store))flash(t("hud.yeterliMermerVeBakir"));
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
            if(button(t("hud.v", getResourceDisplayName(m.getTunnelResource(i,j))),x+32,a,136,28,TEXT))dropdown=j;
            if(button("–",x+182,a,32,28,TEXT))g.people.unassignWorkerFromMineTunnel(m,i,j);
            skin.drawCounterWell(batch,h,x+217,a,100,28);
            center(m.getTunnelAssignedWorkers(i,j)+" / "+m.getMaxWorkersPerTunnel(i),x+267,a+5,SMALL,TEXT);
            if(button("+",x+320,a,32,28,TEXT) && !g.people.assignIdleWorkerToMineTunnel(m,i,j))flash(t("hud.tunelDoluVeyaBosta"));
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
        if(g.hazard[i]!=0) label(t("hud.sn2", Game.HAZARDS[g.hazard[i]], (g.downtime[i]+19)/20),x,infoY,SMALL,RED);
        else label(t("hud.depoyaTasimakIcinMaden"),x,infoY,SMALL,BLUE);
        if(button(t(m.allowsCaravan(i)?"hud.kervanAcik":"hud.kervanKapali"),x+232,infoY-5,120,26,m.allowsCaravan(i)?MINT:MUTED))m.toggleCaravan(i);
        if(g.demand.level()>=Roads.RAIL_CYCLE)wagons(x,infoY+34,i);
        if(dropdown>=0){
            int a=dropdownTop(y,level);
            int cnt=getAvailableResourceCountForLevel(level);
            skin.drawInsetSlot(batch,h,x+30,a-2,140,cnt*25+4);
            for(int k=0;k<cnt;k++)
                button(getResourceDisplayName(getAvailableResourceAt(level,k)),x+32,a+k*25,136,25,GOLD);
        }
    }

    /** Madenin vagonları: bedel karşılığı yenisi, altında vagoncu sayısı. */
    private void wagons(int x,int y,int m){
        Wagons w=g.wagons;
        int n=w.count(m),cost[]=w.cost(m);
        boolean rail=Wagons.railAt(g,m);
        label(t("hud.vagonSayisi",n,Wagons.PER_MINE),x,y+5,SMALL,TEXT);
        if(cost.length>0){
            boolean enough=w.canAfford(g,m);
            for(int k=0,at=x+92;k<cost.length;k+=2,at+=62){
                label(""+cost[k+1],at,y+5,SMALL,g.store.hasEnoughAcrossAll((byte)cost[k],cost[k+1])?GOLD:RED);
                icon(art.goods[cost[k]],at+20,y+2,22);
                if(hover(at,y,48,28))label(getResourceDisplayName((byte)cost[k]),at,y-13,SMALL,GOLD);
            }
            if(button(t("hud.vagonAl"),x+232,y,120,28,rail && enough?MINT:MUTED)){
                if(!rail)flash(t("hud.madenOnuneRay"));
                else if(!w.buy(g,m))flash(t("hud.yolMalzemesiYok"));
                else audio.playUi(SoundSystem.SFX_BUILD);
            }
        }
        int drivers=g.people.getJobCount(JOB_WAGONEER);
        label(t("hud.vagoncu"),x,y+41,SMALL,n>0 && drivers==0?RED:BLUE);
        if(button("–",x+232,y+36,28,28,TEXT))g.people.unassignWorkerFromJob(JOB_WAGONEER);
        center(""+drivers,x+292,y+41,SMALL,TEXT);
        if(button("+",x+324,y+36,28,28,TEXT) && !g.people.assignIdleWorkerToJob(JOB_WAGONEER))flash(t("hud.bostaYuggYok"));
    }

    /** Tek harfli yön tuşları bitişik (WASD), uzun adlar boşlukla yazılır. */
    private String keyHint(int action){String n=settings.keyName(action);return n.length()==1?n:n+" ";}
    private void help(int x,int y){
        label(t("hud.kontrollerVeOyunRehberi"),x,y+3,SMALL,MUTED);
        if(button((audio.isAllMuted()?t("hud.sesKapali"):t("hud.sesAcik"))+"   "+settings.keyName(Settings.MUTE),x+228,y-2,124,26,GOLD,!audio.isAllMuted()))audio.toggleAllMuted();
        skin.drawDivider(batch,h,x,y+30,352);
        String[] lines={t("hud.01IlkSunu"),t("hud.iscilerdenBirSunakTasiyicisi"),
                t("hud.mantarToplaAclikItaati"),
                t("hud.02Uretim"),t("hud.insaMenusundenBirYapi", Plot.SIDE),
                t("hud.uretimIscileriTumAcik"),
                t("hud.curufIcinAtikSahasi"),
                t("hud.03DerinMadenler"),t("hud.ileMagarayiBulTunele", settings.keyName(Settings.CAVE)),
                t("hud.komurS2KalayS3"),
                t("hud.depoyaTasimakIcinMaden2"),
                t("hud.04Ordu"),t("hud.orduRehberi"),t("hud.orduEmri", settings.keyName(Settings.ARMY)),
                t("hud.05Harita"),t("hud.kameraTekerlekYakinlastir", keyHint(Settings.UP), keyHint(Settings.LEFT), keyHint(Settings.DOWN), settings.keyName(Settings.RIGHT)),
                t("hud.makroKatmanIzgaraOlay", settings.keyName(Settings.MACRO), settings.keyName(Settings.LAYER), settings.keyName(Settings.GRID), settings.keyName(Settings.LOG)),
                t("hud.yeniBolgeDuraklatKaydet", settings.keyName(Settings.NEW_CAVE), settings.keyName(Settings.PAUSE), settings.keyName(Settings.SAVE))};
        for(int i=0;i<lines.length;i++){
            boolean header=lines[i].startsWith("0");
            label(lines[i],x,y+40+i*24,header?BODY:SMALL,header?GOLD:TEXT);
        }
        if(button(t("hud.ansiklopediyiAc",settings.keyName(Settings.CODEX)),x,y+44+lines.length*24,352,28,MINT))overlay.openCodex(GameMenu.CLOSED);
    }
}

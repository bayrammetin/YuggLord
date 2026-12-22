package com.yugglord.world;

import java.nio.file.*;
import static com.yugglord.world.TileConstants.*;

public class CampaignTest {
    private static int tests;
    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }
    private static void run(Game g, int ticks) {
        for (int i=0;i<ticks;i++) g.tick();
    }
    private static int build(Game g,int t) {
        for(int r=2;r<28;r++) for(int y=32-r;y<=32+r;y++) for(int x=35-r;x<=35+r;x++) {
            if (y==32 || x==35) continue;
            if(g.sites.build(g,t,x,y)) return g.sites.size-1;
        }
        throw new AssertionError("Build failed "+Sites.NAMES[t]);
    }
    private static int mine(Game g) {
        int a=g.world.getChunk(0,0).getCaveTileIndex(0);
        return g.mines.constructMineOnCave(g.world,a&63,a>>6,g.store);
    }
    private static void assign(Game g, byte role) {
        check(g.people.assignIdleWorkerToJob(role),"No worker for "+role);
    }
    private static void initial(Game g) {
        assign(g,JOB_HAUL_TO_ALTAR);
        assign(g,JOB_HAUL_TO_ALTAR);
        for(int i=0;i<420 && g.demand.level()==0;i++) g.tick();
        check(g.demand.level()==1 && g.world.getLoadedChunkCount()==2,"First reward");
        check(g.world.getCentralAltar().getLifetimeOfferedAmount(
                new byte[]{RESOURCE_COPPER,RESOURCE_MARBLE,RESOURCE_WILD_MUSHROOM}[g.demand.lord])==40,"Exact delivery");
        check(g.demand.hasPendingBlessingChoice() && g.demand.getPendingChoiceCount()==3,"Pending 3-card blessing choice after cycle 1");
    }

    private static byte pickBotBlessing(Game g, int lord) {
        byte[] preferred = switch (lord) {
            case DivineDemand.LORD_KORHAN -> new byte[]{
                    Blessings.CLEAN_SMELTING, Blessings.BLAST_FURNACE, Blessings.DEEP_DRILLS,
                    Blessings.STRONG_HAULERS, Blessings.LORD_FAVOR, Blessings.PREFAB_MASONRY};
            case DivineDemand.LORD_TASATA -> new byte[]{
                    Blessings.PREFAB_MASONRY, Blessings.CLEAN_SMELTING, Blessings.STRONG_HAULERS,
                    Blessings.DEEP_DRILLS, Blessings.SANCTUARY_HYMN, Blessings.LORD_FAVOR};
            default -> new byte[]{
                    Blessings.BOUNTIFUL_SPORES, Blessings.CLEAN_SMELTING, Blessings.BLOOD_FRENZY,
                    Blessings.STRONG_HAULERS, Blessings.DEEP_DRILLS, Blessings.LORD_FAVOR};
        };
        for (byte pref : preferred) {
            for (int i = 0; i < g.demand.getPendingChoiceCount(); i++) {
                if (g.demand.getPendingChoice(i) == pref) return pref;
            }
        }
        return g.demand.getPendingChoice(0);
    }

    private static boolean hasEnoughCoalOrFuel(Game g, int minFuel) {
        return g.store.getTotalStoredAcrossAll(RESOURCE_COAL) + g.store.getTotalStoredAcrossAll(ITEM_FUEL) >= minFuel;
    }

    // Realistic colony bot: no free resources, instant deliveries or debug unlocks.
    private static void campaign(int lord) {
        Game g=new Game(lord);
        check(!g.sites.build(g,Sites.STILL,31,34),"Locked technology");
        initial(g);
        check(g.chooseBlessing(pickBotBlessing(g,lord)),"Choose cycle 1 blessing");
        for(byte j=JOB_GATHER_COPPER;j<=JOB_GATHER_MUSHROOM;j++)assign(g,j);
        int m=mine(g);
        check(m==0,"Cave");
        int primaryType=new int[]{Sites.FOUNDRY,Sites.CUTTER,Sites.STILL}[lord];
        int b=build(g,primaryType);
        if(lord==DivineDemand.LORD_KORHAN)build(g,Sites.DUMP);
        if(lord==DivineDemand.LORD_MORYA)build(g,Sites.FARM);
        assign(g,JOB_CRAFTER);
        assign(g,JOB_CRAFTER);
        assign(g,JOB_MINE_HAULER);
        check(g.people.assignIdleWorkerToMineTunnel(g.mines,m,0),"Miner 1");
        check(g.people.assignIdleWorkerToMineTunnel(g.mines,m,0),"Miner 2");

        int extraWorkshop = -1;
        int thirdWorkshop = -1;
        boolean secondDump = false;
        boolean secondFarm = false;
        for(int i=0;i<60000 && !g.gameOver && g.demand.level()<6;i++){
            if(g.demand.hasPendingBlessingChoice()){
                check(g.chooseBlessing(pickBotBlessing(g,lord)),"Choose blessing");
            }
            int level=g.demand.level();
            if(g.demand.sacrificesLeft()>0)g.sacrifice();

            // Maden seviyesi ve tünel genişletme
            byte desiredMineOre = switch (level) {
                case 0, 1 -> RESOURCE_COPPER;
                case 2 -> RESOURCE_COAL;
                case 3 -> RESOURCE_TIN;
                case 4 -> lord==DivineDemand.LORD_KORHAN ? RESOURCE_IRON : RESOURCE_BRAMIT;
                default -> RESOURCE_RAMTIN;
            };
            if(lord==DivineDemand.LORD_KORHAN && level>=2 && !hasEnoughCoalOrFuel(g,12)
                    && MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),RESOURCE_COAL)){
                desiredMineOre=RESOURCE_COAL;
            }
            if(lord==DivineDemand.LORD_KORHAN && level==4 && g.demand.remaining(RESOURCE_IRON)==0 && g.demand.remaining(ITEM_STEEL)>0
                    && !hasEnoughCoalOrFuel(g,10)){
                desiredMineOre=RESOURCE_COAL;
            }
            if(lord==DivineDemand.LORD_KORHAN && level==5 && g.demand.remaining(ITEM_ANCIENT_ALLOY)>0
                    && g.store.getTotalStoredAcrossAll(RESOURCE_BRAMIT)<6){
                desiredMineOre=RESOURCE_BRAMIT;
            }
            if(g.mines.isMineBuilt(m)){
                if(!MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),desiredMineOre)){
                    g.mines.upgradeMineLevel(m,g.store);
                } else if(g.mines.getTunnelResource(m,0)!=desiredMineOre){
                    g.mines.setTunnelResource(m,0,desiredMineOre);
                }
                if(g.mines.getMineLevel(m)>=2 && g.mines.getUnlockedTunnelCount(m)<Math.min(4,g.mines.getMaxTunnelCount(m))){
                    g.mines.unlockNewTunnel(m,g.store);
                }
                int openT = g.mines.getUnlockedTunnelCount(m);
                if(openT>=2){
                    byte t1Ore;
                    if(lord==DivineDemand.LORD_KORHAN && (level==3 || level==4)) t1Ore = RESOURCE_COAL;
                    else if(lord==DivineDemand.LORD_KORHAN && level==5) t1Ore = RESOURCE_BRAMIT;
                    else if(lord==DivineDemand.LORD_KORHAN && level>=2) t1Ore = RESOURCE_COAL;
                    else t1Ore = RESOURCE_BASALT;
                    if(MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),t1Ore)
                            && g.mines.getTunnelResource(m,1)!=t1Ore){
                        g.mines.setTunnelResource(m,1,t1Ore);
                    }
                }
                if(openT>=3){
                    byte t2Ore;
                    if(lord==DivineDemand.LORD_TASATA) t2Ore = RESOURCE_MARBLE;
                    else if(lord==DivineDemand.LORD_KORHAN && level==3) t2Ore = RESOURCE_COPPER;
                    else if(lord==DivineDemand.LORD_KORHAN && level==4) t2Ore = RESOURCE_BASALT;
                    else if(lord==DivineDemand.LORD_KORHAN && level==5) t2Ore = RESOURCE_COAL;
                    else t2Ore = RESOURCE_COPPER;
                    if(MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),t2Ore)
                            && g.mines.getTunnelResource(m,2)!=t2Ore){
                        g.mines.setTunnelResource(m,2,t2Ore);
                    }
                }
                if(openT>=4){
                    byte t3Ore = RESOURCE_BASALT;
                    if(MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),t3Ore)
                            && g.mines.getTunnelResource(m,3)!=t3Ore){
                        g.mines.setTunnelResource(m,3,t3Ore);
                    }
                }
            }

            if(i%100==0){
                // Barınma ve tapınak
                if(g.people.getYuggCount()>=g.beds()-2 && g.canAffordBlueprint(g.siteBuildCost(Sites.HOME),g.siteBuildCost(Sites.HOME))){
                    build(g,Sites.HOME);
                }
                if(lord==DivineDemand.LORD_TASATA && g.demand.structuresRemaining()>0 && i%200==0){
                    int sType=g.sites.count[Sites.SHRINE]<3?Sites.SHRINE:Sites.HOME;
                    if(g.canAffordBlueprint(g.siteBuildCost(sType),g.siteBuildCost(sType)))build(g,sType);
                }
                if(lord==DivineDemand.LORD_MORYA && g.sites.count[Sites.SHRINE]<2
                        && g.canAffordBlueprint(g.siteBuildCost(Sites.SHRINE),g.siteBuildCost(Sites.SHRINE))){
                    build(g,Sites.SHRINE);
                }
                // İkinci ve üçüncü atölyeler, ek atık sahası / mantar bağı
                if(extraWorkshop<0 && level>=2 && g.canAffordBlueprint(g.siteBuildCost(primaryType),g.siteBuildCost(primaryType))){
                    extraWorkshop=build(g,primaryType);
                }
                if(thirdWorkshop<0 && level>=4 && g.canAffordBlueprint(g.siteBuildCost(primaryType),g.siteBuildCost(primaryType))){
                    thirdWorkshop=build(g,primaryType);
                }
                if(lord==DivineDemand.LORD_KORHAN && !secondDump && level>=3
                        && g.canAffordBlueprint(g.siteBuildCost(Sites.DUMP),g.siteBuildCost(Sites.DUMP))){
                    build(g,Sites.DUMP);
                    secondDump=true;
                }
                if(lord==DivineDemand.LORD_MORYA && !secondFarm && level>=3
                        && g.canAffordBlueprint(g.siteBuildCost(Sites.FARM),g.siteBuildCost(Sites.FARM))){
                    build(g,Sites.FARM);
                    secondFarm=true;
                }
                // Depo yükseltme
                if(g.store.getStorageLevel(0)<3 && g.store.getRemainingSpace(0)<350)g.store.upgradeStorage(0);

                // Korhan dökümhane seviye ve reçete yönetimi
                if(lord==DivineDemand.LORD_KORHAN){
                    byte wantProd = switch (level) {
                        case 3 -> ITEM_BRONZE;
                        case 4 -> ITEM_STEEL;
                        case 5 -> ITEM_ANCIENT_ALLOY;
                        default -> ITEM_REFINED_COPPER;
                    };
                    for(int ws : new int[]{b, extraWorkshop, thirdWorkshop}){
                        if(ws>=0 && g.sites.built[ws]){
                            if(g.sites.level[ws]<Sites.requiredLevel(Sites.FOUNDRY,wantProd))g.sites.upgrade(g,ws);
                            if(g.sites.level[ws]>=Sites.requiredLevel(Sites.FOUNDRY,wantProd) && g.sites.product[ws]!=wantProd){
                                g.sites.setProduct(g,ws,wantProd);
                            }
                        }
                    }
                }
                // Morya imbik reçete yönetimi (iksir / merhem)
                if(lord==DivineDemand.LORD_MORYA){
                    byte wantPot = g.demand.remaining(ITEM_SALVE)>0 ? ITEM_SALVE : ITEM_MUSHROOM_LIQUOR;
                    for(int ws : new int[]{b, extraWorkshop, thirdWorkshop}){
                        if(ws>=0 && g.sites.built[ws] && g.sites.product[ws]!=wantPot){
                            g.sites.setProduct(g,ws,wantPot);
                        }
                    }
                }

                // İşçi ölçekleme (orta/geç oyun 30-50 Yugg kolonisi)
                int targetCrafters = thirdWorkshop>=0 ? 6 : (extraWorkshop>=0 ? 4 : 2);
                int targetMineHaulers = level>=4 ? 4 : (level>=2 ? 3 : 2);
                int targetAltarHaulers = level>=4 ? 4 : 3;
                if(g.people.getJobCount(JOB_IDLE)>0){
                    if(g.people.getJobCount(JOB_CRAFTER)<targetCrafters){
                        g.people.assignIdleWorkerToJob(JOB_CRAFTER);
                    } else if(g.people.getJobCount(JOB_MINE_HAULER)<targetMineHaulers){
                        g.people.assignIdleWorkerToJob(JOB_MINE_HAULER);
                    } else if(g.people.getJobCount(JOB_HAUL_TO_ALTAR)<targetAltarHaulers){
                        g.people.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR);
                    } else if(g.mines.isMineBuilt(m)){
                        int t0Target = Math.min(level>=4 ? 8 : 6, g.mines.getMaxWorkersPerTunnel(m));
                        if(g.mines.getTunnelAssignedWorkers(m,0)<t0Target
                                && g.people.assignIdleWorkerToMineTunnel(g.mines,m,0)){
                            // Öncelik ana kota cevheri (tünel 0)
                        } else {
                            int openT = g.mines.getUnlockedTunnelCount(m);
                            for(int t=0;t<openT;t++){
                                if(g.people.assignIdleWorkerToMineTunnel(g.mines,m,t))break;
                            }
                        }
                    }
                }

                for(byte role=1;role<=4;role++){
                    byte res = YuggColonyManager.jobToResourceType(role);
                    int stock=g.store.getTotalStoredAcrossAll(res);
                    if(stock>450 && g.demand.remaining(res)==0)g.people.unassignWorkerFromJob(role);
                    if((stock<120 || g.demand.remaining(res)>0) && g.people.getJobCount(role)==0)g.people.assignIdleWorkerToJob(role);
                }
                for(int ws : new int[]{b, extraWorkshop, thirdWorkshop}){
                    if(ws>=0 && g.sites.built[ws]){
                        g.sites.paused[ws]=g.demand.remaining(g.sites.product[ws])==0
                                && g.store.getTotalStoredAcrossAll(g.sites.product[ws])>80;
                    }
                }
            }
            g.tick();
        }
        System.out.printf("%s  %d ticks (%.1f min), %d offerings, %d blessings, wrath=%d, gameOver=%s%n",
                DivineDemand.NAMES[lord],g.time,g.time/1200.0,g.demand.level(),
                g.demand.getChosenBlessingCount(),g.demand.wrath,g.gameOver);
        check(!g.gameOver && g.demand.level()==6 && g.world.getLoadedChunkCount()==7,"Campaign "+lord);
        check(g.time>=12000 && g.time<=52000,"Campaign "+lord+" pacing in 20-40 min curve: "+g.time+" ticks");
        check(g.demand.getChosenBlessingCount()==5,"Campaign "+lord+" chose 5 blessings");
        check(lord!=2 || g.world.getCentralAltar().getLifetimeSacrifices()==12,"Sacrifices");
    }

    private static void productionAndSave() throws Exception {
        Game g=new Game(0);
        initial(g);
        g.chooseBlessing(Blessings.STRONG_HAULERS); // cüruf/üretim hızı etkilemeyen lütuf
        int f=build(g,Sites.FOUNDRY);
        assign(g,JOB_CRAFTER);
        run(g,650);
        check(g.sites.slag[f]==4 && g.store.getStoredAmount(0,RESOURCE_COPPER)==32,"Slag jam");
        run(g,200);
        check(g.store.getStoredAmount(0,RESOURCE_COPPER)==32,"No lost inputs while blocked");
        build(g,Sites.DUMP);
        run(g,210);
        check(g.sites.waste>0 && g.store.getStoredAmount(0,RESOURCE_COPPER)<32,"Waste removal");
        Path file=Files.createTempFile(Path.of("build"),"colony-",".dat");
        try {
            GameSave.write(g,file);
            Game restored=GameSave.read(file);
            run(g,600);
            run(restored,600);
            check(restored.time==g.time && restored.sites.waste==g.sites.waste
                    && restored.store.getStoredAmount(0,ITEM_REFINED_COPPER)==g.store.getStoredAmount(0,ITEM_REFINED_COPPER)
                    && restored.rng.nextLong()==g.rng.nextLong(),"Save/load continuation");
        } finally { Files.deleteIfExists(file); }
    }

    private static int layManualRoute(Game g, int kind, int sx, int sy, int dx, int dy) {
        int maxCells = g.world.getLoadedChunkCount() * TILES_PER_CHUNK;
        int[] qx = new int[maxCells], qy = new int[maxCells], par = new int[maxCells];
        var seen = new java.util.HashSet<Long>();
        int[] dxs = {1, -1, 0, 0}, dys = {0, 0, 1, -1};
        qx[0] = sx;
        qy[0] = sy;
        par[0] = -1;
        seen.add((((long) sx) << 32) | (sy & 0xffffffffL));
        int tail = 1, found = -1;
        for (int head = 0; head < tail && found < 0; head++) {
            for (int d = 0; d < 4; d++) {
                int nx = qx[head] + dxs[d], ny = qy[head] + dys[d];
                if (nx == dx && ny == dy) {
                    qx[tail] = nx;
                    qy[tail] = ny;
                    par[tail] = head;
                    found = tail++;
                    break;
                }
                long key = (((long) nx) << 32) | (ny & 0xffffffffL);
                if (seen.contains(key) || !g.routes.canLayIntermediate(g, nx, ny)) continue;
                seen.add(key);
                qx[tail] = nx;
                qy[tail] = ny;
                par[tail++] = head;
            }
        }
        check(found > 0, "Found orthogonal manual path from " + sx + "," + sy + " to " + dx + "," + dy);
        int n = 0;
        for (int p = found; p >= 0; p = par[p]) n++;
        int[] pathX = new int[n], pathY = new int[n];
        for (int p = found; p >= 0; p = par[p]) {
            pathX[--n] = qx[p];
            pathY[n] = qy[p];
        }
        check(g.routes.beginDraw(g, kind, pathX[0], pathY[0]), "Begin manual draw");
        for (int k = 1; k < pathX.length; k++) {
            check(g.routes.extendDraw(g, pathX[k], pathY[k]), "Extend draw step " + k);
        }
        check(g.routes.canCommitDraw(g), "Manual draw ready to commit");
        int slot = g.routes.commitDraw(g);
        check(slot >= 0, "Manual draw committed");
        return slot;
    }

    private static void transport() throws Exception {
        Game g = new Game(1);
        int m = mine(g);
        int mx = g.mines.getMineWorldX(m), my = g.mines.getMineWorldY(m);
        int sx = g.store.getStorageWorldX(0), sy = g.store.getStorageWorldY(0);

        // 1) Kilitli seviye ve şantiye kontrolü
        check(!g.routes.canStartDraw(g, Routes.CHANNEL, mx, my), "Early channel locked");
        for (int n = 0; n < 3; n++) g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        check(!g.routes.beginDraw(g, Routes.CHANNEL, mx, my), "Unbuilt mine cannot start route");
        g.mines.completeBuild(m);

        // 2) Kare kare manuel çizim doğrulaması: çapraz/zıplama reddi, geri alma, engel reddi
        check(g.routes.beginDraw(g, Routes.CHANNEL, mx, my), "Begin channel draft");
        check(!g.routes.extendDraw(g, mx + 2, my), "Non-adjacent jump rejected");
        check(!g.routes.extendDraw(g, mx + 1, my + 1), "Diagonal step rejected");
        int stepX = mx, stepY = my;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            if (g.routes.canLayIntermediate(g, mx + d[0], my + d[1])) {
                stepX = mx + d[0];
                stepY = my + d[1];
                break;
            }
        }
        check(g.routes.extendDraw(g, stepX, stepY) && g.routes.draftLength() == 2, "Valid orthogonal step");
        check(g.routes.extendDraw(g, mx, my) && g.routes.draftLength() == 1, "Backtrack step undoes last tile");
        check(g.routes.extendDraw(g, stepX, stepY) && g.routes.draftLength() == 2, "Re-extend step");
        g.routes.undoDrawStep();
        check(g.routes.draftLength() == 1, "undoDrawStep removes last tile");
        g.routes.cancelDraw();
        check(!g.routes.isDrawing(), "cancelDraw clears draft");
        check(!g.routes.canLayIntermediate(g, 32, 32), "Altar blocked for intermediate track");

        // 3) Manuel döküm kanalı şantiye olarak döşenir -> Yugg'lar fiziksel inşa eder -> kaynak transferi başlar
        int basaltBefore = g.store.getTotalStoredAcrossAll(RESOURCE_BASALT);
        int copperBefore = g.store.getTotalStoredAcrossAll(RESOURCE_COPPER);
        int cancelSlot = layManualRoute(g, Routes.CHANNEL, mx, my, sx, sy);
        check(!g.routes.isBuilt(cancelSlot) && g.routes.state[cancelSlot] == Routes.STATE_BUILDING,
                "Route starts as unbuilt blueprint");
        check(g.routes.demolishLine(g, cancelSlot), "Cancel unbuilt route");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_BASALT) == basaltBefore
                && g.store.getTotalStoredAcrossAll(RESOURCE_COPPER) == copperBefore,
                "Cancelling unbuilt route refunds 100% basalt and copper");

        int line = layManualRoute(g, Routes.CHANNEL, mx, my, sx, sy);
        int steps = g.routes.length(line);
        check(!g.routes.isBuilt(line) && g.routes.state[line] == Routes.STATE_BUILDING,
                "Manual channel starts in STATE_BUILDING");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_BASALT) == basaltBefore - Routes.basaltCost(Routes.CHANNEL, steps),
                "Basalt deducted by manual route length");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_COPPER) == copperBefore - Routes.copperCost(Routes.CHANNEL, steps),
                "Copper deducted by manual route length");
        for (int i = 0; i < steps; i++) {
            float dx = Math.abs(g.routes.wx(line, i + 1) - g.routes.wx(line, i));
            float dy = Math.abs(g.routes.wy(line, i + 1) - g.routes.wy(line, i));
            check(dx + dy == 1, "Adjacent grid steps");
        }
        g.people.assignIdleWorkerToMineTunnel(g.mines, m, 0);
        run(g, 900);
        check(g.routes.isBuilt(line), "Yuggs physically constructed the channel route");
        int moved = g.routes.delivered[line];
        check(moved > 0, "Channel transfer");

        // 4) Raya yükselt -> lokomotifçi olmadan bekleme
        check(g.routes.upgradeLine(g, line), "Rail upgrade");
        run(g, 120);
        check(moved == g.routes.delivered[line], "No driver stops rail");
        check(g.routes.state[line] == Routes.STATE_WAIT_CREW && g.routes.crewAssigned[line] == 0,
                "Rail reports waiting for crew");

        // 5) 3 lokomotifçi ata, yakıt yokken anında STATE_WAIT_FUEL
        for (int k = 0; k < 3; k++) assign(g, JOB_DRIVER);
        run(g, 20);
        check(g.routes.crewAssigned[line] == Routes.CREW, "Live crew assigned to rail");
        check(g.routes.state[line] == Routes.STATE_WAIT_FUEL, "Rail waits for fuel when empty");
        check(g.routes.diagnosticHint(g, line).contains("İmbik"), "Fuel hint tells player to brew fuel at Still");

        // 5b) Depoda başlangıç stoku (80 bakır) olsa bile yer varsa Maden -> Depo rayı cevheri taşımalı
        int stockCopperNow = g.store.getStoredAmount(0, RESOURCE_COPPER);
        if (stockCopperNow < 80) g.store.deposit(0, RESOURCE_COPPER, 80 - stockCopperNow);
        run(g, 40);
        check(g.mines.getReserveAmount(m, RESOURCE_COPPER) > 0, "Mine accumulated copper reserve while stock is at 80");

        // 6) Yakıt yükle -> sefer, canlı yakıt tüketimi, normal ve eski kayıt (legacy GameSave) uyumluluğu
        g.store.deposit(0, ITEM_FUEL, 3);
        run(g, 4);
        check(g.routes.amount[line] > 0 && g.routes.state[line] == Routes.STATE_TO_DEST, "Cargo in transit on rail");
        check(g.routes.fuelConsumed[line] >= 1 && g.routes.fuel[line] < Routes.FUEL_PER_ITEM,
                "Live fuel consumed while traveling");

        Path path = Files.createTempFile(Path.of("build"), "cargo-", ".dat");
        try {
            GameSave.write(g, path);
            Game restored = GameSave.read(path);
            check(restored.routes.amount[line] == g.routes.amount[line]
                    && restored.routes.position[line] == g.routes.position[line]
                    && restored.routes.state[line] == g.routes.state[line]
                    && restored.routes.fuel[line] == g.routes.fuel[line]
                    && restored.routes.crewAssigned[line] == g.routes.crewAssigned[line],
                    "In-flight rail state restored");
            run(restored, 400);
            check(restored.routes.delivered[line] > moved, "Restored train reached depot");
        } finally {
            Files.deleteIfExists(path);
        }

        // Eski kayıt (2.2 öncesi yeni alanları null) göç testi
        Path legacyPath = Files.createTempFile(Path.of("build"), "legacy-", ".dat");
        try {
            Game legacy = new Game(1);
            for (int n = 0; n < 3; n++) legacy.world.getCentralAltar().completeCurrentCycle();
            legacy.demand.refresh();
            int lm = mine(legacy);
            legacy.mines.completeBuild(lm);
            int lLine = layManualRoute(legacy, Routes.TRAIN,
                    legacy.mines.getMineWorldX(lm), legacy.mines.getMineWorldY(lm),
                    legacy.store.getStorageWorldX(0), legacy.store.getStorageWorldY(0));
            legacy.routes.completeBuild(lLine);
            legacy.store.deposit(0, ITEM_FUEL, 2);
            legacy.people.assignIdleWorkerToMineTunnel(legacy.mines, lm, 0);
            for (int k = 0; k < 3; k++) assign(legacy, JOB_DRIVER);
            run(legacy, 300);
            for (String fName : new String[]{"state", "returning", "fuel", "fuelConsumed", "crewAssigned",
                    "built", "buildWork", "buildTotal", "buildFromEnd"}) {
                var field = Routes.class.getDeclaredField(fName);
                field.setAccessible(true);
                field.set(legacy.routes, null);
            }
            GameSave.write(legacy, legacyPath);
            Game migrated = GameSave.read(legacyPath);
            check(migrated.routes.state != null && migrated.routes.returning != null
                    && migrated.routes.fuel != null && migrated.routes.fuelConsumed != null
                    && migrated.routes.crewAssigned != null && migrated.routes.built != null
                    && migrated.routes.isBuilt(lLine), "Legacy save initialized 2.2 + build arrays");
            if (migrated.routes.amount[lLine] > 0) {
                check(migrated.routes.state[lLine] == Routes.STATE_TO_DEST && migrated.routes.fuel[lLine] > 0f,
                        "Legacy in-flight train migrated to STATE_TO_DEST with fuel");
            }
            run(migrated, 450);
            check(migrated.routes.delivered[lLine] > 0, "Migrated legacy train delivered cargo");
        } finally {
            Files.deleteIfExists(legacyPath);
        }

        // 7) Fiziksel geri dönüş testi (position = 0 ışınlanması OLMAMALI!)
        boolean sawReturning = false;
        float returnStartPos = 0f, returnStartFuel = 0f;
        for (int t = 0; t < 400; t++) {
            g.tick();
            if (g.routes.delivered[line] > moved && !sawReturning && g.routes.state[line] == Routes.STATE_RETURNING) {
                sawReturning = true;
                returnStartPos = g.routes.position[line];
                returnStartFuel = g.routes.fuel[line];
                check(returnStartPos > 0f && g.routes.returning[line],
                        "Train starts physical return from destination instead of teleporting to 0");
                break;
            }
        }
        check(sawReturning, "Observed STATE_RETURNING immediately after unloading");

        // Sefer ortasında lokomotifçi eksilirse vagon rayda durmalı
        g.people.unassignWorkerFromJob(JOB_DRIVER);
        g.tick();
        check(g.routes.state[line] == Routes.STATE_WAIT_CREW && g.routes.crewAssigned[line] == 2,
                "Missing driver pauses train mid-return");
        float pausedPos = g.routes.position[line];
        run(g, 20);
        check(g.routes.position[line] == pausedPos, "Paused train stays at exact track coordinate");
        assign(g, JOB_DRIVER);

        // Fiziksel dönüş ilerlerken pozisyon azalmalı ve yakıt düşmeli
        run(g, 3);
        check(g.routes.position[line] < returnStartPos, "Train physically moves backward along track");
        if (g.routes.fuelConsumed[line] == 1) {
            check(g.routes.fuel[line] < returnStartFuel, "Fuel burns during return trip");
        }
        boolean returnedHome = false;
        for (int t = 0; t < 300; t++) {
            g.tick();
            if (!g.routes.returning[line] && g.routes.position[line] == 0f) {
                returnedHome = true;
                break;
            }
        }
        check(returnedHome, "Train physically returned to origin");

        // 8) Yakıt bitince durma testi
        g.store.withdrawAcrossAll(ITEM_FUEL, g.store.getTotalStoredAcrossAll(ITEM_FUEL));
        g.routes.fuel[line] = 0f;
        g.routes.state[line] = Routes.STATE_IDLE;
        int held = g.routes.delivered[line];
        run(g, 250);
        check(g.routes.delivered[line] == held, "No fuel stops rail");

        // 9) Esnek lojistik zinciri: Depo → Dökümhane → Depo manuel kanalları
        int f = build(g, Sites.FOUNDRY);
        run(g, 260);
        check(g.sites.built[f], "Foundry physically built");
        g.sites.inA[f] = 0;
        g.sites.fuelBuf[f] = 0;
        g.sites.outBuf[f] = 0;
        g.sites.slag[f] = 0;
        g.store.deposit(0, RESOURCE_COPPER, 20);
        g.store.deposit(0, RESOURCE_COAL, 10);
        g.store.deposit(0, RESOURCE_BASALT, 40);
        int fx = g.sites.x[f], fy = g.sites.y[f];
        int toFoundry = layManualRoute(g, Routes.CHANNEL, sx, sy, fx, fy);
        int fromFoundry = layManualRoute(g, Routes.CHANNEL, fx, fy, sx, sy);
        assign(g, JOB_CRAFTER);
        int refinedBefore = g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER);
        run(g, 900);
        check(g.routes.isBuilt(toFoundry) && g.routes.isBuilt(fromFoundry), "Foundry channels physically built");
        check(g.routes.delivered[toFoundry] > 0, "Storage→Foundry channel fed inputs/fuel");
        check(g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER) > refinedBefore,
                "Foundry smelted refined copper from channel-fed inputs");
        // Çıktı tamponundaki ürünleri yalnızca Foundry→Storage kanalının taşıdığını doğrula
        g.people.unassignWorkerFromJob(JOB_CRAFTER);
        int refinedMid = g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER);
        g.sites.outBuf[f] += 6;
        run(g, 200);
        check(g.routes.delivered[fromFoundry] >= 6
                && g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER) >= refinedMid + 6,
                "Foundry→Storage channel returned refined copper");
        check(g.sites.demolish(g, f), "Demolish foundry with attached routes");
        check(g.routes.countLinesForEndpoint(fx, fy) == 0, "Foundry demolition cleared connected lines");
    }

    private static void workshopAndHazard() {
        Game g=new Game(2);
        initial(g);
        while(g.people.unassignWorkerFromJob(JOB_HAUL_TO_ALTAR)){}
        assign(g,JOB_GATHER_MUSHROOM);
        int b=build(g,Sites.STILL);
        assign(g,JOB_CRAFTER);
        for (byte k : new byte[]{ITEM_SALVE,ITEM_FUEL}) {
            g.sites.product[b]=k;
            run(g,420);
            check(g.store.getStoredAmount(0,k)>0,"Brew "+k);
        }
        int m=mine(g);
        check(g.people.assignIdleWorkerToMineTunnel(g.mines,m,0),"Mine worker");
        run(g,310);
        int before=g.mines.getTotalReserveInMine(m);
        check(before>0,"Active mine");
        g.hazard[m]=2;
        g.downtime[m]=101;
        run(g,100);
        check(g.mines.getTotalReserveInMine(m)==before,"Hazard stops mining");
        run(g,220);
        check(g.hazard[m]==0 && g.mines.getTotalReserveInMine(m)>before,"Mine reopens");
    }

    private static void life() {
        Game g=new Game(1);
        initial(g);
        while(g.people.unassignWorkerFromJob(JOB_HAUL_TO_ALTAR)){}
        int farm=build(g,Sites.FARM);
        check(Sites.fertile(g.world,g.sites.x[farm],g.sites.y[farm]),"Farm terrain");
        int home=build(g,Sites.HOME);
        build(g,Sites.SHRINE);
        check(!g.sites.built[home] && g.beds()==18,"House starts as unbuilt scaffolding");
        assign(g,JOB_CRAFTER);
        check(g.fauna.interact(g,0,true) && !g.fauna.interact(g,0,true),"Tame order queued once");
        check(g.fauna.mounts==0,"Taming is not instant teleportation");
        check(g.fauna.interact(g,1,false) && g.store.getTotalStoredAcrossAll(ITEM_MEAT)==0,"Hunting is not instant teleportation");
        assign(g,JOB_HUNTER);
        assign(g,JOB_GATHER_BASALT);
        run(g,1100);
        check(g.sites.built[home] && g.fauna.mounts>=1,"Physical house construction and physical taming completed");
        check(g.births>0 && g.migrants>0 && g.beds()==36,"Housing and growth");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM)>50,"Farm harvest");
        Game stress=new Game(2);
        for(int i=12;i<1200;i++)stress.people.spawnYugg(31,33,JOB_IDLE);
        run(stress,2000);
        check(stress.danger>0 && stress.raids>0 && stress.fled>0,"Starvation and unrest");
        check(stress.people.getJobCount(JOB_IDLE)==stress.people.getYuggCount(),"Job counts after departures");
    }

    private static void multiStorageUpgradeAndDemolish() {
        Game g = new Game(0);
        // Son kalan tek depo yıkılamamalı
        check(!g.store.demolishStorage(g, 0), "Cannot demolish last storage");

        // Mağaranın hemen yanına 2. bir Depo inşa et (15 Mermer + 15 Bazalt bedelle)
        int caveCell = g.world.getChunk(0, 0).getCaveTileIndex(0);
        int cx = caveCell & 63, cy = caveCell >> 6;
        int depX = -1, depY = -1;
        for (int r = 1; r <= 5 && depX < 0; r++) {
            for (int dy = -r; dy <= r && depX < 0; dy++) {
                for (int dx = -r; dx <= r && depX < 0; dx++) {
                    if (g.store.canBuildStorage(g, cx + dx, cy + dy)) {
                        depX = cx + dx;
                        depY = cy + dy;
                    }
                }
            }
        }
        check(depX >= 0, "Found valid tile near cave for second storage");
        int marbleBefore = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        int secondSlot = g.store.buildStorage(g, depX, depY);
        check(secondSlot == 1 && g.store.getStorageCount() == 2 && !g.store.isStorageBuilt(secondSlot),
                "Second storage placed as scaffolding");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) == marbleBefore,
                "Materials stay in depot until physically carried");
        run(g, 260);
        check(g.store.isStorageBuilt(secondSlot), "Yuggs physically carried materials and built second storage");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) == marbleBefore - StorageManager.BUILD_STORAGE_COST,
                "Storage build cost physically withdrawn and delivered");

        // Maden ile en yakın olan 2. Depo arasına manuel kanal döşe!
        int m = mine(g);
        check(!g.mines.isMineBuilt(m), "Mine starts as scaffolding");
        run(g, 260);
        check(g.mines.isMineBuilt(m), "Yuggs physically built the mine");
        for (int n = 0; n < 2; n++) g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        int routeLine = layManualRoute(g, Routes.CHANNEL, cx, cy, depX, depY);
        check(g.routes.targetStorageSlot(g, routeLine) == secondSlot, "Manual route targets second storage");

        // 2. Depoya ürün koyup yıkalım: stok 1. depoya aktarılmalı, %50 bedel iade edilmeli ve bağlı hat sökülmeli
        int coalPreDemolish = g.store.getStoredAmount(0, RESOURCE_COAL);
        g.store.deposit(secondSlot, RESOURCE_COAL, 25);
        int marblePreDemolish = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        check(g.store.demolishStorage(g, secondSlot), "Second storage demolished");
        check(g.store.getStorageCount() == 1, "Storage count back to 1");
        check(g.store.getStoredAmount(0, RESOURCE_COAL) == coalPreDemolish + 25, "Items transferred to remaining storage on demolish");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) == marblePreDemolish + StorageManager.BUILD_STORAGE_COST / 2,
                "50% storage refund granted");
        check(g.routes.mode[routeLine] == 0, "Route connected to demolished storage was cleanly removed");

        // Yapı (Konut) kurma ve yıkma (%50 iade + yatak sayısının geri düşmesi)
        int hIdx = build(g, Sites.HOME);
        check(!g.sites.built[hIdx] && g.beds() == 14, "Unbuilt house adds 0 beds");
        run(g, 200);
        check(g.sites.built[hIdx] && g.beds() == 26, "Built house added 12 beds");
        int mBeforeHouseDemolish = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        check(g.sites.demolish(g, hIdx), "House demolished");
        check(g.beds() == 14 && g.sites.size == 0, "Beds reverted and site removed");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) == mBeforeHouseDemolish + Sites.COST[Sites.HOME] / 2,
                "50% site refund granted");

        // Maden yıkma (Mağaranın tekrar doğal mağaraya dönmesi ve %50 iade)
        check(g.people.assignIdleWorkerToMineTunnel(g.mines, m, 0), "Assign miner before demolish");
        run(g, 80);
        check(g.mines.demolishMine(g, m), "Mine demolished");
        check(g.mines.getMineCount() == 0 && g.people.getJobCount(JOB_MINE_WORKER) == 0,
                "Miners evicted and mine count 0");
        check(g.world.hasFlagAt(cx, cy, FLAG_CAVE_ENTRANCE) && !g.world.hasFlagAt(cx, cy, FLAG_HAS_BUILDING),
                "Cave tile reverted to natural cave");
    }

    private static void physicalNeedsAndSlag() {
        Game g = new Game(0);
        initial(g);
        while(g.people.unassignWorkerFromJob(JOB_HAUL_TO_ALTAR)){}
        int home = build(g, Sites.HOME);
        int shrine = build(g, Sites.SHRINE);
        run(g, 220);
        check(g.sites.built[home] && g.sites.built[shrine], "Home and Shrine physically built");

        // 1) Yorulan Yugg uzakta donmak yerine Konuta yürüyüp orada uyumalı
        g.people.energy[0] = 5;
        double distBeforeSleep = Math.hypot(g.people.getTilePosX(0) - (g.sites.x[home] + 0.5f),
                g.people.getTilePosY(0) - (g.sites.y[home] + 0.5f));
        run(g, 5);
        check(g.people.getState(0) == YuggColonyManager.STATE_NEED_SLEEP && (distBeforeSleep < 0.5 || !g.people.sleeping[0]),
                "Exhausted Yugg walks toward House instead of freezing on spot");
        run(g, 80);
        double distAtHome = Math.hypot(g.people.getTilePosX(0) - (g.sites.x[home] + 0.5f),
                g.people.getTilePosY(0) - (g.sites.y[home] + 0.5f));
        check(distAtHome < 0.6, "Yugg physically arrived at House to rest");

        // 2) Acıkan Yugg yemek için Depoya yürüyüp depodan mantar/et tüketmeli
        g.people.energy[1] = 90;
        g.people.hunger[1] = 65;
        int foodBefore = g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM);
        run(g, 80);
        check(g.people.hunger[1] < 20 && g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM) < foodBefore,
                "Hungry Yugg physically walked to Storage and ate food");

        // 3) Korkan Yugg Tapınağa yürüyüp korkusunu düşürmeli
        g.people.energy[2] = 90;
        g.people.hunger[2] = 0;
        g.people.fear[2] = 60;
        run(g, 90);
        check(g.people.fear[2] < 45, "Fearful Yugg visited Shrine and calmed down");
    }

    private static void pathfindingAndPhysicalMounts() {
        // 1) Engel sakınmalı A* yol bulma testi: Yugg ile kaynak arasına FLAG_SOLID kaya duvarı ve bina örelim
        WorldGrid world = new WorldGrid();
        world.initializeStartingWorld(new java.util.Random(12345L));
        // Alanı tamamen düz temiz toprak yap
        Chunk c = world.getChunk(0, 0);
        for (int y = 10; y <= 24; y++) {
            for (int x = 10; x <= 24; x++) {
                c.setTerrain(x, y, TERRAIN_DIRT);
                c.setSurfaceResource(x, y, RESOURCE_NONE, (short) 0);
                c.removeFlag(x, y, (byte) (FLAG_SOLID | FLAG_HAS_BUILDING | FLAG_CAVE_ENTRANCE | FLAG_CENTRAL_ALTAR));
                c.setBuildingEntity(x, y, NO_ENTITY);
            }
        }
        StorageManager store = new StorageManager();
        store.addStorageBuilding(world, 12, 16);
        // x = 16 boyunca y = 13..19 arasında dikey bir kaya/bina engeli ör (düz çizgi x=12,y=16 -> x=20,y=16 yolunu tamamen kapatır!)
        for (int wallY = 13; wallY <= 19; wallY++) {
            c.addFlag(16, wallY, FLAG_SOLID);
        }
        world.setSurfaceResourceAt(20, 16, RESOURCE_COPPER, (short) 100);

        YuggColonyManager colony = new YuggColonyManager();
        int worker = colony.spawnYugg(12.5f, 16.5f, JOB_IDLE);
        colony.assignIdleWorkerToJob(JOB_GATHER_COPPER);

        boolean touchedWall = false;
        boolean detouredAroundWall = false;
        for (int t = 1; t <= 260; t++) {
            colony.updateTick(world, store, t);
            int tx = (int) Math.floor(colony.getTilePosX(worker));
            int ty = (int) Math.floor(colony.getTilePosY(worker));
            if (tx == 16 && ty >= 13 && ty <= 19) {
                touchedWall = true;
            }
            if (ty < 13 || ty > 19) {
                detouredAroundWall = true;
            }
        }
        check(!touchedWall, "Yugg never walked through solid rock/building wall");
        check(detouredAroundWall, "Yugg detoured around the wall via A* pathfinding");
        check(store.getTotalStoredAcrossAll(RESOURCE_COPPER) >= 10,
                "Yugg navigated around wall to resource and returned around wall to depot");

        // 2) Fiziksel Evcil Binekler testi: Evcil binek ışınlanmadan binicisine yürümeli, politikayla yönetilebilmeli
        Game g = new Game(0);
        // Tüm Yugg'ları boşta tut, yalnızca Yugg #0'ı Bakır Toplayıcı yap
        int beetle = g.fauna.spawnTamedMount(Fauna.SPECIES_BEETLE, 20.5f, 20.5f);
        int lizard = g.fauna.spawnTamedMount(Fauna.SPECIES_LIZARD, 44.5f, 20.5f);
        check(beetle == 0 && lizard == 1 && g.fauna.mounts == 2, "Two physical tamed mounts spawned");
        check(!g.fauna.mountBoarded[beetle] && g.fauna.getActiveMountedCount() == 0,
                "Newly tamed mount starts unboarded at its world position");

        // Binek politikasını POLICY_PEN (Dinlen) yapınca hiçbir işçiye atanmamalı
        g.fauna.setMountPolicy(g, lizard, Fauna.POLICY_PEN);
        assign(g, JOB_GATHER_COPPER);
        g.tick();
        check(g.fauna.mountRider[beetle] >= 0 && !g.fauna.mountBoarded[beetle],
                "Beetle paired with gatherer but NOT teleported on first tick");
        check(g.fauna.mountRider[lizard] < 0, "Resting (POLICY_PEN) lizard is not auto-assigned");

        // Yeterli süre çalıştırınca taş böceği fiziksel olarak yürüyüp işçiye ulaşmalı ve binilmeli
        run(g, 140);
        check(g.fauna.mountBoarded[beetle] && g.fauna.getActiveMountedCount() == 1,
                "Beetle physically walked to rider and boarded");
        int rider = g.fauna.mountRider[beetle];
        check(g.people.mounted[rider] && g.people.ridingBeetle[rider], "Rider mounted on Stone Beetle");

        // Politika yalnızca Lojistik (POLICY_HAUL) yapılınca Toplayıcı Yugg binekten fiziksel olarak inmeli
        float riderX = g.people.getTilePosX(rider), riderY = g.people.getTilePosY(rider);
        g.fauna.setMountPolicy(g, beetle, Fauna.POLICY_HAUL);
        check(!g.fauna.mountBoarded[beetle] && g.fauna.mountRider[beetle] < 0,
                "Policy change physically dismounted incompatible gatherer");
        check(Math.hypot(g.fauna.mountX[beetle] - riderX, g.fauna.mountY[beetle] - riderY) < 0.1,
                "Dismounted beetle remained at rider's physical map coordinates");
    }

    private static void foundryFuelAndAlloys() throws Exception {
        Game g = new Game(0);
        initial(g);
        int f = build(g, Sites.FOUNDRY);
        build(g, Sites.DUMP);
        assign(g, JOB_CRAFTER);
        // Dökümhane şantiyesi tamamlanana kadar bekle
        run(g, 220);
        check(g.sites.built[f], "Foundry built for fuel test");

        // 1) Tüm yakıtı boşalt: Dökümhane yakıtsız durmalı ve bakır tüketilmemeli
        g.store.withdrawAcrossAll(RESOURCE_COAL, g.store.getTotalStoredAcrossAll(RESOURCE_COAL));
        g.store.withdrawAcrossAll(ITEM_FUEL, g.store.getTotalStoredAcrossAll(ITEM_FUEL));
        g.sites.fuelBuf[f] = 0;
        g.sites.inA[f] = 0;
        g.sites.outBuf[f] = 0;
        int copperBefore = g.store.getTotalStoredAcrossAll(RESOURCE_COPPER);
        run(g, 160);
        check(g.sites.noFuel[f], "Foundry flagged noFuel when coal and biofuel are empty");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_COPPER) == copperBefore,
                "No copper consumed without fuel");

        // 2) Biyoyakıt (ITEM_FUEL) verince üretim devam etmeli ve yakıt tüketilmeli
        g.store.deposit(0, ITEM_FUEL, 4);
        run(g, 360);
        int refinedTotal = g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER)
                + g.world.getCentralAltar().getCurrentOfferedAmount(ITEM_REFINED_COPPER);
        check(refinedTotal >= 2,
                "Foundry resumed smelting with biofuel (store=" + g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER)
                        + " altar=" + g.world.getCentralAltar().getCurrentOfferedAmount(ITEM_REFINED_COPPER)
                        + " slag=" + g.sites.slag[f] + " fuel=" + g.store.getTotalStoredAcrossAll(ITEM_FUEL)
                        + " inA=" + g.sites.inA[f] + " out=" + g.sites.outBuf[f] + ")");
        check(g.store.getTotalStoredAcrossAll(ITEM_FUEL) < 4, "Biofuel was consumed");

        // 3) Bronz (Bakır + Kalay), S2 + Çelik (Demir + Kömür), S3 + Kadim Alaşım (Bramit + Ramtin + 2 Yakıt)
        g.store.deposit(0, RESOURCE_COAL, 30);
        g.store.deposit(0, RESOURCE_TIN, 20);
        g.store.deposit(0, RESOURCE_IRON, 20);
        g.store.deposit(0, RESOURCE_BRAMIT, 20);
        g.store.deposit(0, RESOURCE_RAMTIN, 20);
        g.store.deposit(0, RESOURCE_MARBLE, 120);
        g.store.deposit(0, RESOURCE_BASALT, 120);

        // S1'de Çelik ve Kadim Alaşım kilitli olmalı
        check(!g.sites.setProduct(g, f, ITEM_STEEL), "Steel locked at foundry S1");
        check(!g.sites.setProduct(g, f, ITEM_ANCIENT_ALLOY), "Ancient alloy locked at foundry S1");

        // Bronz (S1)
        check(g.sites.setProduct(g, f, ITEM_BRONZE), "Select bronze recipe");
        run(g, 520);
        check(g.store.getTotalStoredAcrossAll(ITEM_BRONZE) >= 2, "Bronze produced");

        // Yükselt S1 -> S2 ve Çelik üret
        check(g.sites.upgrade(g, f) && g.sites.level[f] == 2, "Upgrade foundry to S2");
        check(!g.sites.setProduct(g, f, ITEM_ANCIENT_ALLOY), "Ancient alloy still locked at foundry S2");
        check(g.sites.setProduct(g, f, ITEM_STEEL), "Select steel recipe at S2");
        run(g, 520);
        check(g.store.getTotalStoredAcrossAll(ITEM_STEEL) >= 2, "Steel produced");

        // Yükselt S2 -> S3 ve Kadim Alaşım üret
        check(g.sites.upgrade(g, f) && g.sites.level[f] == 3, "Upgrade foundry to S3");
        check(g.sites.setProduct(g, f, ITEM_ANCIENT_ALLOY), "Select ancient alloy recipe at S3");
        // Tampon ve kayıt/yükleme doğrulaması
        g.sites.inA[f] = 2;
        g.sites.inB[f] = 2;
        g.sites.fuelBuf[f] = 2;
        Path file = Files.createTempFile(Path.of("build"), "foundry-", ".dat");
        try {
            GameSave.write(g, file);
            Game restored = GameSave.read(file);
            check(restored.sites.level[f] == 3 && restored.sites.product[f] == ITEM_ANCIENT_ALLOY
                    && restored.sites.inA[f] == 2 && restored.sites.inB[f] == 2 && restored.sites.fuelBuf[f] == 2,
                    "Foundry level, recipe and buffers restored from save");
        } finally {
            Files.deleteIfExists(file);
        }
        run(g, 400);
        check(g.store.getTotalStoredAcrossAll(ITEM_ANCIENT_ALLOY) >= 2, "Ancient alloy produced");
    }

    private static void patienceWrathAndFailState() throws Exception {
        // 1) Sabır geri sayımı, süre dolunca öfke darbeleri (korku dalgası, maden sarsıntısı, zorunlu kurban)
        Game g = new Game(0);
        int m = mine(g);
        g.mines.completeBuild(m);
        int startPatience = g.demand.maxPatienceTicks;
        check(startPatience == DivineDemand.patienceDurationForLevel(0) && g.demand.patienceTicks == startPatience,
                "Initial patience initialized for level 0");
        run(g, 100);
        check(g.demand.patienceTicks == startPatience - 100 && g.demand.wrath == 0,
                "Patience ticks down without wrath before deadline");

        // Süre sonuna sar
        g.demand.patienceTicks = 1;
        int fearBefore = g.people.fear[0];
        g.tick();
        check(g.demand.isOverdue() && g.demand.wrath == DivineDemand.WRATH_PER_STRIKE && g.demand.wrathStrikes == 1,
                "Overdue cycle triggers first wrath strike");
        check(g.people.fear[0] > fearBefore, "Wrath strike sends fear wave to Yuggs");
        check(g.hazard[m] != 0 && g.downtime[m] >= 120, "Wrath strike triggers mine tremor");

        // 2. darbe -> wrath >= 40 ve zorunlu kurban talebi
        int sacBefore = g.demand.sacrifices;
        run(g, DivineDemand.WRATH_INTERVAL_TICKS);
        check(g.demand.wrath == DivineDemand.WRATH_PER_STRIKE * 2 && g.demand.wrathStrikes == 2,
                "Second wrath strike escalates wrath");
        check(g.demand.forcedSacrifices == 1 && g.demand.sacrifices == sacBefore + 1,
                "High wrath demands mandatory sacrifice");

        // Zorunlu kurban verilince öfke bir miktar düşmeli
        int wrathBeforeSac = g.demand.wrath;
        check(g.sacrifice(), "Mandatory sacrifice accepted");
        check(g.demand.wrath == wrathBeforeSac - 10, "Sacrifice soothes wrath slightly");

        // GameSave gidiş-dönüş (yeni alanların korunması)
        Path file = Files.createTempFile(Path.of("build"), "wrath-", ".dat");
        try {
            GameSave.write(g, file);
            Game restored = GameSave.read(file);
            check(restored.demand.patienceTicks == g.demand.patienceTicks
                    && restored.demand.maxPatienceTicks == g.demand.maxPatienceTicks
                    && restored.demand.wrath == g.demand.wrath
                    && restored.demand.wrathStrikes == g.demand.wrathStrikes
                    && restored.demand.forcedSacrifices == g.demand.forcedSacrifices
                    && restored.gameOver == g.gameOver
                    && restored.defeatReason == g.defeatReason
                    && restored.collapseTicks == g.collapseTicks,
                    "Wrath and patience fields preserved in GameSave");
        } finally {
            Files.deleteIfExists(file);
        }

        // Eski GameSave uyumluluğu (maxPatienceTicks == 0)
        Path legacyFile = Files.createTempFile(Path.of("build"), "legacy-patience-", ".dat");
        try {
            Game old = new Game(1);
            old.demand.maxPatienceTicks = 0;
            old.demand.patienceTicks = 0;
            old.demand.wrath = 0;
            GameSave.write(old, legacyFile);
            Game migrated = GameSave.read(legacyFile);
            check(migrated.demand.maxPatienceTicks == DivineDemand.patienceDurationForLevel(0)
                    && migrated.demand.patienceTicks == migrated.demand.maxPatienceTicks
                    && !migrated.gameOver,
                    "Legacy save initializes valid patience without immediate overdue");
        } finally {
            Files.deleteIfExists(legacyFile);
        }

        // Sunu tamamlanınca sabır sıfırlanmalı ve öfke kısmen azalmalı
        int wrathBeforeCycle = g.demand.wrath;
        g.world.getCentralAltar().offerMaterial(RESOURCE_COPPER, g.demand.quota[RESOURCE_COPPER]);
        g.tick();
        check(g.demand.level() == 1
                && g.demand.patienceTicks == DivineDemand.patienceDurationForLevel(1)
                && g.demand.wrath == Math.max(0, wrathBeforeCycle - 35)
                && g.demand.forcedSacrifices == 0
                && g.demand.hasPendingBlessingChoice(),
                "Completing cycle resets patience, cools wrath and offers blessing choices");

        // 2) Öfke tükenişi -> DEFEAT_LORD_WRATH
        Game wrathLose = new Game(0);
        wrathLose.demand.patienceTicks = 0;
        wrathLose.demand.wrathCooldownTicks = 1;
        wrathLose.demand.wrath = DivineDemand.MAX_WRATH - DivineDemand.WRATH_PER_STRIKE;
        wrathLose.tick();
        check(wrathLose.gameOver && wrathLose.defeatReason == Game.DEFEAT_LORD_WRATH,
                "Max wrath triggers defeat");
        long frozenTime = wrathLose.time;
        run(wrathLose, 50);
        check(wrathLose.time == frozenTime, "Simulation stops after defeat");

        // 3) İtaat çöküşü -> DEFEAT_OBEDIENCE_COLLAPSE
        Game obedLose = new Game(0);
        obedLose.obedience = 0;
        for (int i = 0; i < obedLose.people.getYuggCount(); i++) {
            obedLose.people.hunger[i] = 100;
            obedLose.people.fear[i] = 100;
            obedLose.people.energy[i] = 0;
        }
        obedLose.store.withdrawAcrossAll(RESOURCE_WILD_MUSHROOM, obedLose.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM));
        run(obedLose, Game.OBEDIENCE_COLLAPSE_TICKS + 10);
        check(obedLose.gameOver && obedLose.defeatReason == Game.DEFEAT_OBEDIENCE_COLLAPSE,
                "Sustained obedience collapse triggers defeat");

        // 4) yuggCount > 3 ölümsüzlük korumasının kalkması: <= 3 Yugg kaçarak 0'a inebilmeli -> DEFEAT_COLONY_EXTINCT
        Game extinct = new Game(2);
        extinct.demand.sacrifices = 100;
        while (extinct.people.getYuggCount() > 3) {
            check(extinct.sacrifice(), "Sacrifice down to 3 Yuggs");
        }
        check(extinct.people.getYuggCount() == 3, "Three Yuggs left before test");
        extinct.store.withdrawAcrossAll(RESOURCE_WILD_MUSHROOM, extinct.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM));
        extinct.obedience = 50;
        for (int i = 0; i < 3; i++) {
            extinct.people.hunger[i] = 100;
            extinct.people.fear[i] = 100;
            extinct.people.energy[i] = 0;
            extinct.people.mood[i] = YuggColonyManager.MAD;
            extinct.people.obedience[i] = 0;
        }
        // Yalnızca kaçış mekaniği ile 3 -> 0 düşüşünü doğrula (itaat çöküşü süresini uzatarak)
        boolean fledBelowThree = false;
        for (int t = 0; t < 4000 && !extinct.gameOver; t++) {
            extinct.collapseTicks = 0;
            extinct.tick();
            if (extinct.people.getYuggCount() < 3) fledBelowThree = true;
        }
        check(fledBelowThree && extinct.people.getYuggCount() == 0
                && extinct.gameOver && extinct.defeatReason == Game.DEFEAT_COLONY_EXTINCT,
                "Last 3 MAD Yuggs can flee removing immortality guard and causing extinction defeat");

        // 5) Son Yugg'un kurban edilmesi -> DEFEAT_COLONY_EXTINCT (<= 3 sınırı kalktı)
        Game sacExtinct = new Game(2);
        sacExtinct.demand.sacrifices = 20;
        while (sacExtinct.people.getYuggCount() > 0) {
            check(sacExtinct.sacrifice(), "Sacrifice permitted down to last Yugg");
        }
        check(sacExtinct.gameOver && sacExtinct.defeatReason == Game.DEFEAT_COLONY_EXTINCT,
                "Sacrificing last Yugg causes extinction defeat");

        // 6) Temiz yeni oyun
        Game fresh = new Game(0);
        check(!fresh.gameOver && fresh.defeatReason == Game.DEFEAT_NONE && fresh.collapseTicks == 0
                && fresh.demand.wrath == 0 && fresh.demand.patienceTicks == fresh.demand.maxPatienceTicks
                && fresh.people.getYuggCount() == 12,
                "Fresh game starts cleanly without leftover defeat state");
    }

    private static void lordMechanicsAndEvents() throws Exception {
        // 1) Korhan (Savaş Lordu): hızlı döküm, 2× cüruf, yüksek maden verimi, ağır kaza
        Game korhan = new Game(DivineDemand.LORD_KORHAN);
        check(korhan.hasActiveLordEvent() && korhan.eventTitle.contains("Korhan"),
                "Korhan starts with intro lord event card");
        check(Sites.slagPerSmelt(DivineDemand.LORD_KORHAN) == 2
                && Sites.slagPerSmelt(DivineDemand.LORD_TASATA) == 1
                && Sites.slagPerSmelt(DivineDemand.LORD_MORYA) == 1,
                "Korhan produces double slag per smelt");
        korhan.dismissLordEvent();
        check(!korhan.hasActiveLordEvent(), "Event card can be dismissed");

        // Korhan maden verimi karşılaştırması (Taşata'ya göre daha yüksek)
        Game tasataMine = new Game(DivineDemand.LORD_TASATA);
        int km = mine(korhan);
        int tm = mine(tasataMine);
        korhan.mines.completeBuild(km);
        tasataMine.mines.completeBuild(tm);
        korhan.mines.onWorkerAssignedToTunnel(km, 0);
        korhan.mines.onWorkerEnteredTunnel(km, 0);
        tasataMine.mines.onWorkerAssignedToTunnel(tm, 0);
        tasataMine.mines.onWorkerEnteredTunnel(tm, 0);
        for (int t = 0; t < 120; t++) {
            korhan.mines.updateTick(korhan.downtime, korhan.demand.lord, false);
            tasataMine.mines.updateTick(tasataMine.downtime, tasataMine.demand.lord, false);
        }
        check(korhan.mines.getTotalReserveInMine(km) > tasataMine.mines.getTotalReserveInMine(tm),
                "Korhan mines yield more ore than Taşata under identical setup");

        // Korhan S1 maden kazası testi (daha erken ve korku dalgası + olay kartı)
        korhan.time = 599;
        korhan.rng.setSeed(1L);
        int fearBeforeAcc = korhan.people.fear[0];
        boolean triggeredKorhanHazard = false;
        for (int attempt = 0; attempt < 20 && !triggeredKorhanHazard; attempt++) {
            korhan.time = 599;
            korhan.downtime[km] = 0;
            korhan.hazard[km] = 0;
            korhan.tick();
            if (korhan.hazard[km] != 0) triggeredKorhanHazard = true;
        }
        check(triggeredKorhanHazard && korhan.hasActiveLordEvent() && korhan.eventTitle.contains("Maden Kazası")
                && korhan.people.fear[0] >= fearBeforeAcc,
                "Korhan can trigger S1 mine accident with event card and fear wave");

        // Korhan dökümhane süresi (24 tick)
        initial(korhan);
        check(korhan.hasActiveLordEvent() && korhan.eventTitle.equals(DivineDemand.cycleTitle(DivineDemand.LORD_KORHAN, 1)),
                "Cycle completion triggers Korhan event card");
        int kf = build(korhan, Sites.FOUNDRY);
        run(korhan, 220);
        check(korhan.sites.built[kf], "Korhan foundry built");
        korhan.sites.inA[kf] = 4;
        korhan.sites.fuelBuf[kf] = 2;
        korhan.sites.slag[kf] = 0;
        assign(korhan, JOB_CRAFTER);
        int copperBeforeSmelt = korhan.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER);
        run(korhan, 120);
        check(korhan.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER) >= copperBeforeSmelt + 2
                || korhan.sites.slag[kf] >= 2, "Korhan foundry smelts rapidly and emits 2x slag");

        // 2) Taşata (Anıt Lordu): barınma, itaat, 3 blok verimi, devasa blok + yapı kotası
        Game tasata = new Game(DivineDemand.LORD_TASATA);
        check(tasata.beds() == 18, "Taşata base housing is 18");
        check(Sites.outputCount(Sites.CUTTER, ITEM_BASALT_BLOCK, 1, DivineDemand.LORD_TASATA) == 3,
                "Taşata cutter outputs 3 basalt blocks");
        initial(tasata);
        check(tasata.demand.structureQuota == 3 && tasata.demand.quota[ITEM_BASALT_BLOCK] == 54
                && tasata.demand.quota[RESOURCE_MARBLE] == 70,
                "Taşata demands basalt blocks, marble and monument structure quota from cycle 1");
        // Malzeme kotaları dolsa bile yapı kotası dolmadan sunu tamamlanmamalı
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
            if (tasata.demand.quota[k] > 0) tasata.world.getCentralAltar().offerMaterial(k, tasata.demand.quota[k]);
        }
        run(tasata, 5);
        check(tasata.demand.level() == 1 && tasata.demand.percent() < 100 && tasata.demand.structuresRemaining() == 3,
                "Taşata cycle waits for structure quota even when materials are filled");
        int th = build(tasata, Sites.HOME);
        int ts = build(tasata, Sites.SHRINE);
        run(tasata, 350);
        check(tasata.sites.built[th] && tasata.sites.built[ts], "Taşata built Home and Shrine");
        check(tasata.beds() == 36, "Taşata home adds 18 beds");
        check(tasata.demand.level() == 2, "Completing structure quota advances Taşata cycle");

        // İtaat avantajı: aynı başlangıç koşullarında Taşata > Korhan > Morya (yüksek korku altında)
        Game oKorhan = new Game(DivineDemand.LORD_KORHAN);
        Game oTasata = new Game(DivineDemand.LORD_TASATA);
        Game oMorya = new Game(DivineDemand.LORD_MORYA);
        for (Game gg : new Game[]{oKorhan, oTasata, oMorya}) {
            for (int i = 0; i < gg.people.getYuggCount(); i++) gg.people.fear[i] = 40;
            gg.people.needs(gg);
        }
        check(oTasata.obedience > oKorhan.obedience && oKorhan.obedience > oMorya.obedience,
                "Taşata has highest obedience and Morya suffers sharpest fear penalty");

        // 3) Morya (Ritüel Lordu): mantar/imbik bonusu, gönüllü Kan Mucizesi, korku, sabır durması
        Game morya = new Game(DivineDemand.LORD_MORYA);
        check(Sites.outputCount(Sites.FARM, RESOURCE_WILD_MUSHROOM, 1, DivineDemand.LORD_MORYA) == 9
                && Sites.outputCount(Sites.STILL, ITEM_MUSHROOM_LIQUOR, 1, DivineDemand.LORD_MORYA) == 3,
                "Morya boosts farm mushrooms and still potions");
        check(morya.demand.sacrificesLeft() == 0, "Morya starts with no mandatory sacrifice at cycle 0");
        int patienceBeforeMiracle = morya.demand.patienceTicks;
        int fearBeforeMiracle = morya.people.fear[0];
        check(morya.sacrifice(), "Morya permits voluntary sacrifice for Blood Miracle");
        check(morya.isMiracleActive() && morya.miracleTicks == Game.MIRACLE_DURATION_TICKS,
                "Voluntary sacrifice activates 30s Blood Miracle");
        check(morya.people.fear[0] >= fearBeforeMiracle + 14, "Blood Miracle spreads fear wave");
        check(morya.hasActiveLordEvent() && morya.eventTitle.equals("Kan Mucizesi"),
                "Blood Miracle triggers ritual event card");
        run(morya, 40);
        check(morya.demand.patienceTicks == patienceBeforeMiracle,
                "Blood Miracle pauses patience countdown");

        // 4) Sabır uyarısı ve öfke olay kartları
        morya.miracleTicks = 0;
        morya.demand.patienceTicks = 601;
        morya.tick();
        check(morya.hasActiveLordEvent() && morya.eventTitle.contains("Sabırsızlanıyor"),
                "Patience 30s warning triggers lord event card");
        morya.demand.patienceTicks = 1;
        morya.tick();
        check(morya.hasActiveLordEvent() && morya.eventTitle.contains("Öfkesi"),
                "Wrath strike triggers lord event card");

        // 5) GameSave gidiş-dönüş ve legacy uyumluluğu
        Path saveFile = Files.createTempFile(Path.of("build"), "lords-32-", ".dat");
        try {
            morya.miracleTicks = 250;
            morya.demand.structureQuota = 5;
            morya.demand.builtStructures = 3;
            GameSave.write(morya, saveFile);
            Game loaded = GameSave.read(saveFile);
            check(loaded.miracleTicks == 250
                    && loaded.demand.structureQuota == 5
                    && loaded.demand.builtStructures == 3
                    && loaded.eventTitle.equals(morya.eventTitle)
                    && loaded.eventBody.equals(morya.eventBody)
                    && loaded.eventEffect.equals(morya.eventEffect)
                    && loaded.eventTone == morya.eventTone
                    && loaded.eventUntil == morya.eventUntil,
                    "Lord mechanics and event card fields persist through GameSave");
        } finally {
            Files.deleteIfExists(saveFile);
        }

        Path legacyFile = Files.createTempFile(Path.of("build"), "lords-legacy-", ".dat");
        try {
            Game legacy = new Game(DivineDemand.LORD_MORYA);
            legacy.eventTitle = null;
            legacy.eventBody = null;
            legacy.eventEffect = null;
            legacy.news = null;
            GameSave.write(legacy, legacyFile);
            Game migrated = GameSave.read(legacyFile);
            check(migrated.eventTitle != null && migrated.eventBody != null
                    && migrated.eventEffect != null && migrated.news != null
                    && !migrated.hasActiveLordEvent(),
                    "Legacy save migrates null event/news strings safely");
        } finally {
            Files.deleteIfExists(legacyFile);
        }
    }

    private static void blessingsAndPacing() throws Exception {
        // 1) Tempo eğrisi: artan sabır bütçesi (20-40 dk hedefi)
        int totalPatience = 0;
        for (int n = 0; n < DivineDemand.ASCENSION; n++) {
            int p = DivineDemand.patienceDurationForLevel(n);
            if (n > 0) check(p > DivineDemand.patienceDurationForLevel(n - 1), "Patience scales upward at cycle " + n);
            totalPatience += p;
        }
        check(totalPatience >= 36000 && totalPatience <= 54000,
                "Total 6-cycle patience budget in 30-45 min range: " + totalPatience);

        // 2) 3 farklı yoldan 3 kart sunulması, tekrar/geçersiz seçim reddi, sonraki döngüde tekrarlanmama
        Game g = new Game(DivineDemand.LORD_KORHAN);
        g.demand.offerBlessingChoices(g.rng, 1);
        check(g.demand.hasPendingBlessingChoice() && g.demand.getPendingChoiceCount() == 3,
                "Offered 3 blessing choices");
        int seenPaths = 0;
        for (int i = 0; i < 3; i++) {
            byte id = g.demand.getPendingChoice(i);
            check(Blessings.isValid(id), "Valid card ID " + id);
            seenPaths |= (1 << Blessings.PATH[id]);
        }
        check(seenPaths == 0b111, "Choices cover all 3 strategic paths");
        check(!g.chooseBlessing((byte) 99), "Invalid blessing ID rejected");

        byte firstPick = g.demand.getPendingChoice(0);
        check(g.chooseBlessing(firstPick), "Picked first blessing");
        check(g.demand.hasBlessing(firstPick) && !g.demand.hasPendingBlessingChoice()
                && g.demand.getChosenBlessingCount() == 1, "Blessing recorded and choice cleared");
        check(!g.chooseBlessing(firstPick), "Duplicate pick rejected");

        // İkinci teklif turunda seçilen kart tekrar gelmemeli
        g.demand.offerBlessingChoices(g.rng, 2);
        for (int i = 0; i < g.demand.getPendingChoiceCount(); i++) {
            check(g.demand.getPendingChoice(i) != firstPick, "Chosen card is never offered again");
        }

        // 3) Somut mekanik etkiler (12 kart)
        // DEEP_VAULTS + PREFAB_MASONRY + SEISMIC_SUPPORTS + LORD_FAVOR
        Game mods = new Game(DivineDemand.LORD_KORHAN);
        int capBefore = mods.store.getCapacity(0);
        int upStoreBefore = mods.store.getEffectiveUpgradeCost((byte) 1);
        int siteCostBefore = mods.siteBuildCost(Sites.FOUNDRY);
        int mineUpBefore = mods.mines.getEffectiveUpgradeBasaltCost((byte) 1);
        mods.demand.pendingChoices[0] = Blessings.DEEP_VAULTS;
        mods.demand.pendingChoices[1] = Blessings.PREFAB_MASONRY;
        mods.demand.pendingChoices[2] = Blessings.SEISMIC_SUPPORTS;
        mods.demand.pendingChoiceCount = 3;
        check(mods.chooseBlessing(Blessings.DEEP_VAULTS), "Select DEEP_VAULTS");
        check(mods.store.getCapacity(0) == capBefore * 140 / 100, "DEEP_VAULTS expands storage by 40%");
        check(mods.store.getEffectiveUpgradeCost((byte) 1) < upStoreBefore, "DEEP_VAULTS discounts storage upgrade");

        mods.demand.pendingChoices[0] = Blessings.PREFAB_MASONRY;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.PREFAB_MASONRY), "Select PREFAB_MASONRY");
        check(mods.siteBuildCost(Sites.FOUNDRY) == siteCostBefore * 80 / 100, "PREFAB_MASONRY discounts site cost");
        check(mods.storageBuildCost() < StorageManager.BUILD_STORAGE_COST, "PREFAB_MASONRY discounts storage build cost");
        check(mods.mineBuildCost() < MineManager.getBuildMineMarbleCost(), "PREFAB_MASONRY discounts mine build cost");

        mods.demand.pendingChoices[0] = Blessings.SEISMIC_SUPPORTS;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.SEISMIC_SUPPORTS), "Select SEISMIC_SUPPORTS");
        check(mods.mines.getEffectiveUpgradeBasaltCost((byte) 1) < mineUpBefore, "SEISMIC_SUPPORTS discounts mine upgrade");

        // LORD_FAVOR
        mods.demand.wrath = 40;
        int patBefore = mods.demand.maxPatienceTicks;
        mods.demand.pendingChoices[0] = Blessings.LORD_FAVOR;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.LORD_FAVOR), "Select LORD_FAVOR");
        check(mods.demand.maxPatienceTicks == patBefore * 125 / 100 && mods.demand.wrath == 20,
                "LORD_FAVOR extends patience by 25% and reduces wrath by 20");

        // BLOOD_FRENZY (Korhan -> 20 sn coşku, Morya -> 45 sn / +8 korku)
        mods.demand.pendingChoices[0] = Blessings.BLOOD_FRENZY;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.BLOOD_FRENZY), "Select BLOOD_FRENZY on Korhan");
        check(mods.isMiracleActive() && mods.miracleDurationTicks == 400 && mods.miracleTicks == 400,
                "BLOOD_FRENZY triggers 20s frenzy for non-Morya lords");

        Game moryaFrenzy = new Game(DivineDemand.LORD_MORYA);
        moryaFrenzy.demand.pendingChoices[0] = Blessings.BLOOD_FRENZY;
        moryaFrenzy.demand.pendingChoiceCount = 1;
        check(moryaFrenzy.chooseBlessing(Blessings.BLOOD_FRENZY), "Select BLOOD_FRENZY on Morya");
        int fearBeforeFrenzy = moryaFrenzy.people.fear[0];
        check(moryaFrenzy.sacrifice(), "Morya voluntary sacrifice with BLOOD_FRENZY");
        check(moryaFrenzy.miracleDurationTicks == 900 && moryaFrenzy.miracleTicks == 900
                && moryaFrenzy.people.fear[0] == fearBeforeFrenzy + 8,
                "Morya BLOOD_FRENZY gives 45s miracle and reduced fear (+8)");

        // BLAST_FURNACE & CLEAN_SMELTING & BOUNTIFUL_SPORES & SANCTUARY_HYMN & DEEP_DRILLS
        check(Sites.slagLimit(mods) == 4, "Default slag limit is 4");
        mods.demand.pendingChoices[0] = Blessings.BLAST_FURNACE;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.BLAST_FURNACE) && Sites.slagLimit(mods) == 6,
                "BLAST_FURNACE raises slag limit to 6");

        mods.demand.pendingChoices[0] = Blessings.CLEAN_SMELTING;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.CLEAN_SMELTING), "Select CLEAN_SMELTING");
        check(Sites.outputCount(Sites.FOUNDRY, ITEM_REFINED_COPPER, mods) == 3,
                "CLEAN_SMELTING adds +1 foundry output");
        check(mods.sites.nextSmeltSlag(mods) == 1, "CLEAN_SMELTING halves Korhan slag (2 -> 1)");

        mods.demand.pendingChoices[0] = Blessings.BOUNTIFUL_SPORES;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.BOUNTIFUL_SPORES), "Select BOUNTIFUL_SPORES");
        check(Sites.outputCount(Sites.FARM, RESOURCE_WILD_MUSHROOM, mods) == 12,
                "BOUNTIFUL_SPORES doubles farm output");

        Game hymnGame = new Game(DivineDemand.LORD_KORHAN);
        hymnGame.sites.count[Sites.HOME] = 1;
        int bedsBefore = hymnGame.beds();
        hymnGame.demand.pendingChoices[0] = Blessings.SANCTUARY_HYMN;
        hymnGame.demand.pendingChoiceCount = 1;
        check(hymnGame.chooseBlessing(Blessings.SANCTUARY_HYMN), "Select SANCTUARY_HYMN");
        check(hymnGame.beds() == bedsBefore + 6, "SANCTUARY_HYMN adds +6 beds per home");

        // DEEP_DRILLS hız karşılaştırması
        Game baseMine = new Game(DivineDemand.LORD_TASATA);
        Game drillMine = new Game(DivineDemand.LORD_TASATA);
        drillMine.demand.pendingChoices[0] = Blessings.DEEP_DRILLS;
        drillMine.demand.pendingChoiceCount = 1;
        check(drillMine.chooseBlessing(Blessings.DEEP_DRILLS), "Select DEEP_DRILLS");
        int mBase = mine(baseMine), mDrill = mine(drillMine);
        baseMine.mines.completeBuild(mBase);
        drillMine.mines.completeBuild(mDrill);
        baseMine.mines.onWorkerAssignedToTunnel(mBase, 0);
        baseMine.mines.onWorkerEnteredTunnel(mBase, 0);
        drillMine.mines.onWorkerAssignedToTunnel(mDrill, 0);
        drillMine.mines.onWorkerEnteredTunnel(mDrill, 0);
        for (int t = 1; t <= 400; t++) {
            baseMine.mines.updateTick(baseMine.downtime, baseMine.demand.lord, false, t, false);
            drillMine.mines.updateTick(drillMine.downtime, drillMine.demand.lord, false, t, true);
        }
        check(drillMine.mines.getTotalReserveInMine(mDrill) > baseMine.mines.getTotalReserveInMine(mBase),
                "DEEP_DRILLS speeds up mine extraction");

        // 4) GameSave gidiş-dönüş (seçili lütuflar + bekleyen kartlar + senkron bonuslar)
        mods.demand.offerBlessingChoices(mods.rng, 2);
        Path saveFile = Files.createTempFile(Path.of("build"), "blessings-", ".dat");
        try {
            GameSave.write(mods, saveFile);
            Game loaded = GameSave.read(saveFile);
            check(loaded.demand.blessingMask == mods.demand.blessingMask
                    && loaded.demand.getChosenBlessingCount() == mods.demand.getChosenBlessingCount()
                    && loaded.demand.getPendingChoiceCount() == mods.demand.getPendingChoiceCount()
                    && loaded.store.getCapacity(0) == mods.store.getCapacity(0)
                    && loaded.siteBuildCost(Sites.FOUNDRY) == mods.siteBuildCost(Sites.FOUNDRY)
                    && loaded.mines.getEffectiveUpgradeBasaltCost((byte) 1) == mods.mines.getEffectiveUpgradeBasaltCost((byte) 1)
                    && loaded.miracleDurationTicks == mods.miracleDurationTicks,
                    "Blessing selections, pending cards and derived bonuses persist in GameSave");
        } finally {
            Files.deleteIfExists(saveFile);
        }

        // 5) Eski GameSave göç uyumluluğu
        Path legacyFile = Files.createTempFile(Path.of("build"), "blessings-legacy-", ".dat");
        try {
            Game legacy = new Game(DivineDemand.LORD_TASATA);
            legacy.demand.chosenBlessings = null;
            legacy.demand.pendingChoices = null;
            legacy.demand.blessingMask = 0;
            legacy.miracleDurationTicks = 0;
            GameSave.write(legacy, legacyFile);
            Game migrated = GameSave.read(legacyFile);
            check(migrated.demand.chosenBlessings != null && migrated.demand.pendingChoices != null
                    && !migrated.demand.hasPendingBlessingChoice()
                    && migrated.demand.getChosenBlessingCount() == 0
                    && migrated.miracleDurationTicks == Game.MIRACLE_DURATION_TICKS,
                    "Legacy save migrates missing blessing arrays safely");
        } finally {
            Files.deleteIfExists(legacyFile);
        }
    }

    private static boolean hasEvent(WorldEvents ev, byte kind) {
        for (int i = 0; i < ev.size(); i++) {
            if (ev.kind(i) == kind) return true;
        }
        return false;
    }

    private static void testWorldEventsAndSerialization() throws Exception {
        // 1) Ring buffer üst limiti (CAPACITY) taşma olmadan korunmalı
        WorldEvents buf = new WorldEvents();
        for (int i = 0; i < 320; i++) {
            buf.push(WorldEvents.EVT_DELIVERY, i, i + 0.5f, RESOURCE_COPPER, i, 0);
        }
        check(buf.size() == WorldEvents.CAPACITY, "WorldEvents bounded at CAPACITY");
        check(buf.amount(0) == 320 - WorldEvents.CAPACITY && buf.amount(buf.size() - 1) == 319,
                "WorldEvents keeps newest events in FIFO order");
        buf.clear();
        check(buf.isEmpty() && buf.size() == 0, "WorldEvents clears cleanly");

        // 2) Gerçek oyun akışında olaylar tetiklenmeli (sunu, döngü, teslimat, harcama, üretim, kurban, öfke/kaza)
        Game g = new Game(DivineDemand.LORD_KORHAN);
        check(g.events().isEmpty(), "Initial deposits do not emit frame-0 events");
        assign(g, JOB_HAUL_TO_ALTAR);
        assign(g, JOB_HAUL_TO_ALTAR);
        boolean sawOffer = false, sawCycle = false;
        for (int t = 0; t < 420 && g.demand.level() == 0; t++) {
            g.tick();
            if (hasEvent(g.events(), WorldEvents.EVT_ALTAR_OFFER)) sawOffer = true;
            if (hasEvent(g.events(), WorldEvents.EVT_CYCLE_COMPLETE)) sawCycle = true;
        }
        check(sawOffer && sawCycle, "Altar offer and cycle completion emit events");
        g.events().clear();

        // Lütuf seçimi ve üretim/teslimat/harcama olayları
        check(g.chooseBlessing(g.demand.getPendingChoice(0)), "Choose blessing for event check");
        check(hasEvent(g.events(), WorldEvents.EVT_ALTAR_OFFER), "Blessing choice emits altar burst event");
        g.events().clear();

        int foundry = build(g, Sites.FOUNDRY);
        assign(g, JOB_CRAFTER);
        assign(g, JOB_GATHER_COPPER);
        boolean sawSpend = false, sawCraft = false, sawDelivery = false;
        for (int t = 0; t < 1200 && !(sawSpend && sawCraft && sawDelivery); t++) {
            g.tick();
            if (hasEvent(g.events(), WorldEvents.EVT_SPEND)) sawSpend = true;
            if (hasEvent(g.events(), WorldEvents.EVT_CRAFT_DONE)) sawCraft = true;
            if (hasEvent(g.events(), WorldEvents.EVT_DELIVERY)) sawDelivery = true;
        }
        check(sawSpend && sawCraft && sawDelivery,
                "Construction spend (" + sawSpend + "), craft done (" + sawCraft + ") and delivery (" + sawDelivery + ") emit events");
        check(g.sites.built[foundry], "Foundry was built during event check");
        g.events().clear();

        // Kurban + Lord öfkesi / maden kazası olayları
        g.store.deposit(0, RESOURCE_MARBLE, 20);
        g.store.deposit(0, RESOURCE_BASALT, 20);
        int m = mine(g);
        check(m == 0, "Mine blueprint created");
        g.mines.completeBuild(m);
        g.demand.wrath = 40;
        g.demand.sacrifices = 1;
        check(g.sacrifice(), "Sacrifice emits event");
        check(hasEvent(g.events(), WorldEvents.EVT_SACRIFICE), "EVT_SACRIFICE emitted");
        g.events().clear();

        g.demand.patienceTicks = 1;
        g.tick();
        check(hasEvent(g.events(), WorldEvents.EVT_LORD_WRATH) && hasEvent(g.events(), WorldEvents.EVT_MINE_HAZARD),
                "Wrath strike emits EVT_LORD_WRATH and EVT_MINE_HAZARD");

        // 3) GameSave sonrası transient events() null olmamalı ve kullanılabilir olmalı
        Path saveFile = Files.createTempFile(Path.of("build"), "events-", ".dat");
        try {
            GameSave.write(g, saveFile);
            Game loaded = GameSave.read(saveFile);
            check(loaded.events() != null && loaded.events().isEmpty(), "Deserialized game starts with clean WorldEvents");
            loaded.emit(WorldEvents.EVT_BUILD_COMPLETE, 32.5f, 32.5f, RESOURCE_NONE, 0, 1);
            check(loaded.events().size() == 1 && loaded.events().kind(0) == WorldEvents.EVT_BUILD_COMPLETE,
                    "Deserialized game WorldEvents accepts events");
        } finally {
            Files.deleteIfExists(saveFile);
        }
    }

    public static void main(String[] args) throws Exception {
        for(int i=0;i<3;i++)campaign(i);
        productionAndSave();
        transport();
        workshopAndHazard();
        life();
        multiStorageUpgradeAndDemolish();
        physicalNeedsAndSlag();
        pathfindingAndPhysicalMounts();
        foundryFuelAndAlloys();
        patienceWrathAndFailState();
        lordMechanicsAndEvents();
        blessingsAndPacing();
        testWorldEventsAndSerialization();
        System.out.println("CampaignTest: "+tests+" checks passed");
    }
}

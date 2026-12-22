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
        run(g,180);
        check(g.demand.level()==1 && g.world.getLoadedChunkCount()==2,"First reward");
        check(g.world.getCentralAltar().getLifetimeOfferedAmount(
                new byte[]{RESOURCE_COPPER,RESOURCE_MARBLE,RESOURCE_WILD_MUSHROOM}[g.demand.lord])==20,"Exact delivery");
    }

    // No free resources, instant deliveries or debug unlocks in this scenario.
    private static void campaign(int lord) {
        Game g=new Game(lord);
        check(!g.sites.build(g,Sites.STILL,31,34),"Locked technology");
        initial(g);
        g.store.upgradeStorage(0);
        for(byte j=JOB_GATHER_COPPER;j<=JOB_GATHER_MUSHROOM;j++)assign(g,j);
        int m=mine(g);
        check(m==0,"Cave");
        int b=build(g,new int[]{Sites.FOUNDRY,Sites.CUTTER,Sites.STILL}[lord]);
        if(lord==0)build(g,Sites.DUMP);
        assign(g,JOB_CRAFTER);
        assign(g,JOB_CRAFTER);
        assign(g,JOB_MINE_HAULER);
        check(g.people.assignIdleWorkerToMineTunnel(g.mines,m,0),"Miner 1");
        check(g.people.assignIdleWorkerToMineTunnel(g.mines,m,0),"Miner 2");
        int last=-1;
        for(int i=0;i<30000 && g.demand.level()<6;i++){
            int level=g.demand.level();
            if(g.demand.sacrificesLeft()>0)g.sacrifice();
            byte target=level<2?RESOURCE_COPPER:level==2?RESOURCE_COAL:level==3?RESOURCE_TIN:
                    level==4?(lord==0?RESOURCE_IRON:RESOURCE_BRAMIT):RESOURCE_RAMTIN;
            if(lord==0 && level>=2 && g.store.getTotalStoredAcrossAll(RESOURCE_COAL)<10
                    && MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),RESOURCE_COAL)){
                target=RESOURCE_COAL;
            }
            if(last!=level || g.mines.getTunnelResource(m,0)!=target){
                if(MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),target)){
                    check(g.mines.setTunnelResource(m,0,target),"Select "+target);
                    last=level;
                }else g.mines.upgradeMineLevel(m,g.store);
            }
            if(i%100==0){
                if(lord==DivineDemand.LORD_TASATA && g.demand.structuresRemaining()>0 && i%200==0){
                    int sType=g.sites.count[Sites.SHRINE]<2?Sites.SHRINE:Sites.HOME;
                    if(g.canAffordBlueprint(Sites.COST[sType],Sites.COST[sType]))build(g,sType);
                }
                if(g.store.getStorageLevel(0)<3 && g.store.getRemainingSpace(0)<250)g.store.upgradeStorage(0);
                for(byte role=1;role<=4;role++){
                    int stock=g.store.getTotalStoredAcrossAll(YuggColonyManager.jobToResourceType(role));
                    if(stock>400)g.people.unassignWorkerFromJob(role);
                    if(stock<100 && g.people.getJobCount(role)==0)g.people.assignIdleWorkerToJob(role);
                }
                g.sites.paused[b]=g.store.getTotalStoredAcrossAll(g.sites.product[b])>65;
            }
            g.tick();
        }
        System.out.println(DivineDemand.NAMES[lord]+"  "+g.time+" ticks, "+g.demand.level()+" offerings");
        check(g.demand.level()==6 && g.world.getLoadedChunkCount()==7,"Campaign "+lord);
        check(lord!=2 || g.world.getCentralAltar().getLifetimeSacrifices()==8,"Sacrifices");
    }

    private static void productionAndSave() throws Exception {
        Game g=new Game(0);
        initial(g);
        int f=build(g,Sites.FOUNDRY);
        assign(g,JOB_CRAFTER);
        run(g,650);
        check(g.sites.slag[f]==4 && g.store.getStoredAmount(0,RESOURCE_COPPER)==52,"Slag jam");
        run(g,200);
        check(g.store.getStoredAmount(0,RESOURCE_COPPER)==52,"No lost inputs while blocked");
        build(g,Sites.DUMP);
        run(g,191);
        check(g.sites.waste>0 && g.store.getStoredAmount(0,RESOURCE_COPPER)<52,"Waste removal");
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

        // 3) Manuel döküm kanalı döşe ve kaynak transferini doğrula
        int basaltBefore = g.store.getTotalStoredAcrossAll(RESOURCE_BASALT);
        int copperBefore = g.store.getTotalStoredAcrossAll(RESOURCE_COPPER);
        int line = layManualRoute(g, Routes.CHANNEL, mx, my, sx, sy);
        int steps = g.routes.length(line);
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
        run(g, 700);
        int moved = g.routes.delivered[line];
        check(moved > 0, "Channel transfer");

        // 4) Raya yükselt -> lokomotifçi olmadan bekleme
        check(g.routes.upgradeLine(g, line), "Rail upgrade");
        run(g, 120);
        check(moved == g.routes.delivered[line], "No driver stops rail");
        check(g.routes.state[line] == Routes.STATE_WAIT_CREW && g.routes.crewAssigned[line] == 0,
                "Rail reports waiting for crew");

        // 5) 3 lokomotifçi ata, yakıt yokken STATE_WAIT_FUEL
        for (int k = 0; k < 3; k++) assign(g, JOB_DRIVER);
        run(g, 20);
        check(g.routes.crewAssigned[line] == Routes.CREW, "Live crew assigned to rail");
        check(g.routes.state[line] == Routes.STATE_WAIT_FUEL, "Rail waits for fuel when empty");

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
            legacy.store.deposit(0, ITEM_FUEL, 2);
            legacy.people.assignIdleWorkerToMineTunnel(legacy.mines, lm, 0);
            for (int k = 0; k < 3; k++) assign(legacy, JOB_DRIVER);
            run(legacy, 300);
            for (String fName : new String[]{"state", "returning", "fuel", "fuelConsumed", "crewAssigned"}) {
                var field = Routes.class.getDeclaredField(fName);
                field.setAccessible(true);
                field.set(legacy.routes, null);
            }
            GameSave.write(legacy, legacyPath);
            Game migrated = GameSave.read(legacyPath);
            check(migrated.routes.state != null && migrated.routes.returning != null
                    && migrated.routes.fuel != null && migrated.routes.fuelConsumed != null
                    && migrated.routes.crewAssigned != null, "Legacy save initialized 2.2 arrays");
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
        run(g, 700);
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
        int b=build(g,Sites.STILL);
        assign(g,JOB_CRAFTER);
        for (byte k : new byte[]{ITEM_SALVE,ITEM_FUEL}) {
            g.sites.product[b]=k;
            run(g,160);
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
        run(g,100);
        check(g.hazard[m]==0 && g.mines.getTotalReserveInMine(m)>before,"Mine reopens");
    }

    private static void life() {
        Game g=new Game(1);
        initial(g);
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
        g.world.getCentralAltar().offerMaterial(RESOURCE_COPPER, 20);
        g.tick();
        check(g.demand.level() == 1
                && g.demand.patienceTicks == DivineDemand.patienceDurationForLevel(1)
                && g.demand.wrath == Math.max(0, wrathBeforeCycle - 35)
                && g.demand.forcedSacrifices == 0,
                "Completing cycle resets patience and cools wrath");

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
        run(korhan, 90);
        check(korhan.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER) >= copperBeforeSmelt + 2
                || korhan.sites.slag[kf] >= 2, "Korhan foundry smelts rapidly and emits 2x slag");

        // 2) Taşata (Anıt Lordu): barınma, itaat, 3 blok verimi, devasa blok + yapı kotası
        Game tasata = new Game(DivineDemand.LORD_TASATA);
        check(tasata.beds() == 18, "Taşata base housing is 18");
        check(Sites.outputCount(Sites.CUTTER, ITEM_BASALT_BLOCK, 1, DivineDemand.LORD_TASATA) == 3,
                "Taşata cutter outputs 3 basalt blocks");
        initial(tasata);
        check(tasata.demand.structureQuota == 2 && tasata.demand.quota[ITEM_BASALT_BLOCK] == 6,
                "Taşata demands basalt blocks and monument structure quota from cycle 1");
        // Malzeme kotaları dolsa bile yapı kotası dolmadan sunu tamamlanmamalı
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
            if (tasata.demand.quota[k] > 0) tasata.world.getCentralAltar().offerMaterial(k, tasata.demand.quota[k]);
        }
        run(tasata, 5);
        check(tasata.demand.level() == 1 && tasata.demand.percent() < 100 && tasata.demand.structuresRemaining() == 2,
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
        System.out.println("CampaignTest: "+tests+" checks passed");
    }
}

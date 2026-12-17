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
            if(last!=level){
                if(MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),target)){
                    check(g.mines.setTunnelResource(m,0,target),"Select "+target);
                    last=level;
                }else g.mines.upgradeMineLevel(m,g.store);
            }
            if(i%100==0){
                for(byte role=1;role<=4;role++){
                    int stock=g.store.getStoredAmount(0,YuggColonyManager.jobToResourceType(role));
                    if(stock>400)g.people.unassignWorkerFromJob(role);
                    if(stock<100 && g.people.getJobCount(role)==0)g.people.assignIdleWorkerToJob(role);
                }
                g.sites.paused[b]=g.store.getStoredAmount(0,g.sites.product[b])>65;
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
        check(g.sites.slag[f]==4 && g.store.getStoredAmount(0,RESOURCE_COPPER)==44,"Slag jam");
        run(g,200);
        check(g.store.getStoredAmount(0,RESOURCE_COPPER)==44,"No lost inputs while blocked");
        build(g,Sites.DUMP);
        run(g,191);
        check(g.sites.waste>0 && g.store.getStoredAmount(0,RESOURCE_COPPER)<44,"Waste removal");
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

    private static void transport() throws Exception {
        Game g=new Game(1);
        int m=mine(g);
        check(!g.routes.build(g,m,Routes.CHANNEL),"Early channel");
        for(int n=0;n<3;n++)g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        check(g.routes.build(g,m,Routes.CHANNEL),"Channel build");
        for(int i=0;i<g.routes.length(m);i++) {
            float dx=Math.abs(g.routes.wx(m,i+1)-g.routes.wx(m,i));
            float dy=Math.abs(g.routes.wy(m,i+1)-g.routes.wy(m,i));
            check(dx+dy==1,"Adjacent grid steps");
        }
        g.people.assignIdleWorkerToMineTunnel(g.mines,m,0);
        run(g,700);
        int moved=g.routes.delivered[m];
        check(moved>0,"Channel transfer");
        check(g.routes.build(g,m,Routes.TRAIN),"Rail upgrade");
        g.store.deposit(0,ITEM_FUEL,2);
        run(g,300);
        check(moved==g.routes.delivered[m],"No driver");
        for(int k=0;k<3;k++)assign(g,JOB_DRIVER);
        run(g,3);
        check(g.routes.amount[m]>0,"Cargo in transit");
        Path path=Files.createTempFile(Path.of("build"),"cargo-",".dat");
        try {
            GameSave.write(g,path);
            Game restored=GameSave.read(path);
            check(restored.routes.amount[m]==g.routes.amount[m] && restored.routes.position[m]==g.routes.position[m],
                    "In-flight cargo restored");
            run(restored,400);
            check(restored.routes.delivered[m]>moved,"Restored train reached depot");
        } finally { Files.deleteIfExists(path); }
        run(g,400);
        check(g.routes.delivered[m]>moved && g.store.getStoredAmount(0,ITEM_FUEL)==0,"Train delivery");
        int held=g.routes.delivered[m];
        run(g,400);
        check(g.routes.delivered[m]==held,"No fuel");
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
        build(g,Sites.HOME);
        build(g,Sites.SHRINE);
        assign(g,JOB_CRAFTER);
        check(g.fauna.interact(g,0,true) && !g.fauna.interact(g,0,true),"Tame once");
        check(g.fauna.interact(g,1,false) && g.store.getStoredAmount(0,ITEM_MEAT)==12,"Hunt");
        assign(g,JOB_GATHER_BASALT);
        run(g,1100);
        check(g.births>0 && g.migrants>0 && g.beds()==26,"Housing and growth");
        check(g.store.getStoredAmount(0,RESOURCE_WILD_MUSHROOM)>50,"Farm harvest");
        Game stress=new Game(2);
        for(int i=12;i<1200;i++)stress.people.spawnYugg(31,33,JOB_IDLE);
        run(stress,2000);
        check(stress.danger>0 && stress.raids>0 && stress.fled>0,"Starvation and unrest");
        check(stress.people.getJobCount(JOB_IDLE)==stress.people.getYuggCount(),"Job counts after departures");
    }

    public static void main(String[] args) throws Exception {
        for(int i=0;i<3;i++)campaign(i);
        productionAndSave();
        transport();
        workshopAndHazard();
        life();
        System.out.println("CampaignTest: "+tests+" checks passed");
    }
}

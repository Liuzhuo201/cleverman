package clever;

import carpet.patches.EntityPlayerMPFake;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

// Four independent starts on a raised ridge outside the default 8x8 test box.
final class MountainTrial {
    BlockPos base;
    ServerPlayer p;
    int reached;
    boolean slope,cut,pillar;
    final java.util.List<net.minecraft.world.entity.monster.Creeper> pack=new java.util.ArrayList<>();
    int chasing;

    Vec3 point(int x,int y,int z) { return Vec3.atBottomCenterOf(base.offset(x,y,z)); }

    void reset(GameTestHelper h,int mode) {
        var l=h.getLevel();
        l.clockManager().setTotalTicks(l.registryAccess().get(net.minecraft.world.clock.WorldClocks.OVERWORLD).orElseThrow(),1000);
        var prev=Cleverman.agents.remove(p.getUUID());
        if (prev!=null) prev.change("idle");
        for(var item:l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,p.getBoundingBox().inflate(40))) item.discard();
        for(int x=-10;x<=20;x++) for(int z=-5;z<=5;z++) {
            int height=x<3 ? 0 : 2;
            if (mode==0 || mode==3) {
                if (x==3 && z>=2) height=1;
                if (x>=8) height=4;
                if (x==8 && z<=-1) height=3;
                if (x>=13) height=5;
            }
            for(int y=-1;y<=6;y++) {
                var block=y<height ? Blocks.STONE : Blocks.AIR;
                if (mode==1 && x==3 && y==1) block=Blocks.DIRT;
                l.setBlockAndUpdate(base.offset(x,y,z),block.defaultBlockState());
            }
        }
        p.snapTo(point(0,0,0),-90,0);
        p.setDeltaMovement(Vec3.ZERO);
        p.getInventory().clearContent();
        p.getInventory().setItem(0,new ItemStack(Items.APPLE));
        if (mode==0 || mode==2) p.getInventory().setItem(1,new ItemStack(Items.DIRT,1));
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(5);
        Cleverman.attach(p);
        var b=Cleverman.agents.get(p.getUUID());
        if (mode!=3) {
            b.terrain.waypoint=mode==0 ? point(16,5,0) : point(7,2,0);
            b.terrain.reconsider=p.tickCount+300;
            b.terrain.purpose="summit";
        }
        reached=0;
    }

    void schedule(GameTestHelper h) {
        var l=h.getLevel();
        base=h.absolutePos(new BlockPos(6,14,4));
        var forced=new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        for(int x=(base.getX()-10)>>4;x<=(base.getX()+20)>>4;x++)
            for(int z=(base.getZ()-5)>>4;z<=(base.getZ()+5)>>4;z++)
                if(l.setChunkForced(x,z,true)) forced.add(new net.minecraft.world.level.ChunkPos(x,z));
        l.setBlockAndUpdate(base.below(),Blocks.STONE.defaultBlockState());
        if (!EntityPlayerMPFake.createFake("RidgeTrial",l.getServer(),point(0,0,0),-90,0,l.dimension(),GameType.SURVIVAL,false))
            throw new AssertionError("mountain spawn");
        for(int i=0;i<4;i++) {
            int mode=i, start=100+300*i;
            h.runAtTickTime(start,()->{
                p=l.getServer().getPlayerList().getPlayerByName("RidgeTrial");
                reset(h,mode);
                if(mode==3) {
                    for(int z=-4;z<=4;z+=2) {
                        var mob=h.spawn(EntityTypes.CREEPER,new Vec3(.5,14,z+4.5));
                        mob.setTarget(p);
                        pack.add(mob);
                    }
                }
            });
            for(int k=2;k<=240;k+=2) {
                int t=k;
                h.runAtTickTime(start+t,()->{
                    var rel=p.position().subtract(point(0,0,0));
                    if (mode==3) chasing=Math.max(chasing,(int)pack.stream().filter(c->c.isAlive() &&
                        c.getTarget()==p && c.getX()>base.getX()-4.5).count());
                    if(mode==3 && t==40) for(var c:pack)
                        System.out.printf("PACK age=%d target=%b x=%.1f%n",c.tickCount,c.getTarget()==p,c.getX()-base.getX());
                    if(t%40==0 || t==12)
                        System.out.printf("RIDGE %d tick=%d x=%.2f y=%.2f z=%.2f hp=%.1f%n",mode,t,rel.x,rel.y,rel.z,p.getHealth());
                    if (reached==0 && rel.y>=(mode==0 || mode==3 ? 4.95:1.95)
                            && rel.x>=(mode==0 || mode==3 ? 13:5) && p.onGround()) reached=t;
                    if(t!=240) return;
                    boolean ok=reached!=0 && p.isAlive() && !p.isRemoved();
                    System.out.println("RESULT mode="+mode+" reached="+reached+" alive="+(p.isAlive() && !p.isRemoved()));
                    switch(mode) {
                        case 0 -> slope=ok && p.getInventory().countItem(Items.DIRT)==1;
                        case 1 -> cut=ok && l.getBlockState(base.offset(3,1,0)).isAir();
                        case 2 -> pillar=ok && p.getInventory().countItem(Items.DIRT)==0
                            && l.getBlockState(base.offset(2,0,0)).getBlock()==Blocks.DIRT;
                        case 3 -> {
                            for (var chunk:forced) l.setChunkForced(chunk.x(),chunk.z(),false);
                            System.out.println("PURSUIT moving="+chasing+" hp="+p.getHealth());
                            if (!slope || !cut || !pillar || !ok || chasing<3)
                                throw new AssertionError("slope="+slope+" cut="+cut+" pillar="+pillar+" chase="+ok);
                            h.succeed();
                        }
                    }
                });
            }
        }
    }
}

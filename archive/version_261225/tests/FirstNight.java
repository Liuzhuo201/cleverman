package clever;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class FirstNight {
    private BlockPos camp;
    static void run(GameTestHelper h,ServerPlayer p) {
        new FirstNight().cycle(h,p);
    }

    void cycle(GameTestHelper h,ServerPlayer p) {
        var l=h.getLevel();
        var clock=l.registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        l.clockManager().setPaused(clock,false);
        l.clockManager().setTotalTicks(clock,1000);
        var b=Cleverman.agents.get(p.getUUID());
        b.change("idle");
        p.getInventory().clearContent();
        for (var e:l.getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(16))) e.discard();
        for(int x=0;x<8;x++) for(int z=0;z<8;z++) {
            for(int y=1;y<7;y++) h.setBlock(x,y,z,y==1 ? Blocks.STONE : Blocks.AIR);
            if(x<3) for(int y=2;y<=3;y++) h.setBlock(x,y,z,Blocks.STONE);
        }
        p.snapTo(h.absoluteVec(new Vec3(2.5,4,3.5)));
        p.setDeltaMovement(Vec3.ZERO);
        var edge=h.absolutePos(new BlockPos(3,4,3));
        if (b.terrain.step(edge)!=-2 || b.terrain.step(edge.above(2))!=-9) throw new AssertionError("edge classification");
        var pos=h.absoluteVec(new Vec3(6.5,2,3.5));
        l.addFreshEntity(new ItemEntity(l,pos.x,pos.y,pos.z,new ItemStack(Items.APPLE),0,0,0));
        h.runAtTickTime(7570,()->{
            System.out.println("DESCENT "+p.position()+" hp="+p.getHealth()+" apples="+p.getInventory().countItem(Items.APPLE));
            if (p.getHealth()!=20 || p.getInventory().countItem(Items.APPLE)==0) throw new AssertionError("descent");
            for(int x=0;x<8;x++) for(int z=0;z<8;z++) {
                h.setBlock(x,1,z,Blocks.STONE);
                h.setBlock(x,2,z,Blocks.DIRT);
                h.setBlock(x,3,z,Blocks.GRASS_BLOCK);
            }
            p.snapTo(h.absoluteVec(new Vec3(3.5,4,3.5)));
            p.setDeltaMovement(Vec3.ZERO);
            p.getInventory().clearContent();
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(0);
            Cleverman.metabolism=true;
            l.clockManager().setTotalTicks(clock,0);
            // Start at sunrise without food, tools or building materials.
            h.spawn(EntityTypes.COW,6,4,3);
        });
        for (int i:new int[]{500,6500,10000,11200,13500,18500,23900,24500,24800}) {
            h.runAtTickTime(7570+i,()->{
                System.out.println("CYCLE "+i+" time="+l.getOverworldClockTime()+" hp="+p.getHealth()+" food="+p.getFoodData().getFoodLevel()
                    +" dirt="+p.getInventory().countItem(Items.DIRT)+" state="+b.action+" sealed="+b.shelter.sealed+" pos="+p.position());
                if (!p.isAlive()) throw new AssertionError("died");
                if (i==500 && p.getInventory().countItem(Items.BEEF)==0) throw new AssertionError("no morning food");
                if (i==13500) {
                    if(!b.shelter.sealed) throw new AssertionError("no night shelter");
                    camp=b.shelter.site;
                    var spawn=b.shelter.site.getX()-h.absolutePos(BlockPos.ZERO).getX()<4?6:1;
                    var z=h.spawn(EntityTypes.ZOMBIE,spawn,4,3);
                    z.setTarget(p);
                    var skeleton=h.spawn(EntityTypes.SKELETON,spawn,4,5);
                    skeleton.setTarget(p);
                }
                if(i==23900 && !b.shelter.sealed) throw new AssertionError("left shelter early");
                if(i==24800) {
                    if (l.getOverworldClockTime()<24000 || b.shelter.sealed || p.blockPosition().equals(camp)
                            || p.getFoodData().getFoodLevel()<10)
                        throw new AssertionError("failed dawn");
                    MovementTrial.setup(h,p);
                }
            });
        }
    }
}

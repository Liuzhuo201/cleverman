package clever;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.util.Mth;

// Give the controller a known destination and introduce a wall across its route.
final class MovementTrial {
    float yaw, peak;
    double total;
    int arrived, stationary, longest;
    Vec3 last;

    static void setup(GameTestHelper h,ServerPlayer p) {
        for (var e:p.level().getEntitiesOfClass(Monster.class,p.getBoundingBox().inflate(24))) e.discard();
        for(int x=0;x<8;x++) for(int z=0;z<8;z++) {
            h.setBlock(x,1,z,Blocks.STONE);
            for(int y=2;y<7;y++)
                h.setBlock(x,y,z,x==3 && z<=5 && y<=4 ? Blocks.STONE : Blocks.AIR);
        }
        p.snapTo(h.absoluteVec(new Vec3(1.5,2,3.5)),90,0);
        p.setDeltaMovement(Vec3.ZERO);
        var goal=h.absoluteVec(new Vec3(6.5,2,3.5));
        var brain=Cleverman.agents.get(p.getUUID());
        brain.change("idle");
        brain.fleeUntil=0;
        brain.scanUntil=0;
        // Separate the navigation measurements from regeneration and eating after the night trial.
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(5);
        brain.terrain.waypoint=goal;
        brain.terrain.purpose="detour trial";
        brain.terrain.reconsider=p.tickCount+200;
        p.getInventory().setItem(0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE));
    }

    static void schedule(GameTestHelper h) {
        var m=new MovementTrial();
        m.last=h.absoluteVec(new Vec3(1.5,2,3.5));
        m.yaw=90;
        var goal=h.absoluteVec(new Vec3(6.5,2,3.5));
        for (int i=1;i<=150;i++) {
            int t=i;
            h.runAtTickTime(32370+t,()->{
                if (m.arrived!=0) return;
                var b=Cleverman.agents.values().iterator().next();
                var p=b.player;
                if (t%10==0) System.out.println("WALK "+t+" "+p.position().subtract(goal)+" "+b.action);
                var delta=Math.abs(Mth.wrapDegrees(p.getYRot()-m.yaw));
                m.peak=Math.max(m.peak,delta);
                m.total+=delta;
                m.yaw=p.getYRot();
                m.stationary=p.position().distanceTo(m.last)<.02 ? m.stationary+1 : 0;
                m.longest=Math.max(m.longest,m.stationary);
                m.last=p.position();
                if (p.distanceToSqr(goal)<2) m.arrived=t;
                if (t==150 || m.arrived>0) {
                    System.out.println("DETOUR arrival="+m.arrived+" peak="+m.peak+" total="+m.total+" pause="+m.longest);
                    if (m.arrived==0 || m.peak>24 || m.total>520 || m.longest>18)
                        throw new AssertionError("movement regression");
                    unreachable(h,p);
                }
            });
        }
    }

    private static void unreachable(GameTestHelper h, ServerPlayer p) {
        // The second destination is separated by a continuous wall. The
        // controller should abandon it and choose a reachable survey route.
        for (int z=0;z<8;z++) for (int y=2;y<=4;y++) h.setBlock(3,y,z,Blocks.STONE);
        var brain=Cleverman.agents.get(p.getUUID());
        brain.terrain.waypoint=h.absoluteVec(new Vec3(1.5,2,3.5));
        brain.terrain.purpose="unreachable trial";
        brain.terrain.reconsider=p.tickCount+200;
        int start=p.tickCount;
        h.runAtTickTime(h.getTick()+80,()->{
            System.out.println("RECOVERY state="+brain.action+" elapsed="+(p.tickCount-start));
            if (brain.action.equals("unreachable trial") || brain.terrain.avoid==null
                    || brain.action.equals("scan")) throw new AssertionError("did not abandon blocked route");
            h.succeed();
        });
    }
}

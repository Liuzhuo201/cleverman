package clever;

import net.minecraft.world.clock.WorldClocks;
import carpet.patches.EntityPlayerMPFake;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

class SkillsTrial {
    final GameTestHelper h;
    final BlockPos base;
    ServerPlayer p;
    Brain b;
    SkillsTrial(GameTestHelper h) { this(h,false); }
    SkillsTrial(GameTestHelper h,boolean meadow) {
        this.h=h;
        base=h.absolutePos(meadow ? new BlockPos(35,-2,3) : new BlockPos(3,14,3));
        var l=h.getLevel();
        // Keep the entire raised arena ticking, including projectiles, drops and furnace.
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++)
            l.setChunkForced((base.getX()>>4)+dx,(base.getZ()>>4)+dz,true);
        l.clockManager().setTotalTicks(l.registryAccess().get(net.minecraft.world.clock.WorldClocks.OVERWORLD).orElseThrow(),1000);
        if(!meadow) for(int x=-10;x<=10;x++) for(int z=-9;z<=9;z++) l.setBlockAndUpdate(base.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        if (!EntityPlayerMPFake.createFake("GuideTrial",l.getServer(),point(0,0,0),0,0,l.dimension(),GameType.SURVIVAL,false))
            throw new AssertionError("spawn rejected");
        h.runAtTickTime(90,()->{
            p=l.getServer().getPlayerList().getPlayerByName("GuideTrial");
            p.getInventory().clearContent();
            if(!Cleverman.attach(p)) throw new AssertionError("attach");
            b=Cleverman.agents.get(p.getUUID());
        });
    }
    Vec3 point(int x,int y,int z) { return Vec3.atBottomCenterOf(base.offset(x,y,z)); }
    void check(boolean ok,String what) {
        System.out.println("CHECK "+what+" "+ok+" pos="+p.position().subtract(point(0,0,0))+" hp="+p.getHealth()+" task="+b.action);
        if(!ok) throw new AssertionError(what);
    }
    boolean wet, blocked;
    void rest() {
        h.runAtTickTime(100,()->{
            p.getInventory().setItem(0,new ItemStack(Items.BIRCH_LOG,2));
            var a=point(3,0,0);
            p.level().addFreshEntity(new ItemEntity(p.level(),a.x,a.y,a.z,new ItemStack(Items.WOOL.white(),3),0,0,0));
        });
        h.runAtTickTime(220,()->{
            check(b.workshop.bed() && b.workshop.count(Items.WOOL.white())==0,"craft bed");
            p.level().clockManager().setTotalTicks(p.level().registryAccess().get(WorldClocks.OVERWORLD).orElseThrow(),13500);
        });
        h.runAtTickTime(288,()->{
            check(b.rest.bed!=null && p.isSleeping(),"placed and slept in bed");
            h.succeed();
        });
    }

    net.minecraft.world.entity.monster.zombie.Zombie zombie, guard;
    net.minecraft.world.entity.monster.skeleton.Skeleton archer;

    void battle() {
        var l=h.getLevel();
        l.clockManager().setTotalTicks(l.registryAccess().get(WorldClocks.OVERWORLD).orElseThrow(),14500);
        h.runAtTickTime(100,()->{
            p.snapTo(point(0,0,0));
            p.setDeltaMovement(Vec3.ZERO);
            p.getInventory().setItem(0,new ItemStack(Items.STONE_SWORD));
            zombie=h.spawn(EntityTypes.ZOMBIE,6,14,3);
            zombie.setBaby(false);
            for (var slot:net.minecraft.world.entity.EquipmentSlot.values())
                if (slot.isArmor()) zombie.setItemSlot(slot,ItemStack.EMPTY);
            zombie.setTarget(p);
        });
        h.runAtTickTime(450,()->{
            System.out.println("CHECK aerial="+b.combat.aerialHits+" zombie="+zombie.getHealth()+" age="+zombie.tickCount+" at="+zombie.position().subtract(point(0,0,0)));
            check(!zombie.isAlive() && p.isAlive() && b.combat.aerialHits>0,"jump attack and kill");
            p.snapTo(point(6,0,0));
            p.setDeltaMovement(Vec3.ZERO);
            p.setHealth(20);
            guard=h.spawnWithNoFreeWill(EntityTypes.ZOMBIE,11,14,3);
            b.combat.pushes=0;
            for(int z=-2;z<=2;z++) for(int x=9;x<=10;x++)
                l.setBlockAndUpdate(base.offset(x,-1,z),Blocks.AIR.defaultBlockState());
        });
        h.runAtTickTime(530,()->{
            System.out.println("CHECK pushes="+b.combat.pushes+" guard age="+guard.tickCount+" at="+guard.position().subtract(point(0,0,0)));
            check(b.combat.pushes>0 && guard.getY()<base.getY()-2 && p.isAlive(),"ledge knockback");
            guard.discard();
            p.snapTo(point(0,0,0));
            p.setDeltaMovement(Vec3.ZERO);
            p.getInventory().clearContent();
            p.getInventory().setItem(0,new ItemStack(Items.SHIELD));
            archer=h.spawn(EntityTypes.SKELETON,10,14,3);
            archer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.BOW));
            archer.setTarget(p);
        });
        h.runAtTickTime(565,()->archer.performRangedAttack(p,1f));
        for(int t=550;t<720;t+=2) h.runAtTickTime(t,()->{
            if(p.isBlocking() && p.getMainHandItem().is(Items.SHIELD)
                && p.getMainHandItem().getDamageValue()>0 && p.getHealth()==20) blocked=true;
        });
        h.runAtTickTime(720,()->{
            System.out.println("CHECK guard="+p.isBlocking()+" damage="+p.getMainHandItem().getDamageValue()+" distance="+p.distanceTo(archer));
            check(blocked && p.getHealth()==20,"block skeleton arrows");
            h.succeed();
        });
    }
    void tools() {
        var l=h.getLevel();
        l.setBlockAndUpdate(base.offset(4,-1,0),Blocks.GRASS_BLOCK.defaultBlockState());
        for(int i=0;i<4;i++) l.setBlockAndUpdate(base.offset(4,i,0),Blocks.OAK_LOG.defaultBlockState());
        for(int z=-1;z<=1;z++) l.setBlockAndUpdate(base.offset(4,4,z),Blocks.OAK_LEAVES.defaultBlockState());
        for(int x=-8;x<=8;x++) for(int y=0;y<3;y++)
            l.setBlockAndUpdate(base.offset(x,y,4),Blocks.STONE.defaultBlockState());
        h.runAtTickTime(100,()->{
            p.getInventory().setItem(8,new ItemStack(Items.APPLE));
            b.enabled.remove(Skill.CRAFT);
        });
        h.runAtTickTime(530,()->{
            check(b.workshop.count(Items.OAK_LOG)==4 && !b.workshop.pick(),"wood and craft toggle");
            b.enabled.add(Skill.CRAFT);
        });
        for(int t:new int[]{740,1200,2000,3000}) h.runAtTickTime(t,()->{
            var w=b.workshop;
            System.out.println("GEAR "+t+" logs="+w.count(Items.OAK_LOG)+" planks="+w.count(Items.OAK_PLANKS)+" sticks="+w.count(Items.STICK)+" bench="+w.table+" cobble="+w.count(Items.COBBLESTONE)+" pick="+w.pick()+" stone="+w.has(Items.STONE_PICKAXE));
            if(t==3000) {
                check(w.table!=null && w.has(Items.WOODEN_PICKAXE) && w.has(Items.STONE_PICKAXE)
                    && w.has(Items.STONE_SWORD) && w.has(Items.FURNACE),"tree to stone equipment");
                h.succeed();
            }
        });
    }
    void forge() {
        h.runAtTickTime(100,()->{
            p.getInventory().setItem(0,new ItemStack(Items.BIRCH_LOG,6));
            p.getInventory().setItem(1,new ItemStack(Items.STONE_PICKAXE));
            p.level().setBlockAndUpdate(base.offset(3,0,1),Blocks.IRON_ORE.defaultBlockState());
            p.level().setBlockAndUpdate(base.offset(3,0,-1),Blocks.COAL_ORE.defaultBlockState());
            p.getInventory().setItem(3,new ItemStack(Items.FURNACE));
        });
        h.runAtTickTime(650,()->{
            var w=b.workshop;
            check(w.furnace!=null && w.has(Items.SHIELD) && !w.has(Items.RAW_IRON)
                && !w.has(Items.COAL) && !w.has(Items.IRON_INGOT),"smelt and assemble shield");
            h.succeed();
        });
    }
    void water() {
        var l=h.getLevel();
        for(int x=1;x<=6;x++) for(int z=-9;z<=9;z++) {
            l.setBlockAndUpdate(base.offset(x,-6,z),Blocks.STONE.defaultBlockState());
            for(int y=-5;y<0;y++) l.setBlockAndUpdate(base.offset(x,y,z),Blocks.WATER.defaultBlockState());
        }
        h.runAtTickTime(100,()->{
            p.snapTo(point(0,0,0));
            p.setDeltaMovement(Vec3.ZERO);
            var a=point(8,0,0);
            l.addFreshEntity(new ItemEntity(l,a.x,a.y,a.z,new ItemStack(Items.APPLE),0,0,0));
        });
        h.runAtTickTime(125,()->wet=p.isInWater());
        h.runAtTickTime(245,()->{
            check(wet && p.getInventory().countItem(Items.APPLE)>0,"river pickup");
            p.snapTo(point(3,-5,0));
            p.setAirSupply(95);
        });
        h.runAtTickTime(360,()->{
            check(p.isAlive() && !p.isUnderWater() && p.getAirSupply()>150 && p.getHealth()==20,"surface from depth");
            p.snapTo(point(3,-1,0));
            p.setDeltaMovement(Vec3.ZERO);
            p.setAirSupply(300);
            p.getInventory().clearContent();
            var a=point(3,-4,0);
            l.addFreshEntity(new ItemEntity(l,a.x,a.y,a.z,new ItemStack(Items.APPLE),0,0,0));
        });
        h.runAtTickTime(370,()->check(b.action.equals("swim dive"),"dive toward submerged food"));
        h.runAtTickTime(385,()->check(p.getY()<base.getY()-1.35,"descend below surface"));
        h.runAtTickTime(550,()->{
            check(!p.isUnderWater() && p.getHealth()==20 && b.workshop.has(Items.APPLE),"retrieve food and breathe");
            h.succeed();
        });
    }
}

package clever;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import carpet.patches.EntityPlayerMPFake;

public class Trials {
    @GameTest(maxTicks=25000) public void patrol(GameTestHelper h) { new NightTrial(h).patrol(false); }
    @GameTest(maxTicks=25000) public void wild(GameTestHelper h) { new NightTrial(h,true).patrol(true); }
    @GameTest(maxTicks=13000) public void threats(GameTestHelper h) { new NightTrial(h).threats(); }
    @GameTest(maxTicks=1100) public void battle(GameTestHelper h) { new SkillsTrial(h).battle(); }
    @GameTest(maxTicks=600) public void rest(GameTestHelper h) { new SkillsTrial(h).rest(); }
    @GameTest(maxTicks=3200) public void tools(GameTestHelper h) { new SkillsTrial(h).tools(); }
    @GameTest(maxTicks=700) public void water(GameTestHelper h) { new SkillsTrial(h).water(); }
    @GameTest(maxTicks=800) public void forge(GameTestHelper h) { new SkillsTrial(h).forge(); }
    @GameTest(maxTicks=1500) public void mountain(GameTestHelper h) {
        new MountainTrial().schedule(h);
    }
    @GameTest(maxTicks=34000) public void forage(GameTestHelper h) {
        MovementTrial.schedule(h);
        var l=h.getLevel();
        for(int x=-10;x<=12;x++) for(int z=-3;z<=5;z++)
            l.setBlockAndUpdate(h.absolutePos(new BlockPos(x,1,z)),Blocks.STONE.defaultBlockState());
        if(!EntityPlayerMPFake.createFake("CleverTrial",l.getServer(),h.absoluteVec(new Vec3(.5,2,2.5)),0,0,l.dimension(),GameType.SURVIVAL,false))
            throw new AssertionError("spawn rejected");
        h.runAtTickTime(100,()->{
            var p=l.getServer().getPlayerList().getPlayerByName("CleverTrial");
            p.getInventory().clearContent();
            p.getFoodData().setFoodLevel(10);
            p.getFoodData().setSaturation(0);
            var v=h.absoluteVec(new Vec3(6.5,2,2.5));
            var apple=new ItemEntity(l,v.x,v.y,v.z,new ItemStack(Items.APPLE),0,0,0);
            l.addFreshEntity(apple);
            for(int y=2;y<=4;y++) h.setBlock(3,y,2,Blocks.STONE);
            if(!Cleverman.attach(p)) throw new AssertionError("attach");
            var brain=Cleverman.agents.get(p.getUUID());
            h.runAtTickTime(115,()->{
                if(!brain.action.equals("scan")) throw new AssertionError("saw through wall");
                for(int y=2;y<=4;y++) h.setBlock(3,y,2,Blocks.AIR);
            });
            h.runAtTickTime(125,()->{
                if(!brain.action.equals("collect")) throw new AssertionError("no approach");
                var zombie=h.spawn(EntityTypes.ZOMBIE,6,2,2);
                h.runAtTickTime(133,()->{
                    if(!brain.action.equals("retreat")) throw new AssertionError("no retreat");
                });
                h.runAtTickTime(148,()->{
                    System.out.println("Zombie target="+zombie.getTarget());
                    if(zombie.getTarget()!=p) throw new AssertionError("zombie targeting");
                    zombie.discard();
                });
            });
            h.runAtTickTime(330,()->{
                System.out.println("BODY "+p.position()+" food="+p.getFoodData().getFoodLevel()+" apple="+apple.isAlive());
                if(apple.isAlive() || p.getFoodData().getFoodLevel()!=14) throw new AssertionError("meal");
                Cleverman.agents.remove(p.getUUID()).change("idle");
                p.snapTo(h.absoluteVec(new Vec3(5.5,2,2.5)));
                Cleverman.metabolism=true;
                p.getFoodData().setSaturation(0);
            });
            h.runAtTickTime(6430,()->{
                Cleverman.metabolism=false;
                if(p.getFoodData().getFoodLevel()!=13) throw new AssertionError("idle metabolism");
                var mob=h.spawn(EntityTypes.CREEPER,3,2,2);
                h.runAtTickTime(6454,()->{
                    System.out.println("sight="+mob.hasLineOfSight(p)+" pos="+mob.position()+" diff="+l.getDifficulty()+" ai="+mob.isNoAi());
                    System.out.println("Creeper target="+mob.getTarget()+" alive="+mob.isAlive()+" tick="+mob.tickCount+" player="+p);
                    if(mob.getTarget()!=p) throw new AssertionError("creeper targeting");
                    mob.discard();
                    ((EntityPlayerMPFake)p).kill(net.minecraft.network.chat.Component.literal("End fixture"));
                    egg(h);
                });
            });
        });
    }
    private void egg(GameTestHelper h) {
        var l=h.getLevel();
        l.clockManager().setTotalTicks(l.registryAccess().get(net.minecraft.world.clock.WorldClocks.OVERWORLD).orElseThrow(),1000);
        var user = h.makeMockPlayer(GameType.CREATIVE);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        user.setItemInHand(hand, new ItemStack(CleverEgg.egg));
        var ground = h.absolutePos(new BlockPos(1,1,2));
        var origin = Vec3.atBottomCenterOf(ground.above());
        var hit = new net.minecraft.world.phys.BlockHitResult(origin, net.minecraft.core.Direction.UP, ground, false);
        var context = new net.minecraft.world.item.context.UseOnContext(user,hand,hit);
        if (!user.getItemInHand(hand).useOn(context).consumesAction()) throw new AssertionError("egg failed");
        h.runAtTickTime(6480,()->{
            if (Cleverman.agents.size()!=1) throw new AssertionError("egg did not attach one brain");
            var bot = Cleverman.agents.values().iterator().next().player;
            System.out.println("Egg: food="+bot.getFoodData().getFoodLevel()+" distance="+bot.position().distanceTo(origin));
            if (bot.getFoodData().getFoodLevel()!=20 || bot.position().distanceTo(origin)<1)
                throw new AssertionError("full Cleverman stood still");
            var apple = new ItemEntity(bot.level(),origin.x,origin.y,origin.z,new ItemStack(Items.APPLE),0,0,0);
            bot.level().addFreshEntity(apple);
            h.runAtTickTime(6560,()->{
                if (apple.isAlive() || bot.getInventory().getItem(0).getItem()!=Items.APPLE
                        || bot.getFoodData().getFoodLevel()!=20)
                    throw new AssertionError("no food reserve at full hunger");
                survival(h,bot);
            });
        });
    }
    private void survival(GameTestHelper h, net.minecraft.server.level.ServerPlayer bot) {
        var origin=h.absoluteVec(new Vec3(3.5,2,2.5));
        bot.snapTo(origin);
        bot.setDeltaMovement(Vec3.ZERO);
        for(int y=2;y<5;y++) h.setBlock(4,y,2,Blocks.STONE);
        var creeper=h.spawn(EntityTypes.CREEPER,1,2,2);
        creeper.setTarget(bot);
        creeper.setSwellDir(1);
        var brain=Cleverman.agents.get(bot.getUUID());
        h.runAtTickTime(6570,()->{
            if (!brain.action.equals("retreat")) throw new AssertionError("no creeper response");
        });
        h.runAtTickTime(6600,()->{
            System.out.println("Escape hp="+bot.getHealth()+" distance="+bot.distanceTo(creeper)+" delta="+bot.position().subtract(origin)+" mob="+creeper.position().subtract(origin));
            if (bot.getHealth()<20 || bot.distanceTo(creeper)<5) throw new AssertionError("creeper escape");
            creeper.discard();
            for(int y=2;y<5;y++) h.setBlock(4,y,2,Blocks.AIR);
        });
        h.runAtTickTime(6630,()->{
            // Extend the hunting surface to the arena edge. Otherwise a fleeing cow
            // can drop meat two blocks below the platform, out of sight.
            for (int x=0;x<8;x++) for (int z=6;z<8;z++) h.setBlock(x,1,z,Blocks.STONE);
            bot.snapTo(origin);
            bot.setDeltaMovement(Vec3.ZERO);
            bot.getInventory().clearContent();
            for(int x=4;x<=10;x++) h.setBlock(x,1,2,Blocks.GRASS_BLOCK);
            brain.terrain.waypoint=null;
            brain.terrain.visited.clear();
            brain.terrain.survey(bot.tickCount);
            System.out.println("Survey "+brain.terrain.purpose+" "+brain.terrain.waypoint);
            if (!"search pasture".equals(brain.terrain.purpose)) throw new AssertionError("pasture");
            var cow=h.spawn(EntityTypes.COW,7,2,2);
            h.runAtTickTime(6930,()->{
                System.out.println("Hunt cowAlive="+cow.isAlive()+" beef="+bot.getInventory().countItem(Items.BEEF)
                    +" bot="+bot.position().subtract(origin)+" drop="+brain.memory);
                for (var item:bot.level().getEntitiesOfClass(ItemEntity.class,bot.getBoundingBox().inflate(16)))
                    System.out.println("Loose "+item.getItem()+" "+item.position().subtract(origin)+" seen="+bot.hasLineOfSight(item));
                if (cow.isAlive() || bot.getInventory().countItem(Items.BEEF)==0)
                    throw new AssertionError("hunt or pickup failed");
                bot.getInventory().clearContent();
                // Isolate raw log collection. The tools test exercises conversion.
                brain.enabled.remove(Skill.CRAFT);
                bot.snapTo(origin);
                bot.setDeltaMovement(Vec3.ZERO);
                for(int y=2;y<6;y++) h.setBlock(6,y,2,Blocks.OAK_LOG);
                h.setBlock(6,6,2,Blocks.OAK_LEAVES);
                h.setBlock(5,6,2,Blocks.OAK_LEAVES);
                brain.orchard.searchAt=0;
            });
        });
        h.runAtTickTime(7500,()->{
            for (int y=2;y<6;y++)
                if (h.getLevel().getBlockState(h.absolutePos(new BlockPos(6,y,2))).getBlock()==Blocks.OAK_LOG)
                    throw new AssertionError("oak not harvested");
            System.out.println("Logs collected="+bot.getInventory().countItem(Items.OAK_LOG));
            if(bot.getInventory().countItem(Items.OAK_LOG)==0) throw new AssertionError("timber not collected");
            Cleverman.agents.get(bot.getUUID()).enabled.add(Skill.CRAFT);
            FirstNight.run(h,bot);
        });
    }
}




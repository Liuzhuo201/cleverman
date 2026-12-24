package clever;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class NightTrial extends SkillsTrial {
    NightTrial(GameTestHelper h) { super(h); }

    NightTrial(GameTestHelper h,boolean meadow) { super(h,meadow); }

    void patrol(boolean wild) {
        var l=h.getLevel();
        var clock=l.registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        l.clockManager().setPaused(clock,false);
        l.clockManager().setTotalTicks(clock,0);
        Cleverman.metabolism=true;
        if(wild) {
            // Superflat is at y=4. Avoid filling the nighttime spawn cap with daytime slimes.
            var spawning=net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS;
            l.getGameRules().set(spawning,false,l.getServer());
            h.runAtTickTime(13000,()->l.getGameRules().set(spawning,true,l.getServer()));
            for(int x=-5;x<=5;x++) for(int z=-5;z<=5;z++)
                l.setChunkForced((base.getX()>>4)+x,(base.getZ()>>4)+z,true);
            // Use a plains biome so the local spawn table includes ordinary zombies and skeletons.
            h.runAtTickTime(1000,()->{
                int x=base.getX(), z=base.getZ();
                var server=l.getServer();
                for(int dx=-64;dx<64;dx+=32) for(int dz=-64;dz<64;dz+=32)
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                        "fillbiome "+(x+dx)+" 0 "+(z+dz)+" "+(x+dx+31)+" 11 "+(z+dz+31)+" minecraft:plains");
            });
            // GameTest does not keep distant entities ticking when a chase leaves its test box.
            for(int t=12900;t<=24000;t+=100) h.runAtTickTime(t,()->{
                if(!p.isAlive()) return;
                int cx=p.blockPosition().getX()>>4, cz=p.blockPosition().getZ()>>4;
                for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++)
                    l.setChunkForced(cx+x,cz+z,true);
            });
            // Open pasture around the resource patch. No hostile entities placed by this test.
            for(int t=13000;t<=23000;t+=1000) h.runAtTickTime(t,()->{
                var near=l.getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(64),
                    e->e instanceof net.minecraft.world.entity.monster.Enemy);
                System.out.println("PACK "+near.stream().collect(java.util.stream.Collectors.groupingBy(e->e.getType().toString(),java.util.stream.Collectors.counting())));
                System.out.println("WILD monsters="+near.size()+" difficulty="+l.getDifficulty()+" pos="+p.position().subtract(point(0,0,0)));
            });
        }
        h.runAtTickTime(92,()->{
            p.setHealth(20);
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(5);
        });
        for(int x:new int[]{-4,4}) {
            l.setBlockAndUpdate(base.offset(x,-1,0),Blocks.GRASS_BLOCK.defaultBlockState());
            for(int y=0;y<5;y++) l.setBlockAndUpdate(base.offset(x,y,0),Blocks.OAK_LOG.defaultBlockState());
            for(int z=-1;z<=1;z++) l.setBlockAndUpdate(base.offset(x,5,z),Blocks.OAK_LEAVES.defaultBlockState());
        }
        for(int x=-8;x<=8;x++) for(int y=0;y<2;y++) {
            var rock=y==1 && x%4==0 ? Blocks.IRON_ORE : y==0 && x%4==0 ? Blocks.COAL_ORE : Blocks.STONE;
            l.setBlockAndUpdate(base.offset(x,y,4),rock.defaultBlockState());
        }
        if(wild) {
            for(int x=-7;x<=7;x++) {
                l.setBlockAndUpdate(base.offset(x,0,5),Blocks.IRON_ORE.defaultBlockState());
                l.setBlockAndUpdate(base.offset(x,1,5),Blocks.COAL_ORE.defaultBlockState());
            }
        }
        for(int x=-3;x<=3;x+=2) h.spawn(EntityTypes.COW,x+(wild?35:3),wild?-2:14,1);
        for(int t:new int[]{100,1200,3000,6000,10000,12950,15000,18000,21000,23000,24050}) {
            h.runAtTickTime(t,()->{
                var w=b.workshop;
                System.out.println("PLAN "+t+" time="+l.getOverworldClockTime()+" hp="+p.getHealth()+" hunger="+p.getFoodData().getFoodLevel()
                    +" armor="+p.getArmorValue()+" steak="+w.count(Items.COOKED_BEEF)+" food="+b.plan.food+" task="+b.action+" stone="+w.has(Items.STONE_PICKAXE)+" sword="+w.has(Items.STONE_SWORD)
                    +" shield="+w.has(Items.SHIELD)+b.plan.status());
                if(!p.isAlive()) throw new AssertionError("died on patrol");
                if(t==12950) check(b.plan.committed && w.has(Items.STONE_PICKAXE),"ready before night");
                if(t==24050) {
                    check(l.getOverworldClockTime()>=24000 && nightKills>=6 && both,"dawn after six kills of both types");
                    h.succeed();
                }
            });
        }
        // Independent release points. No target assignment, equipment grants, respawns or healing for the bot.
        for(int i=0;!wild && i<10;i++) {
            int n=i;
            h.runAtTickTime(13100+i*950,()->{
                if(b.plan.kills()>=6) return;
                int x=(n%4<2?-6:6)+3, z=(n%2==0?-6:2)+3;
                if(n%2==0) {
                    var s=h.spawn(EntityTypes.SKELETON,x,14,z);
                    s.setItemInHand(MAIN_HAND,new ItemStack(Items.BOW));
                } else h.spawn(EntityTypes.ZOMBIE,x,14,z);
                System.out.println("RELEASE "+n+" distance="+p.position().distanceTo(point(x-3,0,z-3)));
            });
        }
        h.runAtTickTime(23100,()->{nightKills=b.plan.kills();both=b.plan.zombies>0 && b.plan.skeletons>0;});
    }
    int nightKills;
    boolean both;
    Mob attacker;
    void threats() {
        var l=h.getLevel();
        var clock=l.registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        l.clockManager().setPaused(clock,true);
        l.clockManager().setTotalTicks(clock,15000);
        var types=java.util.List.of(EntityTypes.PILLAGER,EntityTypes.ZOMBIE,EntityTypes.SKELETON,
            EntityTypes.SPIDER,EntityTypes.HUSK,EntityTypes.STRAY,EntityTypes.DROWNED,EntityTypes.VINDICATOR,
            EntityTypes.CAVE_SPIDER,EntityTypes.SLIME,EntityTypes.WITCH,EntityTypes.BOGGED,
            EntityTypes.PARCHED,EntityTypes.ZOMBIE_VILLAGER,EntityTypes.SILVERFISH,EntityTypes.PHANTOM,
            EntityTypes.ENDERMAN,EntityTypes.EVOKER,EntityTypes.CREEPER);
        for(int i=0;i<types.size();i++) {
            var type=types.get(i);
            int start=110+i*600;
            h.runAtTickTime(start,()->{
                for(var mob:l.getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(80))) mob.discard();
                b.change("reset trial");
                b.fleeUntil=0;
                p.snapTo(point(-4,0,0));
                p.fallDistance=0;
                p.setDeltaMovement(Vec3.ZERO);
                p.removeAllEffects();
                p.setHealth(20);
                p.getFoodData().setFoodLevel(20);
                p.getFoodData().setSaturation(5);
                p.getInventory().clearContent();
                p.getInventory().setItem(0,new ItemStack(Items.STONE_SWORD));
                p.getInventory().setItem(1,new ItemStack(Items.SHIELD));
                p.getInventory().setItem(2,new ItemStack(Items.BEEF,4));
                attacker=h.spawn(type,9,14,3);
                if(attacker instanceof Zombie z) z.setBaby(false);
                if(attacker instanceof Slime s) s.setSize(4,true);
                if(type==EntityTypes.HUSK) attacker.setItemInHand(MAIN_HAND,new ItemStack(Items.IRON_SPEAR));
                if(type==EntityTypes.PILLAGER) attacker.setItemInHand(MAIN_HAND,new ItemStack(Items.CROSSBOW));
                if(type==EntityTypes.VINDICATOR) attacker.setItemInHand(MAIN_HAND,new ItemStack(Items.IRON_AXE));
                if(attacker instanceof AbstractSkeleton) attacker.setItemInHand(MAIN_HAND,new ItemStack(Items.BOW));
                if(type==EntityTypes.PHANTOM) attacker.snapTo(point(5,5,0));
                attacker.setTarget(p);
            });
            h.runAtTickTime(start+550,()->{
                System.out.println("THREAT "+type+" hp="+p.getHealth()+" mob="+attacker.getHealth()+" shield="+p.getOffhandItem().getDamageValue()+" task="+b.action);
                check(p.isAlive() && (type!=EntityTypes.PILLAGER || attacker.isDeadOrDying()),"survive "+type);
                if(type==EntityTypes.CREEPER) h.succeed();
            });
        }
    }
}

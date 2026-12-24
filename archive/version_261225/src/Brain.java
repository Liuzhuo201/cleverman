package clever;

import carpet.fakes.ServerPlayerInterface;
import carpet.helpers.EntityPlayerActionPack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import java.util.Comparator;
import java.util.List;

final class Brain {
    final java.util.EnumSet<Skill> enabled=java.util.EnumSet.allOf(Skill.class);
    final Swimming swimming;
    final Workshop workshop;
    final Mining mining;
    final Combat combat;
    final NightPlan plan;
    final Rest rest;
    final ServerPlayer player;
    final EntityPlayerActionPack controls;
    final Terrain terrain;
    final Motion motion;
    final Orchard orchard;
    final Shelter shelter;
    String action = "idle";
    Vec3 memory;
    int expires, deadline, retry, fleeUntil, scanUntil;
    Vec3 threat;
    List<Vec3> threats=List.of();
    Animal prey;
    int huntUntil, huntRetry, woolRetry, woolHunts;

    Brain(ServerPlayer p) {
        player = p;
        swimming = new Swimming(this);
        workshop = new Workshop(this);
        mining = new Mining(this);
        combat = new Combat(this);
        plan = new NightPlan(this);
        rest = new Rest(this);
        terrain = new Terrain(p);
        motion = new Motion(this);
        orchard = new Orchard(this);
        shelter = new Shelter(this);
        controls = ((ServerPlayerInterface)p).getActionPack();
    }

    static boolean edible(ItemStack stack) {
        var item = stack.getItem();
        return item == Items.APPLE || item == Items.BREAD || item == Items.CARROT
            || item == Items.COOKED_BEEF || item == Items.BAKED_POTATO
            || item == Items.BEEF || item == Items.PORKCHOP || item == Items.MUTTON
            || item == Items.COOKED_PORKCHOP || item == Items.COOKED_MUTTON;
    }

    void change(String next) {
        if (action.equals(next)) return;
        controls.stopAll();
        motion.reset();
        player.stopUsingItem();
        action = next;
        System.out.printf("Cleverman %s tick=%d action=%s pos=%s food=%d saturation=%.2f hp=%.1f%n",
            player.getScoreboardName(), player.tickCount, next, player.position(),
            player.getFoodData().getFoodLevel(), player.getFoodData().getSaturationLevel(), player.getHealth());
    }

    void walk(String state, Vec3 goal, boolean fast) {
        if (enabled.contains(Skill.SWIM) && swimming.enter(goal,state.equals("retreat"))) return;
        change(state);
        motion.walk(goal,fast);
    }

    void abandon(int tick) {
        switch (action) {
            case "circle back to camp", "return to resources" -> plan.retry=tick+160;
            case "close for melee" -> {
                combat.avoided=combat.pursuit;
                combat.avoidUntil=tick+160;
            }
            case "collect" -> { memory=null; retry=tick+60; }
            case "pursue" -> { prey=null; huntRetry=tick+60; }
            case "collect wool" -> woolRetry=tick+100;
            case "approach oak" -> { orchard.root=null; orchard.searchAt=tick+80; }
            case "gather timber" -> orchard.waitUntil=tick;
            case "reach campsite" -> { shelter.plot=null; shelter.nextSearch=tick+40; }
            case "retrieve dirt", "find soil" -> shelter.stalled=160;
            case "return to workbench", "return to furnace" -> workshop.retry=tick+160;
            case "return to bed" -> rest.retry=tick+200;
            case "approach mine", "collect minerals" -> mining.defer(tick);
        }
        terrain.avoid=motion.destination;
        terrain.avoidUntil=tick+80;
        terrain.waypoint=null;
        change("reorient");
    }

    boolean danger(int tick) {
        var seen=player.level().getEntitiesOfClass(Mob.class,player.getBoundingBox().inflate(plan.patrol()?32:18),
            e -> e instanceof Enemy && e.isAlive() && player.distanceToSqr(e)<=combat.rangeSquared(e)
                && player.hasLineOfSight(e));
        var closest=seen.stream().min(Comparator.comparingDouble(e ->
            player.distanceToSqr(e)*(e instanceof Creeper ? .2 : combat.ranged(e) ? .65 : 1)));
        if (closest.isPresent()) {
            threats=seen.stream().map(Mob::position).toList();
            terrain.danger=threats;
            terrain.dangerUntil=tick+160;
            var enemy=closest.get();
            if ((tick>=fleeUntil || player.distanceToSqr(enemy)<16) && (seen.size()==1 || combat.isolated(enemy,seen)) && enabled.contains(Skill.COMBAT) && combat.engage(enemy,tick)) {
                fleeUntil=0;
                return true;
            }
            threat=enemy.position();
            if (tick>=fleeUntil) fleeUntil=tick+(enemy instanceof Creeper ? 24 : plan.active() && plan.food>0 ? 38 : 8);
            terrain.waypoint=null;
        }
        if (tick>=fleeUntil) return false;
        var away=player.position().subtract(threat);
        walk("retreat",player.position().add(away),true);
        return true;
    }

    boolean useful(Animal a) {
        var type=a.getType();
        return (type==EntityTypes.COW || type==EntityTypes.PIG || type==EntityTypes.SHEEP)
            && a.isAlive() && !a.isBaby() && !a.hasCustomName() && !a.isLeashed()
            && !a.isVehicle() && player.distanceToSqr(a)<400 && player.hasLineOfSight(a);
    }

    boolean hunt(int tick,boolean woolOnly) {
        if (tick<huntRetry) return false;
        if (prey!=null && !useful(prey)) {
            if (!prey.isAlive()) {
                huntRetry=tick+30;
                prey=null;
                change("check drops");
                return true;
            }
            prey=null;
            return false;
        }
        if (prey==null) {
            prey=player.level().getEntitiesOfClass(Animal.class,player.getBoundingBox().inflate(20),
                a->useful(a) && (!woolOnly || a.getType()==EntityTypes.SHEEP))
                .stream().min(Comparator.comparingDouble(a->player.distanceToSqr(a))).orElse(null);
            if (prey==null) return false;
            if (woolOnly) woolHunts++;
            huntUntil=tick+400;
        }
        if (tick>=huntUntil) {
            prey=null;
            huntRetry=tick+160;
            return false;
        }
        if (!player.isWithinEntityInteractionRange(prey,0)) {
            walk("pursue",prey.position(),true);
        } else {
            change("hunt");
            if (!workshop.hold(Items.STONE_SWORD)) workshop.hold(Items.WOODEN_SWORD);
            controls.lookAt(prey.getBoundingBox().getCenter());
            if (player.getAttackStrengthScale(0)>=.99f) {
                player.attack(prey);
                player.swing(InteractionHand.MAIN_HAND,player.getMainHandItem().getAttackAnimation(),false);
            }
        }
        return true;
    }

    void think() {
        int tick=player.tickCount;
        plan.update();
        if (player.isSleeping()) { change("sleep"); return; }
        if (enabled.contains(Skill.SWIM) && swimming.update(tick)) return;
        if (shelter.secure(tick)) return;
        if (danger(tick)) {
            shelter.interrupt();
            return;
        }
        plan.observe(tick);
        var inv=player.getInventory();
        boolean supplied=false;
        for (int i=0;i<36;i++) {
            if (!edible(inv.getItem(i))) continue;
            supplied=true;
            memory=null;
            if (plan.stage!=NightPlan.Stage.SUPPLIES && prey!=null && prey.getType()!=EntityTypes.SHEEP) prey=null;
            int appetite=20-player.getFoodData().getFoodLevel();
            if (appetite==0 || (appetite<3 && player.getHealth()>=player.getMaxHealth())) break;
            if (i>=9) {
                inv.pickSlot(i);
                i=inv.getSelectedSlot();
            }
            if (!action.equals("eat") || inv.getSelectedSlot()!=i) {
                change("eat");
                inv.setSelectedSlot(i);
                controls.start(EntityPlayerActionPack.ActionType.USE,EntityPlayerActionPack.Action.continuous());
            }
            return;
        }
        if (plan.committed && plan.kills()<NightPlan.GOAL) {
            if (plan.stage==NightPlan.Stage.RECOVER && player.getFoodData().getFoodLevel()>=18) {
                change("recover between fights");
                return;
            }
            if (plan.patrol()) {
                if(plan.stayLocal(tick)) return;
                terrain.survey(tick);
                if (terrain.waypoint==null) change("scan for monsters");
                else walk("night patrol",terrain.waypoint,false);
                return;
            }
        }
        if (!plan.committed && enabled.contains(Skill.SLEEP) && rest.work(tick)) return;
        boolean bedAvailable=enabled.contains(Skill.SLEEP) && tick>=rest.retry && (rest.bed!=null || workshop.bed());
        if (!plan.committed && !(plan.active() && shelter.time()<9500) && !bedAvailable && enabled.contains(Skill.SHELTER) && shelter.prepare(tick,supplied)) return;
        boolean stock=plan.stage==NightPlan.Stage.SUPPLIES;
        if (plan.active() && workshop.collectAt>0 && tick>=workshop.collectAt
                && enabled.contains(Skill.CRAFT) && workshop.work(tick)) return;
        if (plan.active() && workshop.collectAt>0 && !supplied && player.getFoodData().getFoodLevel()>=17) supplied=true;
        if ((!supplied || stock) && tick>=retry) {
            var food=player.level().getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(14),
                e -> e.isAlive() && edible(e.getItem()) && player.distanceToSqr(e)<=196 && player.hasLineOfSight(e))
                .stream().min(Comparator.comparingDouble(e->player.distanceToSqr(e)));
            if (food.isPresent()) {
                memory=food.get().position();
                expires=tick+120;
            } else if (tick>=expires || (memory!=null && player.distanceToSqr(memory)<1)) memory=null;
            if (memory!=null) {
                if (!action.equals("collect")) deadline=tick+160;
                if (tick<deadline) {
                    walk("collect",memory,false);
                    return;
                }
                memory=null;
                retry=tick+80;
            }
        }
        if ((!supplied || stock) && enabled.contains(Skill.HUNT) && hunt(tick,false)) return;
        if (enabled.contains(Skill.WOOD) && (orchard.root!=null || tick<orchard.waitUntil) && orchard.work(tick)) return;
        boolean needWool=!plan.committed && plan.stage!=NightPlan.Stage.SUPPLIES && enabled.contains(Skill.SLEEP) && enabled.contains(Skill.CRAFT) && rest.bed==null
                && !workshop.bed() && !workshop.readyBed() && tick>=woolRetry;
        if (needWool) {
            var wool=player.level().getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(10),
                e->e.isAlive() && Items.WOOL.asList().contains(e.getItem().getItem()) && player.hasLineOfSight(e));
            if (!wool.isEmpty()) {
                walk("collect wool",wool.getFirst().position(),false);
                return;
            }
        }
        if (enabled.contains(Skill.CRAFT) && workshop.work(tick)) return;
        if (enabled.contains(Skill.WOOD) && workshop.needWood() && orchard.work(tick)) return;
        if (enabled.contains(Skill.MINE) && mining.work(tick)) return;
        if (plan.revisit(tick)) return;
        if (needWool && supplied && workshop.pick() && enabled.contains(Skill.HUNT)
                && (woolHunts<3 || prey!=null) && hunt(tick,true)) return;
        if (plan.stayLocal(tick)) return;
        if (action.equals("idle") || action.equals("eat")) scanUntil=tick+20;
        if (tick<scanUntil && player.getFoodData().getFoodLevel()<20) {
            change("scan");
            return;
        }
        terrain.survey(tick);
        if (terrain.waypoint==null) change("scan");
        else walk(terrain.purpose,terrain.waypoint,false);
    }
}

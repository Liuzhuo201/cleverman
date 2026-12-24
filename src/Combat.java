package clever;

import carpet.helpers.EntityPlayerActionPack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

final class Combat {
    final Brain b;
    final ServerPlayer p;
    int jumpingUntil, avoidUntil;
    Mob avoided, pursuit;
    int aerialHits, pushes;

    Combat(Brain brain) { b=brain; p=b.player; }

    boolean cliff(Mob enemy) {
        Vec3 dir=enemy.position().subtract(p.position()).multiply(1,0,1).normalize();
        var behind=BlockPos.containing(enemy.position().add(dir.scale(1.25)));
        for(int depth=0;depth<=3;depth++) if(!b.terrain.clear(behind.below(depth))) return false;
        return b.terrain.floor(enemy.blockPosition().below()) && p.onGround() && b.terrain.floor(p.blockPosition().below());
    }

    boolean ranged(Mob e) { return e instanceof AbstractSkeleton || e instanceof Pillager
        || e.getMainHandItem().is(net.minecraft.tags.ItemTags.SPEARS) || e.getMainHandItem().is(Items.TRIDENT); }

    int rangeSquared(Mob e) {
        if (e instanceof Slime slime) return slime.getSize()==1 ? -1 : 36;
        if(e.getType()==EntityTypes.ENDERMAN && e.getTarget()!=p) return -1;
        if(e.getType()==EntityTypes.WITCH || e.getType()==EntityTypes.EVOKER) return 20*20;
        if(e==avoided && p.tickCount<avoidUntil && p.distanceToSqr(e)>25) return -1;
        if (Math.abs(p.getY()-e.getY())>6 && e.getTarget()!=p) return -1;
        if (b.plan.patrol() && (e instanceof Zombie || e instanceof Skeleton)) return 32*32;
        if (e instanceof Creeper) return b.plan.patrol() && e.getTarget()!=p ? 11*11 : 18*18;
        if (ranged(e) || e instanceof Vindicator) return 18*18;
        return e.getTarget()==p ? 14*14 : 7*7;
    }

    boolean isolated(Mob target,java.util.List<Mob> seen) {
        if (seen.stream().anyMatch(e->e instanceof Creeper)) return false;
        // Distant patrol sightings should not be treated as a surrounding pack.
        if (b.plan.patrol() && seen.stream().filter(e->p.distanceToSqr(e)<144).count()<=1) return true;
        if (ranged(target) && p.distanceToSqr(target)<169 && b.enabled.contains(Skill.SHIELD)
                && b.workshop.has(Items.SHIELD) && seen.stream().noneMatch(e->e!=target && p.distanceToSqr(e)<25)) return true;
        if (p.getHealth()>=13 && b.workshop.has(Items.STONE_SWORD)) {
            if (seen.stream().allMatch(e->e instanceof Slime)) return true;
            if (seen.size()<=4 && seen.stream().allMatch(e->e instanceof Slime || e instanceof Zombie
                    || e instanceof Spider || ranged(e)) && seen.stream().filter(this::ranged).count()<=1) return true;
        }
        if (seen.size()==2 && p.getHealth()>=13 && b.workshop.has(Items.STONE_SWORD)
                && b.enabled.contains(Skill.SHIELD) && b.workshop.has(Items.SHIELD)
                && seen.stream().allMatch(e->e instanceof Zombie || ranged(e))) {
            return ranged(target) || p.distanceToSqr(target)<36;
        }
        if(p.distanceToSqr(target)>64) return false;
        for(var other:seen) if(other!=target && (other instanceof Creeper || ranged(other)
                || p.distanceToSqr(other)<100 || target.distanceToSqr(other)<64)) return false;
        return true;
    }

    boolean equipShield() {
        if(p.getOffhandItem().is(Items.SHIELD)) return true;
        int index=b.workshop.slot(Items.SHIELD);
        if(index<0 || p.containerMenu!=p.inventoryMenu) return false;
        int src=p.inventoryMenu.findSlot(p.getInventory(),index).orElse(-1);
        if(src<0) return false;
        p.inventoryMenu.clicked(src,Inventory.SLOT_OFFHAND,ContainerInput.SWAP,p);
        return p.getOffhandItem().is(Items.SHIELD);
    }

    void sword() {
        var w=b.workshop;
        if (!w.hold(Items.IRON_SWORD) && !w.hold(Items.STONE_SWORD)) w.hold(Items.WOODEN_SWORD);
    }

    boolean engage(Mob enemy,int tick) {
        boolean archer=ranged(enemy);
        boolean caster=enemy.getType()==EntityTypes.WITCH || enemy.getType()==EntityTypes.EVOKER;
        boolean flier=enemy.getType()==EntityTypes.PHANTOM;
        if(flier && !p.isWithinEntityInteractionRange(enemy,0)) return false;
        if (!(enemy instanceof Zombie || archer || enemy instanceof Spider || enemy instanceof Slime
                || enemy instanceof Vindicator || caster || flier || enemy.getType()==EntityTypes.SILVERFISH
                || enemy.getType()==EntityTypes.ENDERMAN)) return false;
        var w=b.workshop;
        boolean weapon=w.has(Items.IRON_SWORD) || w.has(Items.STONE_SWORD) || w.has(Items.WOODEN_SWORD);
        boolean reach=p.isWithinEntityInteractionRange(enemy,0);
        boolean push=reach && cliff(enemy);
        boolean shield=b.enabled.contains(Skill.SHIELD) && w.has(Items.SHIELD);
        if(p.getHealth()<10 && !reach) return false;
        if (b.plan.stage==NightPlan.Stage.RECOVER && !reach && !(archer && shield)) return false;
        boolean axe=enemy instanceof Vindicator || enemy.getType()==EntityTypes.ENDERMAN;
        if (axe && weapon && !push) {
            sword();
            // Do not trade blows with an axe. Back away while the sword recharges.
            if(!reach && p.distanceToSqr(enemy)>36 && p.getHealth()<16) return false;
            if((!reach && p.distanceToSqr(enemy)<30) || p.getAttackStrengthScale(0)<.95f) {
                b.change("space axe attacks");
                b.controls.lookAt(enemy.getEyePosition());
                var back=p.position().subtract(enemy.position()).multiply(1,0,1).normalize();
                b.controls.setForward(b.terrain.step(BlockPos.containing(p.position().add(back)))==0 ? -.65f : 0);
                return true;
            }
        }
        if (archer && shield) {
            if(weapon) { sword(); shield=equipShield(); }
            else w.hold(Items.SHIELD);
            if (shield && (!weapon || !reach || p.getAttackStrengthScale(0)<.95f)) {
                var next=BlockPos.containing(p.position().add(enemy.position().subtract(p.position()).multiply(1,0,1).normalize()));
                boolean safe=b.terrain.step(next)==0;
                if(!safe && enemy.getY()<p.getY()-3) return false;
                if (safe || reach || !weapon) {
                    b.change("block arrows");
                    b.controls.lookAt(enemy.getEyePosition());
                    var hand=weapon ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                    if (!p.isUsingItem()) p.gameMode.useItem(p,p.level(),p.getItemInHand(hand),hand);
                    b.controls.setForward(weapon && !reach && safe ? 1 : 0);
                    return true;
                }
            }
        }
        if (!weapon && !push) return false;
        if (archer && !reach && !shield && p.distanceToSqr(enemy)>25) return false;
        if (!reach) {
            sword();
            pursuit=enemy;
            b.walk("close for melee",enemy.position(),true);
            return true;
        }
        b.change(push?"ledge strike":"melee");
        sword();
        b.controls.lookAt(enemy.getBoundingBox().getCenter());
        if(p.getAttackStrengthScale(0)<.95f) return true;
        if (push || axe) {
            b.controls.setSprinting(true);
            if(push) pushes++;
        } else {
            if (!archer && !caster && !flier && p.onGround() && tick>=jumpingUntil+16 && b.terrain.clear(p.blockPosition().above(2))) {
                b.controls.start(EntityPlayerActionPack.ActionType.JUMP,EntityPlayerActionPack.Action.once());
                jumpingUntil=tick+14;
                return true;
            }
            if (!archer && !caster && !flier && tick<jumpingUntil && p.getDeltaMovement().y>=0) return true;
            if (!p.onGround() && p.getDeltaMovement().y<0) aerialHits++;
        }
        p.attack(enemy);
        if(enemy.isDeadOrDying() && enemy.getKillCredit()==p) b.plan.record(enemy);
        p.swing(InteractionHand.MAIN_HAND,p.getMainHandItem().getAttackAnimation(),false);
        return true;
    }
}

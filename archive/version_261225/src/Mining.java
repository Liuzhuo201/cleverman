package clever;

import carpet.helpers.EntityPlayerActionPack;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class Mining {
    final Brain b;
    final ServerPlayer p;
    BlockPos target;
    int searchAt, timeout;
    Mining(Brain brain) { b=brain; p=b.player; }
    void defer(int tick) { target=null; searchAt=tick+65; }

    int value(BlockPos pos) {
        var block=p.level().getBlockState(pos).getBlock();
        var w=b.workshop;
        if (b.plan.active() && block==Blocks.STONE && !w.has(Items.STONE_PICKAXE) && w.count(Items.COBBLESTONE)<3) return 100;
        if(block==Blocks.IRON_ORE && (w.has(Items.STONE_PICKAXE)||w.has(Items.IRON_PICKAXE)) && w.count(Items.RAW_IRON)<6) return 60;
        if(block==Blocks.COAL_ORE && w.count(Items.COAL)<6) return 30;
        if(block==Blocks.STONE && ((!w.has(Items.FURNACE) && w.furnace==null) || !w.has(Items.STONE_PICKAXE) || !w.has(Items.STONE_SWORD))
            && w.count(Items.COBBLESTONE)<16) return 1;
        return 0;
    }

    boolean aimed() {
        var ray=b.shelter.hit();
        return target!=null && ray!=null && target.equals(ray.getBlockPos()) && value(target)>0;
    }
    void guard() {
        if (b.action.equals("mine stone or ore") && !aimed()) {
            b.change("check mine");
            target=null;
        }
    }
    boolean work(int tick) {
        var w=b.workshop;
        if (!w.pick() || tick<searchAt || p.getInventory().getFreeSlot()<0) return false;
        if (target==null) {
            var drops=p.level().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(7),
                e->e.isAlive() && (e.getItem().getItem()==Items.COBBLESTONE || e.getItem().getItem()==Items.COAL
                || e.getItem().getItem()==Items.RAW_IRON) && p.hasLineOfSight(e));
            var nearest=drops.stream().min(Comparator.comparingDouble(e->p.distanceToSqr(e)));
            if(nearest.isPresent()) {
                b.walk("collect minerals",nearest.get().position(),false);
                return true;
            }
            var here=p.blockPosition();
            double best=-Double.MAX_VALUE;
            for (var pos:BlockPos.betweenClosed(here.offset(-6,0,-6),here.offset(6,2,6))) {
                int worth=value(pos);
                if (worth==0 || !b.terrain.visible(pos) || pos.getX()==here.getX() && pos.getZ()==here.getZ()) continue;
                double score=worth-p.distanceToSqr(Vec3.atCenterOf(pos));
                if(score>best) { best=score; target=pos.immutable(); }
            }
            if (target==null) {searchAt=tick+25; return false;}
            timeout=tick+160;
        }
        if(tick>=timeout || value(target)==0) {defer(tick);return false;}
        var center=Vec3.atCenterOf(target);
        if (p.getEyePosition().distanceTo(center)>4.4 || !b.terrain.visible(target)) {
            b.walk("approach mine",center,false);
            return true;
        }
        if (!b.action.equals("mine stone or ore")) {
            b.change("mine stone or ore");
            if(!w.hold(Items.IRON_PICKAXE) && !w.hold(Items.STONE_PICKAXE)) w.hold(Items.WOODEN_PICKAXE);
            b.controls.lookAt(center);
            if(aimed()) b.controls.start(EntityPlayerActionPack.ActionType.ATTACK,EntityPlayerActionPack.Action.continuous());
        }
        return true;
    }
}

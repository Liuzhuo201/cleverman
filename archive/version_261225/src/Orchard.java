package clever;

import carpet.helpers.EntityPlayerActionPack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

// A visible trunk rooted in soil with a natural canopy is a candidate, not proof of ownership.
final class Orchard {
    final Brain brain;
    final ServerPlayer p;
    BlockPos root, target;
    int searchAt, giveUp, waitUntil;
    int height;

    Orchard(Brain brain) { this.brain=brain; p=brain.player; }

    boolean log(BlockPos pos) {
        var b=p.level().getBlockState(pos).getBlock();
        return Workshop.WOODS.containsKey(b.asItem());
    }

    boolean leaf(BlockPos pos) {
        var s=p.level().getBlockState(pos);
        return s.hasProperty(BlockStateProperties.PERSISTENT)
            && !s.getValue(BlockStateProperties.PERSISTENT);
    }

    void find(int tick) {
        searchAt=tick+32;
        double best=121;
        for (var pos:BlockPos.betweenClosed(p.blockPosition().offset(-10,-2,-10),p.blockPosition().offset(10,2,10))) {
            if (!log(pos)) continue;
            var ground=p.level().getBlockState(pos.below()).getBlock();
            if (ground!=Blocks.GRASS_BLOCK && ground!=Blocks.DIRT && ground!=Blocks.PODZOL) continue;
            double d=p.distanceToSqr(Vec3.atCenterOf(pos));
            if (d>=best || !brain.terrain.visible(pos)) continue;
            int n=1;
            while (n<=8 && log(pos.above(n))) n++;
            if (n<2 || n>8) continue;
            boolean canopy=false;
            for (var q:BlockPos.betweenClosed(pos.offset(-2,n-1,-2),pos.offset(2,n+1,2))) {
                if (leaf(q) && brain.terrain.visible(q)) { canopy=true; break; }
            }
            if (!canopy) continue;
            root=pos.immutable();
            height=Math.min(n,5);
            best=d;
            giveUp=tick+600;
        }
    }

    boolean work(int tick) {
        if (tick<waitUntil) {
            var logs=p.level().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(6),
                e -> Workshop.WOODS.containsKey(e.getItem().getItem())
                    && p.hasLineOfSight(e));
            if (!logs.isEmpty()) {
                brain.walk("gather timber",logs.getFirst().position(),false);
                return true;
            }
            brain.change("watch for apples");
            return true;
        }
        if (root==null && tick>=searchAt) find(tick);
        if (root==null) return false;
        if (tick>=giveUp) {
            root=null;
            searchAt=tick+240;
            return false;
        }
        BlockPos next=null;
        for(int i=0;i<height;i++) if(log(root.above(i))) { next=root.above(i); break; }
        if (next==null) {
            root=null;
            waitUntil=tick+100;
            brain.change("watch for apples");
            return true;
        }
        var center=Vec3.atCenterOf(next);
        if (p.getEyePosition().distanceTo(center)>4.4 || !brain.terrain.visible(next)) {
            brain.walk("approach oak",center,false);
            return true;
        }
        if (!next.equals(target) || !brain.action.equals("cut oak")) {
            brain.change("aim at oak");
            target=next;
        }
        brain.controls.lookAt(center);
        if (!aimed()) brain.change("aim at oak");
        else if (!brain.action.equals("cut oak")) {
            brain.change("cut oak");
            brain.controls.start(EntityPlayerActionPack.ActionType.ATTACK,EntityPlayerActionPack.Action.continuous());
        }
        return true;
    }

    boolean aimed() {
        return target!=null && log(target)
            && p.pick(4.5,1,false) instanceof net.minecraft.world.phys.BlockHitResult hit
            && hit.getBlockPos().equals(target);
    }
}

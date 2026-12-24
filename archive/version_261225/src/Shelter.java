package clever;

import carpet.helpers.EntityPlayerActionPack;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// One-cell hut. All construction is done through player reach, inventory and block faces.
final class Shelter {
    static final Direction[] SIDES={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
    final Brain brain;
    final ServerPlayer p;
    BlockPos site, mine, plot;
    BlockPos doorway;
    int nextSearch, started, lastPlace, miningSince, lastCount, stalled;
    boolean sealed;
    Shelter(Brain b) { brain=b; p=b.player; }

    int time() { return Math.floorMod(p.level().getOverworldClockTime(),24000); }
    boolean night() { return time()>=10500 || time()<400; }

    boolean soil(BlockPos pos) {
        var b=p.level().getBlockState(pos).getBlock();
        return b==Blocks.DIRT || b==Blocks.GRASS_BLOCK;
    }

    boolean selectDirt() {
        var inv=p.getInventory();
        for (int i=0;i<36;i++) if (inv.getItem(i).getItem()==Items.DIRT) {
            if (i<9) inv.setSelectedSlot(i);
            else inv.pickSlot(i);
            return true;
        }
        return false;
    }

    void interrupt() {
        plot=null;
        if (!sealed) site=null;
    }

    BlockHitResult hit() {
        var r=p.pick(p.blockInteractionRange(),1,false);
        return r instanceof BlockHitResult h && h.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK ? h : null;
    }

    void guardMining() {
        if (mine==null) return;
        if (!brain.action.equals("gather dirt") && !brain.action.equals("open shelter")) {
            mine=null;
            return;
        }
        var h=hit();
        if (h==null || !h.getBlockPos().equals(mine) || !soil(mine)) {
            brain.change("inspect shelter");
            mine=null;
        }
    }

    void dig(BlockPos pos,String action) {
        if (pos.equals(mine) && brain.action.equals(action)) return;
        brain.change("inspect shelter");
        brain.controls.lookAt(pos.getY()<p.blockPosition().getY()
            ? Vec3.atCenterOf(pos).add(0,.49,0) : Vec3.atCenterOf(pos));
        var h=hit();
        if (h==null || !h.getBlockPos().equals(pos) || !soil(pos)) return;
        mine=pos;
        miningSince=p.tickCount;
        brain.change(action);
        brain.controls.start(EntityPlayerActionPack.ActionType.ATTACK,EntityPlayerActionPack.Action.continuous());
    }

    boolean collect(int tick) {
        var drop=p.level().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(5),
            e->e.isAlive() && e.getItem().getItem()==Items.DIRT && p.hasLineOfSight(e))
            .stream().min(Comparator.comparingDouble(e->p.distanceToSqr(e)));
        if (drop.isPresent()) {
            brain.walk("retrieve dirt",drop.get().position(),false);
            return true;
        }
        if (mine!=null) {
            if (tick-miningSince<80) return true;
            brain.change("inspect shelter");
            mine=null;
            return false;
        }
        if (!p.onGround()) return false;
        var here=p.blockPosition();
        for (var d:SIDES) {
            var pos=here.relative(d).below();
            if (!soil(pos) || !p.level().isEmptyBlock(pos.above())
                    || !brain.terrain.visible(pos,Vec3.atBottomCenterOf(pos.above()))) continue;
            // Never dig beneath the player's footprint.
            if (p.getBoundingBox().inflate(.02).intersects(new net.minecraft.world.phys.AABB(pos))) continue;
            dig(pos,"gather dirt");
            if (mine!=null) return true;
        }
        // After mining a ring around ourselves, step toward fresh exposed soil.
        var next=BlockPos.betweenClosedStream(here.offset(-4,-2,-4),here.offset(4,0,4))
            .filter(q->soil(q) && p.level().isEmptyBlock(q.above()) && q.distManhattan(here)>2
                && brain.terrain.visible(q,Vec3.atBottomCenterOf(q.above())))
            .map(BlockPos::immutable)
            .min(Comparator.comparingDouble(q->p.distanceToSqr(Vec3.atBottomCenterOf(q.above()))));
        if (next.isEmpty()) return false;
        brain.walk("find soil",Vec3.atBottomCenterOf(next.get().above()),false);
        return true;
    }

    boolean fits(BlockPos pos) {
        if (!brain.terrain.floor(pos.below()) || !p.level().isEmptyBlock(pos.above(2))
                || !p.level().isEmptyBlock(pos.above(3))) return false;
        for (var d:SIDES) {
            var side=pos.relative(d);
            if (!brain.terrain.floor(side.below()) || !p.level().isEmptyBlock(side)
                    || !p.level().isEmptyBlock(side.above()) || !p.level().isEmptyBlock(side.above(2))) return false;
        }
        return p.level().isEmptyBlock(pos) && p.level().isEmptyBlock(pos.above()) && exitFor(pos)!=null;
    }

    BlockPos exitFor(BlockPos pos) {
        for (var d:SIDES) {
            if (brain.terrain.step(pos.relative(d,2))==0) return pos.relative(d);
        }
        return null;
    }

    boolean choose(int tick) {
        if (plot!=null && tick-started>140) plot=null;
        if (plot==null) {
            if (tick<nextSearch) return false;
            nextSearch=tick+24;
            var here=p.blockPosition();
            double best=64;
            for (var pos:BlockPos.betweenClosed(here.offset(-6,-1,-6),here.offset(6,1,6))) {
                double dist=p.distanceToSqr(Vec3.atBottomCenterOf(pos));
                if (dist<best && fits(pos) && brain.terrain.visible(pos.below(),Vec3.atBottomCenterOf(pos))) {
                    plot=pos.immutable();
                    best=dist;
                }
            }
            started=tick;
        }
        if (plot==null) return false;
        var center=Vec3.atBottomCenterOf(plot);
        if (p.distanceToSqr(center)>.025 || !p.onGround()) {
            brain.walk("reach campsite",center,false);
            return true;
        }
        brain.change("settle");
        if (!fits(plot)) { plot=null; return false; }
        site=plot;
        doorway=exitFor(site);
        plot=null;
        started=tick;
        return true;
    }

    void place(BlockPos support,Direction face) {
        Vec3 point=Vec3.atCenterOf(support).relative(face,.499);
        brain.controls.lookAt(point);
        var ray=hit();
        if (ray==null || !ray.getBlockPos().equals(support) || ray.getDirection()!=face || !selectDirt()) return;
        var result=p.gameMode.useItemOn(p,p.level(),p.getMainHandItem(),InteractionHand.MAIN_HAND,ray);
        if (result.consumesAction()) {
            p.swing(InteractionHand.MAIN_HAND,p.getMainHandItem().getInteractAnimation(),false);
            lastPlace=p.tickCount;
        }
    }

    boolean build(int tick) {
        brain.change("build shelter");
        if (tick-started>180 || (!p.blockPosition().equals(site) && !p.blockPosition().equals(site.above()))) {
            site=null;
            nextSearch=tick+80;
            return false;
        }
        if (tick-lastPlace<5) return true;
        for (var d:SIDES) {
            var side=site.relative(d);
            for(int i=0;i<2;i++) {
                var block=side.above(i);
                if (soil(block)) continue;
                place(block.below(),Direction.UP);
                return true;
            }
        }
        var post=site.north().above(2);
        if (!soil(post)) {
            if (p.onGround()) brain.controls.start(EntityPlayerActionPack.ActionType.JUMP,EntityPlayerActionPack.Action.once());
            else if (p.getEyeY()>post.getY()+.05) place(post.below(),Direction.UP);
        } else if (p.onGround()) {
            if (!soil(site.above(2))) place(post,Direction.SOUTH);
            else {
                sealed=true;
                brain.change("sheltered");
            }
        }
        return true;
    }

    boolean secure(int tick) {
        if (!sealed) return false;
        if (night()) {
            for (var d:SIDES) {
                var side=site.relative(d);
                if (!soil(side) || !soil(side.above())) {
                    site=null;
                    sealed=false;
                    return false;
                }
            }
            brain.change("sheltered");
            return true;
        }
        var exit=doorway;
        if (soil(exit.above())) dig(exit.above(),"open shelter");
        else if (soil(exit)) dig(exit,"open shelter");
        else {
            // Move through the actual opening before resuming a long-range survey.
            brain.terrain.waypoint=Vec3.atBottomCenterOf(exit.offset(exit.subtract(site)));
            brain.terrain.purpose="leave shelter";
            brain.terrain.reconsider=tick+100;
            site=null;
            sealed=false;
            return false;
        }
        return true;
    }

    boolean prepare(int tick,boolean supplied) {
        if (!p.level().dimension().equals(Level.OVERWORLD)) return false;
        if (site!=null) return build(tick);
        int now=time();
        if (now<6000 || (now<9500 && !supplied)) return false;
        int count=p.getInventory().countItem(Items.DIRT);
        if (count<10) {
            if (count!=lastCount) { stalled=0; lastCount=count; }
            if (++stalled>160) {
                if (stalled>210) stalled=0;
                return false;
            }
            return collect(tick);
        }
        return now>=10500 && choose(tick);
    }
}

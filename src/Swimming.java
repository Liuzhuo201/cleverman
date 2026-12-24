package clever;

import carpet.helpers.EntityPlayerActionPack;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

final class Swimming {
    final Brain b;
    final ServerPlayer p;
    Vec3 crossing, shore;
    int deadline, searchAt, diveUntil;
    boolean recovering;

    Swimming(Brain b) { this.b=b; p=b.player; }

    boolean water(BlockPos pos) {
        return p.level().getFluidState(pos).is(FluidTags.WATER);
    }

    boolean enter(Vec3 goal,boolean fleeing) {
        if (fleeing || !p.onGround() || p.isInWater() || p.getAirSupply()<200) return false;
        var dir=goal.subtract(p.position()).multiply(1,0,1).normalize();
        var ahead=BlockPos.containing(p.position().add(dir));
        if (!water(ahead) && !water(ahead.below())) return false;
        if (!b.terrain.clear(ahead.above()) || !b.terrain.clear(ahead) && !water(ahead)) return false;
        crossing=goal;
        deadline=p.tickCount+180;
        b.change("enter water");
        b.controls.lookAt(p.getEyePosition().add(dir)).setForward(1);
        return true;
    }

    Vec3 bank() {
        Vec3 best=null;
        double score=Double.MAX_VALUE;
        for (int i=0;i<16;i++) {
            var d=new Vec3(Math.cos(Math.PI*i/8),0,Math.sin(Math.PI*i/8));
            for (int n=1;n<=14;n++) {
                var at=BlockPos.containing(p.position().add(d.scale(n)));
                if (water(at) || water(at.below())) continue;
                for (int dy=1;dy>=-1;dy--) {
                    var foot=at.above(dy);
                    if (!b.terrain.floor(foot.below()) || !b.terrain.clear(foot) || !b.terrain.clear(foot.above())) continue;
                    var point=Vec3.atBottomCenterOf(foot);
                    double cost=n+(crossing==null ? 0 : point.distanceTo(crossing)*1.7);
                    if (cost<score) { best=point; score=cost; }
                    break;
                }
                break;
            }
        }
        return best;
    }

    boolean update(int tick) {
        if (!p.isInWater() && !p.isUnderWater() &&
                !(b.action.startsWith("swim") && !p.onGround() && water(p.blockPosition().below()))) {
            if (p.onGround() && b.action.startsWith("swim")) {
                b.change("ashore");
                crossing=shore=null;
                diveUntil=searchAt=0;
            }
            return false;
        }
        if (p.getAirSupply()<140) recovering=true;
        if (p.getAirSupply()>=p.getMaxAirSupply()-5) recovering=false;
        if (tick>=deadline) crossing=null;
        if (!recovering && (diveUntil==0 || tick<diveUntil)) {
            var food=p.level().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(7),
                e->e.isAlive() && e.isInWater() && Brain.edible(e.getItem()) && p.hasLineOfSight(e))
                .stream().min(Comparator.comparingDouble(e->p.distanceToSqr(e)));
            if (food.isPresent()) {
                if (diveUntil==0) diveUntil=tick+65;
                var target=food.get().position();
                if (target.y<p.getY()-.3) {
                    b.change("swim dive");
                    b.controls.lookAt(target).setSneaking(true).setForward(.8f);
                    return true;
                }
                crossing=target;
                deadline=tick+25;
            }
        }
        boolean rise=p.isUnderWater() || recovering;
        String state=rise?"swim surface":"swim to shore";
        if (!b.action.equals(state)) {
            b.change(state);
            b.controls.start(EntityPlayerActionPack.ActionType.JUMP,EntityPlayerActionPack.Action.continuous());
        }
        if (!rise && tick>=searchAt) {
            searchAt=tick+12;
            shore=bank();
        }
        Vec3 target=shore;
        if (crossing!=null && water(BlockPos.containing(crossing))) target=crossing;
        if (target==null) target=crossing;
        if (target==null) target=p.position().add(p.getLookAngle().multiply(6,0,6));
        var dir=target.subtract(p.position()).multiply(1,0,1).normalize();
        b.controls.lookAt(p.getEyePosition().add(dir).add(0,rise?.85:0,0));
        b.controls.setForward(rise?.35f:1f);
        return true;
    }
}

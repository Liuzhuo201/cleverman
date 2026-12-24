package clever;

import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Decisions run every other tick. Keep the desired travel direction in world
// coordinates so turning the head doesn't steer the feet into an obstacle.
final class Motion {
    final Brain brain;
    final ServerPlayer p;
    final Terrain map;
    final Routes routes;
    Routes.Step work;
    boolean mining;
    int workStarted, nextEscape;
    final ArrayDeque<BlockPos> path = new ArrayDeque<>();
    Vec3 destination, checkpoint, heading;
    int progressTick, replan, failures, bestTick;
    double bestDistance;
    float speed;
    boolean sprint, emergency;

    Motion(Brain brain) {
        this.brain=brain;
        p=brain.player;
        map=brain.terrain;
        routes=new Routes(brain);
    }

    void reset() {
        cancelWork();
        nextEscape=0;
        heading=destination=checkpoint=null;
        path.clear();
        failures=replan=0;
    }

    void cancelWork() {
        if (mining) brain.controls.stopAll();
        mining=false;
        work=null;
    }

    void guardCut() {
        if (!mining) return;
        var hit=brain.shelter.hit();
        if (hit==null || !hit.getBlockPos().equals(work.pos().below()) || !brain.shelter.soil(hit.getBlockPos())) {
            cancelWork();
            replan=0;
        }
    }

    void edit(int now) {
        brake();
        if (now-workStarted>65 || !map.floor(work.from().below())) {
            brain.abandon(now);
            return;
        }
        if (work.edit()==Routes.Edit.CUT) {
            var block=work.pos().below();
            if (!brain.shelter.soil(block)) {
                cancelWork();
                replan=0;
                return;
            }
            brain.controls.lookAt(Vec3.atCenterOf(block));
            var ray=brain.shelter.hit();
            if (!mining && ray!=null && ray.getBlockPos().equals(block) && p.onGround()) {
                brain.controls.start(carpet.helpers.EntityPlayerActionPack.ActionType.ATTACK,
                    carpet.helpers.EntityPlayerActionPack.Action.continuous());
                mining=true;
            }
        } else {
            var feet=work.from();
            if (map.floor(feet)) {
                cancelWork();
                replan=0;
                return;
            }
            if (!map.clear(feet.above(3)) || !brain.shelter.selectDirt()) {
                brain.abandon(now);
                return;
            }
            if (p.onGround() && p.blockPosition().equals(feet)) {
                brain.controls.start(carpet.helpers.EntityPlayerActionPack.ActionType.JUMP,
                    carpet.helpers.EntityPlayerActionPack.Action.once());
            } else if (p.getY()>feet.getY()+1 && p.blockPosition().equals(feet.above())) {
                brain.shelter.place(feet.below(),Direction.UP);
            }
        }
    }

    void tick() {
        if (heading==null) return;
        // Sprint momentum and a late turn can carry a fleeing player past a safe corner.
        if ((emergency || brain.plan.patrol()) && p.onGround()) {
            var ahead=BlockPos.containing(p.position().add(p.getDeltaMovement().scale(3)).add(heading.scale(.55)));
            boolean edge=map.clear(ahead) && map.step(ahead)==-9;
            brain.controls.setSneaking(edge);
            if(edge) {
                sprint=false;
                // Cancel outward momentum before committing to a turn above a drop.
                var future=p.position().add(p.getDeltaMovement().scale(3));
                if (map.step(BlockPos.containing(future.add(heading.scale(.35))))==-9) {
                    var inward=Vec3.atBottomCenterOf(p.blockPosition()).subtract(p.position()).multiply(1,0,1);
                    if(inward.lengthSqr()>.02) heading=inward.normalize();
                    else { brake(); return; }
                }
            }
        }
        float yaw=p.getYRot();
        float wanted=(float)Math.toDegrees(Math.atan2(-heading.x,heading.z));
        float delta=Mth.wrapDegrees(wanted-yaw);
        float limit=emergency ? 48 : 16;
        float turn=Mth.clamp(delta,-limit,limit);
        float pitch=p.getXRot();
        brain.controls.look(yaw+turn,pitch-Mth.clamp(pitch,-12,12));
        double remaining=Math.toRadians(delta-turn);
        brain.controls.setForward(speed*(float)Math.cos(remaining));
        brain.controls.setStrafing(-speed*(float)Math.sin(remaining));
        brain.controls.setSprinting(sprint && Math.abs(remaining)<.6);
    }

    void brake() {
        heading=null;
        brain.controls.setForward(0).setStrafing(0).setSprinting(false);
    }

    // Skip obsolete bends only if the player's full width fits between obstacles.
    boolean clearWalk(Vec3 target) {
        var delta=target.subtract(p.position());
        if (Math.abs(delta.y)>.45 || delta.lengthSqr()>144) return false;
        int steps=(int)Math.ceil(delta.length()*3);
        for (int i=1;i<=steps;i++) {
            var offset=delta.scale((double)i/steps);
            if (!p.level().noCollision(p,p.getBoundingBox().move(offset.x,0,offset.z))
                || map.step(BlockPos.containing(p.position().add(offset.x,0,offset.z)))!=0)
                return false;
        }
        return true;
    }

    void detour(Vec3 goal,boolean escape) {
        path.clear();
        cancelWork();
        for (var step:routes.plan(goal,escape ? brain.threats : List.of())) {
            if (step.edit()!=Routes.Edit.NONE) {
                work=step;
                if (!step.from().equals(path.peekLast())) path.addLast(step.from());
                break; // Confirm the actual terrain change before planning further.
            }
            path.addLast(step.pos());
        }
    }

    void walk(Vec3 goal,boolean fast) {
        int now=p.tickCount;
        var here=p.position();
        emergency=brain.action.equals("retreat");
        if (destination==null || (!emergency && destination.distanceToSqr(goal)>2.25)) {
            reset();
            destination=goal;
            checkpoint=here;
            progressTick=now;
            bestTick=now;
            bestDistance=here.distanceTo(goal);
        }
        if (work!=null && path.isEmpty()) {
            if (emergency && brain.threats.stream().anyMatch(t->t.distanceToSqr(here)<49)) cancelWork();
            else { edit(now); return; }
        }
        if (!p.onGround() && p.getDeltaMovement().y<0) {
            brake();
            return;
        }
        if (here.distanceTo(goal)<bestDistance-.4) {
            bestDistance=here.distanceTo(goal);
            bestTick=now;
        }
        // Circling counts as movement but not as progress toward a fixed goal.
        if (!emergency && now-bestTick>=60) {
            brain.abandon(now);
            return;
        }
        if (checkpoint.distanceToSqr(here)>.64) {
            progressTick=now;
            checkpoint=here;
            failures=0;
        }
        boolean blocked=path.isEmpty() && now>=replan && p.onGround() && !emergency
            && (goal.y-here.y>1.4 || (Math.abs(goal.y-here.y)<.5 && p.distanceToSqr(goal)>4
            && !map.visible(BlockPos.containing(goal),goal.add(0,.6,0))));
        if (emergency && p.onGround() && now>=nextEscape &&
                (brain.threats.size()>1 || p.horizontalCollision || now-progressTick>=12)) {
            detour(goal,true);
            nextEscape=now+18;
            progressTick=now;
        }
        if (!emergency && p.onGround() && now>=replan && (blocked || p.horizontalCollision || now-progressTick>=14)) {
            detour(goal,false);
            replan=now+16;
            if (now-progressTick>=14 && ++failures>=2) {
                brain.abandon(now);
                return;
            }
        }
        while (!path.isEmpty() && here.distanceToSqr(Vec3.atBottomCenterOf(path.getFirst()))<.10)
            path.removeFirst();
        if (work!=null && path.isEmpty()) {
            workStarted=now;
            edit(now);
            return;
        }
        if (!emergency && work==null && !path.isEmpty() && clearWalk(goal)) path.clear();
        while (path.size()>1) {
            var it=path.iterator();
            it.next();
            if (!clearWalk(Vec3.atBottomCenterOf(it.next()))) break;
            path.removeFirst();
        }
        var target=path.isEmpty()?goal:Vec3.atBottomCenterOf(path.getFirst());
        var offset=target.subtract(here).multiply(1,0,1);
        if (offset.lengthSqr()<.0064 && !emergency) {
            brake();
            return;
        }
        var route=map.steer(target,emergency && path.isEmpty());
        if (route==null) {
            brake();
            return;
        }
        heading=route.direction();
        speed=route.rise()<0 ? .65f : 1;
        if (!emergency && !fast && route.rise()==0) {
            speed=Math.min(speed,(float)Math.max(.28,offset.length()*.85));
            if (brain.action.equals("reach campsite") && offset.length()<1) speed=.32f;
        }
        sprint=fast && route.length()>=2 && route.rise()>=0 && p.getFoodData().getFoodLevel()>6;
        if (route.rise()==1 && p.onGround())
            brain.controls.start(carpet.helpers.EntityPlayerActionPack.ActionType.JUMP,
                carpet.helpers.EntityPlayerActionPack.Action.once());
    }
}

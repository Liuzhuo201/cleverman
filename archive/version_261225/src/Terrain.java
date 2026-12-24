package clever;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Local observations only. Score short, traversable approaches before committing to a heading.
final class Terrain {
    final ServerPlayer p;
    final ArrayDeque<Vec3> visited = new ArrayDeque<>();
    Vec3 waypoint;
    Vec3 avoid;
    int avoidUntil;
    java.util.List<Vec3> danger=java.util.List.of();
    int dangerUntil;
    double arrivalDistance=2;
    String purpose;
    int reconsider;

    Terrain(ServerPlayer p) { this.p=p; }

    boolean visible(BlockPos pos) {
        return visible(pos,Vec3.atCenterOf(pos));
    }

    boolean visible(BlockPos pos,Vec3 point) {
        var hit=p.level().clip(new ClipContext(p.getEyePosition(), point,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,p));
        return hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(pos);
    }

    boolean clear(BlockPos pos) {
        var l=p.level();
        var s=l.getBlockState(pos);
        return s.getFluidState().isEmpty() && s.getCollisionShape(l,pos).isEmpty()
            && (s.isAir() || s.getBlock()==Blocks.SHORT_GRASS || s.getBlock()==Blocks.TALL_GRASS
                || s.getBlock()==Blocks.FERN || s.getBlock()==Blocks.SNOW
                || (s.getBlock()!=Blocks.WITHER_ROSE && s.is(net.minecraft.tags.BlockTags.FLOWERS)));
    }

    boolean floor(BlockPos pos) {
        var l=p.level();
        var state=l.getBlockState(pos);
        return state.getBlock()!=Blocks.MAGMA_BLOCK && state.getBlock()!=Blocks.CACTUS
            && state.isFaceSturdy(l,pos,Direction.UP);
    }

    // Require an uninterrupted column of air and a dry landing within two blocks.
    int step(BlockPos foot) {
        if (!clear(foot.above())) return -9;
        if (clear(foot)) {
            if (floor(foot.below())) return 0;
            for (int depth=1;depth<=2;depth++) {
                if (!clear(foot.below(depth))) break;
                if (floor(foot.below(depth+1))) return -depth;
            }
        } else if (floor(foot) && clear(foot.above(2))) return 1;
        return -9;
    }

    boolean diagonalBlocked(BlockPos from, BlockPos to) {
        if (from.getX()==to.getX() || from.getZ()==to.getZ()) return false;
        var x=from.offset(to.getX()-from.getX(),0,0);
        var z=from.offset(0,0,to.getZ()-from.getZ());
        return (!clear(x) || !clear(x.above())) && (!clear(z) || !clear(z.above()));
    }

    record Route(Vec3 direction, Vec3 end, int length, int grass, int rise) {}

    Route trace(Vec3 dir, int range, boolean survey) {
        var start=p.position();
        var previous=p.blockPosition();
        int length=0, grass=0, y=0, rise=0;
        for (int i=1;i<=range;i++) {
            var foot=BlockPos.containing(start.add(dir.scale(i)).add(0,y,0));
            if (diagonalBlocked(previous,foot)) break;
            int delta=step(foot);
            if (delta==-9) break;
            // Do not count ground beyond a one-way drop as open running space.
            if (delta==-2 && i>1) break;
            if (i==1) rise=delta;
            // Do not plan a running descent across consecutive ledges.
            if (delta<0 && length>0 && rise<0) break;
            y+=delta;
            var ground=foot.above(delta).below();
            previous=ground.above();
            if (survey && p.level().getBlockState(ground).getBlock()==Blocks.GRASS_BLOCK
                && visible(ground,Vec3.atBottomCenterOf(ground.above()))) grass++;
            length=i;
        }
        return new Route(dir,start.add(dir.scale(length)).add(0,y,0),length,grass,rise);
    }

    Route steer(Vec3 goal, boolean escape) {
        var wanted=goal.subtract(p.position()).multiply(1,0,1).normalize();
        // Near a pickup against a wall, the space beyond the goal is irrelevant.
        if (!escape && p.distanceToSqr(goal)<16) {
            var target=BlockPos.containing(goal.x,p.getY(),goal.z);
            if (p.distanceToSqr(goal)<4 && step(target)==0)
                return new Route(wanted,goal,1,0,0);
            var approach=trace(wanted,1,false);
            if (approach.length==1) return approach;
        }
        Route best=null;
        double score=Double.NEGATIVE_INFINITY;
        for (int i=0;i<16;i++) {
            var dir=new Vec3(Math.cos(i*Math.PI/8),0,Math.sin(i*Math.PI/8));
            var r=trace(dir,escape?7:3,false);
            if (r.length==0) continue;
            double value=dir.dot(wanted)*(escape?5:10)+(escape ? r.length : .2*r.length)
                - (r.rise==-2 && (escape || goal.y>=p.getY()-1) ? 14 : 0);
            if (escape && dir.dot(wanted)<-.1) value-=4;
            if (escape && r.rise==-2 && dir.dot(wanted)<-.1) continue;
            if (value>score) { best=r; score=value; }
        }
        return best;
    }

    void survey(int tick) {
        var here=p.position();
        if (waypoint!=null && tick<reconsider && here.distanceToSqr(waypoint)>arrivalDistance) return;
        if (visited.isEmpty() || here.distanceToSqr(visited.getLast())>9) {
            visited.add(here);
            if (visited.size()>24) visited.removeFirst();
        }
        waypoint=null;
        arrivalDistance=2;
        reconsider=tick+90;
        double best=Double.NEGATIVE_INFINITY;
        // A visible ledge can be a goal even when a straight walk would end
        // at its base. The route planner will choose how to get there.
        if (tick>=dangerUntil) {
            var start=p.blockPosition();
            for (var d:Direction.Plane.HORIZONTAL) {
                for (int i=2;i<=7;i++) {
                    var ledge=start.relative(d,i).above();
                    var block=p.level().getBlockState(ledge).getBlock();
                    if (block!=Blocks.GRASS_BLOCK && block!=Blocks.DIRT && block!=Blocks.STONE) continue;
                    if (!floor(ledge) || !clear(ledge.above()) || !clear(ledge.above(2)) || !visible(ledge)) break;
                    var goal=Vec3.atBottomCenterOf(ledge.above());
                    if (avoid!=null && tick<avoidUntil && goal.distanceToSqr(avoid)<16) break;
                    if (visited.stream().anyMatch(v->v.y>=goal.y && v.distanceToSqr(goal)<16)) break;
                    double score=(block==Blocks.GRASS_BLOCK ? 17 : 10)+i;
                    if (score>best) {
                        waypoint=goal;
                        purpose="gain elevation";
                        best=score;
                    }
                    break;
                }
            }
        }
        for(int i=0;i<16;i++) {
            var dir=new Vec3(Math.cos(i*Math.PI/8),0,Math.sin(i*Math.PI/8));
            var r=trace(dir,12,true);
            if (r.length<1) continue;
            double score=r.length+dir.dot(p.getLookAngle())*2+r.grass*2;
            if (tick<dangerUntil) {
                for (var enemy:danger) score-=Math.max(0,18-r.end.distanceTo(enemy))*3;
            }
            if (avoid!=null && tick<avoidUntil && r.end.distanceToSqr(avoid)<16) score-=40;
            for (var old:visited) {
                // Penalize backtracking, not the distance from our current starting point.
                if (old.distanceToSqr(here)>9) score-=Math.max(0,11-old.distanceTo(r.end))*3;
            }
            if (r.length==1) score-=100;
            if (score>best) {
                arrivalDistance=r.length==1 ? .15 : 2;
                waypoint=r.end;
                purpose=r.grass>=3 ? "search pasture" : "survey new ground";
                best=score;
            }
        }
    }

}

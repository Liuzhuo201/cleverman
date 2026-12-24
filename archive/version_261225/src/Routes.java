package clever;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

// Bounded A* for a destination. Escape uses the same footholds with a
// multi-threat cost field and chooses the best reachable refuge.
final class Routes {
    enum Edit { NONE, CUT, PILLAR }
    record Step(BlockPos pos, Edit edit, BlockPos from) {}
    record Node(BlockPos pos, Node parent, Edit edit, double spent, double priority, int dirt) {}
    final Brain b;
    final Terrain map;
    Routes(Brain brain) { b=brain; map=b.terrain; }

    static double range(BlockPos pos,List<Vec3> threats) {
        double closest=Double.POSITIVE_INFINITY;
        for (var t:threats) closest=Math.min(closest,t.distanceToSqr(Vec3.atBottomCenterOf(pos)));
        return Math.sqrt(closest);
    }

    ArrayDeque<Step> plan(Vec3 goal,List<Vec3> threats) {
        boolean flee=!threats.isEmpty();
        var origin=b.player.blockPosition();
        var open=new PriorityQueue<Node>(Comparator.comparingDouble(Node::priority));
        var costs=new HashMap<BlockPos,Double>();
        var best=new Node(origin,null,Edit.NONE,0,0,b.player.getInventory().countItem(Items.DIRT));
        open.add(best);
        costs.put(origin,0d);
        double high=Double.NEGATIVE_INFINITY;
        int budget=flee ? 390 : 480;
        while (!open.isEmpty() && budget-->0) {
            var n=open.remove();
            var at=n.pos;
            if (n.spent>costs.get(at)) continue;
            double dist=Vec3.atBottomCenterOf(at).distanceTo(goal);
            double score=flee ? range(at,threats)+.45*(at.getY()-origin.getY())-.18*n.spent : -dist;
            if (score>high) { best=n; high=score; }
            if (!flee && dist<.8) break;
            for (var dir:Direction.Plane.HORIZONTAL) {
                var face=at.relative(dir);
                if (!b.player.level().getChunkSource().hasChunk(face.getX()>>4,face.getZ()>>4)) continue;
                int rise=map.step(face);
                Edit edit=Edit.NONE;
                if (rise==-9) {
                    // A two-high ledge can become a pair of single steps.
                    if ((!flee && goal.y<at.getY()+1.5) || !map.floor(face) || !map.floor(face.above())
                        || !map.clear(face.above(2)) || !map.clear(face.above(3))
                        || !map.clear(at.above(2))) continue;
                    if (!flee && b.shelter.soil(face.above())) edit=Edit.CUT;
                    else if (n.dirt>0 && map.clear(at.above(3)) && (!flee || range(at,threats)>7))
                        edit=Edit.PILLAR;
                    else continue;
                    rise=2;
                }
                if (rise>0 && !map.clear(at.above(2))) continue;
                var to=face.above(rise);
                double cost=n.spent+1+Math.max(0,rise)*.55+(rise==-2 ? 2 : 0);
                if (edit!=Edit.NONE) cost+=edit==Edit.CUT ? 10 : 8;
                if (flee) {
                    double separation=range(to,threats);
                    if (separation<3 && separation<range(at,threats)) continue;
                    cost+=Math.max(0,7-separation)*.9;
                }
                if (cost>=costs.getOrDefault(to,Double.POSITIVE_INFINITY)) continue;
                costs.put(to,cost);
                double heuristic=flee ? 0 : Vec3.atBottomCenterOf(to).distanceTo(goal);
                open.add(new Node(to,n,edit,cost,cost+heuristic,n.dirt-(edit==Edit.PILLAR?1:0)));
            }
        }
        var path=new ArrayDeque<Step>();
        BlockPos last=null;
        for(var n=best;n.parent!=null;n=n.parent) {
            var step=n.pos.subtract(n.parent.pos);
            if (!step.equals(last) || step.getY()!=0)
                path.addFirst(new Step(n.pos,n.edit,n.parent.pos));
            last=step;
        }
        return path;
    }
}

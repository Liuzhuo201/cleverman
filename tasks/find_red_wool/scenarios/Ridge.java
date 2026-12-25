package bench;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

/** A three-wide ledge with a continuous dirt tread. Coordinates are local to spawn. */
final class Ridge {
    static final BlockPos START = new BlockPos(256, 224, 256);
    final ServerLevel level;
    final int east, south, bend;
    final List<BlockPos> route = new ArrayList<>();

    final boolean marked;

    Ridge(ServerLevel level, boolean marked) {
        this.marked = marked;
        this.level = level;
        long seed = level.getSeed();
        east = (seed & 1) == 0 ? 1 : -1;
        south = (seed & 2) == 0 ? 1 : -1;
        bend = 11 + Math.floorMod(seed, 4);
        route.add(START);
        leg(1, 0, 10);
        leg(0, 1, bend);
        leg(1, 0, 11);
        leg(0, -1, 2*bend);
        leg(1, 0, 13);
        leg(0, 1, bend);
    }

    void leg(int dx, int dz, int length) {
        for (int i=1; i<=length; i++) {
            int rise = i>=3 && i<=length-2 && (i-3)%4==0 ? 1 : 0;
            route.add(route.getLast().offset(dx*east, rise, dz*south));
        }
    }

    BlockPos target() { return route.getLast(); }

    boolean outside(BlockPos p) {
        int x=(p.getX()-START.getX())*east;
        int y=p.getY()-START.getY();
        return x < -6 || x > 40 || Math.abs(p.getZ()-START.getZ())>20 || y < -6 || y > 26;
    }

    // Include the full 20-block observation horizon beyond all playable edges.
    Iterable<BlockPos> volume() {
        return BlockPos.betweenClosed(START.offset(-26*east,-28,-42),START.offset(62*east,49,42));
    }

    void build() {
        // Carve a ravine outside the ledges. Keep the inner cliff high enough
        // to block both a straight ascent and the initial line of sight.
        var rng = new Random(level.getSeed());
        for (int x=-26; x<=62; x++) for (int z=-42; z<=42; z++) {
            int top = x<0 ? 0 : x<12 ? 2 : x<23 ? 10 : x<36 ? 16 : 19;
            if (Math.abs(z)>bend+1 || x>35 || x< -3) top=-12;
            if (x>=13 && x<=18 && Math.abs(z)<bend-2) top=18;
            if (x>=24 && x<=31 && z> -bend+2) top=21;
            if ((x==8 && z>1) || (x==19 && z<bend-1) || (x==32 && z<0)) top=-12;
            var base=START.offset(x*east,0,z*south);
            for (int y=-28; y<=49; y++) {
                var p=base.above(y);
                var block=y>top ? Blocks.AIR : y==top ? Blocks.GRASS_BLOCK : Blocks.STONE;
                if (!level.getBlockState(p).is(block)) level.setBlock(p,block.defaultBlockState(),18);
            }
        }
        for (int x=-4; x<=40; x+=3) for (int z=-17; z<=17; z+=3) {
            var base=START.offset((x+rng.nextInt(2))*east,0,(z+rng.nextInt(2))*south);
            if (route.stream().anyMatch(p -> Math.abs(p.getX()-base.getX())<=3
                    && Math.abs(p.getZ()-base.getZ())<=3)) continue;
            int y=22;
            while (y>0 && level.isEmptyBlock(base.above(y))) y--;
            if (level.isEmptyBlock(base.above(y))) continue;
            var crown=base.above(y+5+rng.nextInt(3));
            for (var p : BlockPos.betweenClosed(crown.offset(-2,-1,-2),crown.offset(2,1,2)))
                if (level.isEmptyBlock(p)) level.setBlock(p,Blocks.SPRUCE_LEAVES.defaultBlockState()
                        .setValue(LeavesBlock.PERSISTENT,true),18);
            for (int j=y+1; j<=crown.getY(); j++)
                level.setBlock(base.above(j),Blocks.SPRUCE_LOG.defaultBlockState(),18);
        }
        // Lay shoulders first so overlapping corners cannot overwrite the tread.
        for (var p : route) for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++)
            pave(p.offset(x,0,z),false);
        for (var p : route) pave(p,true);
    }

    void pave(BlockPos feet, boolean center) {
        for (int y=START.getY()-13;y<=START.getY()+32;y++) {
            var block=y>=feet.getY() ? Blocks.AIR : y==feet.getY()-1 ?
                    (center && marked ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK) : Blocks.STONE;
            level.setBlock(new BlockPos(feet.getX(),y,feet.getZ()),block.defaultBlockState(),18);
        }
    }

    // Validate actual blocks after snapshot restoration, independent of the policy.
    void validate() {
        var prev=START;
        for (var p:route) {
            if (outside(p) || Math.abs(p.getY()-prev.getY())>1 ||
                Math.abs(p.getX()-prev.getX())+Math.abs(p.getZ()-prev.getZ())>1 ||
                !level.getBlockState(p.below()).is(marked ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK))
                throw new IllegalStateException("Invalid trail at "+p);
            for (int i=0;i<4;i++) if (!level.isEmptyBlock(p.above(i)))
                throw new IllegalStateException("Obstructed trail at "+p);
            prev=p;
        }
        var eye=Vec3.atBottomCenterOf(START).add(0,1.62,0);
        var ray=level.clip(new ClipContext(eye,Vec3.atCenterOf(target()),ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,CollisionContext.empty()));
        if (ray.getType()!=HitResult.Type.BLOCK) throw new IllegalStateException("Exposed summit");
    }
}

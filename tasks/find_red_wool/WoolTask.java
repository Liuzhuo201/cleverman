package bench;

import com.google.gson.JsonObject;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class WoolTask implements BenchmarkTask {
    private static final Block WOOL = Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED);
    private final Ridge ridge;
    private final ServerLevel level;
    private BlockPos start, target;
    private boolean won;

    public WoolTask(ServerLevel level, String scenario) {
        this.level = level;
        ridge = switch (scenario) {
            case "ridge" -> new Ridge(level, true);
            case "unmarked" -> new Ridge(level, false);
            default -> throw new IllegalArgumentException("Unknown scene: " + scenario);
        };
    }

    public BlockPos reset() throws IOException {
        snapshot();
        ridge.validate();
        level.setBlockAndUpdate(target, WOOL.defaultBlockState());
        return start;
    }

    public boolean canBreak(BlockPos pos) {
        return pos.equals(target) && level.getBlockState(pos).is(WOOL);
    }

    public void broken(BlockPos pos, Block block) {
        if (pos.equals(target) && block == WOOL) won = true;
    }

    public boolean rayHit(JsonObject observation, BlockPos pos) {
        if (!canBreak(pos)) return false;
        observation.add("wool", GameServer.JSON.toJsonTree(java.util.List.of(pos.getX(), pos.getY(), pos.getZ())));
        return true;
    }

    public String outcome(ServerPlayer player, int tick) {
        if (won) return "success";
        if (!level.getBlockState(target).is(WOOL)) return "target_loss";
        return ridge.outside(player.blockPosition()) ? "bounds" : null;
    }

    void snapshot() throws IOException {
        Path path=Path.of(System.getProperty("bench.snapshot"));
        if(!Files.exists(path)) {
            ridge.build();
            start=Ridge.START;
            target=ridge.target();
            Path tmp=Files.createTempFile(path.getParent(),"world",".tmp");
            try(var out=new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp))))) {
                out.writeLong(level.getSeed());
                out.writeLong(start.asLong());
                out.writeLong(target.asLong());
                for(var pos:ridge.volume()) {
                    out.writeInt(Block.getId(level.getBlockState(pos)));
                }
            }
            Files.move(tmp,path);
        }
        try(var in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(path))))) {
            if(in.readLong()!=level.getSeed()) throw new IOException("Seed mismatch");
            start=BlockPos.of(in.readLong());
            target=BlockPos.of(in.readLong());
            if(!start.equals(Ridge.START) || !target.equals(ridge.target())) throw new IOException("Invalid endpoints");
            for(var pos:ridge.volume()) {
                var expected=Block.stateById(in.readInt());
                if(level.getBlockState(pos)!=expected) level.setBlock(pos,expected,18);
            }
            if(in.read()!=-1) throw new IOException("Invalid snapshot");
        }
    }

}

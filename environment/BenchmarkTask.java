package bench;

import com.google.gson.JsonObject;
import java.io.IOException;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

/** Trusted task hooks. A fresh task instance is constructed per episode. */
public interface BenchmarkTask {
    // Build or restore the snapshot, validate it and return the spawn point.
    BlockPos reset() throws IOException;
    // Return null while the episode is running.
    String outcome(ServerPlayer player, int tick);
    default boolean canBreak(BlockPos pos) { return false; }
    default void broken(BlockPos pos, Block block) {}
    // Return true to stop scanning this azimuth after identifying a target.
    default boolean rayHit(JsonObject obs, BlockPos pos) { return false; }
    default void observe(ServerPlayer player, JsonObject obs) {}
}

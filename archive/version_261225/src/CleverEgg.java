package clever;

import carpet.patches.EntityPlayerMPFake;
import java.util.HashMap;
import java.util.UUID;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

final class CleverEgg extends Item {
    static final Identifier ID = Identifier.fromNamespaceAndPath("cleverman", "cleverman_spawn_egg");
    static final HashMap<String,Integer> pending = new HashMap<>();
    static Item egg;

    CleverEgg() {
        super(new Properties().setId(ResourceKey.create(Registries.ITEM, ID)));
    }

    static void register() {
        egg = Registry.register(BuiltInRegistries.ITEM, ID, new CleverEgg());
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("spawn_eggs"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(egg));
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        var user = context.getPlayer();
        if (user == null || !user.isCreative()) return InteractionResult.FAIL;
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        var pos = context.getClickedPos().relative(context.getClickedFace());
        if (!level.getWorldBorder().isWithinBounds(pos)
                || !level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)
                || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) {
            user.sendSystemMessage(Component.literal("Choose solid ground with two clear blocks above it."));
            return InteractionResult.FAIL;
        }
        String name = "Clever_" + UUID.randomUUID().toString().substring(0,8);
        var server = level.getServer();
        if (!EntityPlayerMPFake.createFake(name, server, Vec3.atBottomCenterOf(pos),
                user.getYRot(), 0, level.dimension(), GameType.SURVIVAL, false)) {
            user.sendSystemMessage(Component.literal("Carpet declined the Cleverman spawn. Check offline player settings."));
            return InteractionResult.FAIL;
        }
        pending.put(name,server.getTickCount()+1200);
        return InteractionResult.SUCCESS;
    }

    // Carpet resolves the player profile asynchronously before adding the player.
    static void finishSpawns(MinecraftServer server) {
        pending.entrySet().removeIf(entry -> {
            var p = server.getPlayerList().getPlayerByName(entry.getKey());
            if (p instanceof EntityPlayerMPFake && Cleverman.attach(p)) return true;
            if (server.getTickCount() < entry.getValue()) return false;
            System.err.println("Cleverman spawn timed out: " + entry.getKey());
            return true;
        });
    }
}

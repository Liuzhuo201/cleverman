package clever;

import carpet.patches.EntityPlayerMPFake;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import java.util.HashMap;
import java.util.UUID;

public class Cleverman implements ModInitializer {
    static final HashMap<UUID,Brain> agents = new HashMap<>();
    static boolean metabolism;

    static boolean attach(ServerPlayer p) {
        if (!(p instanceof EntityPlayerMPFake fake) || fake.isAShadow || p.gameMode.getGameModeForPlayer()!=GameType.SURVIVAL)
            return false;
        agents.computeIfAbsent(p.getUUID(), k -> new Brain(p));
        return true;
    }

    @Override public void onInitialize() {
        CleverEgg.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var root = Commands.literal("cleverman").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
            var choices=Commands.argument("bot",EntityArgument.player());
            for (var skill:Skill.values()) {
                var entry=Commands.literal(skill.name().toLowerCase(java.util.Locale.ROOT));
                for (var mode:new String[]{"on","off"}) {
                    entry.then(Commands.literal(mode).executes(ctx->{
                        var p=EntityArgument.getPlayer(ctx,"bot");
                        var b=agents.get(p.getUUID());
                        if (b==null) {
                            ctx.getSource().sendFailure(Component.literal("Start the bot first."));
                            return 0;
                        }
                        if (mode.equals("on")) b.enabled.add(skill);
                        else b.enabled.remove(skill);
                        b.change("reassess");
                        ctx.getSource().sendSuccess(()->Component.literal(p.getScoreboardName()+" "+skill+" "+mode),false);
                        return 1;
                    }));
                }
                choices.then(entry);
            }
            root.then(Commands.literal("skill").then(choices));
            for (String verb : new String[]{"start","stop","status"}) {
                root.then(Commands.literal(verb).then(Commands.argument("bot", EntityArgument.player()).executes(ctx -> {
                    var p = EntityArgument.getPlayer(ctx,"bot");
                    var source = ctx.getSource();
                    if (verb.equals("start") && !attach(p)) {
                        source.sendFailure(Component.literal("Select a Carpet Survival fake player."));
                        return 0;
                    }
                    Brain brain = agents.get(p.getUUID());
                    if (verb.equals("stop") && brain!=null) {
                        brain.change("idle");
                        agents.remove(p.getUUID());
                    }
                    String state = agents.containsKey(p.getUUID()) ? brain.action : "off";
                    String step = brain!=null && brain.motion.work!=null ? " route="+brain.motion.work.edit() : "";
                    String skills=brain==null ? "" : brain.plan.status()+" enabled="+brain.enabled;
                    source.sendSuccess(() -> Component.literal(p.getScoreboardName()+" "+state+step+" food="+p.getFoodData().getFoodLevel()+skills),false);
                    return 1;
                })));
            }
            for (String option : new String[]{"on","off"}) {
                root.then(Commands.literal("metabolism").then(Commands.literal(option).executes(ctx -> {
                    metabolism = option.equals("on");
                    ctx.getSource().sendSuccess(() -> Component.literal("Survival metabolism "+option),true);
                    return 1;
                })));
            }
            dispatcher.register(root);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {agents.clear(); CleverEgg.pending.clear(); metabolism=false;});
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            CleverEgg.finishSpawns(server);
            if (metabolism) for (var p : server.getPlayerList().getPlayers())
                if (p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && p.isAlive())
                    p.causeFoodExhaustion(16f/24000);
            agents.values().removeIf(brain -> {
                var p = brain.player;
                if (!p.isAlive() || p.isRemoved() || p.gameMode.getGameModeForPlayer()!=GameType.SURVIVAL) {
                    brain.change("idle");
                    return true;
                }
                if (brain.action.equals("cut oak") && !brain.orchard.aimed()) brain.change("aim at oak");
                brain.shelter.guardMining();
                brain.motion.guardCut();
                brain.mining.guard();
                if (p.tickCount%2==0) brain.think();
                brain.motion.tick();
                return false;
            });
        });
    }
}

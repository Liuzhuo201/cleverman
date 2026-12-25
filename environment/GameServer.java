package bench;

import carpet.fakes.ServerPlayerInterface;
import carpet.helpers.EntityPlayerActionPack;
import carpet.patches.EntityPlayerMPFake;
import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;

import net.minecraft.world.phys.*;

public class GameServer {
    static final Gson JSON=new Gson();
    ServerLevel level;
    ServerPlayer player;
    EntityPlayerActionPack controls;
    BlockPos start;
    Socket socket;
    BufferedReader input;
    PrintWriter output;
    boolean attacking;
    int tick;
    final int limit=Integer.getInteger("bench.ticks");
    final Map<String,Integer> palette=new LinkedHashMap<>();
    Map<BlockPos,Integer> previous=Map.of();

    BenchmarkTask task;

    @GameTest(maxTicks=3000)
    public void run(GameTestHelper h) throws Exception {
        level=h.getLevel();
        var server=level.getServer();
        var difficulty=Difficulty.valueOf(System.getProperty("bench.difficulty"));
        server.setDifficulty(difficulty,true);
        if(level.getSeed()!=Long.getLong("bench.seed") || level.getDifficulty()!=difficulty)
            throw new IllegalStateException("World configuration mismatch");
        var rules=level.getGameRules();
        rules.set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS,Boolean.getBoolean("bench.mobs"),server);
        rules.set(net.minecraft.world.level.gamerules.GameRules.RANDOM_TICK_SPEED,0,server);
        task=Class.forName(System.getProperty("bench.task")).asSubclass(BenchmarkTask.class)
                .getConstructor(ServerLevel.class,String.class)
                .newInstance(level,System.getProperty("bench.scenario"));
        start=task.reset();
        PlayerBlockBreakEvents.BEFORE.register((world,actor,pos,state,be)->
            actor!=player || (world==level && task.canBreak(pos)));
        PlayerBlockBreakEvents.AFTER.register((world,actor,pos,state,be)->{
            if(actor==player && world==level) task.broken(pos,state.getBlock());
        });
        if(!EntityPlayerMPFake.createFake("BenchPlayer",server,Vec3.atBottomCenterOf(start),0,0,
                level.dimension(),GameType.SURVIVAL,false)) throw new IllegalStateException("Spawn failed");
        socket=new Socket("127.0.0.1",Integer.getInteger("bench.port"));
        socket.setSoTimeout(5000);
        socket.setTcpNoDelay(true);
        input=new BufferedReader(new InputStreamReader(socket.getInputStream()));
        output=new PrintWriter(socket.getOutputStream(),true);
        output.println(System.getProperty("bench.token"));
        h.runAtTickTime(90,()->{
            // Clear generation-time settling differences immediately before recording tick zero.
            try {start=task.reset();} catch(IOException e) {throw new UncheckedIOException(e);}
            player=server.getPlayerList().getPlayerByName("BenchPlayer");
            player.snapTo(Vec3.atBottomCenterOf(start),0,0);
            player.setDeltaMovement(Vec3.ZERO);
            player.getInventory().clearContent();
            player.setHealth(20);
            player.getFoodData().setFoodLevel(20);
            player.getFoodData().setSaturation(5);
            controls=((ServerPlayerInterface)player).getActionPack();
            step(h);
        });
    }

    List<Double> xyz(Vec3 v) {return List.of(v.x,v.y,v.z);}
    List<Integer> cell(BlockPos p) {return List.of(p.getX(),p.getY(),p.getZ());}

    // Stream absolute changed cells. Each newly entered slice is sent even if entirely air.
    void capture(JsonObject frame) {
        var here=player.blockPosition();
        var changes=new ArrayList<int[]>();
        var additions=new ArrayList<Object>();
        var next=new HashMap<BlockPos,Integer>();
        for(var pos:BlockPos.betweenClosed(here.offset(-8,-8,-8),here.offset(8,8,8))) {
            var state=level.getBlockState(pos);
            var shape=state.getCollisionShape(level,pos);
            String key=state.toString()+" "+shape.toString();
            Integer id=palette.get(key);
            if(id==null) {
                id=palette.size();
                palette.put(key,id);
                additions.add(Map.of("state",state.toString(),"fluid",BuiltInRegistries.FLUID.getKey(state.getFluidState().getType()).toString(),
                    "boxes",shape.toAabbs().stream().map(v->List.of(v.minX,v.minY,v.minZ,v.maxX,v.maxY,v.maxZ)).toList()));
            }
            next.put(pos.immutable(),id);
            if(tick%100==0 || !id.equals(previous.get(pos)))
                changes.add(new int[]{pos.getX(),pos.getY(),pos.getZ(),id});
        }
        previous=next;
        frame.add("cells",JSON.toJsonTree(changes));
        frame.add("palette",JSON.toJsonTree(additions));
    }

    JsonObject observe() {
        var o=new JsonObject();
        o.addProperty("tick",tick);
        o.add("position",JSON.toJsonTree(xyz(player.position())));
        o.add("eye",JSON.toJsonTree(xyz(player.getEyePosition())));
        o.add("velocity",JSON.toJsonTree(xyz(player.getDeltaMovement())));
        o.addProperty("yaw",player.getYRot());
        o.addProperty("pitch",player.getXRot());
        var box=player.getBoundingBox();
        o.add("box",JSON.toJsonTree(List.of(box.minX,box.minY,box.minZ,box.maxX,box.maxY,box.maxZ)));
        o.addProperty("pose",player.getPose().name());
        o.addProperty("ground",player.onGround());
        o.addProperty("wall",player.horizontalCollision);
        o.addProperty("vertical",player.verticalCollision);
        o.addProperty("water",player.isInWater());
        o.addProperty("health",player.getHealth());
        o.addProperty("air",player.getAirSupply());
        o.addProperty("food",player.getFoodData().getFoodLevel());
        var eye=player.getEyePosition();
        var hits=new ArrayList<Object>();
        // Player vision is a fan of block rays. Only report first hits.
        for(int angle=-60;angle<=60;angle+=3) {
            double yaw=Math.toRadians(player.getYRot()+angle);
            for(int pitch=-30;pitch<=65;pitch+=3) {
                double a=Math.toRadians(pitch);
                var dir=new Vec3(-Math.sin(yaw)*Math.cos(a),-Math.sin(a),Math.cos(yaw)*Math.cos(a));
                var ray=level.clip(new ClipContext(eye,eye.add(dir.scale(20)),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
                if(ray.getType()!=HitResult.Type.BLOCK) continue;
                var pos=ray.getBlockPos();
                if(task.rayHit(o,pos)) break;
                if(angle%30==0 && pitch%15==0) hits.add(List.of(angle,pitch,cell(pos),level.getBlockState(pos).toString()));
            }
        }
        o.add("rays",JSON.toJsonTree(hits));
        var hit=(BlockHitResult)player.pick(4.5,1,false);
        if(hit.getType()==HitResult.Type.BLOCK) {
            o.add("aim",JSON.toJsonTree(cell(hit.getBlockPos())));
            o.add("hit",JSON.toJsonTree(xyz(hit.getLocation())));
            o.addProperty("face",hit.getDirection().toString());
        }
        task.observe(player,o);
        return o;
    }

    void step(GameTestHelper h) {
        var frame=new JsonObject();
        frame.add("obs",observe());
        capture(frame);
        String reason=tick>=limit?"timeout":!player.isAlive()?"death":task.outcome(player,tick);
        if(reason!=null) frame.addProperty("end",reason);
        output.println(JSON.toJson(frame));
        if(reason!=null) {finish(h); return;}
        try {
            var a=JsonParser.parseString(input.readLine()).getAsJsonObject();
            if(a.has("stop")) {finish(h);return;}
            controls.look(a.get("yaw").getAsFloat(),a.get("pitch").getAsFloat());
            controls.setForward(a.get("forward").getAsFloat());
            if(a.get("jump").getAsBoolean()) controls.start(EntityPlayerActionPack.ActionType.JUMP,EntityPlayerActionPack.Action.once());
            boolean attack=a.get("attack").getAsBoolean() && player.pick(4.5,1,false) instanceof BlockHitResult hit
                    && hit.getType()==HitResult.Type.BLOCK && task.canBreak(hit.getBlockPos());
            a.addProperty("attack",attack);
            output.println(JSON.toJson(a));
            if(attack!=attacking) {
                controls.start(EntityPlayerActionPack.ActionType.ATTACK,attack?EntityPlayerActionPack.Action.continuous():null);
                attacking=attack;
            }
        } catch(IOException e) {throw new UncheckedIOException(e);}
        tick++;
        h.runAtTickTime(90+tick,()->step(h));
    }

    void finish(GameTestHelper h) {
        controls.stopAll();
        try {socket.close();} catch(IOException e) {throw new UncheckedIOException(e);}
        h.succeed();
    }
}
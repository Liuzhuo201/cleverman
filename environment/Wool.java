package bench;

import carpet.fakes.ServerPlayerInterface;
import carpet.helpers.EntityPlayerActionPack;
import carpet.patches.EntityPlayerMPFake;
import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.file.*;
import java.util.zip.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;

import net.minecraft.world.phys.*;

public class Wool {
    static final Gson JSON=new Gson();
    ServerLevel level;
    ServerPlayer player;
    EntityPlayerActionPack controls;
    BlockPos start, target;
    Socket socket;
    BufferedReader input;
    PrintWriter output;
    boolean won, attacking;
    int tick;
    final int limit=Integer.getInteger("bench.ticks",1200);
    final Map<String,Integer> palette=new LinkedHashMap<>();
    Map<BlockPos,Integer> previous=Map.of();

    Ridge ridge;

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

    @GameTest(maxTicks=3000)
    public void run(GameTestHelper h) throws Exception {
        level=h.getLevel();
        var server=level.getServer();
        server.setDifficulty(Difficulty.PEACEFUL,true);
        if(level.getSeed()!=Long.getLong("bench.seed") || level.getDifficulty()!=Difficulty.PEACEFUL)
            throw new IllegalStateException("World configuration mismatch");
        var rules=level.getGameRules();
        rules.set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS,false,server);
        rules.set(net.minecraft.world.level.gamerules.GameRules.RANDOM_TICK_SPEED,0,server);
        ridge=new Ridge(level);
        snapshot();
        System.out.println("BENCH site "+start+" "+target);
        ridge.validate();
        level.setBlockAndUpdate(target,Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState());
        PlayerBlockBreakEvents.BEFORE.register((world,actor,pos,state,be)->
            actor!=player || (world==level && pos.equals(target) && state.is(Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED))));
        PlayerBlockBreakEvents.AFTER.register((world,actor,pos,state,be)->{
            if(actor==player && world==level && pos.equals(target) && state.is(Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED))) won=true;
        });
        if(!EntityPlayerMPFake.createFake("WoolPlayer",server,Vec3.atBottomCenterOf(start),0,0,
                level.dimension(),GameType.SURVIVAL,false)) throw new IllegalStateException("Spawn failed");
        socket=new Socket("127.0.0.1",Integer.getInteger("bench.port"));
        socket.setSoTimeout(5000);
        socket.setTcpNoDelay(true);
        input=new BufferedReader(new InputStreamReader(socket.getInputStream()));
        output=new PrintWriter(socket.getOutputStream(),true);
        output.println(System.getProperty("bench.token"));
        h.runAtTickTime(90,()->{
            // Clear generation-time settling differences immediately before recording tick zero.
            try {snapshot();} catch(IOException e) {throw new UncheckedIOException(e);}
            ridge.validate();
            level.setBlockAndUpdate(target,Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState());
            player=server.getPlayerList().getPlayerByName("WoolPlayer");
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
                if(level.getBlockState(pos).is(Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED))) {
                    o.add("wool",JSON.toJsonTree(cell(pos)));
                    break;
                }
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
        return o;
    }

    void step(GameTestHelper h) {
        var frame=new JsonObject();
        frame.add("obs",observe());
        capture(frame);
        String reason=tick>=limit?"timeout":won?"success":!player.isAlive()?"death":!level.getBlockState(target).is(Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED))?"target_loss":
            ridge.outside(player.blockPosition())?"bounds":null;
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
                    && hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(target);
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
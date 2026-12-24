package clever;

import static net.minecraft.world.item.Items.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;

// Re-evaluate prerequisites from inventory after every interruption.
// Keep a committed patrol through small changes in hunger and damage.
final class NightPlan {
    enum Stage { OFF, FOOD, WOOD, PICK, STONE, SWORD, SHIELD, SUPPLIES, READY, PATROL, RECOVER, REST, COMPLETE }
    final Brain b;
    final ServerPlayer p;
    Stage stage=Stage.OFF;
    long day=Long.MIN_VALUE;
    int zombies, skeletons, food;
    boolean committed;
    static final int GOAL=6;

    NightPlan(Brain b) { this.b=b; p=b.player; }
    boolean active() {
        return b.enabled.contains(Skill.NIGHT_HUNT) && b.enabled.contains(Skill.COMBAT)
            && p.level().dimension().equals(Level.OVERWORLD);
    }
    boolean patrol() { return stage==Stage.PATROL; }
    int kills() { return zombies+skeletons; }
    String status() { return " plan="+stage+" kills="+kills()+"/"+GOAL+" zombies="+zombies+" skeletons="+skeletons; }

    void record(Mob target) {
        if (!active() || b.shelter.time()<13000 || b.shelter.time()>=23000) return;
        if(target.getType()==EntityTypes.ZOMBIE) zombies++;
        else if(target.getType()==EntityTypes.SKELETON) skeletons++;
        else return;
        System.out.println("Night hunt "+p.getScoreboardName()+status());
    }

    void update() {
        long today=Math.floorDiv(p.level().getOverworldClockTime(),24000L);
        if (today!=day) { camp=null; returning=false; day=today; zombies=skeletons=0; committed=false; }
        food=0;
        for(int i=0;i<36;i++) {
            var s=p.getInventory().getItem(i);
            if(Brain.edible(s)) food+=s.getCount();
        }
        stage=choose();
    }

    // Remember exposed resources seen on earlier tasks, including before we own a pick.
    record Site(BlockPos pos, int expires) {}
    Site timber, rock, iron, coal;
    int retry;
    Vec3 camp;
    boolean returning;

    boolean stayLocal(int tick) {
        if (!active() || tick<b.terrain.dangerUntil || tick<retry) return false;
        if (b.workshop.collectAt>0 && b.workshop.furnace!=null) {
            var pos=Vec3.atBottomCenterOf(b.workshop.furnace);
            if(p.distanceToSqr(pos)>12*12) {
                b.walk("circle back to camp",pos,false);
                return true;
            }
        }
        if (stage!=Stage.READY && stage!=Stage.SUPPLIES && stage!=Stage.PATROL && stage!=Stage.COMPLETE) return false;
        if (camp==null) camp=b.workshop.table==null ? p.position() : Vec3.atBottomCenterOf(b.workshop.table);
        double distance=p.position().distanceTo(camp);
        if (distance>80) { camp=p.position(); returning=false; }
        else if (distance>(patrol()?42:22)) returning=true;
        else if (distance<8) returning=false;
        if(!returning) return false;
        b.walk("circle back to camp",camp,false);
        return true;
    }
    void observe(int tick) {
        if (!active() || b.shelter.time()>=10500 || tick%20!=0) return;
        var eye=p.getEyePosition();
        for(int i=0;i<24;i++) {
            double angle=(i+(tick/20%4)*.25)*Math.PI/12;
            var end=eye.add(18*Math.cos(angle),tick%40==0 ? 0 : -1.5,18*Math.sin(angle));
            var hit=p.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.BLOCK) continue;
            var pos=hit.getBlockPos();
            var block=p.level().getBlockState(pos).getBlock();
            var site=new Site(pos,tick+3600);
            if(block==Blocks.STONE) rock=site;
            else if(block==Blocks.IRON_ORE) iron=site;
            else if(block==Blocks.COAL_ORE) coal=site;
            else if(Workshop.WOODS.containsKey(block.asItem())) timber=site;
        }
    }

    boolean revisit(int tick) {
        if(!active() || tick<retry || b.shelter.time()>=10500 || tick<b.terrain.dangerUntil) return false;
        var w=b.workshop;
        Site site=null;
        if(b.enabled.contains(Skill.WOOD) && w.needWood()) site=timber;
        if(site==null && b.enabled.contains(Skill.MINE) && w.pick()) {
            if(stage==Stage.STONE || stage==Stage.SWORD) site=rock;
            if(stage==Stage.SHIELD && w.collectAt==0) {
                if(!w.has(RAW_IRON) && !w.has(IRON_INGOT)) site=iron;
                if(site==null && !w.has(COAL)) site=coal;
                if(site==null && w.furnace==null && !w.has(FURNACE)) site=rock;
            }
        }
        if(site==null || site.expires()<tick) return false;
        var goal=Vec3.atBottomCenterOf(site.pos());
        if(p.distanceToSqr(goal)<25 || p.distanceToSqr(goal)>48*48) return false;
        b.walk("return to resources",goal,false);
        return true;
    }

    Stage choose() {
        if(!active()) { committed=false; return Stage.OFF; }
        var w=b.workshop;
        int time=b.shelter.time();
        if(kills()>=GOAL) { committed=false; return Stage.COMPLETE; }
        boolean armed=w.has(STONE_SWORD)||w.has(IRON_SWORD);
        boolean guarded=b.enabled.contains(Skill.SHIELD) && (w.has(SHIELD)||p.getOffhandItem().is(SHIELD));
        if (time>=10500) {
            if(!armed || !guarded || p.getHealth()<9 || time>=23000) committed=false;
            else if(food>0 && p.getHealth()>=16 && p.getFoodData().getFoodLevel()>=16) committed=true;
            if(!committed) return Stage.REST;
            if(p.getHealth()<15 || p.getFoodData().getFoodLevel()<17) return Stage.RECOVER;
            return time>=13000 ? Stage.PATROL : Stage.READY;
        }
        committed=false;
        if(food==0) return Stage.FOOD;
        if (!armed || !guarded) {
            if(w.needWood() && !w.pick() && w.table==null) return Stage.WOOD;
            if(!w.pick()) return Stage.PICK;
            if(!w.has(STONE_PICKAXE) && !w.has(IRON_PICKAXE)) return Stage.STONE;
            if(!armed) return Stage.SWORD;
            return Stage.SHIELD;
        }
        return food<4 ? Stage.SUPPLIES : Stage.READY;
    }
}


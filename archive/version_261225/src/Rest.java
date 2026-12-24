package clever;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.phys.Vec3;

final class Rest {
    final Brain b;
    final ServerPlayer p;
    BlockPos bed;
    int retry,attempts;

    Rest(Brain brain) { b=brain; p=b.player; }

    boolean work(int tick) {
        if (!p.level().dimension().equals(Level.OVERWORLD) || tick<retry) return false;
        int time=b.shelter.time();
        if(time<12400 || time>23200) {attempts=0;return false;}
        if (bed!=null && !(p.level().getBlockState(bed).getBlock() instanceof AbstractBedBlock)) bed=null;
        if (bed==null) {
            var item=Items.BED.asList().stream().filter(b.workshop::has).findFirst();
            if (item.isEmpty()) return false;
            b.change("place bed");
            bed=b.workshop.place(item.get(),true);
            if (bed==null) {retry=tick+40;return false;}
        }
        if (p.getEyePosition().distanceToSqr(Vec3.atCenterOf(bed))>=16) {
            b.walk("return to bed",Vec3.atBottomCenterOf(bed),false);
            return true;
        }
        b.change("wait for night");
        if (time>=12600 && tick%20==0) {
            b.workshop.use(bed,false);
            if (p.isSleeping()) {b.change("sleep");attempts=0;}
            else if (++attempts>=4) {attempts=0;retry=tick+1500;return false;}
        }
        return true;
    }
}

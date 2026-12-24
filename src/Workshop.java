package clever;

import static net.minecraft.world.item.Items.*;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

// Recipes specify input arrangements only. Vanilla computes the output and consumes the ingredients.
final class Workshop {
    static final Map<Item,Item> WOODS=Map.of(OAK_LOG,OAK_PLANKS, DARK_OAK_LOG,DARK_OAK_PLANKS,
        BIRCH_LOG,BIRCH_PLANKS, SPRUCE_LOG,SPRUCE_PLANKS, ACACIA_LOG,ACACIA_PLANKS,
        JUNGLE_LOG,JUNGLE_PLANKS, CHERRY_LOG,CHERRY_PLANKS, MANGROVE_LOG,MANGROVE_PLANKS);
    final Brain b;
    final ServerPlayer p;
    BlockPos table, furnace;
    int collectAt, fuelUntil;
    int wait, retry;

    Workshop(Brain brain) { b=brain; p=b.player; }
    int count(Item item) { return p.getInventory().countItem(item); }
    boolean has(Item item) { return count(item)>0 || (item==SHIELD && p.getOffhandItem().is(SHIELD)); }

    int slot(Item item) {
        for (int i=0;i<36;i++) if(p.getInventory().getItem(i).getItem()==item) return i;
        return -1;
    }
    boolean hold(Item item) {
        int i=slot(item);
        if(i<0) return false;
        if(i<9) p.getInventory().setSelectedSlot(i);
        else p.getInventory().pickSlot(i);
        return true;
    }

    boolean nearby(BlockPos pos) {
        return p.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos))<16 && b.terrain.visible(pos);
    }

    boolean use(BlockPos pos,boolean top) {
        if (!p.isWithinBlockInteractionRange(pos,0)) return false;
        b.controls.lookAt(Vec3.atCenterOf(pos).add(0,top?.499:0,0));
        var hit=b.shelter.hit();
        if(hit==null || !hit.getBlockPos().equals(pos) || (top && hit.getDirection()!=Direction.UP)) return false;
        var result=p.gameMode.useItemOn(p,p.level(),p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        if(result.consumesAction()) p.swing(InteractionHand.MAIN_HAND,p.getMainHandItem().getInteractAnimation(),false);
        return result.consumesAction();
    }

    BlockPos place(Item item,boolean bed) {
        if (!hold(item) || !p.onGround()) return null;
        for (var dir:Direction.Plane.HORIZONTAL) {
            var pos=p.blockPosition().relative(dir,2);
            var far=pos.relative(dir);
            if(!p.level().isEmptyBlock(pos) || !b.terrain.floor(pos.below())) continue;
            if(bed && (!p.level().isEmptyBlock(far) || !b.terrain.floor(far.below()))) continue;
            if (use(pos.below(),true)) return pos;
        }
        return null;
    }

    boolean assemble(Item result,Item... ingredients) {
        if (!(p.containerMenu instanceof AbstractCraftingMenu menu) || !menu.getCarried().isEmpty()) return false;
        var grid=menu.getInputGridSlots();
        if (grid.size()<ingredients.length || grid.stream().anyMatch(s->s.hasItem())) return false;
        for(int i=0;i<ingredients.length;i++) {
            var item=ingredients[i];
            if (item==null) continue;
            int src=menu.findSlot(p.getInventory(),slot(item)).orElse(-1);
            if(src<0) return false;
            menu.clicked(src,0,ContainerInput.PICKUP,p);
            menu.clicked(grid.get(i).index,1,ContainerInput.PICKUP,p);
            if(!menu.getCarried().isEmpty()) menu.clicked(src,0,ContainerInput.PICKUP,p);
        }
        var output=menu.getResultSlot();
        if (output.getItem().getItem()!=result) return false;
        int before=count(result);
        menu.clicked(output.index,0,ContainerInput.QUICK_MOVE,p);
        return count(result)>before;
    }

    boolean craft(Item result,Item... ingredients) {
        boolean large=ingredients.length>4;
        if (large && table==null) return false;
        if (large && !nearby(table)) {
            b.walk("return to workbench",Vec3.atBottomCenterOf(table),false);
            return true;
        }
        b.change("craft "+result);
        if (large && (!use(table,false) || !(p.containerMenu instanceof CraftingMenu))) {
            retry=p.tickCount+60;
            return false;
        }
        boolean ok;
        try { ok=assemble(result,ingredients); }
        finally { p.closeContainer(); }
        wait=p.tickCount+10;
        if (!ok) {
            retry=p.tickCount+100;
            System.out.println("Recipe unavailable "+result);
        }
        return true;
    }

    boolean pick() { return has(WOODEN_PICKAXE) || has(STONE_PICKAXE) || has(IRON_PICKAXE); }
    boolean bed() { return BED.asList().stream().anyMatch(this::has); }
    boolean readyBed() {
        return b.enabled.contains(Skill.SLEEP) && b.rest.bed==null && !bed() && WOOL.asList().stream().anyMatch(w->count(w)>=3);
    }

    boolean smelt(int tick) {
        if (furnace!=null && p.level().getBlockState(furnace).getBlock()!=Blocks.FURNACE) {
            furnace=null;
            collectAt=0;
        }
        boolean prepare=b.plan.active() && b.shelter.time()<10000 && has(SHIELD);
        Item input=RAW_IRON;
        int batch=1;
        if(prepare) {
            if(has(BEEF) && !has(COOKED_BEEF)) input=BEEF;
            else if(has(PORKCHOP) && !has(COOKED_PORKCHOP)) input=PORKCHOP;
            else if(has(MUTTON) && !has(COOKED_MUTTON)) input=MUTTON;
            batch=Math.min(6,count(input));
        }
        int remaining=Math.max(0,(fuelUntil-tick-4)/200);
        if (tick<collectAt || (collectAt==0 && (!has(input) || (!has(COAL) && remaining==0)
                || !prepare && (has(IRON_INGOT) || has(SHIELD))))) return false;
        if(remaining>0) batch=Math.min(batch,remaining);
        if (furnace==null) {
            if (!has(FURNACE)) return false;
            b.change("place furnace");
            furnace=place(FURNACE,false);
            if (furnace==null) retry=tick+60;
            return furnace!=null;
        }
        if (!nearby(furnace)) {
            b.walk("return to furnace",Vec3.atBottomCenterOf(furnace),false);
            return true;
        }
        b.change(collectAt!=0 ? "collect furnace output" : input==RAW_IRON ? "smelt iron" : "cook meat");
        try {
            if (!use(furnace,false) || !(p.containerMenu instanceof net.minecraft.world.inventory.FurnaceMenu menu)) {
                retry=tick+60;
                return false;
            }
            if (collectAt!=0) {
                if (menu.getSlot(2).hasItem()) menu.clicked(2,0,ContainerInput.QUICK_MOVE,p);
                collectAt=menu.getSlot(0).hasItem() ? tick+40 : 0;
                return true;
            }
            if (menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem() || menu.getSlot(2).hasItem()) return false;
            for(int i=0;i<(remaining>0?1:2);i++) {
                int src=menu.findSlot(p.getInventory(),slot(i==0?input:COAL)).orElseThrow();
                menu.clicked(src,0,ContainerInput.PICKUP,p);
                for(int n=0;n<(i==0?batch:1);n++) menu.clicked(i,1,ContainerInput.PICKUP,p);
                if(!menu.getCarried().isEmpty()) menu.clicked(src,0,ContainerInput.PICKUP,p);
            }
            if(remaining==0) fuelUntil=tick+1600;
            collectAt=tick+batch*200+10;
            return true;
        } finally { p.closeContainer(); }
    }

    boolean needWood() {
        return (!pick() || (!has(STONE_SWORD) && count(STICK)<1) || (!has(STONE_PICKAXE) && count(STICK)<2)
            || (table==null && !has(CRAFTING_TABLE) && count(COBBLESTONE)>=3 && !has(STONE_PICKAXE))
            || readyBed() || b.enabled.contains(Skill.SHIELD) && has(IRON_INGOT) && !has(SHIELD))
            && WOODS.values().stream().mapToInt(this::count).sum()<9;
    }

    boolean wear(Item armor,int tick) {
        b.change("equip "+armor);
        hold(armor);
        var result=p.gameMode.useItem(p,p.level(),p.getMainHandItem(),InteractionHand.MAIN_HAND);
        if (!result.consumesAction()) retry=tick+100;
        return result.consumesAction();
    }

    boolean work(int tick) {
        if (tick<retry || !p.onGround() || p.containerMenu!=p.inventoryMenu || p.getInventory().getFreeSlot()<0) return false;
        if (tick<wait) return true;
        if (table!=null && (p.distanceToSqr(Vec3.atCenterOf(table))>96*96 ||
            p.level().getBlockState(table).getBlock()!=Blocks.CRAFTING_TABLE)) table=null;
        for (var pair:WOODS.entrySet()) if(has(pair.getKey())) return craft(pair.getValue(),pair.getKey());
        Item wood=WOODS.values().stream().max(java.util.Comparator.comparingInt(this::count)).orElseThrow();
        int planks=count(wood);
        if (b.enabled.contains(Skill.SHIELD) && smelt(tick)) return true;
        if (table==null && !has(CRAFTING_TABLE) && planks>=4) return craft(CRAFTING_TABLE,wood,wood,wood,wood);
        if (table==null && has(CRAFTING_TABLE)) {
            b.change("place workbench");
            table=place(CRAFTING_TABLE,false);
            if (table==null) retry=tick+40;
            return table!=null;
        }
        if (table==null) return false;
        if (b.plan.active() && has(SHIELD)) {
            var chest=net.minecraft.world.entity.EquipmentSlot.CHEST;
            var legs=net.minecraft.world.entity.EquipmentSlot.LEGS;
            if (p.getItemBySlot(chest).isEmpty() && has(IRON_CHESTPLATE)) return wear(IRON_CHESTPLATE,tick);
            if (p.getItemBySlot(legs).isEmpty() && has(IRON_LEGGINGS)) return wear(IRON_LEGGINGS,tick);
            var m=IRON_INGOT;
            if (p.getItemBySlot(chest).isEmpty() && count(m)>=8)
                return craft(IRON_CHESTPLATE,m,null,m,m,m,m,m,m,m);
            if (!p.getItemBySlot(chest).isEmpty() && p.getItemBySlot(legs).isEmpty() && count(m)>=7)
                return craft(IRON_LEGGINGS,m,m,m,m,null,m,m,null,m);
            if (!has(IRON_SWORD) && count(m)>=2 && has(STICK) && (b.shelter.time()>8500 || !p.getItemBySlot(legs).isEmpty()))
                return craft(IRON_SWORD,m,null,null,m,null,null,STICK,null,null);
        }
        if (planks>=3 && readyBed()) for(var color:DyeColor.values()) {
            var wool=WOOL.pick(color);
            if (count(wool)>=3) return craft(BED.pick(color),wool,wool,wool,wood,wood,wood);
        }
        if (planks>=6 && has(IRON_INGOT) && !has(SHIELD) && b.enabled.contains(Skill.SHIELD))
            return craft(SHIELD,wood,IRON_INGOT,wood,wood,wood,wood,null,wood,null);
        if (count(STICK)<2 && planks>=2 && (!has(STONE_PICKAXE) || !has(STONE_SWORD)))
            return craft(STICK,wood,null,wood,null);
        if (!pick() && planks>=3 && count(STICK)>=2)
            return craft(WOODEN_PICKAXE,wood,wood,wood,null,STICK,null,null,STICK,null);
        if (!has(STONE_PICKAXE) && count(COBBLESTONE)>=3 && count(STICK)>=2)
            return craft(STONE_PICKAXE,COBBLESTONE,COBBLESTONE,COBBLESTONE,null,STICK,null,null,STICK,null);
        if (!has(STONE_SWORD) && count(COBBLESTONE)>=2 && has(STICK))
            return craft(STONE_SWORD,COBBLESTONE,null,null,COBBLESTONE,null,null,STICK,null,null);
        if (!b.plan.active() && !has(WOODEN_SWORD) && !has(STONE_SWORD) && pick() && planks>=2 && count(STICK)>=3)
            return craft(WOODEN_SWORD,wood,null,null,wood,null,null,STICK,null,null);
        if (furnace==null && !has(FURNACE) && count(COBBLESTONE)>=8)
            return craft(FURNACE,COBBLESTONE,COBBLESTONE,COBBLESTONE,COBBLESTONE,null,COBBLESTONE,COBBLESTONE,COBBLESTONE,COBBLESTONE);
        return false;
    }
}

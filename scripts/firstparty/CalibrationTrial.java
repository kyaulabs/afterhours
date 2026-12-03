package net.kyaulabs.hexagens;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import static net.kyaulabs.hexagens.SessionProbe.check;

/** Fit each physical upgrade at the bench and check its effect on the same mantle. */
final class CalibrationTrial {
    static void run(ServerPlayer p,BlockPos bench){
        var world=p.level();
        var mantle=new ItemStack(Hexagens.SUIT.get(EquipmentSlot.CHEST));
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND,mantle);
        var hit=new BlockHitResult(Vec3.atCenterOf(bench),Direction.UP,bench,false);
        world.getBlockState(bench).useWithoutItem(world,p,hit);
        for(String part:HexSuit.upgrades)p.addItem(new ItemStack(Hexagens.PARTS.get(part)));
        fit(p,"high_capacity_cell");
        check(HexSuit.capacity(mantle)==24000,"Capacity upgrade");
        HexSuit.put(mantle,"charge",18000);fit(p,"high_capacity_cell");
        check(HexSuit.capacity(mantle)==8000 && HexSuit.get(mantle,"charge")==8000,"Cell removal exceeded base capacity");
        var bits=Hex.REPULSOR.bit()|Hex.VECTOR.bit();
        HexSuit.put(mantle,"installed",bits);HexSuit.put(mantle,"enabled",bits);
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemSlot(EquipmentSlot.CHEST,mantle);
        check(!HexSuit.powered(p,Hex.VECTOR),"Base output supported both high-draw circuits");
        p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);p.setItemInHand(InteractionHand.MAIN_HAND,mantle);
        fit(p,"high_output_regulator");fit(p,"silk_lining");fit(p,"vein_follower");
        check(HexSuit.get(mantle,"silk_lining")==1 && HexSuit.get(mantle,"vein_follower")==0,"Conflicting bore heads fitted");
        p.closeContainer();
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemSlot(EquipmentSlot.CHEST,mantle);
        check(HexSuit.powered(p,Hex.VECTOR),"Regulated output did not support both circuits");
        HexSuit.put(mantle,"enabled",Hex.BORE.bit());HexSuit.put(mantle,"installed",Hex.BORE.bit());
        var seam=p.blockPosition().east(2).above();
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(seam));
        for(int i=0;i<2;i++)world.setBlockAndUpdate(seam.south(i),Blocks.DIAMOND_ORE.defaultBlockState());
        check(p.gameMode.destroyBlock(seam) && world.isEmptyBlock(seam.south()),"Silk head did not expand the cut");
        check(world.getEntitiesOfClass(ItemEntity.class,new AABB(seam).inflate(2),e->e.getItem().is(Items.DIAMOND_ORE)).size()==1,
                "Silk head failed to preserve the extra ore");
        p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);p.setItemInHand(InteractionHand.MAIN_HAND,mantle);
        world.getBlockState(bench).useWithoutItem(world,p,hit);
        fit(p,"silk_lining");fit(p,"vein_follower");
        check(HexSuit.get(mantle,"silk_lining")==0 && HexSuit.get(mantle,"vein_follower")==1,"Cannot exchange bore heads");
        p.closeContainer();p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));p.setItemSlot(EquipmentSlot.CHEST,mantle);
        for(int i=0;i<3;i++) world.setBlockAndUpdate(seam.east(i),Blocks.IRON_ORE.defaultBlockState());
        // The two further blocks run along the viewing axis, outside a flat 3x3 cut.
        int before=HexSuit.charge(p);
        check(p.gameMode.destroyBlock(seam) && world.isEmptyBlock(seam.east()) && world.isEmptyBlock(seam.east(2))
                && before-HexSuit.charge(p)==2*Hex.BORE.energy,"Vein follower missed the deeper seam or billed the wrong amount");
        System.out.println("AFTERHOURS_CALIBRATION_OK capacity, regulator, silk and vein follower");
    }
    private static void fit(ServerPlayer p,String part){
        p.containerMenu.clicked(18+HexSuit.upgrades.indexOf(part),0,ContainerInput.PICKUP,p);
    }
}

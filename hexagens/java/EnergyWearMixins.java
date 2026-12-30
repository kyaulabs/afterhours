package net.kyaulabs.hexagens.mixin;

import java.util.Map;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.kyaulabs.hexagens.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.*;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ItemStack.class)
abstract class EnergyStackMixin {
    @Inject(method="<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/PatchedDataComponentMap;)V",at=@At("RETURN"))
    private void hexagens$oldWear(Holder<Item> item,int count,PatchedDataComponentMap components,CallbackInfo ci) {
        if (item.value() instanceof EnergyGear) {
            components.remove(DataComponents.DAMAGE);
            components.remove(DataComponents.MAX_DAMAGE);
            components.remove(DataComponents.REPAIRABLE);
            components.remove(DataComponents.UNBREAKABLE);
        }
    }
    @Inject(method="processDurabilityChange",at=@At("HEAD"),cancellable=true)
    private void hexagens$billWear(int amount,ServerLevel level,ServerPlayer owner,CallbackInfoReturnable<Integer> result) {
        var stack=(ItemStack)(Object)this;
        if (stack.getItem() instanceof EnergyGear gear) {
            gear.wear(stack,amount,owner);
            result.setReturnValue(0);
        }
    }
    @Inject(method="canDestroyBlock",at=@At("HEAD"),cancellable=true)
    private void hexagens$canCut(BlockState state,Level level,BlockPos pos,Player player,CallbackInfoReturnable<Boolean> result) {
        if (EnergyGear.flatTool((ItemStack)(Object)this,player)) result.setReturnValue(false);
    }
    @Inject(method="getDestroySpeed",at=@At("HEAD"),cancellable=true)
    private void hexagens$cutSpeed(BlockState state,CallbackInfoReturnable<Float> result) {
        if (EnergyGear.flatTool((ItemStack)(Object)this,null)) result.setReturnValue(0f);
    }
    @Inject(method="isCorrectToolForDrops",at=@At("HEAD"),cancellable=true)
    private void hexagens$harvest(BlockState state,CallbackInfoReturnable<Boolean> result) {
        if (EnergyGear.flatTool((ItemStack)(Object)this,null)) result.setReturnValue(false);
    }
}

@Mixin(Player.class)
abstract class EnergyPlayerMixin {
    @Inject(method="attack",at=@At("HEAD"),cancellable=true)
    private void hexagens$flatWeapon(Entity target,CallbackInfo ci) {
        var player = (Player)(Object)this;
        if (EnergyGear.flatTool(player.getMainHandItem(),player)) ci.cancel();
    }

    // The stack-only APIs cannot see the inventory supplying the held item.
    @WrapOperation(method="getDestroySpeed",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;getDestroySpeed(Lnet/minecraft/world/level/block/state/BlockState;)F"))
    private float hexagens$poweredMiningSpeed(ItemStack stack, BlockState state, Operation<Float> original) {
        if (!EnergyGear.isTool(stack)) return original.call(stack,state);
        var player = (Player)(Object)this;
        if (stack.getItem() instanceof Counterweight cutter) return cutter.miningSpeed(stack,state,player);
        if (EnergyGear.flatTool(stack,null) && !EnergyGear.flatTool(stack,player))
            return stack.getItem().getDestroySpeed(stack,state);
        return original.call(stack,state);
    }

    @WrapOperation(method="hasCorrectToolForDrops",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;isCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean hexagens$poweredDrops(ItemStack stack, BlockState state, Operation<Boolean> original) {
        var player = (Player)(Object)this;
        if (EnergyGear.flatTool(stack,null) && !EnergyGear.flatTool(stack,player)) {
            return stack.getItem() instanceof Counterweight cutter ? cutter.correctForDrops(stack,state,player)
                    : stack.getItem().isCorrectToolForDrops(stack,state);
        }
        return original.call(stack,state);
    }
}

@Mixin(LivingEntity.class)
abstract class EnergyArmorWearMixin {
    @Unique private boolean hexagens$busOnline;
    @Unique private boolean hexagens$busChanged;
    @Unique private boolean hexagens$toolReserveOnline;
    @Unique private boolean hexagens$toolReserveChanged;
    @Shadow private void detectEquipmentUpdates() { throw new AssertionError(); }

    @Unique private boolean hexagens$hasSupply() {
        if (!((Object)this instanceof Player p)) return false;
        for (var slot:Hexagens.SUIT.keySet()) if (p.getItemBySlot(slot).getItem() instanceof HexArmor)
            return HexSuit.charge(p)>HexSuit.reserve(p);
        return false;
    }
    @Inject(method="collectEquipmentChanges",at=@At("HEAD"))
    private void hexagens$sampleSupply(CallbackInfoReturnable<Map<EquipmentSlot,ItemStack>> result) {
        boolean online=hexagens$hasSupply();
        hexagens$busChanged=online!=hexagens$busOnline;
        hexagens$busOnline=online;
        boolean tools = (Object)this instanceof Player player
                && (hexagens$onReserve(player.getMainHandItem(),player) || hexagens$onReserve(player.getOffhandItem(),player));
        hexagens$toolReserveChanged = tools != hexagens$toolReserveOnline;
        hexagens$toolReserveOnline = tools;
    }
    @Unique private boolean hexagens$onReserve(ItemStack stack, Player player) {
        return EnergyGear.flatTool(stack,null) && !EnergyGear.flatTool(stack,player);
    }
    @Redirect(method="collectEquipmentChanges",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;equipmentHasChanged(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean hexagens$refreshGear(LivingEntity entity,ItemStack previous,ItemStack current) {
        return entity.equipmentHasChanged(previous,current) || hexagens$busChanged && current.getItem() instanceof HexArmor
                || hexagens$toolReserveChanged && EnergyGear.flatTool(current,null);
    }
    @Redirect(method="collectEquipmentChanges",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;isBroken()Z"))
    private boolean hexagens$inactive(ItemStack stack) {
        return stack.isBroken() || EnergyGear.offline(stack,(LivingEntity)(Object)this);
    }
    @Inject(method="getDamageAfterArmorAbsorb",at=@At("HEAD"))
    private void hexagens$refreshBeforeHit(DamageSource source,float damage,CallbackInfoReturnable<Float> result) {
        if (hexagens$busOnline!=hexagens$hasSupply()) detectEquipmentUpdates();
    }
    @Redirect(method="doHurtEquipment",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;isDamageableItem()Z"))
    private boolean hexagens$billArmor(ItemStack stack) {
        return stack.getItem() instanceof HexArmor || stack.isDamageableItem();
    }
}

@Mixin(EnchantmentHelper.class)
abstract class EnergyEnchantMixin {
    @Inject(method="runIterationOnItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentInSlotVisitor;)V",at=@At("HEAD"),cancellable=true)
    private static void hexagens$flatEnchantments(ItemStack stack,EquipmentSlot slot,LivingEntity wearer,@Coerce Object visitor,CallbackInfo ci) {
        if (EnergyGear.offline(stack,wearer)) ci.cancel();
    }
}

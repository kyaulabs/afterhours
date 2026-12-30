package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;

public final class InfinitySword extends Item implements EnergyGear {
    private static final int DRAW = 4;
    private static final int STANDING_DAMAGE = 40;
    private static final AttributeModifier EDGE = new AttributeModifier(Hexagens.id("energized_edge"), .5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    InfinitySword(Properties p) {
        super(EnergyGear.cell(p.sword(ToolMaterial.NETHERITE,STANDING_DAMAGE-1-ToolMaterial.NETHERITE.attackDamageBonus(),0))
                .component(DataComponents.LORE,InfinityPower.lore("infinity_sword")));
    }
    public static boolean energized(ItemStack stack) {
        return Hexagens.id("infinity_sword_lit").equals(stack.get(DataComponents.ITEM_MODEL));
    }
    private void setActive(ItemStack stack, boolean active) {
        var attributes=stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY);
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS,active
                ? attributes.withModifierAdded(Attributes.ATTACK_DAMAGE,EDGE,EquipmentSlotGroup.MAINHAND)
                : new ItemAttributeModifiers(attributes.modifiers().stream().filter(e->!e.modifier().id().equals(EDGE.id())).toList()));
        stack.set(DataComponents.ITEM_MODEL,Hexagens.id(active?"infinity_sword_lit":"infinity_sword"));
    }
    void toggle(ItemStack stack, ServerPlayer wearer) {
        if (energized(stack)) setActive(stack,false);
        else if (spendEnergy(stack,wearer,DRAW)) setActive(stack,true);
    }
    @Override public float getAttackDamageBonus(Entity target,float base,DamageSource source) {
        if (!(source.getDirectEntity() instanceof LivingEntity wearer)) return 0;
        // Compare like-for-like with a Density V mace and a netherite spear at the same approach speed.
        double smash=MaceItem.canSmashAttack(wearer)
                ? Items.MACE.getAttackDamageBonus(target,base,source)+2.5*wearer.fallDistance : 0;
        var spear=Items.NETHERITE_SPEAR.components().get(DataComponents.KINETIC_WEAPON);
        var closing=KineticWeapon.getMotion(wearer).subtract(KineticWeapon.getMotion(target));
        double charge=Math.floor(Math.max(0,closing.dot(wearer.getLookAngle()))*spear.damageMultiplier());
        return (float)(Math.max(smash,charge)*(energized(wearer.getMainHandItem())?1.5:1));
    }
    @Override public void inventoryTick(ItemStack stack,ServerLevel level,Entity entity,EquipmentSlot slot) {
        // Older energized blades saved their original netherite modifiers on the stack.
        var attributes=stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (attributes!=null && attributes!=components().get(DataComponents.ATTRIBUTE_MODIFIERS)) {
            for (var entry:attributes.modifiers()) {
                var mod=entry.modifier();
                boolean oldDamage=mod.id().equals(BASE_ATTACK_DAMAGE_ID) && mod.amount()==7;
                boolean oldSpeed=mod.id().equals(BASE_ATTACK_SPEED_ID) && Math.abs(mod.amount()+2.4)<.00001;
                if (oldDamage || oldSpeed) {
                    var replacement=new AttributeModifier(mod.id(),oldDamage?STANDING_DAMAGE-1:0,mod.operation());
                    attributes=attributes.withModifierAdded(entry.attribute(),replacement,entry.slot());
                    stack.set(DataComponents.ATTRIBUTE_MODIFIERS,attributes);
                }
            }
        }
        if (energized(stack) && (slot!=EquipmentSlot.MAINHAND || !spendEnergy(stack,entity,DRAW))) setActive(stack,false);
    }
    @Override public boolean isBarVisible(ItemStack stack){return true;}
    @Override public int getBarWidth(ItemStack stack){return bar(stack);}
    @Override public int getBarColor(ItemStack stack){return Hex.ENERGY_COLOR;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,TooltipDisplay display,Consumer<Component> lines,TooltipFlag flags){
        showCharge(stack,lines);
        lines.accept(Component.translatable("tooltip.hexagens.infinity_sword",Component.keybind("key.hexagens.counterweight"),Hex.amount("4 E/t")));
    }
}

package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;

public final class InfinitySword extends Item implements InfinityPower {
    private static final int DRAW = 4;
    private static final AttributeModifier EDGE = new AttributeModifier(Hexagens.id("energized_edge"), .5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    InfinitySword(Properties p) {
        super(p.sword(ToolMaterial.NETHERITE,3,-2.4f).component(DataComponents.UNBREAKABLE,Unit.INSTANCE));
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
    void toggle(ItemStack stack) {
        if (energized(stack)) setActive(stack,false);
        else if (tryUseEnergy(stack,DRAW)) setActive(stack,true);
    }
    @Override public void inventoryTick(ItemStack stack,ServerLevel level,Entity entity,EquipmentSlot slot) {
        if (energized(stack) && (slot!=EquipmentSlot.MAINHAND || !tryUseEnergy(stack,DRAW))) setActive(stack,false);
    }
    @Override public boolean isBarVisible(ItemStack stack){return true;}
    @Override public int getBarWidth(ItemStack stack){return bar(stack);}
    @Override public int getBarColor(ItemStack stack){return Hex.ENERGY_COLOR;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,TooltipDisplay display,Consumer<Component> lines,TooltipFlag flags){
        showCharge(stack,lines);
        lines.accept(Component.translatable("tooltip.hexagens.infinity_sword",Component.keybind("key.hexagens.counterweight"),Hex.amount("4 E/t")));
    }
}

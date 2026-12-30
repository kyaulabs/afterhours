package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class Counterweight extends Item implements EnergyGear {
    public static final int COST = 24;
    private static final float BASE_SPEED = ToolMaterial.NETHERITE.speed();
    public enum Mode {
        PICKAXE("pickaxe", BlockTags.MINEABLE_WITH_PICKAXE, Items.NETHERITE_PICKAXE),
        AXE("axe", BlockTags.MINEABLE_WITH_AXE, Items.NETHERITE_AXE),
        SHOVEL("shovel", BlockTags.MINEABLE_WITH_SHOVEL, Items.NETHERITE_SHOVEL),
        HOE("hoe", BlockTags.MINEABLE_WITH_HOE, Items.NETHERITE_HOE);

        public final TagKey<Block> blocks;
        public final Item vanilla;
        public final Identifier model;
        public final String key;
        Mode(String key, TagKey<Block> blocks, Item vanilla) {
            this.key=key;
            this.blocks=blocks;
            this.vanilla=vanilla;
            this.model=Hexagens.id(key.equals("pickaxe") ? "counterweight" : "counterweight_"+key);
        }
        public Component label() { return Component.translatable("mode.hexagens."+key); }
    }

    Counterweight(Properties properties) {
        super(properties.stacksTo(1).component(DataComponents.WEAPON,new net.minecraft.world.item.component.Weapon(1))
                .component(DataComponents.LORE,InfinityPower.lore("counterweight")).attributes(ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,new AttributeModifier(BASE_ATTACK_DAMAGE_ID,35,AttributeModifier.Operation.ADD_VALUE),EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,new AttributeModifier(BASE_ATTACK_SPEED_ID,-2.4,AttributeModifier.Operation.ADD_VALUE),EquipmentSlotGroup.MAINHAND)
                .build()));
    }

    public static Mode mode(ItemStack stack) {
        var model=stack.get(DataComponents.ITEM_MODEL);
        for (var mode:Mode.values()) if (mode.model.equals(model)) return mode;
        return Mode.PICKAXE;
    }

    public static void select(ItemStack stack, Mode mode) {
        stack.set(DataComponents.ITEM_MODEL,mode.model);
        // Clear the copied transformer on older cutters. The selected model is
        // the only mode state that needs to travel with the stack.
        stack.remove(DataComponents.BLOCK_TRANSFORMER);
    }

    @Override public float getDestroySpeed(ItemStack stack, BlockState state) {
        return miningSpeed(stack, state, null);
    }
    public float miningSpeed(ItemStack stack, BlockState state, LivingEntity miner) {
        if (!hasEnergy(stack,miner,1)) return 0;
        return state.is(mode(stack).blocks) && hasEnergy(stack,miner,COST) ? BASE_SPEED*6 : BASE_SPEED;
    }
    @Override public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return correctForDrops(stack, state, null);
    }
    public boolean correctForDrops(ItemStack stack, BlockState state, LivingEntity miner) {
        if (!hasEnergy(stack,miner,1) || state.is(BlockTags.INCORRECT_FOR_NETHERITE_TOOL)) return false;
        if (!state.requiresCorrectToolForDrops()) return true;
        for (var mode:Mode.values()) if (state.is(mode.blocks)) return true;
        return false;
    }
    @Override public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        if (level instanceof ServerLevel && state.getDestroySpeed(level,pos)>0 && !(miner instanceof net.minecraft.world.entity.player.Player p && p.hasInfiniteMaterials()))
            spendEnergy(stack,miner,state.is(mode(stack).blocks) && hasEnergy(stack,miner,COST)?COST:1);
        return true;
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        var stack=context.getItemInHand();
        if (!hasEnergy(stack,context.getPlayer(),1)) return InteractionResult.PASS;
        // Pack integrations can provide an inline holder for e.g. modded logs.
        // Vanilla's slot codec only accepts registered transformer IDs. Resolve
        // it at use time and run it on the cutter to keep its actual E costs.
        var transformer=mode(stack).vanilla.components().get(DataComponents.BLOCK_TRANSFORMER);
        return transformer==null ? InteractionResult.PASS : transformer.value().transformBlock(context);
    }

    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) { return bar(stack); }
    @Override public int getBarColor(ItemStack stack) { return Hex.ENERGY_COLOR; }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack,context,display,lines,flag);
        lines.accept(Component.translatable("tooltip.hexagens.counterweight.mode",mode(stack).label()));
        showCharge(stack,lines);
    }
}

package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.level.Level;

public final class InfinityTrident extends TridentItem implements EnergyGear {
    public static final int THROW_COST = 48;
    public static final float THROW_DAMAGE = 44;
    private static final AttachmentType<Boolean> PROJECTILE = AttachmentRegistry.create(Hexagens.id("infinity_trident"),
            builder -> builder.persistent(Codec.BOOL).syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));

    InfinityTrident(Properties properties) {
        super(EnergyGear.cell(properties.enchantable(1).attributes(attributes())
                .component(DataComponents.TOOL, createToolProperties())
                .component(DataComponents.WEAPON, new Weapon(1))
                .component(DataComponents.LORE, InfinityPower.lore("infinity_trident"))));
    }

    private static ItemAttributeModifiers attributes() {
        return createAttributes().withModifierAdded(Attributes.ATTACK_DAMAGE,
                new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 35, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND);
    }

    public static void markProjectile(ThrownTrident projectile, ItemStack pickup) {
        if (pickup.getItem() instanceof InfinityTrident && !projectile.level().isClientSide()) {
            ((AttachmentTarget) projectile).setAttached(PROJECTILE, true);
        }
    }

    public static boolean isInfinity(ThrownTrident projectile) {
        return ((AttachmentTarget) projectile).getAttachedOrElse(PROJECTILE, false);
    }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        return hasEnergy(player.getItemInHand(hand), player, THROW_COST)
                ? super.use(level, player, hand) : InteractionResult.PASS;
    }

    @Override public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        return hasEnergy(stack, user, THROW_COST) && super.releaseUsing(stack, level, user, remaining);
    }

    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) { return bar(stack); }
    @Override public int getBarColor(ItemStack stack) { return Hex.ENERGY_COLOR; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                          Consumer<Component> lines, TooltipFlag flags) {
        showCharge(stack, lines);
        lines.accept(Component.translatable("tooltip.hexagens.infinity_trident", Hex.amount(THROW_COST + " E")));
    }
}

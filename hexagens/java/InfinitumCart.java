package net.kyaulabs.hexagens;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.vehicle.minecart.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public final class InfinitumCart extends Minecart {
    private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Hexagens.id("infinitum_cart"));
    public static final EntityType<InfinitumCart> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
            EntityType.Builder.of(InfinitumCart::new, MobCategory.MISC).sized(.98f,.7f).passengerAttachments(.1875f)
                    .clientTrackingRange(8).build(KEY));
    public static final Item ITEM = Hexagens.item("infinitum_cart", p -> new MinecartItem(TYPE, p.stacksTo(1)) {
        @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
            if (ctx.getPlayer() instanceof ServerPlayer p && !GapRail.unlocked(p)) return InteractionResult.FAIL;
            return super.useOn(ctx);
        }
    });
    private static final AttachmentType<Boolean> CHASSIS = AttachmentRegistry.create(Hexagens.id("infinitum_chassis"),
            b -> b.persistent(Codec.BOOL).syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));

    public InfinitumCart(EntityType<?> type, Level level) { super(type,level); }
    @Override protected Item getDropItem() { return ITEM; }
    @Override public ItemStack getPickResult() { return ITEM.getDefaultInstance(); }

    public static boolean equipped(AbstractMinecart cart) {
        return cart instanceof InfinitumCart || ((AttachmentTarget)cart).getAttachedOrElse(CHASSIS,false);
    }

    static void register() {
        UseEntityCallback.EVENT.register((player,level,hand,target,hit) -> {
            if (!(target instanceof AbstractMinecart cart) || player.isSpectator()) return InteractionResult.PASS;
            var stack = player.getItemInHand(hand);
            if (!stack.is(ITEM)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p && level.mayInteract(p,cart.blockPosition()) && GapRail.unlocked(p)) {
                if (equipped(cart)) Hexagens.say(p,"This cart already has an Infinitum chassis.");
                else {
                    ((AttachmentTarget)cart).setAttached(CHASSIS,true);
                    stack.consume(1,p);
                    Hexagens.say(p,"Infinitum chassis fitted.");
                }
            }
            return InteractionResult.SUCCESS;
        });
    }
}

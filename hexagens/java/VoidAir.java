package net.kyaulabs.hexagens;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

public final class VoidAir {
    static final int FULL = 5 * 60 * 20;
    private static final int DAMAGE_INTERVAL = 40;
    static final ResourceKey<DamageType> ASPHYXIATION = ResourceKey.create(Registries.DAMAGE_TYPE, Hexagens.id("asphyxiation"));
    // Negative ticks track the interval between hits after the reserve reaches zero.
    static final AttachmentType<Integer> RESERVE = AttachmentRegistry.createPersistent(
            Hexagens.id("void_air"), Codec.intRange(1 - DAMAGE_INTERVAL, FULL));
    public static final AttachmentType<Integer> HUD_SECONDS = AttachmentRegistry.create(
            Hexagens.id("void_air_seconds"), b -> b.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
    private static final Holder<SoundEvent> TICK = Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT,
            Hexagens.id("void_countdown"), SoundEvent.createVariableRangeEvent(Hexagens.id("void_countdown")));

    static void register() {} // Initialize the attachments and sound before the registries freeze.

    static void tick(ServerPlayer player) {
        AttachmentTarget data = (AttachmentTarget) player;
        int reserve = data.getAttachedOrElse(RESERVE, FULL);
        boolean inVoid = player.level().dimension().equals(Hexagens.VOID);
        if (!inVoid || !player.isAlive() || player.isCreative() || player.isSpectator() || sealed(player)) {
            if (data.hasAttached(HUD_SECONDS)) data.removeAttached(HUD_SECONDS);
            if (!inVoid && reserve < FULL && player.isAlive()) {
                int restored = Math.min(FULL, Math.max(0, reserve) + 5);
                if (restored == FULL) data.removeAttached(RESERVE);
                else data.setAttached(RESERVE, restored);
            }
            return;
        }

        int remaining = reserve == 1 - DAMAGE_INTERVAL ? 0 : reserve - 1;
        data.setAttached(RESERVE, remaining);
        int seconds = Math.ceilDiv(Math.max(0, remaining), 20);
        if (data.getAttachedOrElse(HUD_SECONDS, -1) != seconds) data.setAttached(HUD_SECONDS, seconds);
        if (remaining > 0 && remaining <= 200 && remaining % 20 == 0) {
            player.connection.send(new ClientboundSoundPacket(TICK, SoundSource.PLAYERS, player.getX(),
                    player.getY(), player.getZ(), .7f, 1.05f, player.getRandom().nextLong()));
        }
        if (remaining == 0) {
            var type = player.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ASPHYXIATION);
            player.hurtServer(player.level(), new DamageSource(type), 2);
        }
    }

    static boolean sealed(ServerPlayer player) {
        return (HexSuit.get(HexSuit.piece(player, EquipmentSlot.HEAD), "installed") & Hex.LIFE_SUPPORT.bit()) != 0;
    }
    private VoidAir() {}
}

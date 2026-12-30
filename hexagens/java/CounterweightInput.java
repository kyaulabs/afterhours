package net.kyaulabs.hexagens;

import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record CounterweightInput(int slot,int mode) implements CustomPacketPayload {
    public static final int SWORD_TOGGLE=4;
    public static final Type<CounterweightInput> TYPE=new Type<>(Hexagens.id("counterweight_mode"));
    @Override public Type<CounterweightInput> type(){return TYPE;}
    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE,StreamCodec.composite(
                ByteBufCodecs.VAR_INT,CounterweightInput::slot,ByteBufCodecs.VAR_INT,CounterweightInput::mode,CounterweightInput::new));
        ServerPlayNetworking.registerGlobalReceiver(TYPE,(request,context)->{
            var player=context.player();
            var held=player.getMainHandItem();
            var modes=Counterweight.Mode.values();
            if (!player.isAlive() || player.isSpectator() || player.getInventory().getSelectedSlot()!=request.slot) return;
            if (held.is(Hexagens.SWORD) && request.mode==SWORD_TOGGLE) Hexagens.SWORD.toggle(held,player);
            else if (held.is(Hexagens.COUNTERWEIGHT) && request.mode>=0 && request.mode<modes.length)
                Counterweight.select(held,modes[request.mode]);
        });
    }
}

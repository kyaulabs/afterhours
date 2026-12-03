package net.kyaulabs.hexagens;

import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.EquipmentSlot;

public record HexInput(int action) implements CustomPacketPayload {
    public static final Type<HexInput> TYPE = new Type<>(Hexagens.id("suit_input"));
    public static final int BURST=17, RECALL=18, RESERVE=19;
    @Override public Type<HexInput> type(){return TYPE;}
    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE,StreamCodec.composite(ByteBufCodecs.VAR_INT,HexInput::action,HexInput::new));
        ServerPlayNetworking.registerGlobalReceiver(TYPE,(message,ctx)-> {
            var p=ctx.player(); if (!p.isAlive() || p.isSpectator()) return;
            int key=message.action();
            if (key==BURST || key==RECALL) { HexAbilities.trigger(p,key==RECALL); return; }
            if (key==RESERVE && HexSuit.enabled(p,Hex.RECALL)) {
                var boots=HexSuit.piece(p,EquipmentSlot.FEET);
                HexSuit.put(boots,"release",1-HexSuit.get(boots,"release")); return;
            }
            if (key<0 || key>=Hex.values().length) return;
            var hex=Hex.values()[key]; var part=HexSuit.piece(p,hex.slot);
            if ((HexSuit.get(part,"installed") & hex.bit())!=0)
                HexSuit.put(part,"enabled",HexSuit.get(part,"enabled") ^ hex.bit());
        });
    }
}

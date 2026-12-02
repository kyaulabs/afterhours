package net.kyaulabs.hexagens;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;

/** Paid actions travel with vanilla's tracked equipment, including to players entering view. */
public final class HexVisuals {
    public static final String KEY = "hex_visuals";

    static void cue(ServerPlayer player, Hex hex, int duration) {
        cue(player,hex,duration,null);
    }

    static void cue(ServerPlayer player, Hex hex, int duration, Vec3 target) {
        var gear=HexSuit.piece(player,hex.slot);
        if (gear.isEmpty()) return;
        CustomData.update(DataComponents.CUSTOM_DATA,gear,root->{
            var cues=root.getCompoundOrEmpty(KEY);
            if (cues.getIntOr("wearer",-1)!=player.getId()) cues=new CompoundTag();
            cues.putInt("wearer",player.getId());
            cues.putLong(hex.key(),player.level().getGameTime()+duration);
            if (target!=null) {
                cues.putDouble(hex.key()+"_x",target.x);
                cues.putDouble(hex.key()+"_y",target.y);
                cues.putDouble(hex.key()+"_z",target.z);
            }
            root.put(KEY,cues);
        });
    }

    public static boolean active(CompoundTag cues, Hex hex, int wearer, long now) {
        return cues.getIntOr("wearer",-1)==wearer && cues.getLongOr(hex.key(),0)>now;
    }

    static void flight(ServerPlayer p, boolean flying) {
        ItemStack mantle=HexSuit.piece(p,Hex.VECTOR.slot);
        if (mantle.isEmpty()) return;
        var cues=HexSuit.data(mantle).getCompoundOrEmpty(KEY);
        if (flying!=active(cues,Hex.VECTOR,p.getId(),p.level().getGameTime()) || flying && p.tickCount%20==0)
            cue(p,Hex.VECTOR,flying ? 30 : 0);
    }

    private HexVisuals() {}
}

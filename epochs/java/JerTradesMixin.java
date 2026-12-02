package net.kyaulabs.afterhours.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.HolderGetter;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** JER reads server-side trade sets while it builds its client-side JEI pages. */
@Pseudo
@Mixin(targets="jeresources.util.VillagersHelper",remap=false)
abstract class JerTradesMixin {
    @Redirect(method="initRegistry",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/multiplayer/ClientLevel;registryAccess()Lnet/minecraft/core/RegistryAccess;"))
    private static RegistryAccess afterhours$tradeRegistries(ClientLevel level) {
        var server=Minecraft.getInstance().getSingleplayerServer();
        return server==null ? level.registryAccess() : server.registryAccess();
    }
}

/** JER samples offers with an empty loot context, including trades that roll enchantments. */
@Pseudo
@Mixin(targets="jeresources.collection.TradeList",remap=false)
abstract class JerTradeLootMixin {
    @ModifyArg(method="addTrades",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/storage/loot/LootParams$Builder;<init>(Lnet/minecraft/server/level/ServerLevel;)V"),index=0)
    private ServerLevel afterhours$tradeWorld(ServerLevel original) {
        var server=Minecraft.getInstance().getSingleplayerServer();
        return server==null ? original : server.overworld();
    }

    @ModifyArg(method="addTrades",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/storage/loot/LootContext;<init>(Lnet/minecraft/world/level/storage/loot/LootParams;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/HolderGetter$Provider;)V"),index=2)
    private HolderGetter.Provider afterhours$tradeLoot(HolderGetter.Provider original) {
        var server=Minecraft.getInstance().getSingleplayerServer();
        return server==null ? original : server.reloadableRegistries().lookup();
    }
}

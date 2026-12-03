package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.client.EpochJournalScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.core.Holder;
import net.minecraft.server.dialog.Dialog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class JournalDialogMixin {
    @Inject(method = "showDialog(Lnet/minecraft/core/Holder;Lnet/minecraft/client/gui/screens/dialog/DialogConnectionAccess;Lnet/minecraft/client/gui/screens/Screen;)V",
            at = @At("HEAD"), cancellable = true)
    private void afterhours$journal(Holder<Dialog> dialog, DialogConnectionAccess access, Screen parent, CallbackInfo ci) {
        var game = Minecraft.getInstance();
        var key = dialog.unwrapKey();
        if (game.player == null || key.isEmpty()) return;
        var id = key.get().identifier();
        if (!id.getNamespace().equals("afterhours_epochs")) return;
        var parts = id.getPath().split("/");
        if (id.getPath().equals("journal") || (parts.length == 3 && parts[0].equals("chapter"))) {
            game.gui.setScreen(new EpochJournalScreen(parent, parts.length == 3 ? parts[1] : null));
            ci.cancel();
        }
    }
}

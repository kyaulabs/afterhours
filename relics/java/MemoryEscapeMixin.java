package net.kyaulabs.relics.mixin;

import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class MemoryEscapeMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void echoes$leaveMemory(long window, int action, KeyEvent key, CallbackInfo ci) {
        if (action == com.mojang.blaze3d.platform.InputConstants.PRESS && key.isEscape()
                && (window == 0 || window == Minecraft.getInstance().getWindow().handle())
                && Minecraft.getInstance().gui.screen() == null && MemoryPlayback.isPlaying()) {
            MemoryPlayback.dismiss();
            ci.cancel();
        }
    }
}

package net.kyaulabs.afterhours.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import redstone.multimeter.server.Multimeter;
import redstone.multimeter.server.option.Options;
import redstone.multimeter.server.option.OptionsManager;

@Mixin(value = Multimeter.class, remap = false)
abstract class MultimeterOptionsMixin {
    // Upstream reads the server config on dedicated servers and constructs defaults in single-player.
    @Redirect(method = "reloadOptions", at = @At(value = "NEW", target = "redstone/multimeter/server/option/Options"))
    private Options afterhours$loadSingleplayerOptions() {
        return OptionsManager.load(FabricLoader.getInstance().getConfigDir().resolve("redstone_multimeter"));
    }
}

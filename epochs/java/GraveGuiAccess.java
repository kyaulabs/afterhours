package net.kyaulabs.afterhours.mixin;

import eu.pb4.graves.grave.Grave;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "eu.pb4.graves.ui.GraveGui", remap = false)
public interface GraveGuiAccess {
    @Accessor("grave") Grave afterhours$grave();
}

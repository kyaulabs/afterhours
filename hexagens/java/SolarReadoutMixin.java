package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.energy.EnergyText;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Pseudo
@Mixin(targets="dev.alaindustrial.item.wearable.FluxweaveSolarHelmetItem",remap=false)
abstract class SolarReadoutMixin {
    @ModifyArg(method="appendHoverText",index=3,at=@At(value="INVOKE",
        target="Ldev/alaindustrial/client/tooltip/ItemTooltip;stat(Ldev/alaindustrial/core/tooltip/TooltipRole;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)Ldev/alaindustrial/client/tooltip/ItemTooltip;"))
    private Object[] outputPerTick(Object[] args) {
        return new Object[]{EnergyText.perTick(((Number)args[0]).intValue())};
    }
}

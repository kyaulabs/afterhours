package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.WorkshopCriteria;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import redstone.multimeter.common.meter.Meter;
import redstone.multimeter.common.meter.event.EventType;
import redstone.multimeter.common.meter.event.MeterEvent;
import redstone.multimeter.server.meter.ServerMeterGroup;
import redstone.multimeter.server.meter.log.ServerLogManager;

@Mixin(value = ServerLogManager.class, remap = false)
abstract class MeterLogMixin {
    @Shadow @Final private ServerMeterGroup meterGroup;

    @Inject(method = "logEvent", at = @At("RETURN"))
    private void afterhours$recordPulse(Level level, Meter meter, MeterEvent event, CallbackInfo ci) {
        if (event.getType() != EventType.POWERED || event.getMetadata() == 0 || !(level instanceof ServerLevel server)) return;
        var state = level.getBlockState(meter.getPos().getBlockPos());
        var players = server.getServer().getPlayerList();
        for (var subscriber : meterGroup.getSubscribers()) {
            var player = players.getPlayer(subscriber);
            if (player != null) WorkshopCriteria.POWERED.trigger(player, state);
        }
    }
}

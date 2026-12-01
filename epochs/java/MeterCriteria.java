package net.kyaulabs.afterhours;

import net.fabricmc.api.ModInitializer;
import net.minecraft.advancements.triggers.EnterBlockTrigger;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public final class MeterCriteria implements ModInitializer {
    // Vanilla's block-state predicate also matches the block a virtual meter watches.
    public static final EnterBlockTrigger POWERED = new EnterBlockTrigger();

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, Identifier.parse("afterhours_epochs:meter_powered"), POWERED);
    }
}

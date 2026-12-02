package net.kyaulabs.hexagens.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

// A few upstream displays assemble their labels from literals instead of language keys.
@Pseudo
@Mixin(targets={
    "dev.alaindustrial.client.compat.RecipeViewerLayout","dev.alaindustrial.client.dashboard.DashboardScreen",
    "dev.alaindustrial.client.screen.StatsPanelReadout","mcjty.lib.gui.widgets.EnergyBar",
    "mcjty.rftoolsbase.modules.informationscreen.client.DefaultPowerInformationRenderer"
},remap=false)
abstract class ClientEnergyReadouts {}

@Pseudo
@Mixin(targets={
    "mcjty.deepresonance.modules.generator.block.GeneratorPartBlock","mcjty.rftoolsbase.tools.GenericModuleItem",
    "dev.alaindustrial.command.AlaCommandCommon","dev.alaindustrial.command.ShiftWorkerCommand"
},remap=false)
abstract class CommonEnergyReadouts {}

package net.kyaulabs.hexagens.mixin;

import java.util.function.BiConsumer;
import net.kyaulabs.hexagens.energy.EnergyText;
import net.minecraft.locale.Language;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(Language.class)
abstract class EnergyLanguageMixin {
    @ModifyVariable(method="loadFromJson", at=@At("HEAD"), argsOnly=true, ordinal=0)
    private static BiConsumer<String,String> energyLabels(BiConsumer<String,String> sink) {
        return (key,value)->sink.accept(key,EnergyText.translation(key,value));
    }
}

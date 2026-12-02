package net.kyaulabs.hexagens.mixin;

import java.util.function.BiConsumer;
import net.kyaulabs.hexagens.energy.EnergyText;
import net.minecraft.locale.Language;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(Language.class)
abstract class EnergyLanguageMixin {
    @ModifyVariable(method="loadFromJson", at=@At("HEAD"), argsOnly=true, ordinal=0)
    private static BiConsumer<String,String> packLabels(BiConsumer<String,String> sink) {
        return (key,value)->{
            String studio = "ALA INDUSTRIAL · ";
            if (key.equals("blueprint.alaindustrial.ui.title_block") && value.startsWith(studio))
                sink.accept(key,value.substring(studio.length()));
            else sink.accept(key,EnergyText.translation(key,value));
        };
    }
}

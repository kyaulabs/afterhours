package net.kyaulabs.hexagens.energy;

import org.objectweb.asm.tree.*;
import org.spongepowered.asm.mixin.extensibility.*;

/** Rewrite only display literals in the audited screens and messages. Keep field
 * names, configuration keys, numerical instructions and the energy API untouched. */
public final class EnergyLabelsPlugin implements IMixinConfigPlugin {
    @Override public void postApply(String name,ClassNode target,String mixin,IMixinInfo info) {
        if (!(mixin.endsWith(".ClientEnergyReadouts") || mixin.endsWith(".CommonEnergyReadouts"))) return;
        for (var method:target.methods) for (var insn:method.instructions) {
            if (insn instanceof LdcInsnNode load && load.cst instanceof String s)
                load.cst=EnergyText.normalize(s);
            if (insn instanceof InvokeDynamicInsnNode concat && concat.bsm.getOwner().equals("java/lang/invoke/StringConcatFactory")) {
                for (int i=0;i<concat.bsmArgs.length;i++)
                    if (concat.bsmArgs[i] instanceof String s) concat.bsmArgs[i]=EnergyText.normalize(s);
            }
        }
    }
}

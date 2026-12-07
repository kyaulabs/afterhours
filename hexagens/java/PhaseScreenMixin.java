package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.*;
import net.kyaulabs.hexagens.client.PhaseScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The pack already uses vanilla container synchronization. Supply identical slot layouts on both sides. */
@Mixin(MenuScreens.class)
abstract class PhaseScreenMixin {
    @Inject(method="create",at=@At("HEAD"),cancellable=true)
    private static void phaseScreen(MenuType<?> type,Minecraft game,int id,Component title,CallbackInfo ci){
        if(type!=MenuType.GENERIC_9x6 || game.player==null)return;
        for(var kind:PhaseHardware.Kind.values())if(title.equals(PhaseMenu.title(kind))){
            var menu=new PhaseMenu(id,game.player.getInventory(),kind,null);
            game.player.containerMenu=menu;
            game.gui.setScreen(new PhaseScreen(menu,game.player.getInventory(),title));
            ci.cancel();return;
        }
    }
}

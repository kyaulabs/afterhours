package net.kyaulabs.afterhours.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public final class EpochJournalClient implements ClientModInitializer {
    static KeyMapping journalKey;

    @Override
    public void onInitializeClient() {
        journalKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.afterhours_epochs.journal", InputConstants.KEY_J, KeyMapping.Category.GAMEPLAY));
        ClientTickEvents.END_CLIENT_TICK.register(game -> {
            while (journalKey.consumeClick()) {
                if (game.player != null && game.gui.screen() == null) {
                    game.gui.setScreen(new EpochJournalScreen(null, null));
                }
            }
        });
    }
}

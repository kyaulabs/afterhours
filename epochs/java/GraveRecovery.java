package net.kyaulabs.afterhours;

import eu.pb4.graves.grave.Grave;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public final class GraveRecovery {
    private static final Identifier EVIDENCE = Identifier.parse("afterhours_epochs:evidence/recover_gear");

    public static int remainingItems(Grave grave) {
        int count = 0;
        for (var entry : grave.getItems()) count += entry.stack().getCount();
        return count;
    }

    public static void checkTransfer(Grave grave, ServerPlayer player, int before) {
        if (before <= 0 || remainingItems(grave) >= before) return;
        var evidence = player.level().getServer().getAdvancements().get(EVIDENCE);
        if (evidence != null) player.getAdvancements().award(evidence, "task");
    }
}

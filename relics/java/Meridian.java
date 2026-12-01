package net.kyaulabs.relics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** A personal survey point. Nothing is placed in the world for another player to stumble across. */
public final class Meridian {
    public static final String ID = "meridian_room";

    public static boolean has(ServerPlayer player, String goal) {
        var entry = player.level().getServer().getAdvancements().get(Echoes.id(goal));
        return entry != null && player.getAdvancements().getOrStartProgress(entry).isDone();
    }

    static boolean award(ServerPlayer player, String goal) {
        var entry = player.level().getServer().getAdvancements().get(Echoes.id(goal));
        return entry != null && player.getAdvancements().award(entry, "found");
    }

    public static BlockPos bearing(ServerPlayer player) {
        var uuid = player.getUUID();
        var random = RandomSource.create(player.level().getServer().overworld().getSeed()
                ^ uuid.getMostSignificantBits() ^ Long.rotateLeft(uuid.getLeastSignificantBits(), 21));
        // Keep the destination within the world border, including custom-border worlds.
        var border = player.level().getServer().overworld().getWorldBorder();
        return border.clampToBounds(random.nextInt(2049) - 1024, 0, random.nextInt(2049) - 1024);
    }

    private static BlockPos nearby(ServerPlayer player, ServerLevel level, int radius) {
        if (level.dimension() != Level.OVERWORLD || !has(player, "complete_survey")) return null;
        var point = bearing(player);
        double dx = player.getX() - (point.getX() + .5), dz = player.getZ() - (point.getZ() + .5);
        if (dx * dx + dz * dz > radius * radius || !level.hasChunkAt(point)) return null;
        return point.atY(level.getHeight(Heightmap.Types.WORLD_SURFACE, point.getX(), point.getZ()));
    }

    static boolean focus(ServerPlayer player, ServerLevel level) {
        var point = nearby(player, level, 14);
        if (point == null) return false;
        var ray = Vec3.atCenterOf(point).subtract(player.getEyePosition());
        if (ray.lengthSqr() > 14 * 14 || ray.lengthSqr() > 1 && ray.normalize().dot(player.getViewVector(1)) < .91) return false;
        LiftMemory.begin(player, level, point, ID, Direction.EAST);
        return true;
    }

    static void glimmer(MinecraftServer server) {
        if (server.getTickCount() % 15 != 0) return;
        for (var viewer : server.overworld().players()) {
            var p = nearby(viewer, viewer.level(), 36);
            if (p == null) continue;
            for (int i = 0; i < 4; i++) {
                double angle = i * Math.PI / 2 + server.getTickCount() * .03;
                viewer.level().sendParticles(viewer, ParticleTypes.WAX_ON, true, true,
                        p.getX() + .5 + .65 * Math.cos(angle), p.getY() + .7, p.getZ() + .5 + .65 * Math.sin(angle),
                        2, .03, .12, .03, 0);
            }
        }
    }

    static void finish(ServerPlayer player) {
        if (!has(player, "complete_survey")) return;
        award(player, "meridian");
        if (!has(player, "folio_claimed")) {
            claim(player);
            return;
        }
        var inventory = player.getInventory();
        int plate = inventory.findSlotMatchingItem(new ItemStack(Echoes.BLANK));
        if (plate < 0 || inventory.contains(stack -> stack.is(Echoes.FOLIO))) return;
        inventory.setItem(plate, new ItemStack(Echoes.FOLIO));
        player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(Component.translatable("echoes.folio_gift"));
    }

    static void claim(ServerPlayer player) {
        if (!has(player, "meridian") || has(player, "folio_claimed")) return;
        int slot = player.getInventory().getFreeSlot();
        if (slot < 0) {
            player.sendSystemMessage(Component.translatable("echoes.folio_full"));
            return;
        }
        player.getInventory().setItem(slot, new ItemStack(Echoes.FOLIO));
        award(player, "folio_claimed");
        player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(Component.translatable("echoes.folio_gift"));
    }
}

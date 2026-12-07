package net.kyaulabs.hexagens;

import eu.pb4.graves.grave.GraveManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class GraveTrial {
    private static final String QUEST = "afterhours_epochs:recover_gear";
    private int ticks;
    private BlockPos site;

    void tick(MinecraftServer server, ServerPlayer owner, ServerPlayer witness) {
        var level = server.overworld();
        if (++ticks > 600) throw new IllegalStateException("Timed out waiting for first-death recovery");
        if (ticks == 1) {
            level.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, server);
            level.getGameRules().set(GameRules.KEEP_INVENTORY, false, server);
            site = owner.blockPosition().atY(180);
            for (var pos : BlockPos.betweenClosed(site.offset(-3,-1,-3), site.offset(3,-1,3)))
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            at(owner,level,site);
            if (witness != null) {
                at(witness,level,site.east(2));
                witness.setGameMode(GameType.SURVIVAL);
            }
            owner.setGameMode(GameType.SURVIVAL);
            owner.setPermanentlyInvulnerable(false);
            owner.getInventory().clearContent();
            owner.getInventory().add(new ItemStack(Items.OAK_LOG, 3));
            owner.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
            owner.setExperienceLevels(2);
            owner.setExperiencePoints(0);
            return;
        }
        if (ticks == 100) {
            owner.hurtServer(level, owner.damageSources().fall(), 1000);
            check(!owner.isAlive(), "Survival death did not occur");
            return;
        }
        var compass = BuiltInRegistries.ITEM.getValue(Identifier.parse("universal_graves:grave_compass"));
        if (ticks < 100 || !owner.isAlive() || owner.getInventory().countItem(compass) == 0) return;
        var graves = GraveManager.INSTANCE.getByPlayer(owner);
        check(graves.size() == 1, "One grave for the first death");
        var grave = graves.iterator().next();
        var pos = grave.getLocation().blockPos();
        check(grave.getXp() == 12, "Expected 12 of 16 XP points, found " + grave.getXp());
        check(GraveManager.INSTANCE.getProtectionTime() == -1 && GraveManager.INSTANCE.getBreakingTime() == -1,
                "Owner protection and grave lifetime must be unlimited");
        check(owner.getInventory().countItem(Items.OAK_LOG) == 0, "Inventory contents duplicated on respawn");
        check(!Hexagens.has(owner, QUEST), "Death or the compass completed the recovery quest");
        if (witness != null) {
            check(!grave.canTakeFrom(witness), "A bystander can take the owner's grave");
            interact(witness,pos,true);
            check(witness.getInventory().countItem(Items.OAK_LOG) == 0 && grave.getXp() == 12,
                    "Bystander removed grave contents");
            check(!Hexagens.has(witness, QUEST) && !Hexagens.has(owner, QUEST), "Bystander interaction earned recovery");
        }
        interact(owner,pos,false);
        check(owner.containerMenu != owner.inventoryMenu && !Hexagens.has(owner, QUEST),
                "Opening the grave must leave recovery unearned");
        if (witness == null) {
            var menu = owner.containerMenu;
            var logs = menu.slots.stream().filter(slot -> slot.getItem().is(Items.OAK_LOG)).findFirst().orElseThrow();
            menu.clicked(logs.index, 1, ContainerInput.PICKUP, owner);
            check(menu.getCarried().is(Items.OAK_LOG) && menu.getCarried().getCount() == 2 && Hexagens.has(owner, QUEST),
                    "Picking up part of a stack from one's own grave must count");
        } else {
            // Fill every destination, including the original boot slot. Only XP can move.
            var inventory = owner.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++)
                if (inventory.getItem(i).isEmpty()) inventory.setItem(i, new ItemStack(Items.DIRT,64));
            grave.quickEquip(owner);
            check(grave.getXp() == 0 && owner.getInventory().countItem(Items.OAK_LOG) == 0 && !Hexagens.has(owner, QUEST),
                    "Receiving only XP must leave the quest incomplete");
            for (int i = 0; i < inventory.getContainerSize(); i++)
                if (inventory.getItem(i).is(Items.DIRT)) inventory.setItem(i, ItemStack.EMPTY);
        }
        owner.closeContainer();
        interact(owner,pos,true);
        check(owner.getInventory().countItem(Items.OAK_LOG) == 3, "Owner did not recover the three logs");
        check(owner.getItemBySlot(EquipmentSlot.FEET).is(Items.LEATHER_BOOTS), "Boots did not return to their slot");
        check(owner.experienceLevel == 1 && Math.round(owner.experienceProgress * owner.getXpNeededForNextLevel()) == 5,
                "Owner did not recover 12 XP");
        check(grave.isRemoved(), "Empty grave still active");
        check(Hexagens.has(owner, QUEST) && owner.getInventory().countItem(Items.TORCH) == 4,
                "Owner must earn exactly one recovery reward before crafting a workbench");
        if (witness != null) check(!Hexagens.has(witness, QUEST) && witness.getInventory().countItem(Items.TORCH) == 0,
                "Only the owner earns recovery");
        System.out.println("AFTERHOURS_GRAVES_OK first recovery before workbench, four torches, equipment, 12/16 XP");
        mark("passed");
    }

    private void interact(ServerPlayer player, BlockPos pos, boolean quick) {
        var level = player.level();
        at(player,level,pos.east());
        player.getInventory().setSelectedSlot(7);
        check(player.getMainHandItem().isEmpty(), "Quick recovery needs an empty hand");
        player.setShiftKeyDown(quick);
        level.getBlockState(pos).useWithoutItem(level, player,
                new BlockHitResult(Vec3.atCenterOf(pos),Direction.EAST,pos,false));
        player.setShiftKeyDown(false);
    }
}

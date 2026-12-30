package net.kyaulabs.hexagens;

import java.util.List;
import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.phys.Vec3;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class TridentTrial {
    static final Vec3 PREVIEW = new Vec3(100.5, 162.75, 99.5);
    static final BlockPos SHOOTER = new BlockPos(100, 161, 105);
    static final BlockPos WITNESS = new BlockPos(102, 161, 103);
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final long INITIAL = 112;
    private int stage;
    private int ticks;
    private ServerLevel level;
    private InfinityTrident trident;
    private ItemStack stack;
    private ThrownTrident preview;
    private ThrownTrident vanillaPreview;
    private LivingEntity target;
    private ItemStack reserve;
    private final ToolReserveTrial tools = new ToolReserveTrial();

    void tick(MinecraftServer server, ServerPlayer owner, ServerPlayer witness) {
        check(++ticks < 420, "Infinity Trident timed out at stage " + stage);
        if (stage == 0) {
            level = server.getLevel(Hexagens.VOID);
            check(level != null, "Missing Void dimension");
            for (int x = 94; x <= 108; x++) for (int z = 93; z <= 108; z++) {
                level.setBlockAndUpdate(new BlockPos(x, 160, z), Hexagens.VOIDSTONE.defaultBlockState());
            }
            for (int x = 97; x <= 102; x++) for (int y = 161; y <= 164; y++) {
                level.setBlockAndUpdate(new BlockPos(x, y, 96), Blocks.SMOOTH_STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(new BlockPos(100, 163, 101), Blocks.LIGHT.defaultBlockState());
            owner.setGameMode(GameType.SURVIVAL);
            EquipmentPowerTrial.empty(owner);
            at(owner, level, SHOOTER);
            if (witness != null) {
                witness.setGameMode(GameType.SURVIVAL);
                at(witness, level, WITNESS);
            }
            stack = Hexagens.TRIDENT.getDefaultInstance();
            trident = (InfinityTrident) stack.getItem();
            checkRecipe(owner, witness);
            preview = (ThrownTrident) trident.asProjectile(level, PREVIEW, stack, Direction.NORTH);
            vanillaPreview = new ThrownTrident(level, PREVIEW.x - 1.5, PREVIEW.y - .20, PREVIEW.z, new ItemStack(Items.TRIDENT));
            for (var shot : List.of(preview, vanillaPreview)) {
                shot.setNoGravity(true);
                shot.setNoPhysics(true);
                pose(shot);
                check(level.addFreshEntity(shot), "Could not spawn a comparison projectile");
            }
            owner.setItemInHand(HAND, stack);
            check(!stack.isDamageableItem() && stack.isBarVisible() && stack.getBarWidth() == 0, "Trident uses vanilla durability");
            check(!trident.use(level, owner, HAND).consumesAction(), "Empty trident started charging a throw");
            trident.setStoredEnergy(stack, INITIAL);
            check(!trident.releaseUsing(stack, level, owner, trident.getUseDuration(stack, owner) - 9)
                    && trident.getStoredEnergy(stack) == INITIAL, "A short draw spent energy");
            mark("trident-preview");
            stage = 1;
            return;
        }
        if (stage == 1) {
            pose(preview);
            pose(vanillaPreview);
            if (!has("trident-view-HexTester") || witness != null && !has("trident-view-HexWitness")) return;
            preview.discard();
            vanillaPreview.discard();
            var angler = VoidAngler.TYPE.create(level, EntitySpawnReason.COMMAND);
            check(angler != null, "Could not create the Void Angler");
            angler.setNoAi(true);
            target = angler;
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(80);
            target.setHealth(80);
            target.snapTo(new Vec3(100.5, 161, 98.5));
            check(level.addFreshEntity(target), "Could not spawn the Void Angler");
            stack.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOYALTY), 3);
            owner.lookAt(Anchor.EYES, target.position().add(0, 1.15, 0));
            trident.setStoredEnergy(stack, 0);
            reserve = new ItemStack(Hexagens.BATTERY);
            Hexagens.BATTERY.setStoredEnergy(reserve, InfinityBattery.CAPACITY);
            owner.getInventory().setItem(8,reserve);
            check(trident.use(level, owner, HAND).consumesAction(), "Charged trident could not draw");
            check(trident.releaseUsing(stack, level, owner, trident.getUseDuration(stack, owner) - 12)
                    && owner.getMainHandItem().isEmpty(), "A charged throw did not launch and leave the hand");
            owner.stopUsingItem();
            var shots = level.getEntitiesOfClass(ThrownTrident.class, owner.getBoundingBox().inflate(4),
                    shot -> shot.getOwner() == owner && InfinityTrident.isInfinity(shot));
            check(shots.size() == 1 && trident.getStoredEnergy(shots.getFirst().getWeaponItem()) == 0
                    && Hexagens.BATTERY.getStoredEnergy(reserve) == InfinityBattery.CAPACITY - InfinityTrident.THROW_COST,
                    "A reserve-powered throw did not draw 48 E from the battery");
            stage = 2;
            return;
        }
        if (stage == 2) {
            var recovered = owner.getInventory().getNonEquipmentItems().stream().filter(s -> s.is(Hexagens.TRIDENT)).toList();
            if (recovered.isEmpty()) return;
            check(recovered.size() == 1 && trident.getStoredEnergy(recovered.getFirst()) == 0,
                    "Loyalty duplicated the trident or changed its stored charge");
            check(target.getHealth() < 48, "Thrown damage remained at vanilla trident damage");
            check(witness == null || witness.getInventory().getNonEquipmentItems().stream().noneMatch(s -> s.is(Hexagens.TRIDENT)),
                    "Loyalty delivered to a bystander");
            System.out.println("AFTERHOURS_TRIDENT_OK recipe gates, empty use, short draw, 48 E throw, impact and Loyalty return");
            target.discard();
            stage = 3;
            return;
        }
        if (tools.tick(owner,witness)) mark("passed");
    }

    private static void pose(ThrownTrident shot) {
        // Match the in-flight interpolation while keeping both heads nearly vertical.
        shot.setDeltaMovement(.00005, .003, 0);
    }

    private void checkRecipe(ServerPlayer owner, ServerPlayer witness) {
        var ingredients = List.of(hex("infinity_shard"), hex("infinity_shard"), hex("infinity_shard"),
                hex("infinitum_ingot"), new ItemStack(Items.TRIDENT), hex("infinitum_ingot"),
                hex("refined_voidstone"), hex("hex_cell"), hex("refined_voidstone"));
        var grid = CraftingInput.of(3, 3, ingredients);
        var manager = level.getServer().getRecipeManager();
        check(!EpochGates.workshopAllows(level, stack) && EpochGates.personalResult(owner, stack).isEmpty()
                && manager.getRecipeFor(RecipeType.CRAFTING, grid, level).isEmpty(), "Early Infinity Trident recipe");
        var board = level.getScoreboard();
        var rank = board.getObjective("ah_stage");
        board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("#workshop"), rank).set(99);
        board.getOrCreatePlayerScore(owner, rank).set(99);
        var recipe = manager.getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        check(recipe.id().identifier().equals(Hexagens.id("infinity_trident"))
                && EpochGates.personalResult(owner, recipe.value().assemble(grid)).is(Hexagens.TRIDENT), "Unlocked trident recipe");
        check(witness == null || EpochGates.personalResult(witness, stack).isEmpty(), "Shared trident quest access");
        grant(owner, "afterhours_epochs:infinitum");
        owner.triggerRecipeCrafted(recipe, ingredients);
        check(Hexagens.has(owner, "afterhours_epochs:infinity_trident"), "Trident craft did not complete its journal node");
        EquipmentPowerTrial.empty(owner);
    }

    private static ItemStack hex(String name) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(Hexagens.id(name)).orElseThrow().getDefaultInstance();
    }
}

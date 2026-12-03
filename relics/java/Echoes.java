package net.kyaulabs.relics;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.advancements.triggers.EnterBlockTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class Echoes implements ModInitializer {
    public static final String ID = "afterhours_relics";
    private static final Identifier COPPER_BULB = Identifier.withDefaultNamespace("copper_bulb");
    public static final SequenceRelay ARCHIVE = relay("archive_relay", true), RELAY = relay("sequence_relay", false);
    public static final BlockEntityType<CargoLedger> LEDGER = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("cargo_ledger"), new BlockEntityType<>(CargoLedger::new, java.util.Set.of(ARCHIVE)));
    public static final Item LENS = item("witness_lens", WitnessLens::new), BLANK = item("blank_plate", Item::new), PLATE = item("sequence_plate", Item::new);
    public static final Item RUBBING = item("site_rubbing", Item::new);
    public static final Item FOLIO = item("keepers_folio", KeepersFolio::new);
    public static final EnterBlockTrigger WITNESSED = new EnterBlockTrigger(), BOUND = new EnterBlockTrigger();
    public static final EnterBlockTrigger OPENED_FOLIO = new EnterBlockTrigger();

    static Identifier id(String name) { return Identifier.parse(ID + ":" + name); }

    private static SequenceRelay relay(String name, boolean archive) {
        var key = ResourceKey.create(Registries.BLOCK, id(name));
        var properties = BlockBehaviour.Properties.of().strength(3.0f).sound(net.minecraft.world.level.block.SoundType.COPPER).setId(key);
        return Registry.register(BuiltInRegistries.BLOCK, key, archive ? new CargoLedger.DispatchBox(properties) : new SequenceRelay(properties));
    }

    private static Item item(String name, java.util.function.Function<Item.Properties, Item> make) {
        var key = ResourceKey.create(Registries.ITEM, id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, make.apply(new Item.Properties().setId(key).stacksTo(1)));
    }

    static boolean qualified(ServerPlayer player) {
        if (!FabricLoader.getInstance().isModLoaded("afterhours_epochs")) return true;
        var milestone = player.level().getServer().getAdvancements().get(Identifier.parse("afterhours_epochs:transposer"));
        return milestone != null && player.getAdvancements().getOrStartProgress(milestone).isDone();
    }

    @Override public void onInitialize() {
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(MemoryCue.TYPE, MemoryCue.CODEC);
        MemoryCue.Dismiss.register();
        FieldNotes.register();
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                FieldNotes.creditOldLift(handler.player));
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, id("witnessed"), WITNESSED);
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, id("bound"), BOUND);
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, id("opened_folio"), OPENED_FOLIO);
        ServerTickEvents.END_SERVER_TICK.register(LiftMemory::tick);
        ServerTickEvents.END_SERVER_TICK.register(Meridian::glimmer);
        ServerLifecycleEvents.SERVER_STOPPED.register(LiftMemory::clear);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var held = player.getItemInHand(hand);
            if (player.isSpectator()) return InteractionResult.PASS;
            if (held.is(LENS)) return LENS.use(level, player, hand);
            var pos = hit.getBlockPos();
            var state = level.getBlockState(pos);
            if (held.is(net.minecraft.world.item.Items.PAPER)) {
                String site = FieldNotes.site(state);
                if (site != null) {
                    if (player instanceof ServerPlayer owner && level.mayInteract(player, pos) && player.mayBuild())
                        FieldNotes.rub(owner, site, pos, hand);
                    return InteractionResult.SUCCESS;
                }
            }
            boolean blank = held.is(BLANK) && state.is(ARCHIVE);
            boolean plate = held.is(PLATE) && COPPER_BULB.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
            if (!blank && !plate) return InteractionResult.PASS;
            if (player instanceof ServerPlayer owner && level instanceof ServerLevel server) {
                if (player.mayBuild() && level.mayInteract(player, pos)) {
                    if (!qualified(owner)) owner.sendOverlayMessage(Component.translatable("echoes.epoch"));
                    else if (blank && state.getValue(SequenceRelay.PROVEN)) {
                        owner.setItemInHand(hand, new ItemStack(PLATE));
                        owner.sendOverlayMessage(Component.translatable("echoes.recorded"));
                    } else if (blank) owner.sendOverlayMessage(Component.translatable("echoes.unfinished"));
                    else {
                        var front = hit.getDirection().getAxis().isHorizontal() ? hit.getDirection() : player.getDirection();
                        var bound = RELAY.defaultBlockState().setValue(SequenceRelay.FACING, front);
                        if (server.setBlockAndUpdate(pos, bound)) {
                            BOUND.trigger(owner, bound);
                            owner.sendOverlayMessage(Component.translatable("echoes.bound"));
                        }
                    }
                }
            }
            return InteractionResult.SUCCESS;
        });
    }
}

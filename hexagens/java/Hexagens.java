package net.kyaulabs.hexagens;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

public final class Hexagens implements ModInitializer {
    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("hexagens", path); }
    public static final ResourceKey<Level> VOID = ResourceKey.create(Registries.DIMENSION, id("void"));
    public static final Map<EquipmentSlot,Item> SUIT = new EnumMap<>(EquipmentSlot.class);
    public static final Map<Hex,Item> MODULES = new EnumMap<>(Hex.class);
    public static final Map<String,Item> PARTS = new LinkedHashMap<>();
    public static final Block ORE = block("infinity_ore", p -> new Block(p.strength(6,12).requiresCorrectToolForDrops().lightLevel(s->4)));
    public static final Block VOIDSTONE = block("voidstone", p -> new Block(p.strength(1.5f,6).requiresCorrectToolForDrops()));
    public static final Block REFINED_VOIDSTONE = block("refined_voidstone", p -> new Block(p.strength(50,1200).requiresCorrectToolForDrops()));
    public static final Block PORTAL = block("bore_portal", p -> new BorePortal(p.strength(-1,3600000).noLootTable().lightLevel(s->10).pushReaction(PushReaction.IMMOVEABLE)));
    public static final Block DRILL = block("bedrock_borer", p -> new BedrockBorer(p.strength(-1,3600000).noLootTable().noOcclusion().lightLevel(s -> 8).pushReaction(PushReaction.IMMOVEABLE)));
    public static final Block FOLDED_BORER = block("deploying_borer", p -> new DeployingBorer(p.strength(-1,3600000)
            .noLootTable().noOcclusion().lightLevel(s -> 8).pushReaction(PushReaction.IMMOVEABLE)));
    public static final net.minecraft.world.level.block.entity.BlockEntityType<DeployingBorer.Hinges> BORER_HINGES =
            Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("borer_hinges"),
                    new net.minecraft.world.level.block.entity.BlockEntityType<>(DeployingBorer.Hinges::new, java.util.Set.of(FOLDED_BORER)));
    public static final Block RACK = block("charging_rack", p->new HexCharger(p.strength(4).sound(SoundType.COPPER),false));
    public static final Block STATION = block("hex_charging_station", p->new HexCharger(p.strength(4).noOcclusion().sound(SoundType.COPPER),true));
    static final net.minecraft.world.level.block.entity.BlockEntityType<HexCharger.Buffer> CHARGER =
            Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id("charger"),
                    new net.minecraft.world.level.block.entity.BlockEntityType<>(HexCharger.Buffer::new,java.util.Set.of(RACK,STATION)));
    public static final Block CRUCIBLE = block("wyrmheart_crucible", p -> new WyrmheartCrucible(p.strength(5, 12)
            .noOcclusion().requiresCorrectToolForDrops().sound(SoundType.COPPER).pushReaction(PushReaction.IMMOVEABLE)
            .lightLevel(s -> s.getValue(WyrmheartCrucible.ACTIVE) ? 10 : 4)));
    static final net.minecraft.world.level.block.entity.BlockEntityType<WyrmheartCrucible.Chamber> CHAMBER =
            Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("wyrmheart_crucible"),
                    new net.minecraft.world.level.block.entity.BlockEntityType<>(WyrmheartCrucible.Chamber::new, java.util.Set.of(CRUCIBLE)));
    public static final Block GAP_RAIL = block("gap_rail", p -> new GapRail(p.strength(5,12).noOcclusion()
            .sound(SoundType.COPPER).pushReaction(PushReaction.IMMOVEABLE).lightLevel(s -> 5)));
    public static final net.minecraft.world.level.block.entity.BlockEntityType<GapRail.Dock> GAP_DOCK =
            Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id("gap_rail"),
                    new net.minecraft.world.level.block.entity.BlockEntityType<>(GapRail.Dock::new,java.util.Set.of(GAP_RAIL)));
    public static final Block BENCH = block("hex_workbench", p -> new HexWorkbench(p.strength(3.5f).sound(SoundType.COPPER)
            .noOcclusion().pushReaction(PushReaction.IMMOVEABLE)));
    public static final Counterweight COUNTERWEIGHT = (Counterweight)item("counterweight", Counterweight::new);
    public static final InfinityBattery BATTERY=(InfinityBattery)item("infinity_battery",InfinityBattery::new);
    public static final InfinitySword SWORD=(InfinitySword)item("infinity_sword",InfinitySword::new);
    public static final Item TRIDENT = item("infinity_trident", InfinityTrident::new);
    static Block block(String name, Function<BlockBehaviour.Properties, Block> create) {
        var key = ResourceKey.create(Registries.BLOCK, id(name));
        return Registry.register(BuiltInRegistries.BLOCK, key, create.apply(BlockBehaviour.Properties.of().setId(key)));
    }
    static Item item(String name, Function<Item.Properties, Item> create) {
        var key = ResourceKey.create(Registries.ITEM, id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, create.apply(new Item.Properties().setId(key)));
    }
    public static boolean has(ServerPlayer player, String id) {
        var advancement = player.level().getServer().getAdvancements().get(Identifier.parse(id));
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }
    public static void say(ServerPlayer p, String text) { p.sendOverlayMessage(Component.literal(text)); }

    @Override public void onInitialize() {
        PhaseHardware.register();
        VoidAngler.register();
        VoidHunt.register();
        VoidAir.register();
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, id("archipelago"), VoidIslands.CODEC);
        var diamond = ArmorMaterials.DIAMOND;
        var material = new ArmorMaterial(diamond.durability(), diamond.defense(), diamond.enchantmentValue(), diamond.equipSound(),
                diamond.toughness(), 0, diamond.repairIngredient(), ResourceKey.create(EquipmentAssets.ROOT_ID, id("hexagen")));
        String[] names = {"parallax_visor","arc_mantle","fulcrum_greaves","lodestone_treads"};
        ArmorType[] types = {ArmorType.HELMET,ArmorType.CHESTPLATE,ArmorType.LEGGINGS,ArmorType.BOOTS};
        for (int i=0;i<types.length;i++) {
            ArmorType type = types[i];
            SUIT.put(type.getSlot(),item(names[i], p->new HexArmor(p.humanoidArmor(material,type),type.getSlot())));
        }
        for (var hex: Hex.values()) MODULES.put(hex,item(hex.key()+"_hex",p->new Item(p.stacksTo(1).component(DataComponents.LORE,hex.tooltip()))));
        for (String name: new String[]{"infinity_shard","infinity_dust","infinitum_ingot","angler_lure","hex_cell","regulator","high_capacity_cell","high_output_regulator","silk_lining","vein_follower","bore_collar","survey_sight","crossing_rig"})
            PARTS.put(name,item(name,p-> {
                String effect = switch (name) {
                    case "high_output_regulator" -> "Lets one armor piece power more Hexes at once.";
                    case "silk_lining" -> "Adds Silk Touch to the Bore Hex’s extra blocks.";
                    case "vein_follower" -> "Makes the Bore Hex follow connected blocks of the same kind.";
                    default -> null;
                };
                if (name.equals("high_capacity_cell")) {
                    String capacity = String.format(java.util.Locale.ROOT,"%,d E",HexSuit.UPGRADED_CAPACITY);
                    var line = Hex.line("Stores ").append(Hex.amount(capacity)).append(" in one armor piece.");
                    p.component(DataComponents.LORE, new ItemLore(java.util.List.of(line)));
                } else if (effect != null) {
                    p.component(DataComponents.LORE, new ItemLore(java.util.List.of(Hex.line(effect))));
                }
                if (name.equals("infinity_shard")) return new InfinityCrystal(p);
                return name.equals("crossing_rig") || name.equals("survey_sight") ? new FieldTool(p.stacksTo(1),name) : new Item(p);
            }));
        item("charging_rack",p->new BlockItem(RACK,p.useBlockDescriptionPrefix()));
        item("hex_charging_station",p->new BlockItem(STATION,p.useBlockDescriptionPrefix()));
        team.reborn.energy.api.EnergyStorage.SIDED.registerForBlockEntity((buffer,side)->buffer.input,CHARGER);
        item("wyrmheart_crucible", p -> new WyrmheartCrucible.Kit(CRUCIBLE,p.useBlockDescriptionPrefix()));
        team.reborn.energy.api.EnergyStorage.SIDED.registerForBlocks((level,pos,state,entity,side) -> {
            var base = state.getValue(WyrmheartCrucible.UPPER) ? level.getBlockEntity(pos.below()) : entity;
            return base instanceof WyrmheartCrucible.Chamber chamber ? chamber.input : null;
        }, CRUCIBLE);
        item("hex_workbench", p -> new HexWorkbench.Kit(BENCH, p.useBlockDescriptionPrefix()));
        item("infinity_ore",p->new BlockItem(ORE,p.useBlockDescriptionPrefix()));
        item("voidstone",p->new BlockItem(VOIDSTONE,p.useBlockDescriptionPrefix()));
        item("refined_voidstone",p->new BlockItem(REFINED_VOIDSTONE,p.useBlockDescriptionPrefix()));
        item("bedrock_borer",p->new BedrockBorer.Tool(p.stacksTo(1)));
        item("gap_rail",p->new GapRail.Kit(GAP_RAIL,p.useBlockDescriptionPrefix()));
        GapRail.register();
        HexInput.register();
        CounterweightInput.register();
        InfinityTool.register();
        HexAbilities.register();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for(var player:server.getPlayerList().getPlayers()) {
                BorePortal.touchFloor(player);
                VoidAir.tick(player);
                HexSuit.tick(player);
            }
        });
        UseBlockCallback.EVENT.register((player,level,hand,hit)-> {
            if (player.isSpectator()) return InteractionResult.PASS;
            var state=level.getBlockState(hit.getBlockPos());
            if (state.is(STATION) && (player.getItemInHand(hand).is(BATTERY)
                    || (state.getValue(HexCharger.DOCKED) && player.getItemInHand(hand).isEmpty()))) {
                if (player instanceof ServerPlayer p && level.mayInteract(p,hit.getBlockPos())
                        && level.getBlockEntity(hit.getBlockPos()) instanceof HexCharger.Buffer buffer) buffer.useSlot(p,hand);
                return InteractionResult.SUCCESS;
            }
            if(level.getBlockState(hit.getBlockPos()).is(RACK)){
                if(player instanceof ServerPlayer p && level.mayInteract(p,hit.getBlockPos())) {
                    var held=p.getItemInHand(hand);
                    if (held.getItem() instanceof EnergyGear && !(held.getItem() instanceof HexArmor) && level.getBlockEntity(hit.getBlockPos()) instanceof HexCharger.Buffer buffer)
                        buffer.chargeTool(held);
                    else HexSuit.service(p,hand,hit.getBlockPos());
                }
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }
}

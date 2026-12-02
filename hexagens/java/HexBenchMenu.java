package net.kyaulabs.hexagens;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;

final class HexBenchMenu extends ChestMenu {
    private final BlockPos primary;
    private final Inventory inventory;
    // A physical part gives each design its function. Every design also needs a cell and a circuit.
    private static final List<Item> cores = List.of(Items.SPIDER_EYE, Items.COMPASS, Items.SPYGLASS, Items.GLOW_INK_SAC,
            Items.SHIELD, Items.PISTON, Items.DIAMOND_PICKAXE, Items.LEAD, Items.SLIME_BALL, Items.IRON_BARS,
            Items.HOPPER, Items.POWERED_RAIL, Items.LODESTONE, Items.FEATHER, Items.ENDER_PEARL, Items.LEATHER, Items.ELYTRA);

    HexBenchMenu(int id, Inventory inventory, BlockPos primary) {
        super(MenuType.GENERIC_9x3, id, inventory, new SimpleContainer(27), 3);
        this.primary = primary;
        this.inventory = inventory;
        refresh();
    }

    @Override public boolean stillValid(Player player) {
        var level = player.level();
        var state = level.getBlockState(primary);
        return player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(primary)) <= 64 && HexWorkbench.paired(level, primary, state);
    }

    private Map<Item,Integer> materials(Hex hex) {
        var parts = new LinkedHashMap<Item,Integer>();
        parts.put(Hexagens.PARTS.get("hex_cell"), 1);
        parts.put(BuiltInRegistries.ITEM.getValue(Identifier.parse("techreborn:electronic_circuit")), 1);
        parts.put(cores.get(hex.ordinal()), 1);
        if (hex.infinity) parts.put(Hexagens.PARTS.get("infinity_shard"), hex == Hex.VECTOR ? 2 : 1);
        return parts;
    }

    private int count(Item item) {
        return inventory.getNonEquipmentItems().stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private void consume(Item item, int remaining) {
        for (var stack : inventory.getNonEquipmentItems()) {
            if (stack.is(item)) {
                int used = Math.min(stack.getCount(), remaining);
                stack.shrink(used);
                remaining -= used;
                if (remaining == 0) return;
            }
        }
    }

    private void refresh() {
        for (var hex : Hex.values()) {
            var icon = Hexagens.MODULES.get(hex).getDefaultInstance();
            var lines = new ArrayList<Component>();
            lines.add(Component.literal(HexSuit.description(hex)));
            materials(hex).forEach((item, n) -> lines.add(Component.literal(count(item) + "/" + n + " ").append(item.getDefaultInstance().getHoverName())));
            lines.add(Component.literal(hex.infinity ? "Requires a visit to the Void" : "Overworld design"));
            lines.add(Component.literal("Left: make   Right: fit / remove"));
            icon.set(DataComponents.LORE, new ItemLore(lines));
            getContainer().setItem(hex.ordinal(), icon);
        }
        for (int i = 0; i < HexSuit.upgrades.size(); i++) {
            var icon = Hexagens.PARTS.get(HexSuit.upgrades.get(i)).getDefaultInstance();
            icon.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Hold the armor piece in your main hand."),
                    Component.literal("Click to fit or return this component."))));
            getContainer().setItem(18 + i, icon);
        }
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    @Override public void clicked(int slot, int button, ContainerInput action, Player player) {
        if (!(player instanceof ServerPlayer p) || p.isSpectator() || !stillValid(p)) return;
        if (action == ContainerInput.PICKUP && getCarried().isEmpty() && (button == 0 || button == 1)) {
            if (slot >= 0 && slot < Hex.values().length) {
                var hex = Hex.values()[slot];
                if (button == 1) fit(p, hex);
                else if (mayMake(p, hex)) {
                    var needs = materials(hex);
                    if (needs.entrySet().stream().allMatch(e -> count(e.getKey()) >= e.getValue())) {
                        needs.forEach(this::consume);
                        give(p, Hexagens.MODULES.get(hex));
                    } else Hexagens.say(p, "Check the parts list on this Hex.");
                }
            } else if (slot >= 18 && slot < 18 + HexSuit.upgrades.size()) {
                calibrate(p, HexSuit.upgrades.get(slot - 18));
            }
        }
        refresh();
        broadcastFullState();
    }

    static void give(ServerPlayer p, Item item) {
        p.getInventory().placeItemBackInInventory(new ItemStack(item), Prediction.SERVER_ONLY);
    }

    private boolean mayMake(ServerPlayer p, Hex hex) {
        if (!Hexagens.has(p, "afterhours_epochs:switchboard") && !p.isCreative()) {
            Hexagens.say(p, "Commission the switchboard in your journal first.");
            return false;
        }
        if (hex.infinity && !Hexagens.has(p, "hexagens:entered_void") && !p.isCreative()) {
            Hexagens.say(p, "Carry a sample back from the Void first.");
            return false;
        }
        return true;
    }

    private void fit(ServerPlayer p, Hex hex) {
        var suit = HexSuit.piece(p, hex.slot);
        if (suit.isEmpty()) { Hexagens.say(p, "Equip the matching armor piece first."); return; }
        int mask = HexSuit.get(suit, "installed");
        var module = Hexagens.MODULES.get(hex);
        if ((mask & hex.bit()) != 0) {
            HexSuit.put(suit, "enabled", HexSuit.get(suit, "enabled") & ~hex.bit());
            HexSuit.put(suit, "installed", mask & ~hex.bit());
            give(p, module);
        } else if (hex != Hex.VECTOR && Integer.bitCount(mask & ~Hex.VECTOR.bit()) >= 2) {
            Hexagens.say(p, "Both utility sockets are occupied.");
        } else if (mayMake(p, hex) && count(module) > 0) {
            consume(module, 1);
            HexSuit.put(suit, "installed", mask | hex.bit());
        } else Hexagens.say(p, "Check the design and carry the finished Hex.");
    }

    private void calibrate(ServerPlayer p, String key) {
        var stack = p.getMainHandItem();
        if (!Hexagens.SUIT.containsValue(stack.getItem())) { Hexagens.say(p, "Hold a Hexagen armor piece."); return; }
        if ((key.equals("silk_lining") || key.equals("vein_follower")) && !stack.is(Hexagens.SUIT.get(net.minecraft.world.entity.EquipmentSlot.CHEST))) {
            Hexagens.say(p, "Bore tooling fits the Arc Mantle."); return;
        }
        var part = Hexagens.PARTS.get(key);
        if (HexSuit.get(stack, key) != 0) {
            HexSuit.put(stack, key, 0);
            HexSuit.put(stack, "charge", Math.min(HexSuit.get(stack, "charge"), HexSuit.capacity(stack)));
            give(p, part);
        } else if (count(part) > 0) {
            if (!key.equals("silk_lining") && !p.isCreative() && !Hexagens.has(p,"hexagens:entered_void")) {
                Hexagens.say(p, "Visit the Void before installing Infinity components."); return;
            }
            if (key.equals("vein_follower") && HexSuit.get(stack,"silk_lining") != 0
                    || key.equals("silk_lining") && HexSuit.get(stack,"vein_follower") != 0) {
                Hexagens.say(p, "Remove the existing bore head first."); return;
            }
            consume(part, 1);
            HexSuit.put(stack, key, 1);
        }
    }
}

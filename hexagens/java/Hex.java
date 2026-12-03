package net.kyaulabs.hexagens;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.item.component.ItemLore;
import java.util.List;
import static net.minecraft.world.entity.EquipmentSlot.*;
import static net.kyaulabs.hexagens.energy.EnergyText.perTick;

public enum Hex {
    THREAT(HEAD, false, "Outlines hostile mobs within 16 blocks.", 8, null),
    SURVEYOR(HEAD, true, "Crouch to locate the nearest Void island.", 6, "scan"),
    ASSAY(HEAD, false, "Crouch to identify the block you aim at.", 2, "scan"),
    LOWLIGHT(HEAD, false, "Lets you see in the dark.", 3, null),
    AEGIS(CHEST, false, "Reduces most incoming damage by 20%.", 12, null),
    REPULSOR(CHEST, true, "Pushes nearby hostile mobs away.", 80, "pulse"),
    BORE(CHEST, false, "Mines matching blocks in a 3×3 square.", 12, "extra block"),
    TETHER(CHEST, false, "Pulls you toward the block you aim at.", 35, "pull"),
    IMPULSE(LEGS, false, "Lets you jump higher.", 4, null),
    BRACE(LEGS, false, "Prevents knockback while crouching.", 3, null),
    HAULER(LEGS, false, "Move faster with 12 or more inventory slots filled.", 4, null),
    CRUISE(LEGS, true, "Increases sprint speed by 60%.", 8, null),
    ANCHOR(FEET, true, "Crouch in midair to stop your fall.", 6, "brake"),
    BRAKE(FEET, false, "Slows you down when you fall.", 4, null),
    RECALL(FEET, true, "Returns you to your bound charging rack.", 600, "return"),
    QUIET_STEP(FEET, false, "Walk past sculk sensors without triggering them.", 2, null),
    VECTOR(CHEST, true, "Double-tap jump to fly.", 28, null),
    LIFE_SUPPORT(HEAD, false, "Seals your visor. Breathe indefinitely in The Void.", 0, null);

    public final EquipmentSlot slot;
    public final boolean infinity;
    final int energy;
    public static final int ENERGY_COLOR = 0x64e6e0;
    static final int FLIGHT_STANDBY = 2;
    private final String effect, action;

    Hex(EquipmentSlot slot, boolean infinity, String effect, int energy, String action) {
        this.slot = slot;
        this.infinity = infinity;
        this.effect = effect;
        this.energy = energy;
        this.action = action;
    }

    ItemLore tooltip() {
        if (this == LIFE_SUPPORT) return new ItemLore(List.of(line(effect), line("Passive · ").append(amount("0 E/t"))));
        var power = line("").append(itemIcon("hex_cell","Power")).append(" ")
                .append(amount(action == null ? perTick(energy) + " E/t" : energy + " E"));
        if (this == VECTOR) power.append(" flying · ").append(amount(perTick(FLIGHT_STANDBY)+" E/t")).append(" idle");
        else if (action != null) power.append(" per "+action);
        return new ItemLore(List.of(line(effect), power));
    }

    static Component amount(String text) {
        return Component.literal(text).withStyle(style -> style.withColor(ENERGY_COLOR).withItalic(false));
    }

    private static Component itemIcon(String item, String fallback) {
        return Component.object(new AtlasSprite(AtlasIds.ITEMS, Hexagens.id("item/"+item)), Component.literal(fallback))
                .withStyle(style -> style.withColor(0xffffff).withItalic(false));
    }

    static MutableComponent line(String text) {
        return Component.literal(text).withStyle(style -> style.withColor(0xc0c0c0).withItalic(false));
    }
    public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    public int bit() { return 1 << ordinal(); }
}

package net.kyaulabs.relics;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public final class FieldNotes {
    public static final String LIFT = "ore_lift";
    public static final Map<String, String> SITES = readIndex();

    private static Map<String, String> readIndex() {
        var sites = new LinkedHashMap<String, String>();
        try (var reader = new InputStreamReader(java.util.Objects.requireNonNull(
                FieldNotes.class.getResourceAsStream("/echoes_field_notes.json")), StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(e -> sites.put(e.getKey(), e.getValue().getAsString()));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read the Echoes field index", e);
        }
        return Collections.unmodifiableMap(sites);
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Pages.TYPE, Pages.CODEC);
        for (String site : SITES.keySet()) {
            if (LIFT.equals(site)) continue;
            var key = ResourceKey.create(Registries.BLOCK, Echoes.id(site + "_stone"));
            Registry.register(BuiltInRegistries.BLOCK, key, new WitnessStone(site,
                    BlockBehaviour.Properties.of().strength(3).sound(SoundType.TUFF).setId(key)));
        }
    }

    public static String site(BlockState state) {
        if (state.is(Echoes.ARCHIVE)) return LIFT;
        return state.getBlock() instanceof WitnessStone stone ? stone.site : null;
    }

    private static AdvancementHolder entry(ServerPlayer player, String site) {
        return player.level().getServer().getAdvancements().get(Echoes.id("field_notes/" + site));
    }

    public static boolean has(ServerPlayer player, String site, String criterion) {
        var entry = entry(player, site);
        if (entry == null) return false;
        var progress = player.getAdvancements().getOrStartProgress(entry).getCriterion(criterion);
        return progress != null && progress.isDone();
    }

    static void witnessed(ServerPlayer player, String site) {
        var entry = entry(player, site);
        if (entry != null && player.getAdvancements().award(entry, "seen")
                && SITES.keySet().stream().allMatch(s -> has(player, s, "seen"))) {
            Meridian.award(player, "complete_survey");
            player.sendSystemMessage(Component.translatable("echoes.bearing_found"));
        }
    }

    static void creditOldLift(ServerPlayer player) {
        var quest = player.level().getServer().getAdvancements().get(Identifier.parse("afterhours_epochs:evidence/read_hoist"));
        if (quest != null && player.getAdvancements().getOrStartProgress(quest).isDone() && !has(player, LIFT, "seen"))
            witnessed(player, LIFT);
    }

    static void rub(ServerPlayer player, String site, BlockPos pos, InteractionHand hand) {
        if (!has(player, site, "seen")) {
            player.sendOverlayMessage(Component.translatable("echoes.wait_rubbing"));
            return;
        }
        var copy = new ItemStack(Echoes.RUBBING);
        copy.set(DataComponents.ITEM_MODEL, Echoes.id("rubbings/" + site));
        copy.set(DataComponents.CUSTOM_NAME, Component.translatable("echoes.rubbing", title(site)));
        String lastLine = LIFT.equals(site) ? "echoes.memory.return" : "echoes.memory." + site + ".3";
        copy.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable(lastLine),
                Component.literal(pos.toShortString()))));
        var paper = player.getItemInHand(hand);
        paper.consume(1, player);
        if (paper.isEmpty()) player.setItemInHand(hand, copy);
        else player.getInventory().placeItemBackInInventory(copy, Prediction.SERVER_ONLY);
        var advancement = entry(player, site);
        if (player.getAdvancements().award(advancement, "copied") && SITES.keySet().stream().allMatch(s -> has(player, s, "copied")))
            player.sendSystemMessage(Component.translatable("echoes.finished"));
    }

    public static Component title(String site) { return Component.translatable("echoes.site." + site); }

    static void open(ServerPlayer player) {
        Meridian.claim(player);
        var seen = new ArrayList<String>();
        var copied = new ArrayList<String>();
        for (String site : SITES.keySet()) {
            if (has(player, site, "seen")) seen.add(site);
            if (has(player, site, "copied")) copied.add(site);
        }
        var bearing = Meridian.has(player, "complete_survey") ? Meridian.bearing(player) : BlockPos.ZERO;
        ServerPlayNetworking.send(player, new Pages(seen, copied, bearing.getX(), bearing.getZ(), Meridian.has(player, "meridian")));
    }

    public record Pages(List<String> seen, List<String> copied, int x, int z, boolean legendary) implements CustomPacketPayload {
        public static final Type<Pages> TYPE = new Type<>(Echoes.id("field_notes"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Pages> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(256)), Pages::seen,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(256)), Pages::copied,
                ByteBufCodecs.VAR_INT, Pages::x, ByteBufCodecs.VAR_INT, Pages::z, ByteBufCodecs.BOOL, Pages::legendary, Pages::new);
        @Override public Type<Pages> type() { return TYPE; }
    }
}

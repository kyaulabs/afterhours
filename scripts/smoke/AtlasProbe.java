import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.kyaulabs.relics.Echoes;
import net.kyaulabs.relics.FieldNotes;
import net.kyaulabs.relics.Meridian;
import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Walk every discovery through server lens use and the real client renderer in a disposable world. */
final class AtlasProbe {
    private final List<String> sites = new ArrayList<>(FieldNotes.SITES.keySet());
    private final ServerPlayer player;
    private final ServerLevel level;
    private final BlockPos surveyStart;
    private BlockPos anchor;
    private String site;
    private int index, age;
    private volatile int captured;
    private int overviews;
    private volatile int frames;
    private long viewStart;
    private volatile boolean armed, playing;
    private volatile boolean finished;
    private boolean bookChecked;
    private boolean replacingFolio;
    private static Identifier id(String key) { return Identifier.parse("afterhours_relics:" + key); }

    static void assets(Minecraft game) throws IOException {
        var missing = new ArrayList<String>();
        var names = new ArrayList<>(FieldNotes.SITES.keySet());
        names.add(Meridian.ID);
        for (String name : names) {
            var file = id("memories/" + name + ".json");
            try (var reader = game.getResourceManager().getResourceOrThrow(file).openAsReader()) {
                var track = JsonParser.parseReader(reader).getAsJsonObject();
                if (!track.has("subjects")) continue; // The original lift animates its physical circuit.
                for (var element : track.getAsJsonArray("subjects")) {
                    var beat = element.getAsJsonObject();
                    var sound = Identifier.parse(beat.get("sound").getAsString());
                    if (BuiltInRegistries.SOUND_EVENT.getOptional(sound).isEmpty()) missing.add(name + " sound " + sound);
                    String subject = beat.get("subject").getAsString();
                    if (subject.equals("villager")) continue;
                    if (beat.has("kind") && beat.get("kind").getAsString().equals("item")) {
                        var item=Identifier.parse(subject);
                        var texture=Identifier.fromNamespaceAndPath(item.getNamespace(),"textures/item/"+item.getPath()+".png");
                        if(BuiltInRegistries.ITEM.getOptional(item).isEmpty() || game.getResourceManager().getResource(texture).isEmpty())
                            missing.add(name+" item "+subject);
                        continue;
                    }
                    var block = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(subject)).orElseThrow();
                    var parts = new ArrayList<BlockStateModelPart>();
                    game.getModelManager().getBlockStateModelSet().get(block.defaultBlockState()).collectParts(RandomSource.create(0), parts);
                    if (parts.stream().noneMatch(part -> !part.getQuads(null).isEmpty() ||
                            java.util.Arrays.stream(Direction.values()).anyMatch(face -> !part.getQuads(face).isEmpty())))
                        missing.add(name + " invisible " + subject);
                }
            }
        }
        if (!missing.isEmpty()) throw new IllegalStateException("Memory resources: " + missing);
        var ordinary = List.copyOf(FieldNotes.SITES.keySet());
        for (var notes : List.of(new FieldNotes.Pages(List.of(), List.of(), 0, 0, false),
                new FieldNotes.Pages(ordinary, ordinary, -1024, -1024, false),
                new FieldNotes.Pages(ordinary, ordinary, -1024, -1024, true))) {
            var access = net.kyaulabs.relics.client.FieldBook.contents(notes);
            for (var page : access.pages()) {
                if (game.font.split(page, 114).size() * game.font.lineHeight > 128)
                    throw new IllegalStateException("Field note overflows the book: " + page.getString());
            }
        }
        System.out.println("AFTERHOURS_ATLAS_ASSETS_OK " + names.size());
    }

    AtlasProbe(ServerPlayer player) {
        this.player = player;
        this.level = player.level();
        sites.remove(FieldNotes.LIFT);
        if (!FieldNotes.has(player, FieldNotes.LIFT, "seen")) throw new IllegalStateException("Original lift was not recorded");
        if (Meridian.has(player, "complete_survey") || Meridian.has(player, "meridian")) throw new IllegalStateException("Legend open early");
        surveyStart = player.blockPosition();
        sites.sort(java.util.Comparator.comparing(FieldNotes.SITES::get));
        sites.add(Meridian.ID);
        player.setGameMode(GameType.SURVIVAL);
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
        Echoes.FOLIO.use(level, player, InteractionHand.MAIN_HAND);
        if (player.containerMenu instanceof ChestMenu) throw new IllegalStateException("Borrowed folio opened early");
        prepare();
    }

    private void prepare() {
        site = sites.get(index);
        if (site.equals(Meridian.ID)) {
            if (!Meridian.has(player, "complete_survey") || Meridian.has(player, "meridian") != replacingFolio)
                throw new IllegalStateException("Incorrect legendary threshold");
            var point = Meridian.bearing(player);
            level.getChunkAt(point);
            anchor = point.atY(level.getHeight(Heightmap.Types.WORLD_SURFACE, point.getX(), point.getZ()));
            level.setBlockAndUpdate(anchor.east(3).below(), Blocks.STONE.defaultBlockState());
            stand(anchor.east(3));
        } else {
            if (Meridian.has(player, "complete_survey")) throw new IllegalStateException("Survey unlocked at " + index);
            var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(id(site)).orElseThrow();
            anchor = findNatural(level, surveyStart, structure, site);
            System.out.println("Surveying " + site + " at " + anchor.toShortString());
            stand(anchor.above());
            var paper = new ItemStack(Items.PAPER);
            rub(paper);
            if (!player.getMainHandItem().is(Items.PAPER)) throw new IllegalStateException("Unseen rubbing granted");
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Echoes.LENS));
        if (site.equals(Meridian.ID) && !replacingFolio) {
            while (player.getInventory().getFreeSlot() >= 0)
                player.getInventory().setItem(player.getInventory().getFreeSlot(), new ItemStack(Items.COBBLESTONE, 64));
        }
        player.inventoryMenu.broadcastChanges();
        age = captured = frames = overviews = 0;
        armed = playing = false;
    }

    private void stand(BlockPos pos) {
        player.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(anchor));
    }

    static BlockPos findNatural(ServerLevel level, BlockPos from, net.minecraft.core.Holder<Structure> structure, String key) {
        var near = level.findNearestMapStructure(HolderSet.direct(structure), from, 80, false);
        if (near == null) throw new IllegalStateException("No natural " + key + " in the seeded search area");
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            var chunk = level.getChunk((near.getX() >> 4) + dx, (near.getZ() >> 4) + dz);
            var start = chunk.getStartForStructure(structure.value());
            if (start == null || !start.isValid()) continue;
            var box = start.getBoundingBox();
            for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                if (key.equals(FieldNotes.site(level.getBlockState(pos)))) return pos.immutable();
            }
        }
        throw new IllegalStateException("Located " + key + " but found no anchor at " + near);
    }

    private void rub(ItemStack paper) {
        player.setItemInHand(InteractionHand.MAIN_HAND, paper);
        UseBlockCallback.EVENT.invoker().interact(player, level, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(anchor), Direction.UP, anchor, false));
    }

    void client(Minecraft game) {
        if (!armed || game.player == null) return;
        if (!playing && !MemoryPlayback.isPlaying()) {
            if (frames++ > 220) throw new IllegalStateException("Lens failed at " + site);
            if (!game.player.isUsingItem() && game.player.getMainHandItem().is(Echoes.LENS)
                    && game.player.distanceToSqr(Vec3.atCenterOf(anchor)) < 80) {
                game.player.lookAt(Anchor.EYES, Vec3.atCenterOf(anchor));
                game.options.keyUse.setDown(true);
                game.gameMode.useItem(game.player, InteractionHand.MAIN_HAND);
            }
            return;
        }
        if (MemoryPlayback.isPlaying()) {
            if (!playing) {
                playing = true;
                frames = 0;
                viewStart = game.level.getGameTime();
                game.options.keyUse.setDown(false);
                game.gameMode.releaseUsingItem(game.player);
            }
            frames++;
            long elapsed=game.level.getGameTime()-viewStart;
            if (overviews<2 && elapsed>=(overviews==0 ? 114 : 150)) {
                String view=overviews++==0 ? "surface" : "workshop";
                Screenshot.grab(game.gameDirectory,"atlas-"+site+"-"+view+".png",game.gameRenderer.mainRenderTarget(),1,r->{});
            }
            if (game.level.getGameTime() - viewStart >= 160 + captured * (site.equals(Meridian.ID) ? 140 : 120) && captured < 3) {
                var frame = MemoryPlayback.shot(0);
                String file = "atlas-" + site + "-" + (++captured) + ".png";
                Screenshot.grab(game.gameDirectory, file, game.gameRenderer.mainRenderTarget(), 1, result -> {});
                if (frame == null || frame.eye().distanceTo(frame.target()) < 1.65)
                    throw new IllegalStateException("Camera crowded its subject at " + site + ", shot " + captured + ": " + frame);
            }
        }
    }

    void tick() {
        if (finished) return;
        if (++age == 45) armed = true;
        boolean legend = site.equals(Meridian.ID);
        if (age > 900) throw new IllegalStateException("Timed out at " + site + ", client frames " + frames);
        if (legend && replacingFolio && !player.getInventory().contains(new ItemStack(Echoes.FOLIO))) return;
        if (!(legend ? Meridian.has(player, "meridian") : FieldNotes.has(player, site, "seen"))) return;
        if (!playing || captured != 3) throw new IllegalStateException("Missing client shots at " + site + ": " + captured);
        armed = false;
        if (!legend) {
            rub(new ItemStack(Items.PAPER));
            var rubbing = player.getMainHandItem();
            if (!rubbing.is(Echoes.RUBBING) || !id("rubbings/" + site).equals(rubbing.get(DataComponents.ITEM_MODEL))
                    || !FieldNotes.has(player, site, "copied")) throw new IllegalStateException("Incorrect rubbing for " + site);
            player.inventoryMenu.broadcastChanges();
            System.out.println("AFTERHOURS_ATLAS_SITE " + site + " at " + anchor.toShortString());
            index++;
            prepare();
        } else {
            if (!replacingFolio) {
                if (Meridian.has(player, "folio_claimed") || player.getInventory().contains(stack -> stack.is(Echoes.FOLIO)))
                    throw new IllegalStateException("Full inventory spent the pending reward");
                int slot = (player.getInventory().getSelectedSlot() + 1) % 9;
                player.getInventory().setItem(slot, ItemStack.EMPTY);
                player.setShiftKeyDown(true);
                Echoes.LENS.use(level, player, InteractionHand.MAIN_HAND);
                player.setShiftKeyDown(false);
            }
            if (!Meridian.has(player, "folio_claimed") || !player.getInventory().contains(stack -> stack.is(Echoes.FOLIO)))
                throw new IllegalStateException("No legendary reward after making room");
            Echoes.FOLIO.use(level, player, InteractionHand.MAIN_HAND);
            if (!(player.containerMenu instanceof ChestMenu menu) || menu.getContainer() != player.getEnderChestInventory()
                    || menu.getRowCount() != 3) throw new IllegalStateException("Folio did not open the personal Ender Chest");
            if (!replacingFolio) {
                menu.getContainer().setItem(26, new ItemStack(Items.EMERALD, 3));
                player.closeContainer();
                int slot = player.getInventory().findSlotMatchingItem(new ItemStack(Echoes.FOLIO));
                player.getInventory().setItem(slot, new ItemStack(Echoes.BLANK));
                replacingFolio = true;
                prepare();
                return;
            }
            if (!menu.getContainer().getItem(26).is(Items.EMERALD) || menu.getContainer().getItem(26).getCount() != 3)
                throw new IllegalStateException("Replacement folio lost access to stored items");
            player.closeContainer();
            player.setShiftKeyDown(true);
            Echoes.LENS.use(level, player, InteractionHand.MAIN_HAND);
            player.setShiftKeyDown(false);
            finished = true;
        }
    }

    boolean checkBook(Minecraft game) {
        if (!finished || bookChecked || !(game.gui.screen() instanceof BookViewScreen book)) return false;
        try {
            var field = BookViewScreen.class.getDeclaredField("bookAccess");
            field.setAccessible(true);
            var access = (BookViewScreen.BookAccess)field.get(book);
            for (var page : access.pages()) {
                if (game.font.split(page, 114).size() * game.font.lineHeight > 128)
                    throw new IllegalStateException("Field note overflows the book: " + page.getString());
            }
            int last = access.getPageCount() - 1;
            if (!access.getPage(last).getString().contains("Meridian Room") || !book.setPage(last))
                throw new IllegalStateException("Cannot open the final bearing");
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        System.out.println("AFTERHOURS_ATLAS_OK " + (sites.size() + 1) + " memories; personal chest and field book verified");
        bookChecked = true;
        return true;
    }
}

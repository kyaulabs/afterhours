import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.kyaulabs.relics.Echoes;
import net.kyaulabs.relics.SequenceRelay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Exercise the broken structure, a player-placed repair and the plate on a separate machine. */
final class EchoProbe {
    static final String NS = "afterhours_relics:";
    private static final String[] LENS = {"","redcraft:brass_ingot","amethyst_shard","","spyglass","tinted_glass","redcraft:brass_ingot","",""};
    private final EpochProbe workshop;
    private final ServerLevel level;
    private final ServerPlayer player;
    private BlockPos relay, home;
    private Direction front;
    private int elapsed;
    private int after;
    volatile boolean finished;

    EchoProbe(EpochProbe workshop, ServerLevel level, ServerPlayer player) {
        this.workshop = workshop;
        this.level = level;
        this.player = player;
    }

    void locked() {
        workshop.grid(null, 3, LENS);
        workshop.grid(null, 3, "tinted_glass","energizedpower:iron_plate","redstone");
        var fixture = player.blockPosition().atY(level.getMaxY()-20).north(2);
        workshop.place("copper_bulb", fixture);
        use(fixture, Echoes.PLATE.getDefaultInstance());
        if (level.getBlockState(fixture).is(Echoes.RELAY)) throw new IllegalStateException("Early relay binding");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    void start() {
        workshop.grid(NS+"witness_lens", 3, LENS);
        workshop.grid(NS+"blank_plate", 3, "tinted_glass","energizedpower:iron_plate","redstone");
        workshop.expect("witness_lens", true);
        relay = findDispatchBox();
        front = level.getBlockState(relay).getValue(SequenceRelay.FACING);
        home = relay.north(12).above(5);
        if (stock(relay.relative(front),Items.RAW_IRON)!=32)
            throw new IllegalStateException("Natural lift has no starting cargo at " + relay);
        var stand = relay.relative(front.getOpposite()).relative(front.getClockWise(),3);
        player.teleportTo(stand.getX()+.5, stand.getY(), stand.getZ()+.5);
        use(relay, Echoes.BLANK.getDefaultInstance());
        if (!player.getMainHandItem().is(Echoes.BLANK)) throw new IllegalStateException("Unrepaired plate accepted");
        operate(relay);
        player.setItemInHand(InteractionHand.MAIN_HAND, Echoes.LENS.getDefaultInstance());
        player.inventoryMenu.broadcastChanges();
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(relay));
        elapsed = -50; // Let the site and held stack stream in before using the lens.
    }

    private BlockPos findDispatchBox() {
        var registry = net.minecraft.core.registries.Registries.STRUCTURE;
        var key = net.minecraft.resources.ResourceKey.create(registry,net.minecraft.resources.Identifier.parse(NS+"ore_lift"));
        var structure = level.registryAccess().lookupOrThrow(registry).getOrThrow(key);
        var located = level.findNearestMapStructure(net.minecraft.core.HolderSet.direct(structure),player.blockPosition(),12,false);
        if (located == null) throw new IllegalStateException("No ore lift in the seeded world's search area");
        for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++) {
            var chunk = level.getChunk((located.getX()>>4)+dx,(located.getZ()>>4)+dz);
            var start = chunk.getStartForStructure(structure.value());
            if (start == null || !start.isValid()) continue;
            for (var piece : start.getPieces()) {
                var box = piece.getBoundingBox();
                for (var p : BlockPos.betweenClosed(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ()))
                    if (level.getBlockState(p).is(Echoes.ARCHIVE)) return p.immutable();
            }
        }
        throw new IllegalStateException("Located the lift but found no dispatch box at " + located);
    }

    void tick() {
        if (relay == null || finished) return;
        elapsed++;
        if (elapsed == -14) {
            // The unloading apron has two clear rows. Stand both witnesses outside the roof beams.
            var spot = relay.relative(front, 2).relative(front.getClockWise(), 3);
            var game = net.minecraft.client.Minecraft.getInstance();
            game.execute(() -> CinemaProbe.placeGuest(game, spot, front));
        }
        if (elapsed == 0) {
            var game = net.minecraft.client.Minecraft.getInstance();
            game.execute(() -> CinemaProbe.focus(game, relay));
        }
        if (!CinemaProbe.completed) return;
        after++;
        if (after == 10) {
            workshop.expect("read_hoist", true);
            use(relay, new ItemStack(Items.PAPER));
            if (!net.kyaulabs.relics.FieldNotes.has(player, "ore_lift", "copied"))
                throw new IllegalStateException("The dispatch box did not issue its rubbing");
            player.inventoryMenu.broadcastChanges();
            if (stock(relay.relative(front,3).above(),Items.RAW_IRON)!=1 || level.getBlockState(relay).getValue(SequenceRelay.PROVEN))
                throw new IllegalStateException("Broken lift must deliver once and stop");
            // Place the missing piece using the same redstone item a player would use.
            workshop.placeItem("redstone", relay.relative(front.getOpposite()).relative(front.getClockWise()));
            operate(relay); // stop the old, waiting dispatch
            operate(relay); // send the next load
        }
        if (after == 85) {
            if (!level.getBlockState(relay).getValue(SequenceRelay.PROVEN) || stock(relay.relative(front,3).above(),Items.RAW_IRON)<3)
                throw new IllegalStateException("Repaired lift never completed a return cycle: " + level.getBlockState(relay)
                        + " delivered=" + stock(relay.relative(front,3).above(),Items.RAW_IRON));
            operate(relay);
            use(relay, Echoes.BLANK.getDefaultInstance());
            if (!player.getMainHandItem().is(Echoes.PLATE)) throw new IllegalStateException("Plate did not record");
            player.inventoryMenu.broadcastChanges();
            workshop.expect("record_dispatch", true);
            workshop.place("copper_bulb",home);
            use(home, player.getMainHandItem());
            workshop.expect("bind_dispatch", true);
            if (!player.getMainHandItem().is(Echoes.PLATE)) throw new IllegalStateException("Binding consumed the plate");
            workshop.place("dropper", home.east());
            level.setBlockAndUpdate(home.east(),level.getBlockState(home.east())
                    .setValue(net.minecraft.world.level.block.DropperBlock.FACING,Direction.EAST));
            workshop.place("barrel",home.east(2));
            ((Container)level.getBlockEntity(home.east())).setItem(0,new ItemStack(Items.CARROT,6));
            operate(home);
        }
        if (after == 110) {
            assertHome(1);
            workshop.place("redstone_block", home.west());
        }
        if (after == 130) {
            assertHome(1); // A held receipt cannot free-run.
            level.removeBlock(home.west(),false);
        }
        if (after == 165) {
            assertHome(2);
            var center = Vec3.atCenterOf(relay).relative(front,1).add(0,.8,0);
            // The last two rows of the template are clear at the open front, even in a forest.
            var view = center.relative(front.getClockWise(),3.8).relative(front,-2.5);
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            player.teleportTo(view.x,view.y,view.z);
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,center);
            finished=true;
            System.out.println("AFTERHOURS_ECHOES_OK");
        }
    }

    private void assertHome(int expected) {
        int n=stock(home.east(2),Items.CARROT);
        if (n!=expected) throw new IllegalStateException("Base dispatch delivered "+n+" carrots, expected "+expected);
    }

    private int stock(BlockPos pos, net.minecraft.world.item.Item item) {
        return level.getBlockEntity(pos) instanceof Container c ? c.countItem(item) : -1;
    }

    private void use(BlockPos pos, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        UseBlockCallback.EVENT.invoker().interact(player,level,InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos),Direction.EAST,pos,false));
    }

    private void operate(BlockPos pos) {
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        level.getBlockState(pos).useWithoutItem(level,player,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
    }
}

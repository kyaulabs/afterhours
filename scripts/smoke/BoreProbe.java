import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import com.mojang.blaze3d.platform.NativeImage;
import net.kyaulabs.hexagens.Hexagens;
import net.kyaulabs.hexagens.VoidIslands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Keep the survival player within sight and reach of the active auger. */
final class BoreProbe {
    private final BlockPos bed;
    private long placedAt;
    volatile boolean detailCaptured, scaleCaptured;
    private boolean besideDrill;
    private BlockPos landing;
    private final BlockPos furnace;
    private static final String FILM = System.getProperty("afterhours.boreFilmDir");
    static boolean filming() { return FILM != null; }
    private long firstFrame, lastFrame;

    BoreProbe(ServerPlayer p, BlockPos bed) {
        this.bed = bed;
        var level = p.level();
        // Seal the room before excavation so loose gravel or a neighboring aquifer
        // cannot refill the camera position as the natural chunks start ticking.
        for (int x=-6;x<=6;x++) for (int z=-6;z<=6;z++) {
            level.setBlockAndUpdate(bed.offset(x,0,z), Blocks.DEEPSLATE.defaultBlockState());
            level.setBlockAndUpdate(bed.offset(x,6,z), Blocks.DEEPSLATE.defaultBlockState());
            if(Math.abs(x)==6 || Math.abs(z)==6)
                for(int y=1;y<=5;y++) level.setBlockAndUpdate(bed.offset(x,y,z),Blocks.DEEPSLATE.defaultBlockState());
        }
        for(int y=5;y>=1;y--) for(int x=-5;x<=5;x++) for(int z=-5;z<=5;z++)
            level.setBlockAndUpdate(bed.offset(x,y,z),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(bed, Blocks.BEDROCK.defaultBlockState());
        for (int x : new int[]{-3,3}) for (int z : new int[]{-2,2})
            level.setBlockAndUpdate(bed.offset(x,0,z), Blocks.OCHRE_FROGLIGHT.defaultBlockState());
        furnace = bed.offset(-4,1,1);
        level.setBlockAndUpdate(furnace, Blocks.FURNACE.defaultBlockState());
        var cook = (AbstractFurnaceBlockEntity) level.getBlockEntity(furnace);
        cook.setItem(0, new ItemStack(Hexagens.VOIDSTONE));
        cook.setItem(1, new ItemStack(Items.COAL));
        if (filming())
            frame(p,bed.getX()+2.85,bed.getY()+1,bed.getZ()-2.75,Vec3.atCenterOf(bed.above()).add(0,.14,0));
        else
            frame(p,bed.getX()+1.49,bed.getY()+1,bed.getZ()-2.65,Vec3.atCenterOf(bed.above()).add(0,.27,0));
        clearCamera(p);
    }

    void placed(ServerPlayer p) {
        placedAt = p.level().getGameTime();
        System.out.println("AFTERHOURS_BORER_STARTED at "+placedAt);
    }

    boolean open(ServerPlayer p) {
        clearCamera(p);
        var w=p.level();
        long age=w.getGameTime()-placedAt;
        // An integrated server can catch up several seconds ahead of the
        // camera after world generation. Wait for each view before moving.
        if(age>=180 && detailCaptured && !scaleCaptured && !besideDrill && !filming()) {
            frame(p,bed.getX()+2.0,bed.getY()+1,bed.getZ()+.55,
                    Vec3.atCenterOf(bed).add(-.2,1.35,7));
            besideDrill=true;
        }
        if(age>=265 && scaleCaptured && besideDrill && !filming()) {
            frame(p,bed.getX()+1.49,bed.getY()+1,bed.getZ()-2.65,Vec3.atCenterOf(bed.above()).add(0,.27,0));
            besideDrill=false;
        }
        if (age < 80) {
            var state=w.getBlockState(bed.above());
            check(state.is(Hexagens.FOLDED_BORER) && w.getBlockState(bed).is(Blocks.BEDROCK)
                    && state.getValue(net.kyaulabs.hexagens.DeployingBorer.STAGE)==age/4,"Deployment timing at "+age);
            return false;
        }
        if (age==80) System.out.println("AFTERHOURS_BORER_CUT elapsed_ticks=80");
        if (age < 720) {
            check(w.getBlockState(bed).is(Blocks.BEDROCK) && w.getBlockState(bed.above()).is(Hexagens.DRILL),
                    "Bedrock changed or the drill vanished early at tick "+age);
            return false;
        }
        check(w.getBlockState(bed).is(Hexagens.PORTAL) && w.isEmptyBlock(bed.above()),"Bore failed to break through at tick "+age);
        System.out.println("AFTERHOURS_BORER_OPEN elapsed_ticks="+age);
        return true;
    }

    void clearCamera(ServerPlayer p) {
        var w=p.level();
        BlockPos eye=BlockPos.containing(p.getEyePosition());
        check(p.isAlive() && !p.isInWall() && w.getBlockState(eye).isAir() && w.noCollision(p,p.getBoundingBox()),
                "Unsafe bore camera "+p.position()+" feet="+w.getBlockState(p.blockPosition())+" head="+w.getBlockState(eye));
    }

    void checkLanding(ServerPlayer p) {
        landing=p.blockPosition().below();
        var w=p.level();
        check(w.getBlockState(landing).is(Hexagens.PORTAL),"Missing landing portal");
        for(int x=-4;x<=4;x++) for(int z=-4;z<=4;z++) {
            int r=x*x+z*z;
            if(r>17) continue;
            for(int d=0;d<1+(17-r)/6;d++) {
                if(x==0 && z==0 && d==0) continue;
                check(w.getBlockState(landing.offset(x,-d,z)).is(Hexagens.VOIDSTONE),"Unexpected landing material");
            }
        }
    }

    void showLanding(ServerPlayer p) {
        frame(p,landing.getX()+2.4,landing.getY()+1,landing.getZ()+2.4,
                Vec3.atCenterOf(landing).add(0,.48,0));
    }

    void showIsland(ServerPlayer p) {
        var w=p.level();
        var island=VoidIslands.nearest(w.getChunkSource().randomState(),landing.getX(),landing.getZ());
        BlockPos ore=null;
        int nearest=Integer.MAX_VALUE, stoneCount=0, oreCount=0;
        for(int dx=-island.rx()-5; dx<=island.rx()+5; dx++) for(int dz=-island.rz()-5; dz<=island.rz()+5; dz++) {
            int x=island.x()+dx, z=island.z()+dz;
            // The surveyed island lies outside the player's loaded chunk radius.
            var chunk=w.getChunk(x >> 4,z >> 4);
            int surface=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x & 15,z & 15);
            for(int y=island.y()-island.depth()-8;y<=surface;y++) {
                var at=new BlockPos(x,y,z);
                var state=w.getBlockState(at);
                if(state.isAir()) continue;
                if(state.is(Hexagens.VOIDSTONE)) {stoneCount++;continue;}
                check(state.is(Hexagens.ORE),"Unexpected natural Void block at "+at+": "+state);
                oreCount++;
                if(y==surface && dx*dx+dz*dz<nearest && w.getBlockState(at.east()).is(Hexagens.VOIDSTONE)) {
                    nearest=dx*dx+dz*dz; ore=at;
                }
            }
        }
        check(ore!=null && stoneCount>0,"Missing exposed ore and host stone on island");
        int z=ore.getZ()-2;
        int feet=w.getHeight(Heightmap.Types.WORLD_SURFACE,ore.getX()+1,z);
        frame(p,ore.getX()+1.75,feet,z+.4,Vec3.atCenterOf(ore).add(.24,.47,0));
        System.out.println("AFTERHOURS_VOID_ROCKS_OK voidstone="+stoneCount+" infinity_ore="+oreCount);
    }

    void returnToPortal(ServerPlayer p) {
        p.setPortalCooldown(0);
        p.teleportTo(landing.getX()+.5,landing.getY()+1,landing.getZ()-.6);
    }

    void showSamples(ServerPlayer p) {
        var w=p.level();
        var cook=(AbstractFurnaceBlockEntity)w.getBlockEntity(furnace);
        var result=cook.removeItem(2,1);
        check(result.is(Hexagens.REFINED_VOIDSTONE.asItem()) && cook.getItem(0).isEmpty(),"Furnace did not refine one Voidstone");
        var pos=bed.offset(0,1,2);
        var samples=new net.minecraft.world.level.block.Block[]{Hexagens.VOIDSTONE,Hexagens.REFINED_VOIDSTONE,Hexagens.ORE};
        for(int i=0;i<samples.length;i++) {
            var state=samples[i].defaultBlockState();
            w.setBlockAndUpdate(pos.offset(i-1,0,0),state);
            check(state.requiresCorrectToolForDrops() && !new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(state)
                    && new ItemStack(Items.DIAMOND_PICKAXE).isCorrectToolForDrops(state)
                    && new ItemStack(Items.NETHERITE_PICKAXE).isCorrectToolForDrops(state),"Wrong harvest tier: "+state);
        }
        check(Hexagens.REFINED_VOIDSTONE.defaultBlockState().getDestroySpeed(w,pos)==Blocks.OBSIDIAN.defaultBlockState().getDestroySpeed(w,pos)
                && Hexagens.REFINED_VOIDSTONE.getExplosionResistance()==Blocks.OBSIDIAN.getExplosionResistance(),"Obsidian strength mismatch");
        checkOreDrops(p,bed.offset(-2,1,1),pos.east().above());
        // From the south, east is on the player's right.
        frame(p,pos.getX()+.7,bed.getY()+1,pos.getZ()+3.9,Vec3.atCenterOf(pos));
        System.out.println("AFTERHOURS_REFINED_VOIDSTONE_OK furnace, harvest tiers and obsidian strength");
    }

    private static void checkOreDrops(ServerPlayer p, BlockPos at, BlockPos display) {
        var previous=p.getMainHandItem().copy();
        var silk=new ItemStack(Items.DIAMOND_PICKAXE);
        silk.enchant(p.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH),1);
        var crystal=Hexagens.PARTS.get("infinity_shard");
        for(var tool : java.util.List.of(new ItemStack(Items.IRON_PICKAXE),new ItemStack(Items.DIAMOND_PICKAXE),silk)) {
            p.level().setBlockAndUpdate(at,Hexagens.ORE.defaultBlockState());
            p.setItemInHand(InteractionHand.MAIN_HAND,tool);
            check(p.hasCorrectToolForDrops(Hexagens.ORE.defaultBlockState())==!tool.is(Items.IRON_PICKAXE)
                    && !p.preventsBlockDrops(),"Unexpected tool or game mode for the ore sample");
            check(p.gameMode.destroyBlock(at) && p.level().isEmptyBlock(at),"Failed to mine the ore sample");
            var drops=p.level().getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(.35));
            if (tool.is(Items.IRON_PICKAXE)) check(drops.isEmpty(),"Iron pick yielded Infinity Ore loot");
            else {
                var expected=tool==silk ? Hexagens.ORE.asItem() : crystal;
                if (drops.size()!=1 || !drops.getFirst().getItem().is(expected) || drops.getFirst().getItem().getCount()!=1)
                    throw new IllegalStateException("Unexpected Infinity Ore drops with "+tool+": "+drops+"; table yielded "
                            +net.minecraft.world.level.block.Block.getDrops(Hexagens.ORE.defaultBlockState(),p.level(),at,null,p,tool));
                var drop=drops.getFirst();
                if (expected==crystal) {
                    drop.setPos(display.getX()+.5,display.getY()+.04,display.getZ()+.5);
                    drop.setDeltaMovement(Vec3.ZERO);
                    drop.setPickUpDelay(600);
                } else drop.discard();
            }
        }
        p.setItemInHand(InteractionHand.MAIN_HAND,previous);
        System.out.println("AFTERHOURS_INFINITY_CRYSTAL_OK iron=empty diamond=crystal silk=ore");
    }

    void showCrystal(ServerPlayer p) {
        frame(p,bed.getX()+2,bed.getY()+1,bed.getZ()+4.15,new Vec3(bed.getX()+1.5,bed.getY()+2.26,bed.getZ()+2.5));
    }
    void showOreProfile(ServerPlayer p) {
        var ore=bed.offset(1,1,2);
        check(p.level().getBlockState(ore).is(Hexagens.ORE),"Ore profile sample missing");
        frame(p,ore.getX()+2.15,ore.getY()+.08,ore.getZ()+2.05,Vec3.atCenterOf(ore).add(.16,.08,.16));
    }
    static void checkOreMesh(Minecraft game) {
        var model=game.getModelManager().getBlockStateModelSet().get(Hexagens.ORE.defaultBlockState());
        var parts=new java.util.ArrayList<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart>();
        model.collectParts(net.minecraft.util.RandomSource.create(1),parts);
        for (var side:net.minecraft.core.Direction.values()) {
            int glass=0,stone=0;
            float deepest=0;
            for (var part:parts) for (var quad:part.getQuads(side)) {
                var material=quad.materialInfo();
                var sprite=material.sprite().contents();
                check(sprite.width()==32 && sprite.height()==32,"Ore material did not bake at 32×32");
                if (material.lightEmission()>0) {
                    check(material.layer()==net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT,"Opaque crystal seam");
                    glass++;
                } else {
                    check(material.layer()==net.minecraft.client.renderer.chunk.ChunkSectionLayer.SOLID,"Translucent host rock");
                    stone++;
                }
                for(int i=0;i<4;i++){
                    var v=quad.position(i);
                    float depth=switch(side){case WEST->v.x();case EAST->1-v.x();case DOWN->v.y();
                        case UP->1-v.y();case NORTH->v.z();case SOUTH->1-v.z();};
                    deepest=Math.max(depth,deepest);
                }
            }
            check(glass>0 && stone>0 && deepest>=3f/32,"Flat or incomplete ore face "+side);
        }
        System.out.println("AFTERHOURS_ORE_MESH_OK six 32x32 faces, opaque host, emissive translucent facets and 3-texel recesses");
    }

    static void frame(ServerPlayer p,double x,double y,double z,Vec3 target) {
        double dx=target.x-x, dz=target.z-z;
        float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
        float pitch=(float)Math.toDegrees(Math.atan2(y+p.getEyeHeight()-target.y,Math.hypot(dx,dz)));
        p.teleportTo(p.level(),x,y,z,Set.of(),yaw,pitch,true);
    }

    // Opt-in capture for a player who wants to watch the complete cut again.
    void record(Minecraft game) {
        if(FILM==null)return;
        game.gui.toastManager().clear();
        game.gui.hud.clearTitles();
        game.gui.hud.getChat().clearMessages(false);
        game.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.empty(),false);
        long now=System.nanoTime();
        if(now-lastFrame<38_000_000L)return;
        if(firstFrame==0) {
            firstFrame=now;
            // The optional per-process OpenAL wave output has already started at the menu.
            // Anchor its sample cursor to the first gameplay frame without capturing desktop audio.
            String wave=System.getProperty("afterhours.boreAudio");
            if(wave!=null && Files.isRegularFile(Path.of(wave))) {
                try {
                    Files.createDirectories(Path.of(FILM));
                    Files.writeString(Path.of(FILM,"audio-start-bytes.txt"),Long.toString(Files.size(Path.of(wave))));
                } catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
            }
        }
        lastFrame=now;
        Path file=Path.of(FILM).resolve(String.format(java.util.Locale.ROOT,"%010d.png",(now-firstFrame)/1_000_000L));
        Screenshot.takeScreenshot(game.gameRenderer.mainRenderTarget(), image->net.minecraft.util.Util.ioPool().execute(()->{
            try(image) {
                Files.createDirectories(file.getParent());
                if (image.getWidth()==960) image.writeToFile(file);
                else try(var small=new NativeImage(960,960*image.getHeight()/image.getWidth(),false)) {
                    image.resizeSubRectTo(0,0,image.getWidth(),image.getHeight(),small);
                    small.writeToFile(file);
                }
            } catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
        }));
    }
    private static void check(boolean ok,String reason){if(!ok)throw new IllegalStateException(reason);}
}

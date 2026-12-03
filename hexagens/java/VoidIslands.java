package net.kyaulabs.hexagens;

import com.mojang.serialization.MapCodec;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;

/** One irregular island per seeded 128-chunk cell. Empty chunks take a single bounds check. */
public final class VoidIslands extends FlatLevelSource {
    public static final MapCodec<VoidIslands> CODEC = FlatLevelGeneratorSettings.CODEC.fieldOf("settings")
            .xmap(VoidIslands::new, VoidIslands::settings);
    static final int CELL = 2048;
    public VoidIslands(FlatLevelGeneratorSettings settings) { super(settings); }
    @Override public ChunkGeneratorStructureState createState(HolderLookup<net.minecraft.world.level.levelgen.structure.StructureSet> sets,
            RandomState random, long seed) {
        return ChunkGeneratorStructureState.createForFlat(random, seed, getOrigin(random), getBiomeSource(), java.util.stream.Stream.empty());
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    public record Island(int x,int y,int z,int rx,int rz,int depth,long seam) {
        int[] bounds(int bx,int bz) {
            double dx=(bx-x)/(double)rx, dz=(bz-z)/(double)rz;
            double edge=1-dx*dx-dz*dz + .085*Math.sin(dx*8+dz*4)+.07*Math.cos(dz*10-dx*3);
            if(edge<=0) return null;
            int top=y+(int)Math.floor(2*Math.sin(dx*4+dz*3)+2*edge);
            return new int[]{top-(int)Math.ceil(Math.sqrt(edge)*depth),top};
        }
        BlockState stone(int bx,int by,int bz) {
            long n = net.minecraft.util.Mth.getSeed(bx,by,bz)^seam;
            int vein = Math.floorMod(bx-x+2*(by-y)+(bz-z)/3,21);
            if(vein < 2 && Math.floorMod(n,5)!=0) return Hexagens.ORE.defaultBlockState();
            return Hexagens.VOIDSTONE.defaultBlockState();
        }
    }
    public static Island island(RandomState state,int cx,int cz) {
        var r=state.getOrCreateRandomFactory(Hexagens.id("islands")).at(cx,0,cz);
        return new Island(cx*CELL+384+r.nextInt(CELL-768),60+r.nextInt(68),cz*CELL+384+r.nextInt(CELL-768),
                12+r.nextInt(14),10+r.nextInt(15),7+r.nextInt(12),r.nextLong());
    }
    public static Island nearest(RandomState state,int x,int z) {
        int cx=Math.floorDiv(x,CELL), cz=Math.floorDiv(z,CELL);
        Island best=null; double distance=Double.MAX_VALUE;
        for(int i=-1;i<=1;i++) for(int k=-1;k<=1;k++){
            var candidate=island(state,cx+i,cz+k);
            double d=Math.hypot(candidate.x-x,candidate.z-z);
            if(d<distance){best=candidate;distance=d;}
        }
        return best;
    }
    private Island local(RandomState state,int x,int z){return island(state,Math.floorDiv(x,CELL),Math.floorDiv(z,CELL));}
    @Override public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random,
            StructureManager structures, BiomeManager biomes, WorldGenRegion region, Set<Holder<Biome>> possible) {
        int ox=chunk.getPos().getMinBlockX(),oz=chunk.getPos().getMinBlockZ(); var island=local(random,ox,oz);
        if(Math.abs(ox+8-island.x)>island.rx+12 || Math.abs(oz+8-island.z)>island.rz+12) return CompletableFuture.completedFuture(chunk);
        var surface=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var floor=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        var pos=new BlockPos.MutableBlockPos();
        for(int x=ox;x<ox+16;x++) for(int z=oz;z<oz+16;z++){
            var bounds=island.bounds(x,z); if(bounds==null) continue;
            for(int y=bounds[0];y<=bounds[1];y++){
                var stone=island.stone(x,y,z);
                chunk.setBlockState(pos.set(x,y,z),stone);
                surface.update(x&15,y,z&15,stone); floor.update(x&15,y,z&15,stone);
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor world,RandomState random) {
        var bounds=local(random,x,z).bounds(x,z); return bounds==null?world.getMinY():bounds[1]+1;
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor world,RandomState random) {
        var island=local(random,x,z);var bounds=island.bounds(x,z);
        var blocks=new BlockState[bounds==null?0:bounds[1]-world.getMinY()+1];Arrays.fill(blocks,Blocks.AIR.defaultBlockState());
        if(bounds!=null)for(int y=bounds[0];y<=bounds[1];y++)blocks[y-world.getMinY()]=island.stone(x,y,z);
        return new NoiseColumn(world.getMinY(),blocks);
    }
}

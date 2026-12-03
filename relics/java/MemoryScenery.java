package net.kyaulabs.relics.client;

import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyaulabs.relics.MemoryCue;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class MemoryScenery {
    record Cell(BlockPos pos, BlockState state, int sides) {}
    static BlockState state(String name) throws IOException {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK,name,false).blockState();
        } catch (CommandSyntaxException e) {
            throw new IOException("Unknown remembered block state " + name,e);
        }
    }

    static List<Cell> load(JsonObject data) throws IOException {
        var cells=new ArrayList<Cell>();
        if(!data.has("scenery")) return cells;
        for(var entry:data.getAsJsonObject("scenery").entrySet()) {
            var state=state(entry.getKey());
            for(var point:entry.getValue().getAsJsonArray()) {
                var xyz=point.getAsJsonArray();
                cells.add(new Cell(new BlockPos(xyz.get(0).getAsInt(),xyz.get(1).getAsInt(),xyz.get(2).getAsInt()),state,0));
            }
        }
        return cells;
    }

    // Sample this site when the lens opens. A standing wall or a player's repair keeps its real material.
    static List<Cell> missing(Minecraft game, MemoryCue cue, List<Cell> plan) {
        Map<BlockPos,BlockState> visible=new LinkedHashMap<>();
        for(var cell:plan) {
            var pos=BlockPos.containing(cue.world(Vec3.atLowerCornerOf(cell.pos)));
            var present=game.level.getBlockState(pos);
            if(present.isAir() || present.canBeReplaced()) visible.put(cell.pos,cell.state);
        }
        var result=new ArrayList<Cell>();
        visible.forEach((pos,state) -> {
            int mask=0;
            for(var side:Direction.values()) {
                var neighbor=visible.get(pos.relative(side));
                if(neighbor==null || Block.shouldRenderFace(state,neighbor,side)) mask|=1<<side.ordinal();
            }
            result.add(new Cell(pos,state,mask));
        });
        return List.copyOf(result);
    }
    private MemoryScenery() {}
}

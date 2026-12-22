package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.mine.MineShaftTemplate.Mode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import static com.example.yuanxian.worldplan.mine.StarterMinePlacement.write;

/** 把竖井写进当前生成区块。每格只看自己原来是什么，不读相邻区块，因此与生成顺序无关。 */
final class MineShaftPlacement {
    /** 井口在世界中的位置和朝向。 */
    record Frame(BlockPos origin, Rotation rotation) {
        BlockPos at(BlockPos local) { return origin.offset(local.rotate(rotation)); }

        BlockPos local(int x, int y, int z) {
            var back = switch (rotation) {
                case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
                case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
                default -> rotation;
            };
            return new BlockPos(x - origin.getX(), y - origin.getY(), z - origin.getZ()).rotate(back);
        }
    }

    private MineShaftPlacement() {}

    static void place(MineShaft shaft, Frame frame, ChunkAccess chunk) {
        StarterMineCaveCarver.requireGenerating(chunk);
        var template = shaft.template;
        var states = template.palette.stream().map(s -> parse(s).rotate(frame.rotation())).toArray(BlockState[]::new);
        int masonry = template.part("masonry"), plank = template.part("sill");
        // 木桶等方块实体由 ProtoChunk 首次加载时按实际方块初始化。
        var dummy = new CompoundTag();
        dummy.putString("id", "DUMMY");
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        int low = chunk.getMinBuildHeight() + 5;
        for (var entry : shaft.cells().long2IntEntrySet()) {
            var pos = frame.at(BlockPos.of(entry.getLongKey()));
            if (pos.getX() < x0 || pos.getX() > x0 + 15 || pos.getZ() < z0 || pos.getZ() > z0 + 15 || pos.getY() < low) continue;
            Mode mode = MineShaft.mode(entry.getIntValue());
            int index = MineShaft.state(entry.getIntValue());
            if (mode.ordinal() >= Mode.SKIN.ordinal()) {
                var rock = chunk.getBlockState(pos);
                if (!rock.isCollisionShapeFullBlock(chunk, pos)) {
                    if (mode == Mode.SKIN && rock.getFluidState().isEmpty()) continue;
                    index = mode == Mode.FLOOR && rock.getFluidState().isEmpty() ? plank : masonry;
                } else if (index < 0 || ore(rock)) continue;
            }
            if (pos.getY() < template.deepBelow) index = template.deep.getOrDefault(index, index);
            var state = states[index];
            write(chunk, pos, state, state.hasBlockEntity() ? dummy : null);
            // 护栏要等四周落定才知道朝哪边相连。
            if (state.getBlock() instanceof FenceBlock) chunk.markPosForPostprocessing(pos);
        }
    }

    static void sign(MineShaft shaft, Frame frame, ChunkAccess chunk) {
        var sign = shaft.template.sign;
        var pos = frame.at(sign.pos());
        if (pos.getX() >> 4 != chunk.getPos().x || pos.getZ() >> 4 != chunk.getPos().z) return;
        try {
            write(chunk, pos, parse(shaft.template.palette.get(sign.state())).rotate(frame.rotation()), TagParser.parseTag(sign.nbt()));
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException("井口告示不能解码", e);
        }
    }

    private static boolean ore(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore");
    }

    static BlockState parse(String state) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), state, false).blockState();
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException("矿井材料不存在或状态非法：" + state, e);
        }
    }
}

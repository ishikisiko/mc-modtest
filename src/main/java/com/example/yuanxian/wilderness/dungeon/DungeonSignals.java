package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Site;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Room;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;

import java.util.UUID;

final class DungeonSignals {
    private DungeonSignals() {}

    static boolean relic(Room room, BlockPos local) {
        if (room.relic().isEmpty()) return false;
        var area = room.relic();
        return local.getX() >= area.get(0) && local.getX() <= area.get(3)
                && local.getY() >= area.get(1) && local.getY() <= area.get(4)
                && local.getZ() >= area.get(2) && local.getZ() <= area.get(5);
    }

    private static Room source(Site site, String key) {
        // Both inscriptions and the two altar lamps use the same seed-selected pair.
        String id = switch (key) {
            case "west_lamp" -> site.objectives().getFirst();
            case "east_lamp" -> site.objectives().getLast();
            default -> key;
        };
        return site.form().room(id);
    }

    static void place(Site site, ChunkAccess chunk) {
        site.form().signals().forEach((key,points) -> {
            int rune = source(site,key).rune();
            var state = ModBlocks.DUNGEON_SEAL.get().defaultBlockState().setValue(DungeonSealBlock.RUNE,rune)
                    .rotate(site.rotation());
            for (var point : points) {
                var pos = site.block(point);
                if (chunk.getPos().toLong() == net.minecraft.world.level.ChunkPos.asLong(pos))
                    chunk.setBlockState(pos,state,false);
            }
        });
    }

    static void refresh(ServerLevel level, Site site, DungeonProgress state) {
        for (Room room : site.form().rooms()) {
            if (state.cleared.contains(room.id())) extinguish(level,site.block(room.marker()));
        }
        site.form().standards().forEach((key,changes) -> {
            if (!state.cleared.contains(key)) return;
            var volume = DungeonRuntime.layout(level).rules().volume(site.form());
            var palette = volume.states(level.registryAccess(),site.rotation());
            for (var cell : changes) {
                var pos = site.block(cell.pos());
                if (level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4) == null) continue;
                // A broken mast or a replacement placed by a player is not part of the lowering operation.
                if (level.getBlockState(pos) == palette[cell.raised()])
                    level.setBlock(pos,palette[cell.lowered()],Block.UPDATE_CLIENTS);
            }
        });
        site.form().signals().forEach((key,points) -> {
            var room = source(site,key);
            if (state.cleared.contains(room.id()) || room.reserve() != null && state.cleared.contains(room.reserve()))
                for (var local : points) extinguish(level,site.block(local));
        });
    }

    private static void extinguish(ServerLevel level, BlockPos pos) {
        if (level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4) == null) return;
        var block = level.getBlockState(pos);
        if (block.is(ModBlocks.DUNGEON_SEAL.get()) && block.getValue(DungeonSealBlock.LIT))
            level.setBlock(pos,block.setValue(DungeonSealBlock.LIT,false),Block.UPDATE_CLIENTS);
    }

    static String clues(Site site, DungeonProgress progress, UUID player) {
        var west = site.form().room(site.objectives().getFirst());
        var east = site.form().room(site.objectives().getLast());
        String w = progress.earned(player,west.id()) ? "已熄" : west.clue()+"（"+west.name()+"）";
        String e = progress.earned(player,east.id()) ? "已熄" : east.clue()+"（"+east.name()+"）";
        return "西灯："+w+"，东灯："+e+"。";
    }

    static void guide(Site site, BlockPos pos, DungeonProgress progress, ServerPlayer player) {
        if (site.form().lampGuard() != null && (site.form().room("offering").contains(pos,0)
                || site.form().room("well").contains(pos,0) || site.form().room("boss").contains(pos,0))) {
            if (!progress.canSummon(site,player.getUUID())) DungeonRuntime.hint(player,clues(site,progress,player.getUUID()));
        } else if (pos.distSqr(site.form().entry()) <= 64) {
            DungeonRuntime.hint(player,site.form().title()+" · 使用 /yuanxian dungeon 查看进度或邀请同行。");
        }
    }

    static void victory(ServerLevel level, Site site, Room room, DungeonProgress progress, DungeonProgress.Fight fight) {
        refresh(level,site,progress);
        String result;
        if (site.hasLamp(room.id())) result = room.name()+"的守灯已熄。";
        else if (room.reserve() != null) result = "已占领"+room.name()+"，"+site.form().room(room.reserve()).name()+"不再增援。";
        else if (site.objectives().contains(room.id())) result = room.name()+"的阵印已破，塔主少了一招。";
        else result = room.name()+"的守卫已被击败。";
        for (UUID id : fight.participants) {
            var p = level.getServer().getPlayerList().getPlayer(id);
            if (p != null) p.sendSystemMessage(Component.literal(result));
        }
    }
}

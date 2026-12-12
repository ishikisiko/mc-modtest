package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.YuanxianMod;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 暖炉与祭龛各允许每人寄存一份。完成时间和成品随玩家保存，不依赖城镇持续加载。 */
record LandmarkProgress(long nextDew, Optional<Job> stove, Optional<Job> shrine) {
    private static final LandmarkProgress EMPTY = new LandmarkProgress(0,Optional.empty(),Optional.empty());
    private static final Codec<LandmarkProgress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("next_dew").forGetter(LandmarkProgress::nextDew),
            Job.CODEC.optionalFieldOf("stove").forGetter(LandmarkProgress::stove),
            Job.CODEC.optionalFieldOf("shrine").forGetter(LandmarkProgress::shrine)
    ).apply(i,LandmarkProgress::new));

    record Job(long readyAt, ItemStack result) {
        private static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("ready_at").forGetter(Job::readyAt),
                ItemStack.CODEC.fieldOf("result").forGetter(Job::result)
        ).apply(i,Job::new));

        Job {
            if (readyAt < 0 || result.getCount() != 1) throw new IllegalArgumentException("寄存的地标产物无效");
            result = result.copy();
        }

        @Override public ItemStack result() { return result.copy(); }

        int remaining(long now) { return Math.clamp(readyAt-now,0,Short.MAX_VALUE); }
    }

    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, YuanxianMod.MOD_ID);
    private static final DeferredHolder<AttachmentType<?>,AttachmentType<LandmarkProgress>> TYPE =
            TYPES.register("capital_landmark", () -> AttachmentType.builder(() -> EMPTY).serialize(CODEC).copyOnDeath().build());

    static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    static LandmarkProgress get(ServerPlayer player) {
        return player.getData(TYPE.get());
    }

    static long now(ServerPlayer player) {
        return player.serverLevel().getServer().overworld().getGameTime();
    }

    void collected(ServerPlayer player) {
        player.setData(TYPE.get(),new LandmarkProgress(now(player)+LandmarkRules.INSTANCE.dewInterval,stove,shrine));
    }

    Optional<Job> job(LandmarkKind kind) {
        return switch (kind) {
            case BEIYUAN -> stove;
            case NANJIANG -> shrine;
            default -> Optional.empty();
        };
    }

    void update(ServerPlayer player, LandmarkKind kind, Optional<Job> value) {
        player.setData(TYPE.get(),switch (kind) {
            case BEIYUAN -> new LandmarkProgress(nextDew,value,shrine);
            case NANJIANG -> new LandmarkProgress(nextDew,stove,value);
            default -> throw new IllegalArgumentException("该地标不寄存物品");
        });
    }
}

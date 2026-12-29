package com.example.yuanxian.cultivation.time;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CultivationCalendarSavedData extends SavedData {
    private static final Logger LOGGER = LoggerFactory.getLogger(CultivationCalendarSavedData.class);
    private static final String DATA_NAME = "yuanxian_cultivation_calendar";
    private static final String ELAPSED_TICKS_TAG = "elapsed_calendar_ticks";

    private long elapsedCalendarTicks;

    public CultivationCalendarSavedData() {
    }

    private CultivationCalendarSavedData(CompoundTag tag) {
        long stored = tag.getLong(ELAPSED_TICKS_TAG);
        if (stored < 0) {
            LOGGER.error("Cultivation calendar contained negative elapsed ticks {}; clamping to zero", stored);
            stored = 0;
            setDirty();
        }
        elapsedCalendarTicks = stored;
    }

    public long elapsedCalendarTicks() {
        return elapsedCalendarTicks;
    }

    public void incrementSaturated() {
        elapsedCalendarTicks = CultivationTimeMath.saturatingAdd(elapsedCalendarTicks, 1);
    }

    public void skipNight(long ticks) {
        if (ticks <= 0) return;
        elapsedCalendarTicks = CultivationTimeMath.saturatingAdd(elapsedCalendarTicks, ticks);
        setDirty();
    }

    public void checkpoint() {
        setDirty();
    }

    public static CultivationCalendarSavedData get(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                new Factory<>(CultivationCalendarSavedData::new, CultivationCalendarSavedData::load),
                DATA_NAME);
    }

    /** 从开档算起的第几个修仙月，宗门月结和野外首领刷新共用。 */
    public static long month(ServerLevel level) {
        var scale = CultivationServerConfig.scale();
        return get(level.getServer().overworld()).elapsedCalendarTicks() / scale.ticksPerDay() / scale.daysPerMonth();
    }

    private static CultivationCalendarSavedData load(
            CompoundTag tag, HolderLookup.Provider registries) {
        return new CultivationCalendarSavedData(tag);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong(ELAPSED_TICKS_TAG, elapsedCalendarTicks);
        return tag;
    }
}

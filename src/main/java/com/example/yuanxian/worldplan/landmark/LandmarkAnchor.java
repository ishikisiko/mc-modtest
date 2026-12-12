package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.alchemy.array.AlchemyArrayRules;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** 每座地标一个核心。只检查已经加载的分块，未知区块不算缺件，也不允许结算。 */
public final class LandmarkAnchor extends BlockEntity {
    public enum Form { ROUGH, ASSEMBLING, FORMED }

    // 客户端编网线程只能看到当前区段及相邻一格，不能由它查找几十格外的方块实体。
    private static final Map<BlockPos, LandmarkAnchor> VISIBLE = new ConcurrentHashMap<>();
    private record Check(WeakReference<LevelChunk> chunk, boolean intact) {}

    private final Map<Long, Check> checked = new HashMap<>();
    private long nextSurvey;
    private long lastFresh = Long.MIN_VALUE;
    private int cursor;
    private boolean surveyed;
    private boolean verified;
    private boolean dirty = true;
    private volatile boolean formed;
    private volatile long assemblyStart = -1;
    private long transferTick = -1;

    LandmarkAnchor(BlockPos pos, BlockState state) {
        super(CapitalLandmarkContent.ENTITY.get(), pos, state);
    }

    public int landmark() {
        return getBlockState().getValue(CapitalLandmarkContent.Display.KIND);
    }

    public LandmarkPattern pattern() {
        return LandmarkPattern.get(landmark());
    }

    public long transferTick() {
        return transferTick;
    }

    void startTransfer() {
        if (level != null) transferTick = level.getGameTime();
    }

    public long assemblyStart() {
        return assemblyStart;
    }

    public Form form() {
        if (!formed) return Form.ROUGH;
        return assemblyStart >= 0 ? Form.ASSEMBLING : Form.FORMED;
    }

    public static Form clientForm(LandmarkPattern.Cell cell, BlockPos pos) {
        LandmarkAnchor anchor = VISIBLE.get(cell.anchor(pos));
        return anchor != null && cell.kind().ordinal() == anchor.landmark() ? anchor.form() : Form.ROUGH;
    }

    static @Nullable LandmarkAnchor find(Level level, BlockPos root, LandmarkKind kind) {
        if (!level.hasChunkAt(root)) return null;
        if (level.getBlockEntity(root) instanceof LandmarkAnchor anchor && !anchor.isRemoved()
                && anchor.landmark() == kind.ordinal()) return anchor;
        return null;
    }

    static void changed(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel)) return;
        var cell = LandmarkPattern.cell(state, pos);
        if (cell == null) return;
        var anchor = find(level, cell.anchor(pos), cell.kind());
        if (anchor == null) return;
        anchor.checked.remove(ChunkPos.asLong(pos));
        anchor.dirty = true;
        anchor.verified = false;
    }

    void tick() {
        if (level == null) return;
        if (assemblyStart >= 0 && level.getGameTime() - assemblyStart >= AlchemyArrayRules.get().assemblyTicks()) {
            assemblyStart = -1;
            rebuild();
        }
        if (!level.isClientSide() && (dirty || level.getGameTime() >= nextSurvey)) inspect(false);
    }

    /** 打开界面及实际结算时复读现场，界面保活只查变化和区块身份。 */
    boolean ready(boolean committing) {
        if (level == null || level.isClientSide() || isRemoved()) return false;
        if (dirty || level.getGameTime() >= nextSurvey || committing && lastFresh != level.getGameTime())
            inspect(committing);
        return verified && formed;
    }

    private void inspect(boolean fresh) {
        if (!(level instanceof ServerLevel server)) return;
        var pattern = pattern();
        boolean complete = true;
        boolean broken = !pattern.aligned(worldPosition);
        // 变更回调立即作废所在组，轮查兜底处理直接改写区块的操作。
        int audit = cursor;
        cursor = (cursor + 1) % pattern.groups().size();
        int groupIndex = 0;
        for (var group : pattern.groups()) {
            int x = (worldPosition.getX() >> 4) + group.dx();
            int z = (worldPosition.getZ() >> 4) + group.dz();
            long key = ChunkPos.asLong(x,z);
            var chunk = server.getChunkSource().getChunkNow(x,z);
            boolean revisit = audit == groupIndex++;
            if (chunk == null) {
                checked.remove(key);
                complete = false;
                continue;
            }
            Check check = checked.get(key);
            if (fresh || revisit || check == null || check.chunk().get() != chunk) {
                check = new Check(new WeakReference<>(chunk), group.matches(chunk,worldPosition));
                checked.put(key,check);
            }
            broken |= !check.intact();
        }
        dirty = false;
        if (fresh) lastFresh = level.getGameTime();
        nextSurvey = level.getGameTime() + 20;
        verified = complete && !broken;
        if (!complete && !broken) return;
        boolean next = !broken;
        if (surveyed && formed == next) return;
        assemblyStart = surveyed && !formed && next ? level.getGameTime() : -1;
        formed = next;
        surveyed = true;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (surveyed) tag.putBoolean("Formed", formed);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        surveyed = tag.contains("Formed");
        formed = tag.getBoolean("Formed");
        dirty = true;
        verified = false;
        checked.clear();
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putBoolean("Formed", formed);
        if (level != null && assemblyStart >= 0 && level.getGameTime()-assemblyStart < AlchemyArrayRules.get().assemblyTicks())
            tag.putLong("Assembly", assemblyStart);
        return tag;
    }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        Form old = form();
        formed = tag.getBoolean("Formed");
        assemblyStart = tag.contains("Assembly") ? tag.getLong("Assembly") : -1;
        if (old != form()) rebuild();
    }

    @Override public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet,
                                       HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void rebuild() {
        if (level == null || !level.isClientSide()) return;
        int y0 = worldPosition.getY() >> 4;
        int y1 = (worldPosition.getY() + pattern().height() - 1) >> 4;
        for (var part : pattern().groups()) {
            int x = ((worldPosition.getX() >> 4) + part.dx()) * 16 + 8;
            int z = ((worldPosition.getZ() >> 4) + part.dz()) * 16 + 8;
            for (int y = y0; y <= y1; y++) {
                BlockPos at = new BlockPos(x, y * 16 + 8, z);
                if (!level.hasChunkAt(at)) continue;
                var state = level.getBlockState(at);
                level.sendBlockUpdated(at, state, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override public void onLoad() {
        super.onLoad();
        dirty = true;
        if (level != null && level.isClientSide()) {
            VISIBLE.put(worldPosition, this);
            rebuild();
        }
    }

    private void detach() {
        checked.clear();
        if (level != null && level.isClientSide() && VISIBLE.remove(worldPosition, this)) rebuild();
    }

    @Override public void setRemoved() {
        detach();
        super.setRemoved();
    }

    @Override public void onChunkUnloaded() {
        detach();
        super.onChunkUnloaded();
    }
}

package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.worldplan.landmark.MasteryTransfer.Problem;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

public final class DonghuangTransferMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);
    public static final Supplier<MenuType<DonghuangTransferMenu>> TYPE = MENUS.register("donghuang_transfer",
            () -> IMenuTypeExtension.create(DonghuangTransferMenu::new));
    private static final int PROBLEM = 0, SEQUENCE = 1;

    private final Player viewer;
    private final BlockPos stone;
    private final BlockPos root;
    private final long session;
    private final @Nullable LandmarkAnchor anchor;
    private final SimpleContainerData feedback = new SimpleContainerData(2);
    private boolean committed;

    static void register(IEventBus bus) {
        MENUS.register(bus);
    }

    private DonghuangTransferMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, buffer.readBlockPos(), buffer.readBlockPos(), buffer.readLong(), null);
    }

    private DonghuangTransferMenu(int id, Inventory inventory, BlockPos stone, BlockPos root, long session,
                                  @Nullable LandmarkAnchor anchor) {
        super(TYPE.get(), id);
        viewer = inventory.player;
        this.stone = stone;
        this.root = root;
        this.session = session;
        this.anchor = anchor;
        addDataSlots(feedback);
    }

    static boolean open(ServerPlayer player, BlockPos stone, BlockPos root) {
        var level = player.serverLevel();
        if (!player.isAlive() || player.isSpectator() || !player.canInteractWithBlock(stone, 0)
                || !(level.getBlockEntity(root) instanceof LandmarkAnchor light)
                || light.isRemoved() || light.landmark() != 0 || !light.ready(false)) return false;

        long session = player.getRandom().nextLong();
        CultivationService.syncToClient(player);
        return player.openMenu(new SimpleMenuProvider(
                (id, inv, owner) -> new DonghuangTransferMenu(id, inv, stone, root, session, light),
                Component.translatable(MasteryTransfer.TEXT + "title")), data -> {
                    data.writeBlockPos(stone);
                    data.writeBlockPos(root);
                    data.writeLong(session);
                }).isPresent();
    }

    public long session() {
        return session;
    }

    public Problem problem() {
        int id = feedback.get(PROBLEM);
        return id >= 0 && id < Problem.values().length ? Problem.values()[id] : Problem.INVALID;
    }

    public int feedbackSequence() {
        return feedback.get(SEQUENCE);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != viewer) return false;
        if (anchor == null) return player.level().isClientSide();
        var level = player.level();
        return !committed && player.isAlive() && !player.isSpectator() && level == anchor.getLevel()
                && !anchor.isRemoved() && level.hasChunkAt(root) && level.getBlockEntity(root) == anchor
                && anchor.landmark() == 0 && level.hasChunkAt(stone) && player.canInteractWithBlock(stone, 2)
                && root.equals(DonghuangStones.findAnchor(level, stone, level.getBlockState(stone)));
    }

    void transfer(ServerPlayer player, DonghuangTransferIntent request) {
        if (request.container() != containerId || request.session() != session || player.containerMenu != this
                || !stillValid(player) || anchor == null || !anchor.ready(true)) return;
        var profile = CultivationService.getProfile(player);
        var from = MasteryTransfer.entry(player.registryAccess(), profile, request.from());
        var to = MasteryTransfer.entry(player.registryAccess(), profile, request.to());
        var quote = MasteryTransfer.quote(from, to);
        if (quote.problem() != Problem.NONE || from == null || to == null) {
            reject(quote.problem());
            return;
        }
        if (from.points() != request.fromPoints() || to.points() != request.toPoints()) {
            CultivationService.syncToClient(player);
            reject(Problem.STALE);
            return;
        }
        int amount = request.amount();
        if (amount <= 0 || amount > quote.limit()) {
            reject(Problem.INVALID);
            return;
        }

        var replacement = MasteryTransfer.replacement(profile, from, to, amount);
        if (!CultivationService.replaceProfile(player, replacement).success()) {
            reject(Problem.INVALID);
            return;
        }
        committed = true;
        if (profile.equippedHeart(HeartMethod.Slot.ATTACK).filter(id -> id.equals(from.id()) || id.equals(to.id())).isPresent()
                || profile.equippedHeart(HeartMethod.Slot.DEFENSE).filter(id -> id.equals(from.id()) || id.equals(to.id())).isPresent()) {
            StatsRuntime.refreshPlayer(player);
        }
        player.closeContainer();
        player.serverLevel().blockEvent(root, CapitalLandmarkContent.DISPLAY.get(), CapitalLandmarkContent.TRANSFER_LIGHT, 0);
        String message = to.points() + amount == to.cap() ? "result_full" : "result";
        player.displayClientMessage(Component.translatable(MasteryTransfer.TEXT + message, amount, to.name()), true);
    }

    private void reject(Problem problem) {
        feedback.set(PROBLEM, problem.ordinal());
        feedback.set(SEQUENCE, (feedback.get(SEQUENCE) + 1) & Short.MAX_VALUE);
    }
}

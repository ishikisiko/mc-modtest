package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.cultivation.CultivationService;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

public final class LandmarkMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);
    public static final Supplier<MenuType<LandmarkMenu>> TYPE = MENUS.register("capital_landmark",
            () -> IMenuTypeExtension.create(LandmarkMenu::new));
    public static final int SUBMIT = 0, WASH_TRAIT = 1, WASH_FIRE = 2;
    private static final int FIRE = 0, REMAINING = 1, ERROR = 2;

    private final Player viewer;
    private final LandmarkKind kind;
    private final BlockPos clicked;
    private final @Nullable LandmarkAnchor anchor;
    private final SimpleContainer inputs;
    private final ItemStack pending;
    private final SimpleContainerData data = new SimpleContainerData(3);
    private final ArmillarySelection selection = new ArmillarySelection();
    private boolean committed;

    static void register(IEventBus bus) { MENUS.register(bus); }

    static void open(ServerPlayer player, BlockPos pos, LandmarkAnchor anchor) {
        LandmarkKind kind = anchor.pattern().kind();
        if (kind == LandmarkKind.ZHONGZHOU) CultivationService.initializeAptitudes(player);
        var pending = LandmarkProgress.get(player).job(kind).map(LandmarkProgress.Job::result).orElse(ItemStack.EMPTY);
        player.openMenu(new SimpleMenuProvider((id,inventory,owner) ->
                new LandmarkMenu(id,inventory,kind,pos,anchor,pending), kind.title()), buffer -> {
            buffer.writeEnum(kind);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer,pending);
        });
    }

    private LandmarkMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id,inventory,buffer.readEnum(LandmarkKind.class),BlockPos.ZERO,null,
                ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer));
    }

    private LandmarkMenu(int id, Inventory inventory, LandmarkKind kind, BlockPos clicked,
                         @Nullable LandmarkAnchor anchor, ItemStack pending) {
        super(TYPE.get(),id);
        this.viewer = inventory.player;
        this.kind = kind;
        this.clicked = clicked.immutable();
        this.anchor = anchor;
        this.pending = pending;
        addDataSlots(data);
        if (kind == LandmarkKind.ZHONGZHOU) {
            inputs = new SimpleContainer(0);
            if (viewer instanceof ServerPlayer server) selection.refresh(server,true);
            addDataSlots(selection);
            return;
        }
        inputs = new SimpleContainer(pending.isEmpty() ? (kind == LandmarkKind.MOYU ? 1 : 3) : 0);
        if (pending.isEmpty()) {
            addInput(0,24);
            if (kind != LandmarkKind.MOYU) {
                addInput(1,56);
                addInput(2,kind == LandmarkKind.NANJIANG ? 88 : 111);
            }
            inputs.addListener(container -> data.set(ERROR,0));
        } else if (viewer instanceof ServerPlayer server) updateRemaining(server);
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory,9*(row+1)+col,44+col*18,131+row*18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory,col,44+col*18,189));
    }

    private void addInput(int index, int x) {
        addSlot(new Slot(inputs,index,x,46) {
            @Override public int getMaxStackSize() { return 1; }

            @Override public boolean mayPlace(ItemStack stack) {
                if (!LandmarkRecipes.accepts(kind,index,stack)) return false;
                if (kind == LandmarkKind.BEIYUAN && index < 2 && stack.is(inputs.getItem(1-index).getItem()))
                    return false;
                return true;
            }
        });
    }

    public LandmarkKind kind() { return kind; }
    public ArmillarySelection selection() { return selection; }
    public boolean washFire() { return data.get(FIRE) != 0; }
    public int remaining() { return data.get(REMAINING); }
    public boolean waiting() { return !pending.isEmpty(); }
    public LandmarkProblem problem() { return LandmarkProblem.values()[data.get(ERROR)]; }

    public LandmarkRecipes.Quote quote() {
        if (waiting()) return new LandmarkRecipes.Quote(pending,0,kind == LandmarkKind.BEIYUAN
                ? LandmarkRules.INSTANCE.stewTicks : LandmarkRules.INSTANCE.pillTicks,"");
        return LandmarkRecipes.preview(kind,viewer.registryAccess(),inputs,washFire());
    }

    private void updateRemaining(ServerPlayer player) {
        var job = LandmarkProgress.get(player).job(kind);
        data.set(REMAINING,job.map(value -> value.remaining(LandmarkProgress.now(player))).orElse(0));
    }

    @Override public void broadcastChanges() {
        if (viewer instanceof ServerPlayer server) {
            if (waiting()) updateRemaining(server);
            if (kind == LandmarkKind.ZHONGZHOU) selection.refresh(server,false);
        }
        super.broadcastChanges();
    }

    @Override public boolean stillValid(Player player) {
        if (viewer != player || committed) return false;
        if (anchor == null) return player.level().isClientSide();
        var world = player.level();
        if (anchor.getLevel() != world || !player.isAlive() || player.isSpectator()
                || !world.hasChunkAt(clicked) || !player.canInteractWithBlock(clicked,2)) return false;
        var cell = LandmarkPattern.cell(world.getBlockState(clicked),clicked);
        return cell != null && cell.kind() == kind && cell.anchor(clicked).equals(anchor.getBlockPos())
                && LandmarkAnchor.find(world,anchor.getBlockPos(),kind) == anchor && anchor.ready(false);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer server) || player.containerMenu != this || !stillValid(player)
                || anchor == null) return false;
        data.set(ERROR,0);
        if (button != SUBMIT) {
            if (kind == LandmarkKind.ZHONGZHOU) return selection.click(button);
            if (kind != LandmarkKind.MOYU || (button != WASH_TRAIT && button != WASH_FIRE)) return false;
            data.set(FIRE,button == WASH_FIRE ? 1 : 0);
            return true;
        }
        if (!anchor.ready(true)) return false;
        if (kind == LandmarkKind.ZHONGZHOU) {
            var problem = selection.apply(server);
            if (problem != LandmarkProblem.NONE) return reject(problem);
            String a = AptitudeRuntime.name(ArmillaryTransfer.IDS.get(selection.source()));
            String b = AptitudeRuntime.name(ArmillaryTransfer.IDS.get(selection.target()));
            committed = true;
            player.closeContainer();
            player.displayClientMessage(Component.literal("已从"+a+"转入"+b+" "+selection.amount()+" 点。"),true);
            return true;
        }
        var progress = LandmarkProgress.get(server);
        var job = progress.job(kind);
        if (waiting() != job.isPresent()) return false;
        var plan = quote();
        if (!plan.valid()) return false;
        boolean start = !waiting() && plan.duration() > 0;
        if (start) {
            var next = new LandmarkProgress.Job(LandmarkProgress.now(server)+plan.duration(),plan.result());
            progress.update(server,kind,Optional.of(next));
        } else {
            if (job.isPresent() && (job.get().remaining(LandmarkProgress.now(server)) > 0
                    || !ItemStack.matches(job.get().result(),pending))) return false;
            var problem = LandmarkInteraction.deliver(server,plan.result(),plan.price(),ItemStack.EMPTY);
            if (problem != LandmarkProblem.NONE) return reject(problem);
            if (job.isPresent()) progress.update(server,kind,Optional.empty());
        }
        committed = true;
        for (int slot = 0; slot < inputs.getContainerSize(); slot++) {
            if (kind != LandmarkKind.LINGYUE || slot != 2) inputs.removeItem(slot,1);
        }
        if (kind == LandmarkKind.LINGYUE)
            server.serverLevel().blockEvent(anchor.getBlockPos(),CapitalLandmarkContent.DISPLAY.get(),
                    CapitalLandmarkContent.TRANSFER_LIGHT,0);
        player.closeContainer();
        if (start) open(server,clicked,anchor);
        else player.displayClientMessage(Component.literal("已取回").append(plan.result().getHoverName()),true);
        return true;
    }

    private boolean reject(LandmarkProblem problem) {
        data.set(ERROR,problem.ordinal());
        return false;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        int size = inputs.getContainerSize();
        if (size == 0 || index < 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (index < size) {
            if (!moveItemStackTo(stack,size,slots.size(),true)) return ItemStack.EMPTY;
        } else {
            for (int i = 0; i < size && !stack.isEmpty(); i++) {
                if (!slots.get(i).hasItem() && slots.get(i).mayPlace(stack)) {
                    if (kind == LandmarkKind.LINGYUE && i == 2 && stack.getCount() != before.getCount()) break;
                    slots.get(i).setByPlayer(stack.split(1));
                }
            }
        }
        if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return before;
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) clearContainer(player,inputs);
    }
}

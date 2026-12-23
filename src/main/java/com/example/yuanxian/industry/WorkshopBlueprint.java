package com.example.yuanxian.industry;

import com.example.yuanxian.alchemy.array.AlchemyArrayBlockEntity;
import com.example.yuanxian.arrayterminal.ArrayBlueprint;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.arrayterminal.ArrayTerminalMenu.Status;
import com.example.yuanxian.arrayterminal.FixedAssembly;
import com.example.yuanxian.arrayterminal.WorkshopSite;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.logistics.LogisticsNetwork;
import com.example.yuanxian.production.ProductionKind;
import com.example.yuanxian.talisman.array.TalismanArrayEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Schematics contain geometry and intentions only: no containers, energy balances, paid batches or workers. */
public final class WorkshopBlueprint extends Item {
    private static final String LAYOUT = "Layout";
    private static final String PROGRAM = "Program";
    private static final String ANCHOR = "Anchor";
    private static final String DIM = "Dimension";
    private static final String TURN = "Turn";

    WorkshopBlueprint(Properties properties) { super(properties); }

    private static CompoundTag data(ItemStack item) {
        return item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void set(ItemStack item, CompoundTag tag) {
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static CompoundTag design(IndustrialRecipe product, int quantity, LinePlanner.Route route) {
        var body = new CompoundTag();
        body.put(LAYOUT, WorkshopLayout.forProduct(product, route).build());
        var program = new CompoundTag();
        var orders = new ListTag();
        orders.add(new ProductionOrder(product, quantity, 0).save());
        program.put("Orders", orders);
        program.putString("Route", route.name());
        body.put(PROGRAM, program);
        return body;
    }

    static boolean writeBlank(ServerPlayer player, IndustrialRecipe product, int quantity, LinePlanner.Route route) {
        for (var stack : player.getInventory().items) {
            if (!(stack.getItem() instanceof WorkshopBlueprint) || !data(stack).isEmpty()) continue;
            var drawing = design(product, quantity, route);
            if (expand(drawing, BlockPos.ZERO) == null) return false;
            set(stack, drawing);
            player.getInventory().setChanged();
            return true;
        }
        return false;
    }

    static void issue(ItemStack paper, WorkshopLedger.Account account) {
        var product = account.installed();
        var route = account.line().getBoolean("Segment") ? LinePlanner.Route.MANUAL : LinePlanner.Route.DEEP;
        var drawing = design(product, product.count(), route);
        drawing.putString("Site", account.site);
        drawing.putUUID("Owner", account.customer);
        drawing.putUUID("Contract", account.line().getUUID("Id"));
        set(paper, drawing);
    }

    private static int tier(ServerLevel level, BlockPos pos) {
        var be = level.getBlockEntity(pos);
        if (be instanceof ForgingArrayBlockEntity f) return f.freshCheck().tier().ordinal();
        if (be instanceof AlchemyArrayBlockEntity a) return a.tier().ordinal();
        if (be instanceof TalismanArrayEntity t) return t.currentTier();
        return 0;
    }

    static CompoundTag cell(BlockPos delta, String id, Direction front, int tier) {
        var row = new CompoundTag();
        row.putLong("Offset", delta.asLong());
        row.putString("Block", id);
        row.putInt("Side", front.get3DDataValue());
        row.putInt("Tier", tier);
        return row;
    }

    private static boolean capture(ServerPlayer player, ItemStack paper, MachineEntity machine) {
        if (!machine.canUse(player) || !machine.formed()) return false;
        var level = player.serverLevel();
        var network = new WorkshopNetwork(level, machine);
        var layout = new ListTag();
        for (var entry : network.connected().entrySet()) {
            var state = entry.getValue();
            var pos = entry.getKey();
            if (!level.mayInteract(player, pos)) return false;
            if (state.getBlock() instanceof MachineBlock && state.getValue(MachineBlock.PART) != 0) continue;
            var front = state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                    ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.NORTH;
            boolean port = LogisticsNetwork.endpoint(state);
            var row = cell(pos.subtract(machine.getBlockPos()), BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                    port ? LogisticsNetwork.facing(state) : front, tier(level, pos));
            if (port) {
                row.putBoolean("Extract", LogisticsNetwork.extracting(state));
                row.put("Config", LogisticsNetwork.portProgram(level, pos));
            }
            layout.add(row);
        }
        if (layout.isEmpty() || layout.size() >= IndustryRules.config().maxNodes()) return false;
        var tag = new CompoundTag();
        tag.put(LAYOUT, layout);
        tag.put(PROGRAM, machine.program());
        set(paper, tag);
        return true;
    }

    private record Site(List<Cell> cells, Map<BlockPos,CompoundTag> ports, List<FixedAssembly> mines,
                        Map<ArrayBlueprint,Integer> arrays) {}

    private static Site expand(CompoundTag data, BlockPos anchor) {
        var rows = data.getList(LAYOUT, Tag.TAG_COMPOUND);
        if (rows.isEmpty() || rows.size() > IndustryRules.config().limitBlueprint()) return null;
        var rotation = Rotation.values()[data.getInt(TURN) & 3];
        var cells = new LinkedHashMap<BlockPos,Cell>();
        var ports = new HashMap<BlockPos,CompoundTag>();
        var mines = new ArrayList<FixedAssembly>();
        var arrays = new LinkedHashMap<ArrayBlueprint,Integer>();
        for (var element : rows) {
            var row = (CompoundTag)element;
            var offset = BlockPos.of(row.getLong("Offset"));
            if (offset.distManhattan(BlockPos.ZERO) > IndustryRules.config().maxNodes()) return null;
            var pos = anchor.offset(offset.rotate(rotation));
            String name = row.getString("Block");
            if (!WorkshopNetwork.supported(name)) return null;
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(name));
            var front = rotation.rotate(Direction.from3DDataValue(row.getInt("Side")));
            if (!front.getAxis().isHorizontal() && !LogisticsNetwork.endpoint(block.defaultBlockState())) return null;
            List<Cell> group = new ArrayList<>();
            var state = block.defaultBlockState();
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
                state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
            var family = ArrayBlueprint.Family.fromController(state);
            if (block instanceof MachineBlock machine) {
                for (int i = 0; i < machine.spec.size(); i++)
                    group.add(new Cell(machine.offset(pos, front, i), state.setValue(MachineBlock.PART, i), true));
            } else if (family != null) {
                int tier = row.getInt("Tier");
                if (tier < 1 || tier > ArrayBlueprint.MAX_TIER) return null;
                var array = new ArrayBlueprint(family, pos, front);
                arrays.put(array, tier);
                group = array.cells(tier);
            } else if (ProductionKind.controller(state) == ProductionKind.MINE) {
                var mine = FixedAssembly.production(ProductionKind.MINE, pos, front);
                mines.add(mine);
                group = mine.cells();
            } else if (LogisticsNetwork.endpoint(state)) {
                group.add(new Cell(pos, LogisticsNetwork.interfaceState(front, row.getBoolean("Extract")), false));
                ports.put(pos, row.getCompound("Config"));
            } else {
                group.add(new Cell(pos, state, state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)));
            }
            for (var part : group) {
                var previous = cells.putIfAbsent(part.pos(), part);
                if (previous != null && !(part.air() && previous.air())) return null;
            }
            if (cells.size() > 2048) return null;
        }
        if (!cells.containsKey(anchor) || !(cells.get(anchor).state().getBlock() instanceof MachineBlock)) return null;
        return new Site(List.copyOf(cells.values()), ports, mines, arrays);
    }

    public static List<Cell> preview(ItemStack paper, Level level) {
        var tag = data(paper);
        if (!tag.contains(ANCHOR) || !level.dimension().location().toString().equals(tag.getString(DIM))) return List.of();
        var plan = expand(tag, BlockPos.of(tag.getLong(ANCHOR)));
        return plan == null ? List.of() : plan.cells;
    }

    private static void tell(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), true);
    }

    @Override public InteractionResult onItemUseFirst(ItemStack paper, UseOnContext ctx) {
        if (ctx.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (!(ctx.getPlayer() instanceof ServerPlayer player) || !player.mayBuild() || player.isSpectator())
            return InteractionResult.FAIL;
        var level = player.serverLevel();
        var clicked = ctx.getClickedPos();
        if (!player.canInteractWithBlock(clicked, 1) || !level.mayInteract(player, clicked)) return InteractionResult.FAIL;
        if (level.getBlockEntity(clicked) instanceof com.example.yuanxian.logistics.array.SpaceArrayCoreEntity array) {
            boolean record = player.isShiftKeyDown();
            boolean ok = array.connect(player,paper,record);
            tell(player, !ok ? "先潜行右键成型的收货阵枢" : record ? "已记录收货阵枢，右键另一座阵枢发货" : "已接通发货路线");
            return InteractionResult.CONSUME;
        }
        var tag = data(paper);
        var machine = MachineBlock.root(level, clicked);
        if (machine != null && !tag.contains("Contract")) {
            if (player.isShiftKeyDown()) {
                tell(player, capture(player, paper, machine) ? "已记录产线布局、接口规则和工单" : "设备不完整、无权限或管网过大");
            } else if (!tag.contains(PROGRAM)) {
                tell(player, "潜行右键主机记录整线");
            } else {
                boolean applied = machine.applyProgram(player, tag.getCompound(PROGRAM));
                tell(player, applied ? "已套用工单和保底" : "请先清空工单，核对傀儡和器谱");
            }
            return InteractionResult.CONSUME;
        }
        if (!tag.contains(LAYOUT)) {
            tell(player, "潜行右键设备记录产线，或在工坊订购图纸");
            return InteractionResult.CONSUME;
        }
        var contract = WorkshopContracts.verify(player, tag);
        if (tag.contains("Contract")) {
            if (contract == null || !WorkshopContracts.layout(contract).build().equals(tag.get(LAYOUT))) {
                tell(player, "迁建凭据无效或设备已交付");
                return InteractionResult.CONSUME;
            }
            if (!IndustryOutputs.known(player, contract.installed())) {
                tell(player, "请先达到对应境界并学会目标器谱");
                return InteractionResult.CONSUME;
            }
        }
        var anchor = machine == null ? clicked.relative(ctx.getClickedFace()) : machine.getBlockPos();
        String dimension = level.dimension().location().toString();
        boolean commit = tag.contains(ANCHOR) && tag.getLong(ANCHOR) == anchor.asLong()
                && dimension.equals(tag.getString(DIM)) && !player.isShiftKeyDown();
        if (player.isShiftKeyDown()) tag.putInt(TURN, (tag.getInt(TURN)+1)&3);
        tag.putLong(ANCHOR, anchor.asLong());
        tag.putString(DIM, dimension);
        var site = expand(tag, anchor);
        if (site == null) {
            tell(player, "布局重叠或缺少成型的阵枢");
            return InteractionResult.CONSUME;
        }
        set(paper, tag);
        for (var mine : site.mines) {
            var eye = mine.oreEye();
            if (!level.hasChunkAt(eye) || !ProductionKind.mineEye(level.getBlockState(eye))) {
                tell(player, "采掘头下方需要原有矿眼");
                return InteractionResult.CONSUME;
            }
        }
        var plugins = new HashMap<BlockPos,Map<Item,Integer>>();
        site.ports.forEach((pos, filter) -> plugins.put(pos, LogisticsNetwork.portSettings(level,pos,filter,false)));
        var prepaid = contract == null ? Map.<Item,Integer>of() : WorkshopContracts.parts(site.cells);
        var plan = new WorkshopSite(player, site.cells, paper, plugins, prepaid, site.arrays);
        if (plan.status() == Status.SHORT) {
            var text = Component.literal("还缺：");
            plan.missing().forEach((item,n) -> text.append(item.getDescription()).append(" ×"+n+"  "));
            player.sendSystemMessage(text);
        } else if (plan.status() != Status.READY) {
            player.displayClientMessage(plan.status().label(),true);
        } else if (!commit) {
            tell(player, "需放置 " + plan.additions().size() + " 格，潜行右键旋转，再点原处搭建");
        } else if (plan.additions().isEmpty() && contract == null) {
            tell(player, "当前位置已有整线");
        } else {
            var result = plan.place(player,
                    () -> player.getItemInHand(ctx.getHand()) == paper && player.isAlive() && player.level() == level
                            && player.canInteractWithBlock(clicked,1) && level.mayInteract(player, anchor)
                            && (contract == null || WorkshopContracts.verify(player, tag) != null),
                    () -> MachineBlock.root(level,anchor) != null && site.mines.stream().allMatch(m -> m.complete().test(level)),
                    () -> {
                        for (var cell : plan.additions()) {
                            if (cell.state().getBlock() instanceof MachineBlock && cell.state().getValue(MachineBlock.PART) == 0
                                    && level.getBlockEntity(cell.pos()) instanceof MachineEntity machineEntity)
                                machineEntity.placed(player);
                            var filter = site.ports.get(cell.pos());
                            if (filter != null) LogisticsNetwork.portSettings(level,cell.pos(),filter,true);
                        }
                        var root = MachineBlock.root(level,anchor);
                        if (root != null && !root.applyProgram(player,tag.getCompound(PROGRAM)))
                            tell(player, "设备已安装。绑定傀儡、学会器谱后，用图纸右键主机载入工单");
                        if (contract != null) {
                            WorkshopContracts.finish(player, contract, prepaid, plan.additions());
                            tag.remove("Contract");
                            tag.remove("Owner");
                            tag.remove("Site");
                        }
                        tag.remove(ANCHOR);
                        tag.remove(DIM);
                        set(paper, tag);
                    });
            player.displayClientMessage(result.label(), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        var tag = data(stack);
        if (!tag.contains(LAYOUT)) lines.add(Component.literal("潜行右键工坊主机，记录布局和工单"));
        else {
            lines.add(Component.literal("已记录 " + tag.getList(LAYOUT, Tag.TAG_COMPOUND).size() + " 处工位和管线"));
            lines.add(Component.literal("右键地面预览，潜行右键旋转，再点确认"));
            lines.add(Component.literal(tag.contains("Contract") ? "迁建凭据，仅限签约人使用一次" : "右键已有主机只套用工单"));
        }
    }
}

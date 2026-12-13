package com.example.yuanxian.forging.array;

import com.example.yuanxian.golem.GolemFurnace;
import com.example.yuanxian.golem.GolemSocket;
import com.example.yuanxian.forging.*;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.machine.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Shared persistent single batch. Only this controller owns real items and escrow. */
public final class ForgingArrayBlockEntity extends BlockEntity implements WorldlyContainer, ChamberHost {
    private final GolemFurnace golemFurnace = new GolemFurnace();
    private final DingCrafting direct = new DingCrafting(this);

    public GolemFurnace golemFurnace() { return golemFurnace; }

    public static final int DATA_COUNT=21;
    // Status: idle, refining, incomplete, output blocked, completed, no equipment,
    // not awakened, insufficient materials, already active, wrong trait, denied, recovery required.
    private NonNullList<ItemStack> items=NonNullList.withSize(4,ItemStack.EMPTY);
    private List<ItemStack> reserved=new ArrayList<>();
    private ItemStack frozen=ItemStack.EMPTY,snapshot=ItemStack.EMPTY,display=ItemStack.EMPTY,frozenFire=ItemStack.EMPTY;
    private int pulses;
    private UUID authorizer;
    private int progress,duration,quality,trait,status,mismatch=-1,missing;
    private volatile Tier tier = Tier.NONE;
    private boolean invalidBatch;
    public final ContainerData data=new ContainerData(){
        public int get(int i){return switch(i){
            case 0->direct.duration()>0?direct.progress():progress;case 1->direct.duration()>0?direct.duration():duration;case 2->status;case 3->tier.ordinal();case 4->locked()?1:0;
            case 5->trait;case 6->direct.duration()>0?direct.quality():quality;case 7->mismatch+1;case 8->missing;
            case 9->getBlockState().getValue(ForgingArrayBlock.FACING).get3DDataValue();
            case 10->worldPosition.getX()&65535;case 11->worldPosition.getX()>>>16;
            case 12->worldPosition.getY()&65535;case 13->worldPosition.getY()>>>16;
            case 14->worldPosition.getZ()&65535;case 15->worldPosition.getZ()>>>16;case 16->items.get(2).get(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get())==null?0:items.get(2).get(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get()).maturity();case 17->pulses;case 18->direct.recipe();case 19->direct.process();
            case 20->direct.busy()?1:0;default->0;
        };}
        public void set(int i,int value){}public int getCount(){return DATA_COUNT;}
    };
    public ForgingArrayBlockEntity(BlockPos pos,BlockState state){super(ForgingArrayContent.CONTROLLER_ENTITY.get(),pos,state);}
    public Tier tier(){return tier;}
    public boolean formed(){return tier != Tier.NONE;}
    public boolean active(){return !frozen.isEmpty();}
    public boolean locked(){return golemFurnace.busy()||direct.busy()||active()||invalidBatch||!reserved.isEmpty();}
    public boolean running(){return getBlockState().getValue(ForgingArrayBlock.LIT);}
    public int progress(){return progress;}public int duration(){return duration;}public int status(){return status;}
    public int quality(){return quality;}public int trait(){return trait;}public UUID authorizer(){return authorizer;}
    public ItemStack displayItem(){return level!=null&&level.isClientSide()?display:items.get(0);}
    public ForgingArrayPattern.Check freshCheck(){
        var check=ForgingArrayPattern.check(level,worldPosition,getBlockState().getValue(ForgingArrayBlock.FACING));
        boolean changed = tier != check.tier();
        tier = check.tier();
        mismatch = check.mismatchIndex();
        missing = check.mismatchCount();
        if(changed)sync();return check;
    }
    private boolean actor(ServerPlayer player,ForgingArrayMenu menu){return level!=null&&!level.isClientSide()&&player.level()==level
            &&player.isAlive()&&!player.isSpectator()&&player.containerMenu==menu&&menu.isFor(this)&&stillValid(player);}
    private boolean reject(int code){status=code;setChanged();return false;}
    public boolean select(ServerPlayer player,ForgingArrayMenu menu,int index){
        if(!actor(player,menu)||locked()||index<0||index>=ForgeMark.TRAITS.size())return false;
        trait=index;status=0;setChanged();return true;
    }
    public boolean start(ServerPlayer player,ForgingArrayMenu menu){
        if(!actor(player,menu))return false;
        if(locked())return reject(8);
        var structure = freshCheck();
        if (!structure.formed()) return reject(2);
        if (!structure.tier().atLeast(IngotRecipes.refiningTier(items.get(0)))) return reject(17);
        var recastMetal = WeaponUpgrade.recastMetal(items.get(0));
        if (recastMetal != null && !IngotForgeMenu.reachedRealm(player, recastMetal)) return reject(22);
        if(!items.get(1).isEmpty())return reject(3);
        int cap=EquipmentInfusion.qualityCap(player);
        if(!usableFire())return reject(12);
        var prepared=AuxiliaryRefining.prepare(items.get(0),items.get(2),ForgeMark.TRAITS.get(trait),cap);
        if(!prepared.valid())return reject(prepared.reason()==7?6:prepared.reason()==11?9:5);
        var access=SpiritStoneSources.open(player);
        var payment=ForgingCosts.reserve(access.copies(),prepared.costs());
        if(payment.isEmpty())return reject(7);
        // Build every saved value before the only inventory commit.
        var result=prepared.result().copy();var source=items.get(0).copy();
        var escrow=payment.get().consumed().stream().map(ItemStack::copy).toList();
        if(!access.commit(payment.get().remaining()))return reject(7);
        snapshot=source;frozen=result;frozenFire=items.get(2).copy();pulses=0;reserved=new ArrayList<>(escrow);authorizer=player.getUUID();
        quality=result.get(com.example.yuanxian.item.ModDataComponents.FORGE_MARK.get()).quality();
        duration=ForgingArrayRules.get().duration();
        if(AuxiliaryRefining.validSeed(frozenFire)){var seed=frozenFire.get(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get());duration=Math.max(1,(int)Math.ceil(duration/FoundryRules.get().flame(seed.kind()).speed()));}
        progress=0;status=1;invalidBatch=false;
        setChanged();sync();
        level.playSound(null,worldPosition,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,.6f,.8f);
        return true;
    }
    private boolean usableFire(){
        if(items.get(2).isEmpty())return true;
        if(!AuxiliaryRefining.validSeed(items.get(2)))return false;
        var seed=items.get(2).get(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get());
        if(!seed.kind().equals("earth")||seed.dimension().isEmpty())return true;
        if(!seed.dimension().equals(level.dimension().location().toString()))return false;
        var source=BlockPos.of(seed.origin());
        return source.distSqr(worldPosition)<=Math.pow(FoundryRules.get().fire().earth_radius(),2)&&level.hasChunkAt(source)
                &&level.getBlockState(source).is(com.example.yuanxian.block.ModBlocks.EARTH_FIRE_VENT.get());
    }
    private boolean supplyTrueFire(){
        var seed=frozenFire.get(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get());
        if(seed==null||!seed.kind().equals("samadhi")||progress%FoundryRules.get().fire().samadhi_interval_ticks()!=0)return true;
        var player=authorizer==null?null:level.getServer().getPlayerList().getPlayer(authorizer);
        return player!=null&&player.isAlive()&&com.example.yuanxian.cultivation.CultivationService.spendSpiritualPower(player,FoundryRules.get().fire().samadhi_qi());
    }
    public boolean nurture(ServerPlayer player,ForgingArrayMenu menu){
        if(!actor(player,menu)||locked()||!freshCheck().formed()||!AuxiliaryRefining.validSeed(items.get(2)))return false;
        var seed=items.get(2).get(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get());var cfg=FoundryRules.get();
        if(seed.maturity()>=cfg.fire().max_maturity()||!ForgingIngredients.matches(cfg.flame(seed.kind()).nurture_item(),items.get(3)))return reject(14);
        if(!com.example.yuanxian.cultivation.CultivationService.spendSpiritualPower(player,cfg.fire().nurture_qi()))return reject(13);
        items.get(3).shrink(1);items.get(2).set(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get(),seed.grow(cfg.fire().nurture_gain()));status=15;setChanged();sync();return true;
    }
    public boolean createTrueFire(ServerPlayer player,ForgingArrayMenu menu){
        if(!actor(player,menu)||locked()||!freshCheck().formed()||!items.get(2).isEmpty())return false;
        var cfg=FoundryRules.get();
        if(EquipmentInfusion.qualityCap(player)<1||ForgingSkill.level(player)<cfg.fire().samadhi_skill_level())return reject(16);
        var source=SpiritStoneSources.open(player);var payment=ForgingCosts.reserve(source.copies(),cfg.fire().samadhi_creation_cost());if(payment.isEmpty())return reject(7);
        if(!com.example.yuanxian.cultivation.CultivationService.spendSpiritualPower(player,cfg.fire().samadhi_creation_qi()))return reject(13);
        if(!source.commit(payment.get().remaining())){com.example.yuanxian.cultivation.CultivationService.recoverSpiritualPower(player,cfg.fire().samadhi_creation_qi());return reject(7);}
        items.set(2,FireCaptureItem.seed("samadhi",0,level.dimension().location().toString(),worldPosition));status=15;setChanged();sync();return true;
    }
    public boolean cancel(ServerPlayer player,ForgingArrayMenu menu){
        if(!actor(player,menu)||!locked()||golemFurnace.busy())return false;
        if(authorizer!=null&&!authorizer.equals(player.getUUID())&&!player.hasPermissions(2))return reject(10);
        var refund=reserved;reserved=new ArrayList<>();frozen=ItemStack.EMPTY;snapshot=ItemStack.EMPTY;
        invalidBatch=false;frozenFire=ItemStack.EMPTY;pulses=0;progress=duration=quality=0;authorizer=null;status=0;
        setChanged();sync();
        // Vanilla returns or drops overflow; never mint generic replacements for tagged/ledger materials.
        for(var stack:refund)player.getInventory().placeItemBackInInventory(stack.copy());
        return true;
    }
    @Override public List<ChamberHost.Seat> chamberSeats(boolean validate) {
        if (validate) freshCheck();
        return ForgingArrayPattern.chamberSeats(worldPosition, getBlockState().getValue(ForgingArrayBlock.FACING), tier);
    }

    boolean hasChamber(ChamberEntity.Mode mode) {
        for (var seat : chamberSeats(false)) {
            if (level.hasChunkAt(seat.pos()) && level.getBlockEntity(seat.pos()) instanceof ChamberEntity chamber
                    && chamber.mode() == mode && seat.faces(chamber.outward()) && chamber.owner() == this) return true;
        }
        return false;
    }

    @Override public net.neoforged.neoforge.items.IItemHandler chamberItems(ChamberEntity.Mode mode, int route) {
        return switch (mode) {
            case INPUT -> direct.ingots;
            case OUTPUT -> new ChamberInventory(this, 1);
            case SPIRIT -> null;
        };
    }

    boolean directAction(ServerPlayer player, ForgingArrayMenu menu, int button) {
        if (!actor(player, menu)) return false;
        if (button == DingCrafting.CANCEL_BUTTON && direct.busy()) {
            if (!direct.cancel(player)) return reject(10);
            status = 0;
            setChanged();
            sync();
            return true;
        }
        if (locked()) return false;
        if (button >= DingCrafting.RECIPE_BUTTON && button < DingCrafting.PROCESS_BUTTON) {
            int index = button - DingCrafting.RECIPE_BUTTON;
            if (index >= DingCrafting.recipes().size() || !DingCrafting.recipes().get(index).known(player)) return reject(18);
            return direct.chooseRecipe(index);
        }
        if (button >= DingCrafting.PROCESS_BUTTON && button < DingCrafting.START_BUTTON)
            return direct.chooseProcess(button - DingCrafting.PROCESS_BUTTON);
        if (button != DingCrafting.START_BUTTON) return false;
        if (!items.get(0).isEmpty() || !items.get(1).isEmpty()) return reject(3);
        status = direct.start(player, freshCheck().tier());
        setChanged();
        sync();
        return status == 1;
    }

    public void serverTick(){
        if(level==null||level.isClientSide())return;
        freshCheck();
        var front = getBlockState().getValue(ForgingArrayBlock.FACING);
        var port = GolemSocket.position(worldPosition, front);
        int workTier = level.hasChunkAt(port) && GolemSocket.matches(level.getBlockState(port), front) ? tier.ordinal() : 0;
        boolean advancing = golemFurnace.advancing(workTier);
        if (advancing) { golemFurnace.tick(workTier); setChanged(); }
        if (golemFurnace.busy()) {
            status = advancing ? 1 : golemFurnace.ready() ? 3 : 2;
        } else if (direct.busy()) {
            status = direct.tick(tier);
            advancing = status == 1;
            setChanged();
            if (status == 4 || status == 21) {
                level.playSound(null, worldPosition, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, .5f, 1.25f);
                sync();
            }
        } else if(locked()){
            if(invalidBatch||!ItemStack.matches(snapshot,items.get(0))||!ItemStack.matches(frozenFire,items.get(2))){status=11;invalidBatch=true;}
            else if(!formed())status=2;
            else if(!tier.atLeast(IngotRecipes.refiningTier(snapshot)))status=17;
            else if(!usableFire())status=12;
            else if(!items.get(1).isEmpty())status=3;
            else if(!supplyTrueFire())status=13;
            else {
                status=1;progress++;advancing=true;setChanged();
                var seed=frozenFire.get(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get());
                if(seed!=null&&seed.kind().equals("thunder")&&pulses<FoundryRules.get().fire().thunder_pulses()
                        &&progress*(long)FoundryRules.get().fire().thunder_pulses()>=(long)(pulses+1)*duration){
                    pulses++;progress=Math.min(duration,progress+Math.max(1,(int)Math.ceil(duration*FoundryRules.get().fire().thunder_bonus()/FoundryRules.get().fire().thunder_pulses())));
                    if(level instanceof net.minecraft.server.level.ServerLevel server)server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                            worldPosition.getX()+.5,worldPosition.getY()+1,worldPosition.getZ()+.5,12,.35,.4,.35,.02);
                }
                if(progress>=duration){
                    items.set(0,ItemStack.EMPTY);items.set(1,frozen);frozen=ItemStack.EMPTY;snapshot=ItemStack.EMPTY;
                    com.example.yuanxian.story.craft.FirstCraftOutput.clear(this);
                    if(AuxiliaryRefining.validSeed(items.get(2))){var grown=items.get(2).get(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get());
                        items.get(2).set(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get(),grown.grow(FoundryRules.get().fire().completed_gain()));}
                    frozenFire=ItemStack.EMPTY;reserved=new ArrayList<>();progress=duration;status=4;advancing=false;
                    level.playSound(null,worldPosition,SoundEvents.ANVIL_USE,SoundSource.BLOCKS,.5f,1.25f);sync();
                }
            }
        }
        var state=getBlockState();
        if(state.getValue(ForgingArrayBlock.LIT)!=advancing){level.setBlock(worldPosition,state.setValue(ForgingArrayBlock.LIT,advancing),3);sync();}
    }
    private void sync(){if(level!=null&&!level.isClientSide())level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
    public SimpleContainer dropSnapshot(){
        var directDrops = direct.drops();
        var out = new SimpleContainer(4 + reserved.size() + directDrops.size());
        for (int i = 0; i < 4; i++) out.setItem(i, items.get(i).copy());
        for (int i = 0; i < reserved.size(); i++) out.setItem(i + 4, reserved.get(i).copy());
        for (int i = 0; i < directDrops.size(); i++) out.setItem(i + 4 + reserved.size(), directDrops.get(i).copy());
        return golemFurnace.withDrops(out);
    }
    /** A loaded batch must still own exactly its paid material identities and quantities. */
    static boolean escrowMatches(List<ItemStack> escrow,Map<String,Integer> costs){
        return ForgingCosts.plan(escrow,costs).filter(rest->rest.stream().allMatch(ItemStack::isEmpty)).isPresent();
    }
    @Override public int getContainerSize(){return 4;}@Override public boolean isEmpty(){return items.stream().allMatch(ItemStack::isEmpty);}
    @Override public ItemStack getItem(int i){return i>=0&&i<4?items.get(i):ItemStack.EMPTY;}
    @Override public ItemStack removeItem(int i,int count){
        if(i<0||i>=4||((i==0||i==2||i==3)&&locked()))return ItemStack.EMPTY;
        var removed=ContainerHelper.removeItem(items,i,count);if(!removed.isEmpty()){setChanged();sync();}return removed;
    }
    @Override public ItemStack removeItemNoUpdate(int i){return removeItem(i,Integer.MAX_VALUE);}
    @Override public void setItem(int i,ItemStack stack){
        if(i<0||i>=4||((i==0||i==2||i==3)&&locked()))return;
        items.set(i,stack);stack.limitSize(i==3?64:1);if(i==0){progress=duration=quality=0;status=0;}setChanged();sync();
    }
    @Override public boolean canPlaceItem(int i,ItemStack stack){return !locked()&&(i==0&&WorkshopEquipment.craft(stack).isPresent()||i==2&&AuxiliaryRefining.validSeed(stack)
            ||i==3&&FoundryRules.get().fires().stream().anyMatch(f->ForgingIngredients.matches(f.nurture_item(),stack)));}
    @Override public int getMaxStackSize(){return 64;}
    @Override public boolean stillValid(Player player){return Container.stillValidBlockEntity(this,player);}
    @Override public void clearContent(){items=NonNullList.withSize(4,ItemStack.EMPTY);reserved=new ArrayList<>();frozen=snapshot=frozenFire=ItemStack.EMPTY;pulses=0;invalidBatch=false;authorizer=null;progress=duration=quality=0;setChanged();}
    @Override public int[] getSlotsForFace(Direction side){return new int[0];}
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction side){return false;}
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction side){return false;}
    @Override public Component getDisplayName(){return Component.literal("玄枢炼器鼎");}
    @Override public AbstractContainerMenu createMenu(int id,Inventory inventory,Player player){return new ForgingArrayMenu(id,inventory,this,data);}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){
        super.saveAdditional(tag,registries);
        golemFurnace.save(tag, registries);
        direct.save(tag, registries);
        ContainerHelper.saveAllItems(tag,items,registries);tag.putInt("Version",2);
        tag.putInt("Trait",trait);tag.putInt("Quality",quality);tag.putInt("Progress",progress);tag.putInt("Duration",duration);
        tag.putInt("Pulses",pulses);if(!frozenFire.isEmpty())tag.put("FrozenFire",frozenFire.save(registries));
        tag.putBoolean("InvalidBatch",invalidBatch);if(authorizer!=null)tag.putUUID("Authorizer",authorizer);
        if(!frozen.isEmpty())tag.put("Frozen",frozen.save(registries));if(!snapshot.isEmpty())tag.put("Snapshot",snapshot.save(registries));
        var escrow=new ListTag();for(var stack:reserved)if(!stack.isEmpty())escrow.add(stack.save(registries));tag.put("Reserved",escrow);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){
        super.loadAdditional(tag,registries);
        golemFurnace.load(tag, registries);
        direct.load(tag, registries);
        items=NonNullList.withSize(4,ItemStack.EMPTY);ContainerHelper.loadAllItems(tag,items,registries);
        trait=Math.max(0,Math.min(ForgeMark.TRAITS.size()-1,tag.getInt("Trait")));quality=tag.getInt("Quality");
        progress=tag.getInt("Progress");duration=tag.getInt("Duration");authorizer=tag.hasUUID("Authorizer")?tag.getUUID("Authorizer"):null;
        frozen=ItemStack.parseOptional(registries,tag.getCompound("Frozen"));snapshot=ItemStack.parseOptional(registries,tag.getCompound("Snapshot"));
        frozenFire=ItemStack.parseOptional(registries,tag.getCompound("FrozenFire"));pulses=tag.getInt("Pulses");
        reserved=new ArrayList<>();for(var entry:tag.getList("Reserved",Tag.TAG_COMPOUND)){
            var stack=ItemStack.parseOptional(registries,(CompoundTag)entry);if(!stack.isEmpty())reserved.add(stack);
        }
        invalidBatch=tag.getBoolean("InvalidBatch");tier=Tier.NONE;status=0;
        if(!frozen.isEmpty()||!snapshot.isEmpty()||!reserved.isEmpty()||invalidBatch){
            var expected=AuxiliaryRefining.prepare(snapshot,frozenFire,ForgeMark.TRAITS.get(trait),quality);
            var original=snapshot.get(com.example.yuanxian.item.ModDataComponents.FORGE_MARK.get());
            invalidBatch=invalidBatch||tag.getInt("Version")!=2||pulses<0||pulses>FoundryRules.get().fire().thunder_pulses()||!ItemStack.matches(frozenFire,items.get(2))||authorizer==null||duration<=0||duration>30000||progress<0||progress>=duration
                    ||original==null||original.quality()!=quality
                    ||!ItemStack.matches(snapshot,items.get(0))||!expected.valid()||!ItemStack.matches(expected.result(),frozen)
                    ||!escrowMatches(reserved,expected.costs());
            if(invalidBatch){frozen=ItemStack.EMPTY;status=11;}
        } else {progress=duration=quality=0;snapshot=ItemStack.EMPTY;}
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){
        var tag=new CompoundTag();tag.putInt("Tier",tier.ordinal());
        if(!items.get(0).isEmpty())tag.put("Display",items.get(0).save(registries));return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries){
        Tier prior = tier;
        tier = Tier.byIndex(tag.getInt("Tier"));
        display = ItemStack.parseOptional(registries, tag.getCompound("Display"));
        if (prior != tier) refreshMeshes(prior.atLeast(tier) ? prior : tier);
    }
    private void refreshMeshes(Tier scope) {
        if (scope == Tier.NONE || level == null || !level.isClientSide()) return;
        var facing = getBlockState().getValue(ForgingArrayBlock.FACING);
        for (var c : ForgingArrayRules.get().layout(scope).cells()) {
            if (c.role() == ForgingArrayRules.Role.AIR) continue;
            var pos = ForgingArrayPattern.worldPos(worldPosition, facing, c);
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, 2);
        }
    }
    private void detachPresentation() {
        if (level == null || !level.isClientSide()) return;
        Tier prior = tier;
        tier = Tier.NONE;
        refreshMeshes(prior);
    }
    @Override public void setRemoved(){detachPresentation();super.setRemoved();}
    @Override public void onChunkUnloaded(){detachPresentation();super.onChunkUnloaded();}
    @Override public void onLoad(){super.onLoad();refreshMeshes(tier);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries){handleUpdateTag(packet.getTag(),registries);}
}

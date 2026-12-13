package com.example.yuanxian.forging.array;

import com.example.yuanxian.story.craft.FirstCraft;
import com.example.yuanxian.story.craft.FirstCraftOutput;
import com.example.yuanxian.machine.ChamberHost;

import com.example.yuanxian.forging.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Vanilla button packets carry only a bounded action; identity and costs are server-owned. */
public final class ForgingArrayMenu extends AbstractContainerMenu {
    public static final int WIDTH=316,HEIGHT=238;
    private final Container inventory;private final ContainerData data;
    public static final int VIEW_BUTTON = 1205;
    private final DataSlot cap;
    private final DataSlot manual = DataSlot.standalone();
    private final java.util.List<DataSlot> patterns = new java.util.ArrayList<>();
    public ForgingArrayMenu(int id,Inventory player){this(id,player,new SimpleContainer(4),new SimpleContainerData(ForgingArrayBlockEntity.DATA_COUNT));}
    public ForgingArrayMenu(int id,Inventory player,Container inventory,ContainerData data){
        super(ForgingArrayContent.MENU.get(),id);this.inventory=inventory;this.data=data;
        checkContainerSize(inventory,4);checkContainerDataCount(data,ForgingArrayBlockEntity.DATA_COUNT);
        if(!player.player.level().isClientSide()&&!(inventory instanceof ForgingArrayBlockEntity))throw new IllegalArgumentException("Controller required");
        addSlot(new Slot(inventory,0,150,42){
            @Override public boolean isActive(){return !showsDirect() || hasItem();}
            @Override public boolean mayPlace(ItemStack stack){return !active()&&!showsDirect()&&WorkshopEquipment.craft(stack).isPresent();}
            @Override public boolean mayPickup(Player p){return !active();}
            @Override public int getMaxStackSize(){return 1;}
        });
        addSlot(new FirstCraftOutput(inventory, 1, 268, 42, FirstCraft.PICKAXE));
        addSlot(new Slot(inventory,2,177,74){
            @Override public boolean isActive(){return !showsDirect() || hasItem();}
            @Override public boolean mayPlace(ItemStack stack){return !active()&&AuxiliaryRefining.validSeed(stack);}
            @Override public boolean mayPickup(Player p){return !active();}
            @Override public int getMaxStackSize(){return 1;}
        });
        addSlot(new Slot(inventory,3,236,74){
            @Override public boolean isActive(){return !showsDirect() || hasItem();}
            @Override public boolean mayPlace(ItemStack stack){return !active()&&FoundryRules.get().fires().stream().anyMatch(f->ForgingIngredients.matches(f.nurture_item(),stack));}
            @Override public boolean mayPickup(Player p){return !active();}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(player,9+row*9+col,78+col*18,156+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(player,col,78+col*18,214));
        addDataSlots(data);
        cap=player.player instanceof ServerPlayer server?new DataSlot(){public int get(){return EquipmentInfusion.qualityCap(server);}public void set(int value){}}:DataSlot.standalone();addDataSlot(cap);
        addDataSlot(manual);
        for (var recipe : DingCrafting.recipes()) {
            var known = player.player instanceof ServerPlayer server ? new DataSlot() {
                @Override public int get() { return recipe.known(server) ? 1 : 0; }
                @Override public void set(int value) {}
            } : DataSlot.standalone();
            patterns.add(known);
            addDataSlot(known);
        }
    }
    public int progress(){return data.get(0);}public int duration(){return data.get(1);}public int status(){return data.get(2);}
    public ForgingArrayRules.Tier tier(){return ForgingArrayRules.Tier.byIndex(data.get(3));}
    public boolean formed(){return tier() != ForgingArrayRules.Tier.NONE;}public boolean active(){return data.get(4)!=0;}
    public int traitIndex(){return data.get(5);}public int batchQuality(){return data.get(6);}public int qualityCap(){return cap.get();}
    public int mismatchIndex(){return data.get(7)-1;}public int mismatchCount(){return data.get(8);}
    public Direction facing(){var d=Direction.from3DDataValue(data.get(9));return d.getAxis().isHorizontal()?d:Direction.NORTH;}
    public BlockPos origin(){return new BlockPos((data.get(10)&65535)|(data.get(11)<<16),(data.get(12)&65535)|(data.get(13)<<16),(data.get(14)&65535)|(data.get(15)<<16));}
    public ItemStack input(){return inventory.getItem(0);}public ItemStack output(){return inventory.getItem(1);}
    public ItemStack fire(){return inventory.getItem(2);}public ItemStack nurtureMaterial(){return inventory.getItem(3);}
    public boolean knowsDirect(int index) { return patterns.get(index).get() != 0; }
    public int directRecipe() { return data.get(18); }
    public int directProcess() { return data.get(19); }
    public boolean directBusy() { return data.get(20) != 0; }
    public boolean showsDirect() { return directBusy() || formed() && !active() && manual.get() == 0; }
    public int maturity(){return data.get(16);}
    public boolean isFor(ForgingArrayBlockEntity controller){return inventory==controller;}
    @Override public boolean stillValid(Player player){return inventory.stillValid(player);}
    @Override public boolean clickMenuButton(Player player,int button){
        if(!(player instanceof ServerPlayer server)||!(inventory instanceof ForgingArrayBlockEntity root)||player.containerMenu!=this)return false;
        if(button >= ChamberHost.CHAMBER_BUTTON)
            return stillValid(player) && root.openChamber(server, button - ChamberHost.CHAMBER_BUTTON);
        if (button == VIEW_BUTTON && formed() && !active() && stillValid(player)) {
            manual.set(1 - manual.get());
            return true;
        }
        if(button >= DingCrafting.RECIPE_BUTTON && button <= DingCrafting.CANCEL_BUTTON)
            return root.directAction(server, this, button);
        if(button==com.example.yuanxian.storagebag.StorageBagForgeMenu.OPEN_BUTTON){
            return com.example.yuanxian.storagebag.StorageBagForgeMenu.open(server,root);
        }
        if (button == IngotForgeMenu.OPEN_BUTTON) return IngotForgeMenu.open(server, root);
        return button==0?root.start(server,this):button==1?root.cancel(server,this):button==2?root.nurture(server,this):button==3?root.createTrueFire(server,this):button>=10&&button<10+ForgeMark.TRAITS.size()&&root.select(server,this,button-10);
    }
    @Override public void clicked(int slot,int button,ClickType type,Player player){if(active()&&(slot==0||slot==2||slot==3))return;super.clicked(slot,button,type,player);}
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0||index>=slots.size())return ItemStack.EMPTY;var slot=slots.get(index);
        if(!slot.hasItem()||!slot.mayPickup(player))return ItemStack.EMPTY;
        var stack=slot.getItem();var original=stack.copy();
        if(index<4){if(!moveItemStackTo(stack,4,40,true))return ItemStack.EMPTY;}
        else if(!showsDirect()&&WorkshopEquipment.craft(stack).isPresent()) {if(active()||!moveItemStackTo(stack,0,1,false))return ItemStack.EMPTY;}
        else if(AuxiliaryRefining.validSeed(stack)){if(active()||!moveItemStackTo(stack,2,3,false))return ItemStack.EMPTY;}
        else if(FoundryRules.get().fires().stream().anyMatch(f->ForgingIngredients.matches(f.nurture_item(),stack))){if(active()||!moveItemStackTo(stack,3,4,false))return ItemStack.EMPTY;}
        else if(index<31){if(!moveItemStackTo(stack,31,40,false))return ItemStack.EMPTY;}
        else if(!moveItemStackTo(stack,4,31,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        if(stack.getCount()==original.getCount())return ItemStack.EMPTY;slot.onTake(player,original);return original;
    }
}

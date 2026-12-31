package com.example.yuanxian.qianji;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.manor.ShapeGroup;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class QianjiContent {
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,YuanxianMod.MOD_ID);
    public static final Map<String,DeferredBlock<?>> MATERIALS=new LinkedHashMap<>();
    static {
        registerArchitecture(QianjiCatalog.get());
        registerArchitecture(QianjiCatalog.tianheng());
        registerArchitecture(QianjiCatalog.dungeons());
    }
    private static void registerArchitecture(QianjiCatalog c){
        for (var m : c.materials) {
            // 澄冰保留冰面的滑度和整格碰撞，透光且不因火把融水。相邻整块不画内部面。
            var block = BLOCKS.register(m.id(), () -> {
                if (m.maple()) return new LeavesBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_LEAVES));
                if (m.role().equals("glassice"))
                    return new TransparentBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.PACKED_ICE).noOcclusion());
                return new Block(material(m));
            });
            MATERIALS.put(m.id(), block);
            ITEMS.registerSimpleBlockItem(block);
        }
        for (var bank : c.banks) {
            var block = BLOCKS.register(bank.id(), () -> {
                var properties = properties().lightLevel(state -> bank.lights().get(ShapeGroup.shape(state)));
                // 瀑布会冲掉没有整格碰撞的栏杆和细梁。仅改古迹构件的挡水判定，碰撞仍取切片原形。
                if (c == QianjiCatalog.dungeons()) properties.forceSolidOn();
                return QianjiComponentBlock.create(bank, properties);
            });
            ITEMS.registerSimpleBlockItem(block);
        }
    }
    public static final DeferredBlock<QianjiAtmosphereBlock> ANCHOR=BLOCKS.register("qianji_atmosphere_anchor",()->new QianjiAtmosphereBlock(properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<QianjiAtmosphereEntity>> ENTITY=ENTITIES.register("qianji_atmosphere_anchor",()->BlockEntityType.Builder.of(QianjiAtmosphereEntity::new,ANCHOR.get()).build(null));
    public static final DeferredHolder<CreativeModeTab,CreativeModeTab> TAB=TABS.register("qianji",()->CreativeModeTab.builder().title(Component.translatable("itemGroup.yuanxian.qianji")).icon(()->new ItemStack(MATERIALS.get("qianji_tile").get())).displayItems((p,out)->MATERIALS.forEach((id,b)->{if(id.startsWith("qianji_"))out.accept(b.get());})).build());
    public static final DeferredHolder<CreativeModeTab,CreativeModeTab> TIANHENG_TAB=TABS.register("tianheng",
            ()->CreativeModeTab.builder().title(Component.translatable("itemGroup.yuanxian.tianheng"))
                    .icon(()->new ItemStack(MATERIALS.get("tianheng_jade").get()))
                    .displayItems((p,out)->MATERIALS.forEach((id,b)->{if(id.startsWith("tianheng_"))out.accept(b.get());})).build());
    private static BlockBehaviour.Properties properties(){var c=QianjiCatalog.get();return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(c.strength,c.resistance).sound(SoundType.STONE);}
    private static BlockBehaviour.Properties material(QianjiCatalog.Material m){var p=properties().sound(switch(m.sound()){case "wood"->SoundType.WOOD;case "glass"->SoundType.GLASS;case "grass"->SoundType.GRASS;default->SoundType.STONE;}).lightLevel(s->m.light());if(!m.opaque())p.noOcclusion();if(!m.collides())p.noCollission();return p;}
    public static void register(IEventBus bus){BLOCKS.register(bus);ITEMS.register(bus);TABS.register(bus);ENTITIES.register(bus);}
    private QianjiContent(){}
}

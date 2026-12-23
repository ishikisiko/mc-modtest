package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ForgingMenus {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);
    public static final Supplier<MenuType<ForgingMenu>> TABLE = MENUS.register("forging_table",
            () -> new MenuType<>(ForgingMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<CopperInfusionMenu>> INFUSION = MENUS.register("copper_infusion",
            () -> new MenuType<>(CopperInfusionMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<WorkshopMenu>> WORKSHOP = MENUS.register("forging_workshop",
            () -> new MenuType<>(WorkshopMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<EquipmentInfusionMenu>> EQUIPMENT_INFUSION = MENUS.register("equipment_infusion",
            () -> new MenuType<>(EquipmentInfusionMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<FoundryMenu>> PREPARATION = MENUS.register("forge_preparation",
            () -> new MenuType<>((id,inv)->new FoundryMenu(id,inv,FoundryMenu.Kind.PREPARATION),FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<FoundryMenu>> KILN = MENUS.register("heating_kiln",
            () -> new MenuType<>((id,inv)->new FoundryMenu(id,inv,FoundryMenu.Kind.KILN),FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<FoundryMenu>> ASSEMBLY = MENUS.register("assembly_table",
            () -> new MenuType<>((id,inv)->new FoundryMenu(id,inv,FoundryMenu.Kind.ASSEMBLY),FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<IngotForgeMenu>> INGOTS = MENUS.register("ingot_forge",
            () -> new MenuType<>(IngotForgeMenu::new, FeatureFlags.DEFAULT_FLAGS));
    private ForgingMenus() {}
    public static void register(IEventBus bus) {
        MENUS.register(bus);
        bus.addListener(ForgingMenus::validateIngotRecipes);
    }

    private static void validateIngotRecipes(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> { IngotRecipes.all(); WeaponUpgrade.validate(); com.example.yuanxian.industry.IndustryRules.recipes(); });
    }
}

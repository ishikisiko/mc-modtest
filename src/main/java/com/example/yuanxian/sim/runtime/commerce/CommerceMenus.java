package com.example.yuanxian.sim.runtime.commerce;

import com.example.yuanxian.market.MarketMenu;
import com.example.yuanxian.spiritstone.SpiritStoneBagMenu;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CommerceMenus {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"yuanxian");
    public static final Supplier<MenuType<CommerceMenu>> SHOP=MENUS.register("npc_commerce",()->IMenuTypeExtension.create(CommerceMenu::new));
    public static final Supplier<MenuType<MarketMenu>> MARKET = MENUS.register("market",
            () -> IMenuTypeExtension.create(MarketMenu::new));
    public static final Supplier<MenuType<SpiritStoneBagMenu>> BAG = MENUS.register("spirit_stone_bag",
            () -> IMenuTypeExtension.create(SpiritStoneBagMenu::new));
    public static final Supplier<MenuType<com.example.yuanxian.sim.runtime.economy.EconomyMenu>> ECONOMY = MENUS.register("player_economy", () -> IMenuTypeExtension.create(com.example.yuanxian.sim.runtime.economy.EconomyMenu::new));
    private CommerceMenus() { }
    public static void register(IEventBus bus){MENUS.register(bus);}
}

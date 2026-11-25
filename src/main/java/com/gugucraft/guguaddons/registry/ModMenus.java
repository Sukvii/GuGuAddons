package com.gugucraft.guguaddons.registry;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.menu.ExpeditionCrateMenu;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU,
            GuGuAddons.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<ExpeditionCrateMenu>> EXPEDITION_CRATE = MENUS
            .register("expedition_crate", () -> IMenuTypeExtension.create(ExpeditionCrateMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<com.gugucraft.guguaddons.menu.PermitWorkbenchMenu>> PERMIT_WORKBENCH = MENUS
            .register("permit_workbench", () -> IMenuTypeExtension.create(com.gugucraft.guguaddons.menu.PermitWorkbenchMenu::new));

    private ModMenus() {
    }

    public static void register(IEventBus eventBus) {
        MENUS.register(eventBus);
    }
}

package com.crystaelix.simurail.addon;

import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 烟雾发生器菜单类型注册。
 * Smoke-emitter menu type registration.
 */
public final class SimurailBrakeWeakenerMenus {

	private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU,
			SimurailBrakeWeakener.MOD_ID);

	public static final Supplier<MenuType<SmokeEmitterMenu>> SMOKE_EMITTER = MENUS.register("smoke_emitter",
			() -> IMenuTypeExtension.create(SmokeEmitterMenu::new));

	public static void register(IEventBus modEventBus) {
		MENUS.register(modEventBus);
	}

	private SimurailBrakeWeakenerMenus() {
	}
}

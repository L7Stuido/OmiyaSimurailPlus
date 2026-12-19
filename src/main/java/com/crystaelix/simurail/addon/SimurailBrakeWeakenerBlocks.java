package com.crystaelix.simurail.addon;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 压舱块与烟雾发生器方块注册。
 * Ballast and smoke-emitter block registration.
 */
public final class SimurailBrakeWeakenerBlocks {

	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK,
			SimurailBrakeWeakener.MOD_ID);
	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM,
			SimurailBrakeWeakener.MOD_ID);
	private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,
			SimurailBrakeWeakener.MOD_ID);

	public static final Supplier<Block> BALLAST_8KPG = registerBlock("ballast_8kpg");
	public static final Supplier<Block> BALLAST_16KPG = registerBlock("ballast_16kpg");
	public static final Supplier<Block> BALLAST_32KPG = registerBlock("ballast_32kpg");
	public static final Supplier<Block> BALLAST_64KPG = registerBlock("ballast_64kpg");
	public static final Supplier<CustomGangwayBlock> CUSTOM_GANGWAY = BLOCKS.register("custom_gangway",
			() -> new CustomGangwayBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
					.sound(SoundType.METAL).strength(3.5F)));
	public static final Supplier<BlockEntityType<CustomGangwayBlockEntity>> CUSTOM_GANGWAY_ENTITY =
			BLOCK_ENTITIES.register("custom_gangway", () -> BlockEntityType.Builder.of(
					CustomGangwayBlockEntity::new, CUSTOM_GANGWAY.get()).build(null));

	public static final Supplier<SmokeEmitterBlock> MANUAL_SMOKE_EMITTER = registerEmitter("manual_smoke_emitter", false);
	public static final Supplier<SmokeEmitterBlock> AUTOMATIC_SMOKE_EMITTER = registerEmitter("automatic_smoke_emitter", true);

	public static final Supplier<BlockEntityType<SmokeEmitterBlockEntity>> SMOKE_EMITTER = BLOCK_ENTITIES.register("smoke_emitter",
			() -> BlockEntityType.Builder.of(SmokeEmitterBlockEntity::new,
					MANUAL_SMOKE_EMITTER.get(), AUTOMATIC_SMOKE_EMITTER.get()).build(null));

	public static final Supplier<BlockEntityType<SeatOffsetBlockEntity>> SEAT_OFFSET = BLOCK_ENTITIES.register("seat_offset",
			() -> BlockEntityType.Builder.of(SeatOffsetBlockEntity::new, seatBlocks()).build(null));

	private static Block[] seatBlocks() {
		return BuiltInRegistries.BLOCK.stream().filter(block -> block instanceof SeatBlock).toArray(Block[]::new);
	}

	private static Supplier<Block> registerBlock(String name) {
		Supplier<Block> block = BLOCKS.register(name, () -> new Block(BlockBehaviour.Properties.of()
				.mapColor(MapColor.COLOR_BLACK)
				.sound(SoundType.NETHERITE_BLOCK)
				.requiresCorrectToolForDrops()
				.strength(50.0F, 1200.0F)));
		ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
		return block;
	}

	private static Supplier<SmokeEmitterBlock> registerEmitter(String name, boolean automatic) {
		Supplier<SmokeEmitterBlock> block = BLOCKS.register(name, () -> new SmokeEmitterBlock(
				BlockBehaviour.Properties.of()
						.mapColor(MapColor.COLOR_BLACK)
						.sound(SoundType.NETHERITE_BLOCK)
						.requiresCorrectToolForDrops()
						.strength(50.0F, 1200.0F), automatic));
		ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
		return block;
	}

	public static void register(IEventBus modEventBus) {
		ITEMS.register("custom_gangway", () -> new BlockItem(CUSTOM_GANGWAY.get(), new Item.Properties()));
		BLOCKS.register(modEventBus);
		ITEMS.register(modEventBus);
		BLOCK_ENTITIES.register(modEventBus);
		addToSimurailCreativeSection();
	}

	private static void addToSimurailCreativeSection() {
		ResourceLocation simurailSection = ResourceLocation.fromNamespaceAndPath("simurail", "simurail");
		try {
			Class<?> registrate = Class.forName("dev.simulated_team.simulated.registrate.SimulatedRegistrate");
			Field tabItemsField = registrate.getField("TAB_ITEMS");
			Field itemToSectionField = registrate.getField("ITEM_TO_SECTION");
			@SuppressWarnings("unchecked")
			List<Supplier<Item>> tabItems = (List<Supplier<Item>>)tabItemsField.get(null);
			@SuppressWarnings("unchecked")
			Map<ResourceLocation, ResourceLocation> itemToSection =
					(Map<ResourceLocation, ResourceLocation>)itemToSectionField.get(null);
			addToSimurailCreativeSection("ballast_8kpg", BALLAST_8KPG, simurailSection, tabItems, itemToSection);
			addToSimurailCreativeSection("ballast_16kpg", BALLAST_16KPG, simurailSection, tabItems, itemToSection);
			addToSimurailCreativeSection("ballast_32kpg", BALLAST_32KPG, simurailSection, tabItems, itemToSection);
			addToSimurailCreativeSection("ballast_64kpg", BALLAST_64KPG, simurailSection, tabItems, itemToSection);
			addToSimurailCreativeSection("custom_gangway", CUSTOM_GANGWAY, simurailSection, tabItems, itemToSection);
			addToSimurailCreativeSection("manual_smoke_emitter", MANUAL_SMOKE_EMITTER, simurailSection, tabItems, itemToSection);
			addToSimurailCreativeSection("automatic_smoke_emitter", AUTOMATIC_SMOKE_EMITTER, simurailSection, tabItems, itemToSection);
		}
		catch (ReflectiveOperationException exception) {
			throw new IllegalStateException("Create Simulated creative-tab integration is unavailable", exception);
		}
	}

	private static void addToSimurailCreativeSection(String name, Supplier<? extends Block> block, ResourceLocation section,
			List<Supplier<Item>> tabItems, Map<ResourceLocation, ResourceLocation> itemToSection) {
		tabItems.add(() -> block.get().asItem());
		itemToSection.put(SimurailBrakeWeakener.id(name), section);
	}

	private SimurailBrakeWeakenerBlocks() {
	}
}

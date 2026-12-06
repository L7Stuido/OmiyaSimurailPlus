package com.crystaelix.simurail.addon;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

import com.crystaelix.simurail.api.bogey.BogeyPropertyOverrides;
import com.crystaelix.simurail.api.bogey.BogeyType;
import com.crystaelix.simurail.api.bogey.menu.BogeyCategory;
import com.crystaelix.simurail.api.bogey.menu.BogeyEntry;
import com.crystaelix.simurail.api.bogey.menu.BogeyEntryCategory;
import com.crystaelix.simurail.api.bogey.menu.BogeyMenuManager;
import com.crystaelix.simurail.api.bogey.menu.BogeyParentCategory;
import com.crystaelix.simurail.api.track.TrackTypeEntries;
import com.railwayteam.railways.registry.CRTrackMaterials.CRTrackType;
import com.simibubi.create.content.trains.bogey.BogeySizes;
import com.simibubi.create.content.trains.bogey.BogeySizes.BogeySize;
import com.simibubi.create.content.trains.bogey.BogeyStyle;

import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

/**
 * 可选 create_bb：把 Omiya 驱动样式送进独立 Simurail 菜单。
 * Optional create_bb: add Omiya driver styles to a separate Simurail menu.
 * Reflection keeps this compiling against both the released jar and API v2.
 */
final class SimurailOmiyaCompat {

	private static final Logger LOGGER = LogUtils.getLogger();
	private static final List<String> FAMILY_ORDER = List.of(
			"walschaerts", "gearless", "pistonless", "rodless", "scotch_yoke", "other");
	private static final List<String> VARIANT_ORDER = List.of("long", "short", "default");
	private static final List<String> SIZE_ORDER = List.of(
			"intermediate", "giant", "narrow_standard", "narrow_large",
			"narrow_intermediate", "narrow_ultra_small");
	private static final String API_CLASS = "com.weido.create_bb.api.OmiyaBogeyCompatibility";

	private SimurailOmiyaCompat() {}

	static void register(IEventBus modEventBus) {
		modEventBus.addListener(SimurailOmiyaCompat::onCommonSetup);
	}

	private static void onCommonSetup(FMLCommonSetupEvent event) {
		event.enqueueWork(SimurailOmiyaCompat::registerPhysicalBogeys);
	}

	private static void registerPhysicalBogeys() {
		try {
			Class<?> api = Class.forName(API_CLASS);
			int version = ((Number)api.getField("API_VERSION").get(null)).intValue();
			if(version < 2) {
				LOGGER.warn("Skipping Omiya B&B compatibility: API version {} is older than 2", version);
				return;
			}

			Map<ResourceLocation, String> omiyaSizes = new LinkedHashMap<>();
			for(Object size : asIterable(invokeStatic(api, "driverWheelSizes"))) {
				ResourceLocation id = asResourceLocation(value(size, "id"));
				String folder = asString(value(size, "modelFolder"));
				if(id != null && folder != null && !folder.isBlank()) omiyaSizes.put(id, folder);
			}

			Map<String, Map<String, Map<String, List<BogeyEntry>>>> entries = new LinkedHashMap<>();
			for(Object metadata : asIterable(invokeStatic(api, "physicalBogieStyles"))) {
				ResourceLocation styleId = asResourceLocation(value(metadata, "styleId"));
				if(styleId == null) continue;
				Optional<?> resolved = asOptional(invokeStatic(api, "resolvePhysicalBogieStyle", styleId));
				if(resolved.isEmpty() || !(resolved.get() instanceof BogeyStyle style)) {
					LOGGER.warn("Skipping unresolved Omiya physical style {}", styleId);
					continue;
				}

				for(Object sizeIdValue : asIterable(value(metadata, "selectableSizeIds"))) {
					ResourceLocation sizeId = asResourceLocation(sizeIdValue);
					String sizeKey = sizeId == null ? null : omiyaSizes.get(sizeId);
					if(sizeKey == null) continue;
					BogeySize size = sizeId == null ? null : BogeySizes.all().get(sizeId);
					if(size == null || !style.validSizes().contains(size)) continue;

					boolean narrowOnly = asBoolean(invokeStatic(api, "isNarrowGaugeOnly", size));
					if(narrowOnly && TrackTypeEntries.getEntry(CRTrackType.NARROW_GAUGE).trackType() != CRTrackType.NARROW_GAUGE) continue;

					BogeyType type;
					try {
						type = new BogeyType(style, size);
					}
					catch(RuntimeException exception) {
						LOGGER.warn("Skipping Omiya style/size pair {}/{}", styleId, sizeId, exception);
						continue;
					}
					if(type.block() == null) continue;
					OptionalDouble wheelbase = asOptionalDouble(invokeStatic(api, "nativeWheelbase", style, size));
					if(wheelbase.isPresent() && Double.isFinite(wheelbase.getAsDouble()) && wheelbase.getAsDouble() > 0) {
						setWheelbaseOverride(type, wheelbase.getAsDouble());
					}

					String family = family(styleId);
					String variant = variant(family, styleId);
					entries.computeIfAbsent(family, ignored -> new LinkedHashMap<>())
							.computeIfAbsent(variant, ignored -> new LinkedHashMap<>())
							.computeIfAbsent(sizeKey, ignored -> new ArrayList<>())
							.add(new BogeyEntry(entryId(styleId, sizeId),
									Component.translatable("simurail_bogey_entry.simurail_omiya",
											Component.translatable("create_bb.bogies.style." + styleId.getPath()),
											Component.translatable("simurail_bogey_category.simurail_omiya.size." + sizeKey)),
									type));
				}
			}

			List<BogeyCategory<?>> categories = categories(entries);
			if(!categories.isEmpty()) {
				BogeyMenuManager.addBogeyCategory(new BogeyParentCategory(
						Component.translatable("simurail_bogey_category.simurail_omiya"), categories));
				LOGGER.info("Registered {} Omiya B&B physical bogey entries", entryCount(entries));
			}
		}
		catch(ClassNotFoundException exception) {
			LOGGER.debug("Omiya B&B API not present; skipping optional integration");
		}
		catch(LinkageError | ReflectiveOperationException | RuntimeException exception) {
			LOGGER.warn("Omiya B&B compatibility disabled because its optional API is unavailable", exception);
		}
	}

	private static Object invokeStatic(Class<?> type, String name, Object... args)
			throws ReflectiveOperationException {
		for(Method method : type.getMethods()) {
			if(!method.getName().equals(name) || !java.lang.reflect.Modifier.isStatic(method.getModifiers())
					|| method.getParameterCount() != args.length) continue;
			try {
				return method.invoke(null, args);
			}
			catch(IllegalArgumentException ignored) {
				// Try another overload.
			}
			catch(InvocationTargetException exception) {
				Throwable cause = exception.getCause();
				if(cause instanceof RuntimeException runtime) throw runtime;
				if(cause instanceof Error error) throw error;
				throw exception;
			}
		}
		throw new NoSuchMethodException(type.getName() + "." + name);
	}

	private static Object value(Object object, String name) throws ReflectiveOperationException {
		if(object == null) return null;
		try {
			return object.getClass().getMethod(name).invoke(object);
		}
		catch(NoSuchMethodException ignored) {
			if(object.getClass().isRecord()) {
				for(RecordComponent component : object.getClass().getRecordComponents()) {
					if(component.getName().equals(name)) return component.getAccessor().invoke(object);
				}
			}
			throw ignored;
		}
	}

	private static Iterable<?> asIterable(Object value) {
		if(value instanceof Iterable<?> iterable) return iterable;
		if(value instanceof Object[] array) return List.of(array);
		return List.of();
	}

	private static Optional<?> asOptional(Object value) {
		return value instanceof Optional<?> optional ? optional : Optional.empty();
	}

	private static OptionalDouble asOptionalDouble(Object value) {
		if(value instanceof OptionalDouble optional) return optional;
		if(value instanceof Number number) return OptionalDouble.of(number.doubleValue());
		return OptionalDouble.empty();
	}

	private static boolean asBoolean(Object value) { return value instanceof Boolean b && b; }

	/**
	 * Simurail renamed this override between the 0901 and API-v2 development
	 * jars.  Keep the optional integration binary-compatible with both names;
	 * the reflective call also means an older Simurail simply keeps its native
	 * wheel spacing when neither method is present.
	 */
	private static void setWheelbaseOverride(BogeyType type, double wheelbase)
			throws ReflectiveOperationException {
		for(String methodName : List.of("setVisualAxleSpacingOverride", "setAxleSpacingOverride",
				"setWheelSpacingOverride")) {
			try {
				Method method = BogeyPropertyOverrides.class.getMethod(methodName, BogeyType.class, double.class);
				method.invoke(null, type, wheelbase);
				return;
			}
			catch(NoSuchMethodException ignored) {
				// Try the name used by the next Simurail API generation.
			}
		}
		throw new NoSuchMethodException("No wheel-spacing override method in BogeyPropertyOverrides");
	}

	private static String asString(Object value) { return value instanceof String s ? s : null; }
	private static ResourceLocation asResourceLocation(Object value) { return value instanceof ResourceLocation id ? id : null; }

	private static List<BogeyCategory<?>> categories(Map<String, Map<String, Map<String, List<BogeyEntry>>>> entries) {
		List<BogeyCategory<?>> families = new ArrayList<>();
		for(String family : orderedKeys(entries, FAMILY_ORDER)) {
			List<BogeyCategory<?>> variants = new ArrayList<>();
			for(String variant : orderedKeys(entries.get(family), VARIANT_ORDER)) {
				List<BogeyCategory<?>> sizes = sizeCategories(entries.get(family).get(variant));
				if(sizes.isEmpty()) continue;
				if("default".equals(variant)) variants.addAll(sizes);
				else variants.add(new BogeyParentCategory(Component.translatable(
						"simurail_bogey_category.simurail_omiya." + family + "." + variant), sizes));
			}
			if(!variants.isEmpty()) families.add(new BogeyParentCategory(Component.translatable(
					"simurail_bogey_category.simurail_omiya." + family), variants));
		}
		return families;
	}

	private static List<BogeyCategory<?>> sizeCategories(Map<String, List<BogeyEntry>> entries) {
		List<BogeyCategory<?>> sizes = new ArrayList<>();
		for(String size : orderedKeys(entries, SIZE_ORDER)) {
			List<BogeyEntry> children = entries.get(size);
			if(children != null && !children.isEmpty()) sizes.add(new BogeyEntryCategory(Component.translatable(
					"simurail_bogey_category.simurail_omiya.size." + size), children));
		}
		return sizes;
	}

	private static List<String> orderedKeys(Map<String, ?> entries, List<String> preferredOrder) {
		List<String> ordered = new ArrayList<>();
		for(String key : preferredOrder) if(entries.containsKey(key)) ordered.add(key);
		entries.keySet().stream().filter(key -> !ordered.contains(key)).sorted().forEach(ordered::add);
		return ordered;
	}

	private static int entryCount(Map<String, Map<String, Map<String, List<BogeyEntry>>>> entries) {
		return entries.values().stream().flatMap(variants -> variants.values().stream())
				.flatMap(sizes -> sizes.values().stream()).mapToInt(List::size).sum();
	}

	private static String family(ResourceLocation styleId) {
		String path = styleId.getPath();
		if(path.contains("walschaerts")) return "walschaerts";
		if(path.contains("pistonless")) return "pistonless";
		if(path.contains("rodless")) return "rodless";
		if(path.contains("scotch_yoke")) return "scotch_yoke";
		return path.endsWith("_long") || path.endsWith("_short") ? "gearless" : "other";
	}

	private static String variant(String family, ResourceLocation styleId) {
		if(!"walschaerts".equals(family) && !"gearless".equals(family)) return "default";
		return styleId.getPath().endsWith("_short") ? "short" : "long";
	}

	private static ResourceLocation entryId(ResourceLocation styleId, ResourceLocation sizeId) {
		return SimurailBrakeWeakener.id("omiya/" + path(styleId) + "/" + path(sizeId));
	}

	private static String path(ResourceLocation id) {
		return (id.getNamespace() + "_" + id.getPath()).replace('/', '_');
	}
}

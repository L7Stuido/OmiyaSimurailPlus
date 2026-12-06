package com.crystaelix.simurail.addon;

import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

final class BogeyBlueprintNbtTest {
	@Test
	void blueprintCopyDropsSourceContactsButPreservesOptionsAndOriginal() {
		CompoundTag original = legacyBlueprint();
		CompoundTag before = original.copy();
		CompoundTag copy = BogeyBlueprintNbt.forBlueprint(original);
		assertEquals(before, original, "Saving a blueprint must not mutate the live save data");
		assertNotSame(original, copy);
		assertSanitized(copy, original);
	}

	@Test
	void oldBlueprintIsSanitizedOnLoadAndRepeatedCallsAreIdempotent() {
		CompoundTag old = legacyBlueprint();
		CompoundTag before = old.copy();
		BogeyBlueprintNbt.preparePaste(old);
		assertSanitized(old, before);
		CompoundTag once = old.copy();
		BogeyBlueprintNbt.preparePaste(old);
		assertEquals(once, old);
	}

	@Test
	void absentDefaultNbtIsSupported() {
		assertNull(BogeyBlueprintNbt.forBlueprint(null));
	}

	@Test
	void ordinaryBogeysAlsoDropSourceContacts() {
		CompoundTag ordinary = legacyBlueprint();
		ordinary.remove("options");
		CompoundTag original = ordinary.copy();
		BogeyBlueprintNbt.preparePaste(ordinary);
		assertSanitized(ordinary, original);
	}

	@Test
	void fullyFreeBogeyWithoutAxleCountIsAlsoRecovered() {
		CompoundTag tag = legacyBlueprint();
		CompoundTag extra = tag.getCompound("options").getCompound("type").getCompound("extra");
		extra.remove("free_axle_count");
		extra.putInt(FreeBogeyCompat.ANIMATED, 1);
		BogeyBlueprintNbt.preparePaste(tag);
		assertTrue(tag.getBoolean(BogeyBlueprintNbt.PASTED));
		assertFalse(tag.contains("axle_front"));
	}

	private static CompoundTag legacyBlueprint() {
		CompoundTag tag = new CompoundTag();
		CompoundTag extra = new CompoundTag();
		extra.putInt("free_axle_count", 4);
		extra.putInt("free_axle_spacing", 32);
		extra.putString("model", "test-model");
		CompoundTag options = new CompoundTag();
		CompoundTag type = new CompoundTag();
		type.put("extra", extra);
		options.put("type", type);
		tag.put("options", options);
		tag.putInt("simurail_inertia_size", 300);
		tag.putString("connection_front", "preserved");
		for(String key : new String[]{"pivot", "pivot_offset", "pivot_rot", "axle_front", "axle_back"}) {
			CompoundTag stale = new CompoundTag();
			stale.putString("segment", "source-location");
			stale.putBoolean("y_fixed", true);
			stale.putBoolean("z_fixed", true);
			tag.put(key, stale);
		}
		tag.putDouble("visual_speed", 15);
		return tag;
	}

	private static void assertSanitized(CompoundTag clean, CompoundTag original) {
		for(String key : new String[]{"pivot", "pivot_offset", "pivot_rot", "axle_front", "axle_back", "visual_speed"}) {
			assertFalse(clean.contains(key), key);
		}
		assertTrue(clean.getBoolean(BogeyBlueprintNbt.PASTED));
		assertEquals(original.getCompound("options"), clean.getCompound("options"));
		assertEquals(300, clean.getInt("simurail_inertia_size"));
		assertEquals("preserved", clean.getString("connection_front"));
	}
}

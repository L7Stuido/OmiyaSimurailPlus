package com.crystaelix.simurail.addon;

import net.minecraft.nbt.CompoundTag;

/** Only used by the physics-bogey Photomancy mapper, never world saves. */
public final class BogeyBlueprintNbt {
	public static final String PASTED = "simurail_bogey_pasted";
	public static final String MAPPED_PIVOT = "omiya_blueprint_mapped_pivot";

	private BogeyBlueprintNbt() {}

	public static CompoundTag forBlueprint(CompoundTag original) {
		if(original == null) return null;
		CompoundTag copy = original.copy();
		preparePaste(copy);
		return copy;
	}

	public static void preparePaste(CompoundTag tag) {
		// Contacts and auxiliary bodies belong to the source location.
		// Retain options/extra, model data, inertia and connections.
		tag.remove("pivot");
		tag.remove(MAPPED_PIVOT);
		tag.remove("pivot_offset");
		tag.remove("pivot_rot");
		tag.remove("axle_front");
		tag.remove("axle_back");
		tag.remove("visual_speed");
		// read() can run before setLevel() or afterLoadBlockEntity().
		tag.putBoolean(PASTED, true);
	}
}

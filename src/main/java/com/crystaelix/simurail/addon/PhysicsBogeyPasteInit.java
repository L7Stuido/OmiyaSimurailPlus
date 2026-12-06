package com.crystaelix.simurail.addon;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.nbt.CompoundTag;

/**
 * Photomancy/蓝图粘贴后强制按已加载 extra 重新初始化转向架。
 * Re-init a bogey from already-loaded extra after Photomancy/schematic paste.
 */
public interface PhysicsBogeyPasteInit {
	long simurail$lastGameTick();

	void simurail$reinitializeFromNbt();

	/** Final validated pivot reference, after every blueprint block entity has loaded. */
	void simurail$restoreBlueprintPivot(CompoundTag mappedPivot);

	void simurail$ensureRecovery(boolean pasted);

	/** Only called before the sub-level iterates its physics actors. */
	void simurail$prepareRecovery(ServerSubLevel subLevel, RigidBodyHandle handle, double timeStep);

	boolean simurail$needsRecovery();

	boolean simurail$hasValidPhysics();

	boolean simurail$discardStalePhysics(ServerSubLevel subLevel);
}

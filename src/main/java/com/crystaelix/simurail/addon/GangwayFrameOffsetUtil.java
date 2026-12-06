package com.crystaelix.simurail.addon;

import java.util.LinkedHashSet;
import java.util.Set;

import com.crystaelix.simurail.content.gangway_frame.GangwayFrame;
import net.minecraft.world.level.Level;
import org.joml.Vector3d;

/**
 * 按连接图收集风挡并统一写入偏移。
 * Collect connected gangway frames and apply one shared offset.
 */
public final class GangwayFrameOffsetUtil {

	private GangwayFrameOffsetUtil() {}

	public static Set<GangwayFrame> collect(GangwayFrame clicked, Level level) {
		Set<GangwayFrame> frames = new LinkedHashSet<>();
		frames.add(clicked);
		if(level != null) {
			frames.addAll(clicked.getNeighbors(level, 15));
		}
		return frames;
	}

	public static void setOffset(GangwayFrame clicked, Level level, double x, double y, double z) {
		for(GangwayFrame frame : collect(clicked, level)) {
			if(frame instanceof GangwayFrameOffset offset) {
				offset.simurail$setGangwayOffset(x, y, z);
			}
		}
	}

	/**
	 * Uses the same anchor as Simurail's native 1023 connection search, including
	 * the entity's offset injection and every GangwayFrameShape implementation.
	 */
	public static Vector3d connectionCenter(GangwayFrame frame, Vector3d destination) {
		return frame.getGangwayAnchor(destination);
	}

}

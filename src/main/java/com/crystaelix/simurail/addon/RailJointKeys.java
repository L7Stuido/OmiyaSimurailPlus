package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.api.track.TrackSegment;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;

import net.minecraft.world.phys.Vec3;

/**
 * 无向轨道边与节点身份。只有两条边共享一个节点才算过缝；
 * 离开节点和进入下一段是同一次穿越。
 * Undirected edge/node identity. A joint exists only when two edges share a node;
 * leaving a node and entering the next edge is one crossing.
 */
public final class RailJointKeys {

	private static final int SNAP = 8;

	private RailJointKeys() {}

	public static Object of(TrackSegment segment) {
		if(segment == null) {
			return null;
		}
		TrackNodeLocation start = segment.edgeStart();
		TrackNodeLocation end = segment.edgeEnd();
		if(start == null || end == null) {
			return null;
		}
		return new EdgeKey(node(start), node(end));
	}

	public static Object jointNode(Object previousEdge, Object currentEdge) {
		if(!(previousEdge instanceof EdgeKey previous) || !(currentEdge instanceof EdgeKey current)) {
			return null;
		}
		NodeKey shared = null;
		int matches = 0;
		if(close(previous.a, current.a) || close(previous.a, current.b)) {
			shared = previous.a;
			matches++;
		}
		if(close(previous.b, current.a) || close(previous.b, current.b)) {
			shared = previous.b;
			matches++;
		}
		return matches == 1 ? shared : null;
	}

	public static boolean sameNode(Object left, Object right) {
		return left instanceof NodeKey a && right instanceof NodeKey b && close(a, b);
	}

	private static boolean close(NodeKey left, NodeKey right) {
		return left.equals(right);
	}

	private static NodeKey node(TrackNodeLocation location) {
		Vec3 pos = location.getLocation();
		return new NodeKey(Math.round(pos.x * SNAP), Math.round(pos.y * SNAP),
				Math.round(pos.z * SNAP), location.dimension);
	}

	private record NodeKey(long x, long y, long z, Object dim) {}

	private record EdgeKey(NodeKey a, NodeKey b) {

		@Override
		public boolean equals(Object obj) {
			if(this == obj) {
				return true;
			}
			if(!(obj instanceof EdgeKey other)) {
				return false;
			}
			return close(a, other.a) && close(b, other.b) || close(a, other.b) && close(b, other.a);
		}

		@Override
		public int hashCode() {
			return a.hashCode() + b.hashCode();
		}
	}
}

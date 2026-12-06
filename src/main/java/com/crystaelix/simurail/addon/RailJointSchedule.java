package com.crystaelix.simurail.addon;

import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.DoubleSupplier;

/**
 * One crossing per leading physical axle; visual axle sounds follow distance.
 * Synchronized because physics callbacks produce events and block ticks play them.
 */
public final class RailJointSchedule<K> {

	public static final double MIN_SPEED = 0.2D;
	private static final double REARM_DISTANCE = 0.5D;
	private static final double EPSILON = 1E-8;
	private final PriorityQueue<Double> clicks = new PriorityQueue<>();
	private final Map<K, Double> recentJoints = new HashMap<>();
	private int mode = PhysicsBogeyRailJoint.MODE_OFF;
	private int direction;
	private double distance;
	private double seamlessDistance;
	private double seamlessThreshold;
	private int readyClicks;

	public synchronized void setMode(int mode) {
		int next = PhysicsBogeyRailJoint.clampMode(mode);
		if(this.mode != next) {
			this.mode = next;
			reset();
		}
	}

	public synchronized void reset() {
		clicks.clear();
		recentJoints.clear();
		direction = 0;
		distance = 0;
		seamlessDistance = 0;
		seamlessThreshold = 0;
		readyClicks = 0;
	}

	/** Advance before axle track callbacks, so newly detected joints start at this position. */
	public synchronized int advance(double speed, double seconds, double spacing, DoubleSupplier random) {
		if(mode == PhysicsBogeyRailJoint.MODE_OFF || !moving(speed)
				|| !Double.isFinite(seconds) || seconds <= 0) {
			return 0;
		}
		updateDirection(speed);
		double travelled = Math.abs(speed) * seconds;
		if(!Double.isFinite(travelled)) {
			return 0;
		}
		distance += travelled;
		recentJoints.values().removeIf(at -> distance - at > REARM_DISTANCE);
		if(mode == PhysicsBogeyRailJoint.MODE_SEAMED) {
			collectDueClicks();
			return 0;
		}
		spacing = Double.isFinite(spacing) && spacing > 0 ? spacing : 1;
		if(seamlessThreshold == 0) {
			seamlessThreshold = randomSpacing(spacing, random);
		}
		seamlessDistance += travelled;
		int joints = 0;
		while(seamlessDistance + EPSILON >= seamlessThreshold) {
			seamlessDistance = Math.max(0, seamlessDistance - seamlessThreshold);
			seamlessThreshold = randomSpacing(spacing, random);
			readyClicks++;
			joints++;
		}
		return joints;
	}

	public synchronized boolean cross(K joint, boolean logicalFront, double speed, double[] axlePositions) {
		if(mode != PhysicsBogeyRailJoint.MODE_SEAMED || joint == null || !moving(speed)
				|| logicalFront != (speed > 0) || axlePositions.length == 0) {
			return false;
		}
		for(double position : axlePositions) {
			if(!Double.isFinite(position)) {
				return false;
			}
		}
		updateDirection(speed);
		Double previous = recentJoints.get(joint);
		if(previous != null && distance - previous <= REARM_DISTANCE) {
			return false;
		}
		recentJoints.put(joint, distance);
		double leading = Double.NEGATIVE_INFINITY;
		for(double position : axlePositions) {
			leading = Math.max(leading, position * direction);
		}
		for(double position : axlePositions) {
			clicks.add(distance + leading - position * direction);
		}
		collectDueClicks();
		return true;
	}

	/** Stopping drops already due audio but keeps axes that have not yet reached the joint. */
	public synchronized int drainReady(double speed) {
		int result = mode != PhysicsBogeyRailJoint.MODE_OFF && moving(speed)
				&& direction == (speed > 0 ? 1 : -1) ? readyClicks : 0;
		readyClicks = 0;
		return result;
	}

	private void updateDirection(double speed) {
		int next = speed > 0 ? 1 : -1;
		if(direction != 0 && direction != next) {
			reset();
		}
		direction = next;
	}

	private void collectDueClicks() {
		while(!clicks.isEmpty() && clicks.peek() <= distance + EPSILON) {
			clicks.remove();
			readyClicks++;
		}
	}

	private static double randomSpacing(double spacing, DoubleSupplier random) {
		double sample = random.getAsDouble();
		return spacing * (0.65D + (Double.isFinite(sample) ? Math.clamp(sample, 0, 1) : 0.5D) * 0.7D);
	}

	private static boolean moving(double speed) {
		return Double.isFinite(speed) && Math.abs(speed) >= MIN_SPEED;
	}
}

package com.crystaelix.simurail.addon.client.bbmodel;

import com.crystaelix.simurail.addon.SteamWheel;
import java.util.HashMap;
import java.util.Map;

/** C57 1, drawing coordinates (Z,Y) in BB units. +Z points towards the cab.
 * The bind pose is forward gear at zero crank angle. */
final class C571Gear {
    private record Pin(double z, double y) {
        Pin offset(double dz, double dy) { return new Pin(z + dz, y + dy); }
        Pin spin(double dz, double dy, double angle) {
            double c = Math.cos(angle), s = Math.sin(angle);
            return offset(c * dz - s * dy, s * dz + c * dy);
        }
        double angle(Pin end) { return Math.atan2(end.y - y, end.z - z); }
        Pin joint(Pin other, double radius, double length) {
            double dz = other.z - z, dy = other.y - y;
            double d = Math.hypot(dz, dy);
            double along = (radius * radius - length * length + d * d) / (2 * d);
            double height = Math.sqrt(Math.max(0, radius * radius - along * along));
            return offset((along * dz + height * dy) / d, (along * dy - height * dz) / d);
        }
    }

    record Transform(float y, float z, float rx) {
        static Transform spin(double turns) { return new Transform(0, 0, (float)(-360 * turns)); }
    }

    private static final Pin CENTER = new Pin(125, 15.73569);
    private static final Pin PIVOT = new Pin(91, 30.55);
    private static final Pin SHAFT = new Pin(95, 44);
    private static final double CHORD = 2 * Math.asin(9.15 * 0.42 / 60);
    private static final Side LEFT = solve(0, 1);
    private static final Side RIGHT = solve(-Math.PI / 2, 1);
    private record Side(Pin crank, Pin eccentric, Pin foot, Pin cross, Pin drop, Pin block, Pin top,
                        Pin valve, Pin bottom, Pin hanger, Pin arm, Pin reach, Pin screw, double tangent) {}

    private static Side solve(double theta, double u) {
        Pin crank = CENTER.spin(-2.00115, 5.01024, theta);
        Pin eccentric = CENTER.spin(-3.45867, -1.25696, theta);
        Pin foot = PIVOT.joint(eccentric, 9.15, 34);
        double tilt = Math.atan2(foot.z - PIVOT.z, PIVOT.y - foot.y);
        Pin cross = new Pin(crank.z - horizontal(53.1, crank.y - 16.4), 16.4);
        Pin drop = new Pin(cross.z, 14.6);
        double angle = u * CHORD;
        Pin block = PIVOT.spin(30 * (Math.cos(angle) - 1), -30 * Math.sin(angle), tilt + CHORD / 2);
        double tangent = tilt + CHORD / 2 - angle - Math.PI / 2;

        // Close the combination lever against the 12.1 BB union link and the horizontal valve guide.
        double lo = -1.3, hi = 1.3;
        double topY = 0, topZ = 0, valveZ = 0, bottomZ = 0, bottomY = 0;
        for (int i = 0; i < 30; i++) {
            double a = (lo + hi) / 2;
            double sin = Math.sin(a), cos = Math.cos(a);
            topY = 25.5 + 2.5 * cos;
            topZ = block.z - horizontal(30, topY - block.y);
            valveZ = topZ - 2.5 * sin;
            bottomZ = valveZ - 12.8 * sin;
            bottomY = 25.5 - 12.8 * cos;
            if (Math.hypot(bottomZ - drop.z, bottomY - drop.y) < 12.1) lo = a;
            else hi = a;
        }
        Pin top = new Pin(topZ, topY);
        Pin valve = new Pin(valveZ, 25.5);
        Pin bottom = new Pin(bottomZ, bottomY);
        Pin hanger = block.offset((topZ - block.z) * .24, (topY - block.y) * .24);
        Pin arm = SHAFT.joint(hanger, 11.2, 12.3);
        Pin reach = SHAFT.spin(0, -5.6, arm.angle(SHAFT));
        Pin screw = new Pin(reach.z + horizontal(111, 41.2 - reach.y), 41.2);
        return new Side(crank, eccentric, foot, cross, drop, block, top, valve, bottom, hanger, arm, reach, screw, tangent);
    }

    private static double horizontal(double length, double dy) { return Math.sqrt(length * length - dy * dy); }

    private static Transform motion(Pin rest, Pin current, double delta) {
        return new Transform((float)(current.y - rest.y), (float)(current.z - rest.z),
                (float)Math.toDegrees(Math.IEEEremainder(delta, 2 * Math.PI)));
    }

    private static Transform link(Pin start, Pin end, Pin a, Pin b) {
        return motion(start, a, start.angle(end) - a.angle(b));
    }

    private static void side(Map<String, Transform> result, String prefix, Side ref, Side p) {
        result.put(prefix + "联动杆", motion(ref.crank, p.crank, 0));
        result.put(prefix + "主连杆", link(ref.cross, ref.crank, p.cross, p.crank));
        result.put(prefix + "十字头与活塞杆", motion(ref.cross, p.cross, 0));
        result.put(prefix + "偏心杆", link(ref.foot, ref.eccentric, p.foot, p.eccentric));
        result.put(prefix + "月牙摇臂", link(PIVOT, ref.foot, PIVOT, p.foot));
        result.put(prefix + "半径杆", link(ref.block, ref.top, p.block, p.top));
        result.put(prefix + "组合杆", link(ref.valve, ref.top, p.valve, p.top));
        result.put(prefix + "十字头联杆", link(ref.drop, ref.bottom, p.drop, p.bottom));
        result.put(prefix + "阀杆", motion(ref.valve, p.valve, 0));
        result.put(prefix + "槽内滑块", motion(ref.block, p.block, ref.tangent - p.tangent));
        result.put(prefix + "吊杆", link(ref.hanger, ref.arm, p.hanger, p.arm));
        result.put(prefix + "提升臂", link(SHAFT, ref.arm, SHAFT, p.arm));
    }

    static Map<String, Transform> sample(SteamWheel.Frame frame) {
        var result = new HashMap<String, Transform>(40);
        double angle = frame.turns() * Math.PI * 2;
        Side left = solve(angle, frame.travel());
        Side right = solve(angle - Math.PI / 2, frame.travel());
        Transform turn = Transform.spin(frame.turns());
        result.put("动轴 1", turn);
        result.put("动轴 2", turn);
        result.put("动轴 3", turn);
        result.put("从轮", Transform.spin(frame.rolling()));
        side(result, "左侧 ", LEFT, left);
        side(result, "右侧 ", RIGHT, right);
        result.put("贯通提升轴", result.get("左侧 提升臂"));
        result.put("左侧 换向拉杆", link(LEFT.reach, LEFT.screw, left.reach, left.screw));
        return result;
    }
}

package jp.omiyalab.osp.api;

import com.crystaelix.simurail.addon.PhysicsBogeyTrackRecovery;
import com.crystaelix.simurail.api.math.Frame3d;
import com.crystaelix.simurail.api.track.TrackSegment;
import com.crystaelix.simurail.api.track.TrackTypeOverrides;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyAxle;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.track.TrackSegmentHelper;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.joml.Vector3d;

/** A route belongs to one placement, never to a world coordinate or an existing train. */
public final class PlacementRails {
    private final ServerLevel level;
    private final JsonObject anchor = new JsonObject();
    private final JsonArray cars;
    private final List<Mount> mounts = new ArrayList<>();
    private Vector3d previous;
    private double station;
    private UUID graph;

    public PlacementRails(ServerLevel level, JsonObject spec) {
        this.level = level;
        cars = spec.getAsJsonArray("cars");
        for (String key : List.of("x", "y", "z", "dx", "dz")) anchor.add(key, spec.get(key));
    }

    private record Mount(PhysicsBogeyBlockEntity bogey, Contact first, Contact second, double station) {}
    private record Target(String edge, Vector3d position) {}

    // Always walk from the original anchor. Picking the nearest rail at a switch
    // tip can resolve two points less than a millimetre apart onto different exits.
    private JsonArray sample(JsonArray distances, String label) {
        anchor.add("distances", distances);
        try {
            var api = Class.forName("com.omiyaplus.railx.api.ConsistRailPath");
            String raw = (String) api.getMethod("sample", Level.class, String.class).invoke(null, level, anchor.toString());
            var result = JsonParser.parseString(raw).getAsJsonObject();
            if (!result.get("ok").getAsBoolean()) throw new IllegalStateException(label + " " + result.get("error").getAsString());
            UUID current = UUID.fromString(result.get("graph").getAsString());
            if (graph != null && !graph.equals(current)) throw new IllegalStateException(label + " 放车期间轨网已切换");
            graph = current;
            return result.getAsJsonArray("points");
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(label + " 无法回读锁定进路", ex);
        }
    }

    private static Vector3d vector(JsonObject point, String prefix) {
        return new Vector3d(point.get(prefix + "x").getAsDouble(), point.get(prefix + "y").getAsDouble(),
                point.get(prefix + "z").getAsDouble());
    }

    private static Target target(JsonArray points, int index) {
        var point = points.get(index).getAsJsonObject();
        return new Target(point.get("edge").getAsString(), vector(point, ""));
    }

    private static void offsets(JsonArray distances, double station, PhysicsBogeyBlockEntity bogey) {
        double half = bogey.getOptions().type.logicalAxleSpacing() * 0.5;
        distances.add(-station + half);
        distances.add(-station - half);
    }

    public void register(UUID id, int slot) {
        var car = ConsistHooks.Car.scan(level, id, false);
        if (car == null || car.bogeys().isEmpty()) throw new IllegalStateException("第 " + slot + " 车缺少走行架");
        var order = Comparator.comparingInt((PhysicsBogeyBlockEntity b) -> b.getBlockPos().getZ())
                .thenComparingInt(b -> b.getBlockPos().getX());
        var spec = cars.get(slot - 1).getAsJsonObject();
        car.bogeys().sort(spec.has("reverse") && spec.get("reverse").getAsBoolean() ? order.reversed() : order);
        for (int i = 0; i < car.bogeys().size(); i++) {
            var bogey = car.bogeys().get(i);
            String label = "第 " + slot + " 车 第 " + (i + 1) + " 架";
            var center = car.body().logicalPose().transformPosition(bogey.getBlockPos().getCenter());
            var pos = new Vector3d(center.x, center.y, center.z);
            if (previous != null) station += previous.distance(pos);
            previous = pos;
            // Correct the chord estimate along the sampled tangent, including cant.
            JsonArray near = new JsonArray();
            near.add(-station);
            var point = sample(near, label + " 双轴").get(0).getAsJsonObject();
            var pivot = vector(point, "").fma(13.0 / 16, vector(point, "u"));
            station += pivot.sub(pos).dot(vector(point, "d"));
            JsonArray distances = new JsonArray();
            offsets(distances, station, bogey);
            JsonArray points = sample(distances, label + " 双轴");
            var head = target(points, 0);
            var tail = target(points, 1);
            var first = new Contact(id, graph, head, tail, label + " 轴 1");
            var second = new Contact(id, graph, head, tail, label + " 轴 2");
            mounts.add(new Mount(bogey, first, second, station));
            ((PhysicsBogeyTrackRecovery) bogey.getAxle(true)).simurail$bindRail(first);
            ((PhysicsBogeyTrackRecovery) bogey.getAxle(false)).simurail$bindRail(second);
        }
    }

    public void verify() {
        for (var m : mounts) {
            var distances = new JsonArray();
            offsets(distances, m.station, m.bogey);
            var points = sample(distances, m.first.label + " / 2");
            if (!m.first.head.edge.equals(target(points, 0).edge) || !m.first.tail.edge.equals(target(points, 1).edge)) {
                throw new IllegalStateException(m.first.label + " / 2 放车期间进路改变");
            }
            if (m.bogey.isRemoved() || level.getBlockEntity(m.bogey.getBlockPos()) != m.bogey) {
                throw new IllegalStateException(m.first.label + " / 2 转向架已被移除或替换");
            }
            m.first.verify(m.bogey.getAxle(true));
            m.second.verify(m.bogey.getAxle(false));
        }
    }

    public void clear() {
        for (var m : mounts) {
            ((PhysicsBogeyTrackRecovery) m.bogey.getAxle(true)).simurail$bindRail(null);
            ((PhysicsBogeyTrackRecovery) m.bogey.getAxle(false)).simurail$bindRail(null);
        }
    }

    // Same undirected identifier as RailX TurnoutIds and SIG RailIds.
    private static String node(TrackNodeLocation p) {
        return p.getDimension().location() + "@" + p.getX() + "," + p.getY() + "," + p.getZ() + "," + p.yOffsetPixels;
    }

    private static String edge(TrackEdge edge) {
        String a = node(edge.node1.getLocation());
        String b = node(edge.node2.getLocation());
        return a.compareTo(b) <= 0 ? a + "~" + b : b + "~" + a;
    }

    public static final class Contact {
        private final UUID body, graph;
        private final Target head, tail;
        private final String label;
        private volatile Vector3d committed;
        private volatile boolean corrected;

        private Contact(UUID body, UUID graph, Target head, Target tail, String label) {
            this.body = body;
            this.graph = graph;
            this.head = head;
            this.tail = tail;
            this.label = label;
        }

        private Target nearest(Frame3d frame) {
            return frame.position.distanceSquared(head.position) < frame.position.distanceSquared(tail.position) ? head : tail;
        }

        public boolean expired(ServerSubLevel owner, Frame3d frame) {
            var start = committed;
            return !body.equals(owner.getUniqueId()) || start != null && start.distanceSquared(frame.position) > 0.04;
        }

        public TrackSegment select(TrackSegment found, Frame3d frame, PhysicsBogeyBlockEntity bogey) {
            if (found == null) return null;
            var connection = found.graphConnection();
            if (connection == null || connection.getFirst() == null || connection.getSecond() == null
                    || !graph.equals(connection.getFirst().id)) return found;
            var actual = connection.getSecond();
            var desired = nearest(frame);
            if (edge(actual).equals(desired.edge)) return found;
            // A second exit may only replace a contact at the same switch and
            // within the native wheel capture volume, with compatible gauge.
            for (var node : List.of(actual.node1, actual.node2)) {
                var network = connection.getFirst();
                for (var candidate : network.getConnectionsFrom(node).values()) {
                    if (!edge(candidate).equals(desired.edge)) continue;
                    var type = TrackTypeOverrides.getTrackType(candidate.getTrackMaterial());
                    if (!bogey.getOptions().type.trackTypes().contains(type) && !TrackTypeOverrides.isUniversal(type)) continue;
                    var segment = TrackSegmentHelper.fromTrackEdge(network, candidate, false);
                    for (int i = 0; segment != null && i < 32; i++) {
                        if (segment.inSegmentRange(frame.position, frame.vertical, bogey.isInverted())) {
                            corrected = true;
                            return segment;
                        }
                        if (!candidate.isTurn()) break;
                        segment = segment.next(false);
                    }
                }
            }
            return found;
        }

        public String error(PhysicsBogeyAxle axle, TrackSegment segment, Frame3d frame) {
            var network = axle.getTrackGraph();
            var point = axle.getTrackPoint();
            if (!axle.hasTrack() || segment == null || point == null || point.edge == null || network == null)
                return label + " 未吸附有效轨段";
            if (!Double.isFinite(point.position) || point.node1 == null || point.node2 == null
                    || !graph.equals(network.id) || segment.graphEdge(network) != point.edge
                    || network.getConnectionsFrom(point.node1).get(point.node2) != point.edge)
                return label + " 轮轨接触与当前轨网不一致";
            var selected = nearest(frame);
            if (!edge(point.edge).equals(selected.edge)) return label + " 挂轨边偏离锁定进路";
            return null;
        }

        private void verify(PhysicsBogeyAxle axle) {
            String failure = ((PhysicsBogeyTrackRecovery) axle).simurail$railError();
            if (failure != null) throw new IllegalStateException(failure);
            ((PhysicsBogeyTrackRecovery) axle).simurail$commitRail();
        }

        public boolean keepStationaryContact(Frame3d frame) {
            // Only a corrected wheel needs protection against native periodic
            // re-picking on the stopped train. Release it as soon as it moves.
            if (!corrected) return false;
            committed = new Vector3d(frame.position);
            return true;
        }
    }
}

package jp.omiyalab.osp.api;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.CustomGangwayBlockEntity;
import com.crystaelix.simurail.addon.GangwaySettings;
import com.crystaelix.simurail.addon.KnuckleLatch;
import com.crystaelix.simurail.addon.PhysicsBogeyPasteInit;
import com.crystaelix.simurail.addon.PhysicsBogeyTrackRecovery;
import com.crystaelix.simurail.content.SimurailCouplers;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrame;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3d;

/** Server-thread bridge for the ordered main bodies returned by Sable blueprint placement. */
public final class ConsistHooks {
    private ConsistHooks() {}

    private static final double CAPTURE = 3.0 / 16;
    private static final double CENTRED = 0.015;
    private record Mount(BlockPos hook, boolean outside) {}
    private record Claim(String job, UUID body, UUID peer, BlockPos peerPos) {}
    // Never retain block entities via values. A reused plot gets a fresh key and body ID.
    private static final Map<AutomaticCoupler, Claim> CLAIMS = new WeakHashMap<>();

    record Car(ServerSubLevel body, List<AutomaticCoupler> ends,
                       List<PhysicsBogeyBlockEntity> bogeys, Map<Mount, CustomGangwayBlockEntity> mounts) {
        static Car scan(ServerLevel level, UUID id, boolean validateMounts) {
            var container = SubLevelContainer.getContainer(level);
            if (container == null || !(container.getSubLevel(id) instanceof ServerSubLevel body)
                    || body.isRemoved() || body.getLevel() != level) return null;
            Car car = new Car(body, new ArrayList<>(), new ArrayList<>(), new HashMap<>());
            for (var holder : body.getPlot().getLoadedChunks()) {
                for (var be : holder.getChunk().getBlockEntities().values()) {
                    if (be.isRemoved() || be.getLevel() != level) continue;
                    if (be instanceof AutomaticCoupler hook) car.ends.add(hook);
                    if (be instanceof PhysicsBogeyBlockEntity bogey) car.bogeys.add(bogey);
                    if (be instanceof CustomGangwayBlockEntity floor && floor.accepts(floor.settings().hook())) {
                        Mount key = new Mount(floor.getBlockPos().offset(floor.settings().hook()), floor.outside());
                        if (car.mounts.put(key, floor) != null && validateMounts) {
                            throw new IllegalArgumentException("同一钩座的同层风挡重复");
                        }
                    }
                }
            }
            return car;
        }

        boolean onRails() {
            if (bogeys.isEmpty()) return false;
            for (var bogey : bogeys) {
                var state = (PhysicsBogeyPasteInit) bogey;
                if (!bogey.getOptions().enabled || state.simurail$needsRecovery()
                        || !state.simurail$hasValidPhysics() || bogey.isDerailed()) return false;
            }
            return true;
        }

        Vector3d face(AutomaticCoupler end) {
            return body.logicalPose().transformPosition(end.getCouplerEndPos(new Vector3d()));
        }

        Vector3d facing(AutomaticCoupler end) {
            return body.logicalPose().transformNormal(new Vector3d(end.getDirection())).normalize();
        }

        CustomGangwayBlockEntity mount(AutomaticCoupler end, boolean outside) {
            return mounts.get(new Mount(end.getBlockPos(), outside));
        }
    }

    private enum Mode {
        AUTO, REQUIRED, OFF;

        static Mode read(JsonObject spec, JsonObject link, String key, String label) {
            if (link == null || !link.has(key)) {
                return !spec.has(key) || spec.get(key).getAsBoolean() ? AUTO : OFF;
            }
            var value = link.get(key);
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                switch (value.getAsString()) {
                    case "auto": return AUTO;
                    case "required": return REQUIRED;
                    case "off": return OFF;
                }
            }
            throw new IllegalArgumentException(label + " 的 " + key + " 风挡规则无效");
        }
    }

    private record Pair(Car left, AutomaticCoupler a, Car right, AutomaticCoupler b, String label,
                        Mode inside, Mode outside) {
        static Pair choose(Car left, Car right, int slot, JsonObject spec) {
            String label = "第 " + slot + "–" + (slot + 1) + " 车";
            JsonObject link = null;
            if (spec.has("links")) {
                var item = spec.getAsJsonArray("links").get(slot - 1);
                if (!item.isJsonObject()) throw new IllegalArgumentException(label + " 接头规则应为对象");
                link = item.getAsJsonObject();
            }
            Mode inside = Mode.read(spec, link, "inside", label);
            Mode outside = Mode.read(spec, link, "outside", label);
            Pair selected = null;
            double closest = Double.POSITIVE_INFINITY;
            boolean ambiguous = false;
            for (var a : left.ends) {
                for (var b : right.ends) {
                    // The live poses already include the car's flip. Applying reverse again selects the outer end.
                    if (left.facing(a).dot(right.facing(b)) > -0.95) continue;
                    double distance = left.face(a).distance(right.face(b));
                    if (!Double.isFinite(distance)) continue;
                    if (Math.abs(distance - closest) <= 1e-6) ambiguous = true;
                    else if (distance < closest) {
                        selected = new Pair(left, a, right, b, label, inside, outside);
                        closest = distance;
                        ambiguous = false;
                    }
                }
            }
            if (selected == null || ambiguous) throw new IllegalArgumentException(label + " 无法确定相向车钩");
            if (closest > CAPTURE) throw new IllegalArgumentException(label + " 钩面超出捕获距离，检查落轨基准");
            if (!selected.a.getCouplerType().canConnectTo(selected.b.getCouplerType())
                    || !selected.b.getCouplerType().canConnectTo(selected.a.getCouplerType())) {
                throw new IllegalArgumentException(label + " 钩型不兼容");
            }
            selected.validateLayer(false, inside);
            selected.validateLayer(true, outside);
            return selected;
        }

        double gap() {
            // Match the spring motor and geometry solver even when the two bodies are angled.
            Vector3d first = left.body.logicalPose().transformPosition(a.getCouplerJointPos(new Vector3d()));
            Vector3d second = right.body.logicalPose().transformPosition(b.getCouplerJointPos(new Vector3d()));
            return first.distance(second) - a.getCouplerLength() - b.getCouplerLength();
        }

        boolean atRest() {
            double error = gap();
            if (Math.abs(error) <= CENTRED) return true;
            // On old native couplers a recessed head can touch its neighbour's solid
            // end block before the two model faces coincide. Check the installed end
            // planes, never extend the tolerance of a configurable spring.
            if (!(error > 0 && error <= CAPTURE)
                    || !(a instanceof AutomaticCouplerOffset first) || first.simurail$buffer().travel() != 0
                    || !(b instanceof AutomaticCouplerOffset second) || second.simurail$buffer().travel() != 0) return false;
            double leftInset = inset(a);
            double rightInset = inset(b);
            if (leftInset <= 0 || rightInset <= 0) return false;
            return Math.abs(error - leftInset - rightInset) <= CENTRED;
        }

        private static double inset(AutomaticCoupler end) {
            Vector3d face = end.getCouplerEndPos(new Vector3d());
            var center = end.getBlockPos().getCenter();
            return 0.5 - face.sub(center.x, center.y, center.z).dot(new Vector3d(end.getDirection()));
        }

        boolean secured() {
            return linked(a, b, right.body.getUniqueId()) && linked(b, a, left.body.getUniqueId())
                    && (((KnuckleLatch) a).simurail$validCouplerJoint()
                    || ((KnuckleLatch) b).simurail$validCouplerJoint());
        }

        boolean couple() {
            if (a.hasCouplerPartner() || b.hasCouplerPartner()) return secured();
            if (a.isPowered() || b.isPowered()) return false;
            prepareEnd(a);
            prepareEnd(b);
            if (a.canCouplerConnect() && b.canCouplerConnect()) a.setCouplerPartner(b.getBlockPos());
            // The regular Simurail substep creates the joint and applies the paired buffer.
            return false;
        }

        void validateLayer(boolean outer, Mode mode) {
            var first = left.mount(a, outer);
            var second = right.mount(b, outer);
            if (first == null || second == null) {
                if (mode == Mode.REQUIRED) {
                    String side = first == null ? (second == null ? "两端" : "前车") : "后车";
                    throw new IllegalArgumentException(label + " " + side + "缺少已绑定的必需" + (outer ? "外风挡" : "内风挡"));
                }
                return;
            }
            if (first.getGangwayPartner() != null && first.getGangwayPartner() != second
                    || second.getGangwayPartner() != null && second.getGangwayPartner() != first) {
                throw new IllegalArgumentException(label + " 风挡已连接其他车");
            }
        }

        boolean gangway(boolean outer, Mode mode) {
            var first = left.mount(a, outer);
            var second = right.mount(b, outer);
            if (first == null || second == null) return true;
            if (mode == Mode.OFF) {
                manual(first);
                manual(second);
                first.removeGangwayPartner();
                return true;
            }
            first.registerMount();
            second.registerMount();
            if (first.getGangwayPartner() == null) first.connect(true);
            return first.getGangwayPartner() == second && second.getGangwayPartner() == first;
        }
    }

    private static void manual(CustomGangwayBlockEntity floor) {
        var settings = floor.settings();
        if (settings.automatic()) floor.configure(new GangwaySettings(settings.model(), settings.offset(), settings.hook(), false));
    }

    private static void prepareEnd(AutomaticCoupler end) {
        // An explicit placement may reuse a just-released pair before it has moved apart.
        var latch = (KnuckleLatch) end;
        latch.simurail$clearDisconnectHold();
        if (end.getCouplerType() == SimurailCouplers.KNUCKLE) latch.simurail$tongueOpen(true);
    }

    private static boolean linked(AutomaticCoupler end, AutomaticCoupler other, UUID otherBody) {
        return other.getBlockPos().equals(end.getCouplerPartner())
                && otherBody.equals(((KnuckleLatch) end).getCouplerPartnerSubLevelID());
    }

    private static void reserve(Map<AutomaticCoupler, Claim> plan, String job, Car mine, AutomaticCoupler end,
                                Car next, AutomaticCoupler peer, String label) {
        var claim = new Claim(job, mine.body.getUniqueId(), next.body.getUniqueId(), peer.getBlockPos());
        var existing = CLAIMS.get(end);
        if (plan.put(end, claim) != null || existing != null && !existing.equals(claim)
                || end.hasCouplerPartner() && !linked(end, peer, claim.peer)) {
            throw new IllegalArgumentException(label + " 车钩已被占用或车体标识冲突");
        }
    }

    private static String result(String state, String message) {
        JsonObject result = new JsonObject();
        result.addProperty("state", state);
        result.addProperty("message", message);
        return result.toString();
    }

    public static String connect(ServerLevel level, List<UUID> bodies, String specJson) {
        if (!level.getServer().isSameThread()) return result("failed", "请在服务端主线程放车");
        try {
            JsonObject spec = JsonParser.parseString(specJson).getAsJsonObject();
            String job = spec.get("job").getAsString();
            if (job.isBlank() || bodies.isEmpty() || bodies.stream().anyMatch(java.util.Objects::isNull)
                    || new HashSet<>(bodies).size() != bodies.size()
                    || spec.getAsJsonArray("cars").size() != bodies.size()) {
                return result("failed", "作业、车位数量或车体 UUID 无效");
            }
            if (spec.has("links") && (!spec.get("links").isJsonArray()
                    || spec.getAsJsonArray("links").size() != bodies.size() - 1)) {
                return result("failed", "接头规则数量应为车位数减一");
            }
            List<Car> cars = new ArrayList<>();
            List<Pair> pairs = new ArrayList<>();
            Map<AutomaticCoupler, Claim> plan = new HashMap<>();
            for (int i = 0; i < bodies.size(); i++) {
                Car car = Car.scan(level, bodies.get(i), true);
                if (car == null || car.bogeys.isEmpty() || bodies.size() > 1 && car.ends.isEmpty()) {
                    return result("waiting", "第 " + (i + 1) + " 车等待车体及走行部加载");
                }
                cars.add(car);
                if (i == 0) continue;
                Pair pair = Pair.choose(cars.get(i - 1), car, i, spec);
                reserve(plan, job, pair.left, pair.a, car, pair.b, pair.label);
                reserve(plan, job, car, pair.b, pair.left, pair.a, pair.label);
                pairs.add(pair);
            }
            for (Car car : cars) {
                for (var end : car.ends) {
                    if (end.hasCouplerPartner() && !plan.containsKey(end)) {
                        return result("failed", "外端车钩已连接编组外车辆");
                    }
                }
            }
            CLAIMS.putAll(plan);
            int trucks = 0;
            for (int i = 0; i < cars.size(); i++) {
                Car car = cars.get(i);
                boolean onRails = car.onRails();
                for (var bogey : car.bogeys) {
                    for (int side = 0; side < 2; side++) {
                        var axle = (PhysicsBogeyTrackRecovery) bogey.getAxle(side == 0);
                        String error = axle.simurail$railError();
                        if (error != null) return result(onRails ? "failed" : "waiting", error);
                    }
                }
                if (!onRails) return result("waiting", "第 " + (i + 1) + " 车等待转向架关节及双轴落轨");
                trucks += car.bogeys.size();
            }
            String pending = null;
            for (Pair pair : pairs) {
                if (!pair.couple()) pending = pair.label + " 等待车钩互认及物理关节";
                else if (!pair.atRest()) pending = pair.label + " 等待缓冲回中";
                else if (!pair.gangway(false, pair.inside) || !pair.gangway(true, pair.outside)) pending = pair.label + " 等待风挡对接";
            }
            if (pending != null) return result("waiting", pending);
            return result("ready", trucks + " 架双轴落轨，" + pairs.size() + " 对车钩及可用风挡就绪");
        } catch (IllegalArgumentException ex) {
            return result("failed", "放车检查失败 · " + ex.getMessage());
        } catch (RuntimeException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("OSP consist placement failed", ex);
            return result("failed", "车钩检查失败，请核对放车参数和车体状态");
        }
    }

    /** Abort/undo only the still-matching, mutually claimed endpoints. Bodies may already be gone. */
    public static void release(ServerLevel level, List<UUID> bodies, String specJson) {
        if (bodies.isEmpty() || specJson == null || !level.getServer().isSameThread()) return;
        String job;
        try {
            var spec = JsonParser.parseString(specJson).getAsJsonObject();
            if (!spec.has("job") || !spec.get("job").isJsonPrimitive()) return;
            job = spec.get("job").getAsString();
        } catch (com.google.gson.JsonParseException | IllegalStateException invalid) {
            return;
        }
        Car previous = null;
        for (UUID id : bodies) {
            Car car = id == null ? null : Car.scan(level, id, false);
            if (previous != null && car != null) {
                for (var a : previous.ends) {
                    Claim claim = CLAIMS.get(a);
                    if (claim == null || !claim.job.equals(job) || !claim.body.equals(previous.body.getUniqueId())
                            || !id.equals(claim.peer)) continue;
                    for (var b : car.ends) {
                        if (!b.getBlockPos().equals(claim.peerPos)
                                || !new Claim(job, id, claim.body, a.getBlockPos()).equals(CLAIMS.get(b))) continue;
                        if (linked(a, b, id) && linked(b, a, claim.body)) {
                            for (var floor : previous.mounts.values()) {
                                if (floor.getGangwayPartner() != null
                                        && floor.getBlockPos().offset(floor.settings().hook()).equals(a.getBlockPos())
                                        && floor.getGangwayPartner() == car.mount(b, floor.outside())) {
                                    floor.removeGangwayPartner();
                                }
                            }
                            if (a instanceof GangwayFrame frame && frame.getGangwayPartner() == b) frame.removeGangwayPartner();
                            a.removeCouplerPartner();
                            a.removeCouplerJoint();
                            b.removeCouplerJoint();
                        }
                        CLAIMS.remove(a);
                        CLAIMS.remove(b);
                    }
                }
            }
            previous = car;
        }
    }
}

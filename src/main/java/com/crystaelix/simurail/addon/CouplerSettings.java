package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.api.coupler.CouplerType;
import com.crystaelix.simurail.api.coupler.CouplerTypeRegistry;
import com.crystaelix.simurail.content.SimurailCouplers;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlock;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.simibubi.create.AllItems;
import dev.ryanhcode.sable.Sable;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionResult;
import org.joml.Vector3d;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.network.chat.Component;

public final class CouplerSettings {
    public static final ResourceLocation DUAL = SimurailBrakeWeakener.id("knuckle_shibata");
    private CouplerSettings() {}

    public static boolean editTool(ItemStack stack) {
        return stack.is(Items.IRON_PICKAXE) || AllItems.WRENCH.isIn(stack);
    }

    public static boolean mayEdit(ServerPlayer player, BlockPos pos) {
        if (!player.mayBuild() || !player.level().hasChunkAt(pos)
                || !(editTool(player.getMainHandItem()) || editTool(player.getOffhandItem()))) return false;
        BlockEntity be = player.level().getBlockEntity(pos);
        if (be == null) return false;
        Vector3d center = new Vector3d(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        var owner = Sable.HELPER.getContaining(be);
        if (owner != null) owner.logicalPose().transformPosition(center);
        return player.distanceToSqr(center.x, center.y, center.z) <= 64;
    }

    public static List<CouplerType> appearances() {
        List<CouplerType> result = new ArrayList<>();
        CouplerType type = SimurailCouplers.KNUCKLE;
        do {
            result.add(type);
            type = CouplerTypeRegistry.next(type);
        } while (type != null && !result.contains(type));
        return List.copyOf(result);
    }

    public static void apply(AutomaticCouplerBlockEntity be, ResourceLocation appearance, int length) {
        AutomaticCouplerOffset settings = (AutomaticCouplerOffset) be;
        boolean dual = DUAL.equals(appearance);
        CouplerType next = dual ? (be.getCouplerType() == SimurailCouplers.SHIBATA ? SimurailCouplers.SHIBATA : SimurailCouplers.KNUCKLE)
                : CouplerTypeRegistry.get(appearance);
        if (next == null || length < CouplerLengths.CUSTOM || length > 2) return;
        settings.simurail$dual(dual);
        if (be.getCouplerType() != next) {
            be.setCouplerType(next);
        }
        double current = be.getCouplerLength();
        double selected = CouplerLengths.selected(current, length, be.hasCouplerPartner());
        if (selected != current) be.setCouplerLength(selected);
        be.setChanged();
        be.sendData();
    }

    public enum Action { TONGUE, RELEASE_BASE, TURN }

    public static Action actionAt(AutomaticCoupler end, Vec3 plotHit) {
        if (end.getCouplerType() == SimurailCouplers.KNUCKLE && CouplerTargets.head(end).inflate(.005).contains(plotHit))
            return Action.TONGUE;
        if ((end instanceof AutomaticCouplerOffset || end.getCouplerType() == SimurailCouplers.KNUCKLE)
                && CouplerTargets.base(end, plotHit)) return Action.RELEASE_BASE;
        return null;
    }

    public static boolean acceptsShiftedBase(AutomaticCoupler end, Action action) {
        return action == Action.RELEASE_BASE && end instanceof AutomaticCouplerOffset settings
                && !settings.simurail$dual() && end.getCouplerType() != SimurailCouplers.KNUCKLE;
    }

    private static void toggleBase(AutomaticCouplerBlockEntity end, AutomaticCouplerOffset settings, boolean shift) {
        var level = end.getLevel();
        var state = end.getBlockState();
        // Simurail marks a manual Shift release with TRIGGERED. A real redstone
        // input only sets POWERED and must never be cleared by a base click.
        boolean triggered = state.getValue(AutomaticCouplerBlock.TRIGGERED);
        boolean hold = end.hasCouplerPartner() || !(triggered || settings.simurail$inhibited());
        settings.simurail$inhibited(hold);
        if (end.hasCouplerPartner()) {
            end.removeCouplerPartner();
            end.removeCouplerJoint();
        }
        if (triggered || (shift && hold && !state.getValue(AutomaticCouplerBlock.POWERED))) {
            boolean signal = level.hasNeighborSignal(end.getBlockPos());
            level.setBlock(end.getBlockPos(), state.setValue(AutomaticCouplerBlock.POWERED, hold || signal)
                    .setValue(AutomaticCouplerBlock.TRIGGERED, hold && !signal), 2);
            if (hold) end.tryDisconnectGangway(level, 15);
        }
    }

    public static void use(ServerPlayer player, AutomaticCoupler end, Vec3 location) {
        var be = (BlockEntity) end;
        var action = actionAt(end, location);
        var latch=(KnuckleLatch)end;
        String message;
        // The head and base hit boxes overlap around the shank. Resolve a head
        // hit first so clicking its visible tongue never invokes base release.
        if (action == Action.TONGUE) {
            if (end.hasCouplerPartner() || be.getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED)) {
                player.displayClientMessage(Component.translatable("simurail_brake_weakener.gui.jaw_locked"),true);
                return;
            }
            latch.simurail$tongueOpen(!latch.simurail$tongueOpen());
            if (end instanceof AutomaticCouplerOffset settings) settings.simurail$inhibited(false);
            message=latch.simurail$tongueOpen()?"tongue_open":"tongue_closed";
        } else if (action == Action.RELEASE_BASE) {
            if (end.getCouplerType()==SimurailCouplers.KNUCKLE) {
                KnuckleLatch.release(end);
                message="base_released";
            } else if (end instanceof AutomaticCouplerBlockEntity regular && end instanceof AutomaticCouplerOffset settings) {
                toggleBase(regular, settings, player.isShiftKeyDown());
                message=settings.simurail$inhibited()?"coupling_held":"coupling_ready";
            } else return;
        } else return;
        be.setChanged();
        be.getLevel().sendBlockUpdated(be.getBlockPos(),be.getBlockState(),be.getBlockState(),2);
        IWrenchable.playRotateSound(be.getLevel(),be.getBlockPos());
        player.displayClientMessage(Component.translatable("simurail_brake_weakener.gui."+message),true);
    }
    public static void turn(ServerPlayer player, AutomaticCouplerBlockEntity be) {
        if (!((AutomaticCouplerOffset)be).simurail$dual()) return;
        if (be.hasCouplerPartner()) {
            player.displayClientMessage(Component.translatable("simurail_brake_weakener.gui.uncouple_first"),true);
            return;
        }
        be.setCouplerType(be.getCouplerType()==SimurailCouplers.KNUCKLE ? SimurailCouplers.SHIBATA : SimurailCouplers.KNUCKLE);
        IWrenchable.playRotateSound(be.getLevel(),be.getBlockPos());
    }
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        var target = event.getLevel().getBlockEntity(event.getPos());
        if (target instanceof GangwayFrameBlockEntity
                && !event.getLevel().isClientSide() && editTool(event.getItemStack()) && !player.isShiftKeyDown()) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (!(target instanceof AutomaticCoupler be) || !(target instanceof KnuckleLatch)) return;
        boolean turn = be instanceof AutomaticCouplerOffset settings && settings.simurail$dual() && player.isShiftKeyDown() && event.getHand() == InteractionHand.MAIN_HAND
                && (event.getItemStack().isEmpty() || AllItems.WRENCH.isIn(event.getItemStack()));
        Action action = turn ? Action.TURN : actionAt(be, event.getHitVec().getLocation());
        boolean operate = event.getHand() == InteractionHand.MAIN_HAND && event.getItemStack().isEmpty()
                && action != null && (!player.isShiftKeyDown() || acceptsShiftedBase(be, action));
        if (CouplerTrace.enabled() && event.getLevel().isClientSide()) {
            CouplerTrace.interaction(player, "BLOCK hand=" + event.getHand() + " send=" + (operate || turn)
                    + " action=" + action, event.getHitVec());
        }
        if (operate || turn) {
            if (event.getLevel().isClientSide()) {
                if (action == Action.RELEASE_BASE)
                    com.crystaelix.simurail.addon.client.AutomaticCouplerOffsetInteractions.consumeBasePress();
                foundry.veil.api.network.VeilPacketManager.server().sendPacket(
                        new com.crystaelix.simurail.addon.network.CouplerUsePacket(be.getBlockPos(), action));
            }
        } else if (!(be instanceof AutomaticCouplerOffset) || event.getLevel().isClientSide() || !editTool(event.getItemStack()) || player.isShiftKeyDown()) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
}

package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.addon.bbmodel.BbModelPackages;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock;
import com.simibubi.create.AllItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public interface PantographAppearance {
    String MODEL_TAG = "OmiyaPantographModel";
    BooleanProperty CUSTOM = BooleanProperty.create("omiya_custom_model");

    String simurail$modelId();
    void simurail$setModelId(String id);

    PantographModelTransform simurail$modelTransform();
    void simurail$setModelTransform(PantographModelTransform transform);

    static boolean isWrenchEdit(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !AllItems.WRENCH.isIn(event.getItemStack())
                || !event.getEntity().isShiftKeyDown()) return false;
        var be = event.getLevel().getBlockEntity(event.getPos());
        return be instanceof PantographAppearance && !be.getBlockState().getValue(PantographBlock.DOUBLE);
    }

    static void keepWrenchTarget(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide() && isWrenchEdit(event)) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    static String read(CompoundTag tag) {
        String id = tag == null ? "" : tag.getString(MODEL_TAG);
        return BbModelPackages.isId(id) ? id : "";
    }
}

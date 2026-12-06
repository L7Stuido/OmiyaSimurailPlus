package com.crystaelix.simurail.addon.compat;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;

/** Keep a copied command dormant until a computer attaches, including across a world reload. */
public final class PendingBlueprintControls {
    private CompoundTag pending;
    public boolean read(CompoundTag tag) {
        pending = tag.getBoolean(BlueprintLinkNbt.PENDING_CONTROL)
                && !tag.getCompound("computer_overrides").isEmpty() ? tag.getCompound("computer_overrides").copy() : null;
        return pending != null;
    }
    public void write(CompoundTag tag) {
        if (pending != null) {
            tag.putBoolean(BlueprintLinkNbt.PENDING_CONTROL, true);
            tag.put("computer_overrides", pending.copy());
        }
    }
    public boolean restore(boolean attached, boolean freshCommand, Consumer<CompoundTag> apply) {
        if (pending == null || !attached) return false;
        if (!freshCommand) apply.accept(pending.copy());
        pending = null;
        return true;
    }
}

package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.ElectricCouplerLinks;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets="com.shanhaii.dashpanels.reverser.content.TrainControlNetwork", remap=false)
public abstract class DashPanelsElectricCouplerMixin {
    @ModifyArg(method="tick", at=@At(value="INVOKE", target="Lcom/shanhaii/dashpanels/reverser/content/CouplingGraph;components(Ljava/util/Map;)Ljava/util/List;"), index=0, require=0)
    private static Map<String,Set<String>> simurail$contacts(Map<String,Set<String>> graph, @Local(argsOnly=true) ServerLevel level) {
        ElectricCouplerLinks.addToGraph(level,graph);
        return graph;
    }
}

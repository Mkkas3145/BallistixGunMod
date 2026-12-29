package com.ballistic.client.mixin;

import com.ballistic.client.render.FoliageMaterials;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Iris is optional. Apply aliases to each new pack's map before Iris publishes it to chunk workers. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.materialmap.BlockMaterialMapping", remap = false)
abstract class IrisBlockMaterialMixin {
	@Inject(method = "createBlockStateIdMap", at = @At("RETURN"), require = 0)
	private static void ballistic$foliage(CallbackInfoReturnable<Object2IntMap<BlockState>> cir) {
		FoliageMaterials.apply(cir.getReturnValue());
	}
}

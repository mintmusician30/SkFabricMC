package dev.skfabric.mixin;

import dev.skfabric.mc.AdditionalMinecraft;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Source of the `block can build check` event (BlockItem#canPlace, the vanilla can-place decision). require=0; unverified in game. */
@Mixin(BlockItem.class)
public abstract class BlockCanBuildMixin {
    @Inject(method = "canPlace", at = @At("RETURN"), cancellable = true, require = 0)
    private void skfabric$canBuild(net.minecraft.world.item.context.BlockPlaceContext ctx, net.minecraft.world.level.block.state.BlockState state, CallbackInfoReturnable<Boolean> cir) {
        Boolean vanilla = cir.getReturnValue();
        cir.setReturnValue(AdditionalMinecraft.canBuild(ctx, state, vanilla != null && vanilla));
    }
}

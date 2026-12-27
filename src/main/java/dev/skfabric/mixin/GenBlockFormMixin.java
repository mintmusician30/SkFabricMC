package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `block form`: ServerLevel#tickPrecipitation can freeze water or lay snow; the event fires when the block at or under the position actually changed. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.server.level.ServerLevel")
public abstract class GenBlockFormMixin {
    @Inject(method = "tickPrecipitation", at = @At("HEAD"), require = 0)
    private void skfabric$formBefore(net.minecraft.core.BlockPos pos, CallbackInfo ci) {
        net.minecraft.server.level.ServerLevel lv = (net.minecraft.server.level.ServerLevel) (Object) this;
        McHooks.FORM_BEFORE.set(new net.minecraft.world.level.block.state.BlockState[]{lv.getBlockState(pos), lv.getBlockState(pos.below())});
    }
    @Inject(method = "tickPrecipitation", at = @At("RETURN"), require = 0)
    private void skfabric$formAfter(net.minecraft.core.BlockPos pos, CallbackInfo ci) {
        net.minecraft.world.level.block.state.BlockState[] before = McHooks.FORM_BEFORE.get();
        McHooks.FORM_BEFORE.remove();
        if (before == null) return;
        net.minecraft.server.level.ServerLevel lv = (net.minecraft.server.level.ServerLevel) (Object) this;
        if (lv.getBlockState(pos) != before[0]) McHooks.fireAt("block form", lv, pos, "former", before[0]);
        else if (lv.getBlockState(pos.below()) != before[1]) McHooks.fireAt("block form", lv, pos.below(), "former", before[1]);
    }
}

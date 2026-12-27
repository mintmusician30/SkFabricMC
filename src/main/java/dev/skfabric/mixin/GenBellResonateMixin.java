package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `bell resonate`: BellBlockEntity#makeRaidersGlow runs when a rung bell detects raiders. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.level.block.entity.BellBlockEntity")
public abstract class GenBellResonateMixin {
    @Inject(method = "makeRaidersGlow", at = @At("HEAD"), require = 0)
    private static void skfabric$resonate(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, java.util.List raiders, CallbackInfo ci) {
        McHooks.fireAt("bell resonate", level, pos, "count", (double) raiders.size());
    }
}

package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `anvil damage` (record 485): AnvilBlock#damage(BlockState) is static and returns the damaged state. Target verified against the 26.3 jar. */
@Mixin(targets = "net.minecraft.world.level.block.AnvilBlock")
public abstract class GenAnvilDamageMixin {
    @Inject(method = "damage", at = @At("HEAD"), require = 0)
    private static void skfabric$damage(net.minecraft.world.level.block.state.BlockState state, CallbackInfoReturnable<net.minecraft.world.level.block.state.BlockState> cir) {
        McHooks.fire("anvil damage", null);
    }
}

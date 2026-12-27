package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names verified with javap against 26.3; not run in game. */
@Mixin(net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase.class)
public abstract class EvEntityInsideBlockMixin {
    @Inject(method = "entityInside", at = @At("HEAD"), require = 0)
    private void skfabric$inside(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.InsideBlockEffectApplier app, boolean b, CallbackInfo ci) {
        McHooks.fireAt("entity inside block", level, pos, "entity", entity);
    }
}

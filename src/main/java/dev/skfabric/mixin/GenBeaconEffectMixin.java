package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** `beacon effect` (record 402): BeaconBlockEntity#applyEffects(Level, BlockPos, int, Holder, Holder) is private static; runs once per beacon pulse. */
@Mixin(BeaconBlockEntity.class)
public abstract class GenBeaconEffectMixin {
    @Inject(method = "applyEffects", at = @At("HEAD"), require = 0)
    private static void skfabric$effects(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, int levels, net.minecraft.core.Holder primary, net.minecraft.core.Holder secondary, CallbackInfo ci) {
        if (level.isClientSide()) return;
        McHooks.fire("beacon effect", null, "world", level, "block", new dev.skfabric.mc.Mc.Blk((net.minecraft.server.level.ServerLevel) level, pos), "primary", primary, "secondary", secondary, "levels", (double) levels,
                "applied-beacon-effect", java.util.stream.Stream.of(primary, secondary).filter(java.util.Objects::nonNull).<Object>map(h -> h).toList());
    }
}

package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import net.minecraft.world.entity.monster.piglin.Piglin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** `piglin barter` (record 492): PiglinAi#throwItems(Piglin, List) is what hands out barter results. Target verified against the 26.3 jar. */
@Mixin(targets = "net.minecraft.world.entity.monster.piglin.PiglinAi")
public abstract class GenPiglinBarterMixin {
    @Inject(method = "throwItems", at = @At("HEAD"), require = 0)
    private static void skfabric$barter(net.minecraft.world.entity.monster.piglin.Piglin piglin, java.util.List items, CallbackInfo ci) {
        McHooks.fire("piglin barter", piglin, "items", items, "barter-drops", items);
    }
}

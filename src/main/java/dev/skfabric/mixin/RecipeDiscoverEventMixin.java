package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for ServerRecipeBook.addRecipes (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.stats.ServerRecipeBook.class)
public abstract class RecipeDiscoverEventMixin {
    @Inject(method = "addRecipes", at = @At("HEAD"), require = 0)
    private void skfabric$discover(java.util.Collection recipes, net.minecraft.server.level.ServerPlayer player, CallbackInfoReturnable<Integer> cir) {
        SkriptMixinEvents.recipes(player, recipes);
    }
}

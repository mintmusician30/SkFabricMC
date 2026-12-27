package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for ServerGamePacketListenerImpl.handlePlaceRecipe (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.server.network.ServerGamePacketListenerImpl.class)
public abstract class RecipeBookClickEventMixin {
    @Shadow public net.minecraft.server.level.ServerPlayer player;

    @Inject(method = "handlePlaceRecipe", at = @At("HEAD"), require = 0)
    private void skfabric$recipeClick(net.minecraft.network.protocol.game.ServerboundPlaceRecipePacket packet, CallbackInfo ci) {
        if (this.player != null) SkriptMixinEvents.recipeClick(this.player);
    }
}

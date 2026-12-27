package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.context.UseOnContext;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
/** `entity place` / `player place entity` for HangingEntityItem. */
@Mixin(HangingEntityItem.class)
public abstract class EvPlaceHangingEntityItemMixin {
    @Inject(method = "useOn", at = @At("RETURN"), require = 0)
    private void skfabric$place(net.minecraft.world.item.context.UseOnContext ctx, CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        if (cir.getReturnValue() == null || !cir.getReturnValue().consumesAction() || !(ctx.getPlayer() instanceof ServerPlayer p)) return;
        McHooks.fireAt("entity place", ctx.getLevel(), ctx.getClickedPos(), "player", p);
        McHooks.fireAt("player place entity", ctx.getLevel(), ctx.getClickedPos(), "player", p);
    }
}

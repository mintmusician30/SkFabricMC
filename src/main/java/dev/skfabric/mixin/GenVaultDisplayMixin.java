package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `vault display item`: VaultBlockEntity.Server#cycleDisplayItemFromLootTable chooses the item shown above a vault. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.level.block.entity.vault.VaultBlockEntity$Server")
public abstract class GenVaultDisplayMixin {
    @Inject(method = "cycleDisplayItemFromLootTable", at = @At("HEAD"), require = 0)
    private static void skfabric$display(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.block.entity.vault.VaultState state, net.minecraft.world.level.block.entity.vault.VaultConfig config, net.minecraft.world.level.block.entity.vault.VaultSharedData shared, net.minecraft.core.BlockPos pos, CallbackInfo ci) {
        McHooks.fireAt("vault display item", level, pos);
    }
}

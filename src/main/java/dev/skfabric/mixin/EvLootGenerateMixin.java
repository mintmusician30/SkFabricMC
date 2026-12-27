package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Event hook (build19) for `loot generate`. Target verified with javap against 26.3; not run in game. */
@Mixin(LootTable.class)
public abstract class EvLootGenerateMixin {
    @Inject(method = "getRandomItems(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V", at = @At("HEAD"), require = 0)
    private void skfabric$loot(LootContext ctx, java.util.function.Consumer<?> out, CallbackInfo ci) {
        McHooks.fire("loot generate", null, "world", ctx.getLevel());
    }
}

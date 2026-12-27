package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(targets = "net.minecraft.world.entity.monster.illager.SpellcasterIllager$SpellcasterUseSpellGoal")
public abstract class EvSpellCastMixin {
    @Inject(method = "start", at = @At("HEAD"), require = 0)
    private void skfabric$spell(CallbackInfo ci) {
        for (Class<?> k = this.getClass(); k != null; k = k.getSuperclass())
            for (var f : k.getDeclaredFields()) if (net.minecraft.world.entity.monster.illager.SpellcasterIllager.class.isAssignableFrom(f.getType())) {
                try { f.setAccessible(true); McHooks.fire("entity spell cast", (net.minecraft.world.entity.Entity) f.get(this)); } catch (ReflectiveOperationException ignored) { }
                return;
            }
    }
}

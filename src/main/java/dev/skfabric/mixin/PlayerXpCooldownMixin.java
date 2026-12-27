package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Emits the Skript player experience cooldown change event when vanilla's
 * takeXpDelay field changes. The Player.tick() and takeXpDelay members were
 * checked against the supplied Minecraft 26.3 server jar.
 */
@Mixin(Player.class)
public abstract class PlayerXpCooldownMixin {
    @Shadow public int takeXpDelay;
    @Unique private int skfabric$lastXpDelay = Integer.MIN_VALUE;

    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void skfabric$xpCooldownChanged(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (self.level().isClientSide()) return;
        int current = this.takeXpDelay;
        int previous = this.skfabric$lastXpDelay;
        if (previous != Integer.MIN_VALUE && previous != current) {
            McHooks.fire("experience cooldown change", self,
                "old-cooldown", (double) previous,
                "new-cooldown", (double) current,
                "cooldown", (double) current);
        }
        this.skfabric$lastXpDelay = current;
    }
}

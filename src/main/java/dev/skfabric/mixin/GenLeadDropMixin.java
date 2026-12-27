package dev.skfabric.mixin;

import dev.skfabric.mc.AdditionalMinecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ItemLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets scripts block (or, via the unleash event, force) the lead item that drops when a leash ends. require=0; unverified in game. */
@Mixin(Entity.class)
public abstract class GenLeadDropMixin {
    @Inject(method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$leadDrop(ServerLevel level, ItemLike item, CallbackInfoReturnable<ItemEntity> cir) {
        if (AdditionalMinecraft.onLeadSpawn((Entity) (Object) this, item)) cir.setReturnValue(null);
    }
}

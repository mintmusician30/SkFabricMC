package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(BrewingStandBlockEntity.class)
public abstract class EvBrewingMixin {
    private static final ThreadLocal<int[]> BEFORE = new ThreadLocal<>();
    @Inject(method = "serverTick", at = @At("HEAD"), require = 0)
    private static void skfabric$before(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.BrewingStandBlockEntity be, CallbackInfo ci) {
        Object f = Mc.getField(be, BrewingStandBlockEntity.class, "fuel"), t = Mc.getField(be, BrewingStandBlockEntity.class, "brewTime");
        BEFORE.set(new int[]{f instanceof Number n ? n.intValue() : 0, t instanceof Number n2 ? n2.intValue() : 0});
    }
    @Inject(method = "serverTick", at = @At("RETURN"), require = 0)
    private static void skfabric$after(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.BrewingStandBlockEntity be, CallbackInfo ci) {
        int[] b = BEFORE.get(); BEFORE.remove(); if (b == null) return;
        Object f = Mc.getField(be, BrewingStandBlockEntity.class, "fuel"), t = Mc.getField(be, BrewingStandBlockEntity.class, "brewTime");
        int fuel = f instanceof Number n ? n.intValue() : 0, time = t instanceof Number n2 ? n2.intValue() : 0;
        if (fuel > b[0]) {
            dev.skfabric.engine.Ctx r = McHooks.fireAtResult("brew consume fuel", level, pos, "item", new ItemStack(Items.BLAZE_POWDER));
            if (r != null && (r.cancelled || Boolean.FALSE.equals(r.get("brew-consume")))) {
                Mc.setField(be, BrewingStandBlockEntity.class, "fuel", b[0]);
                be.setChanged();
            }
        }
        if (b[1] == 0 && time > 0) McHooks.fireAt("brew start", level, pos);
    }
}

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
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class EvFurnaceSmeltMixin {
    private static final ThreadLocal<Object[]> CTX = new ThreadLocal<>();
    private static final ThreadLocal<Integer> TIMER = new ThreadLocal<>();
    @Inject(method = "serverTick", at = @At("HEAD"), require = 0)
    private static void skfabric$enter(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity be, CallbackInfo ci) {
        CTX.set(new Object[]{level, pos});
        Object t = Mc.getField(be, AbstractFurnaceBlockEntity.class, "cookingTimer"); TIMER.set(t instanceof Number n ? n.intValue() : 0);
    }
    @Inject(method = "serverTick", at = @At("RETURN"), require = 0)
    private static void skfabric$leave(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity be, CallbackInfo ci) {
        CTX.remove(); Integer before = TIMER.get(); TIMER.remove();
        Object t = Mc.getField(be, AbstractFurnaceBlockEntity.class, "cookingTimer");
        if (before != null && before == 0 && t instanceof Number n && n.intValue() > 0 && Bus.has("furnace smelt start")) McHooks.fireAt("furnace smelt start", level, pos, "item", be.getItem(0).copy());
    }
    @Inject(method = "burn", at = @At("HEAD"), require = 0)
    private static void skfabric$smelt(net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> items, net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b, CallbackInfo ci) {
        Object[] c = CTX.get();
        if (c != null && Bus.has("furnace smelt")) McHooks.fireAt("furnace smelt", (ServerLevel) c[0], (BlockPos) c[1], "item", items.get(0).copy());
    }
}

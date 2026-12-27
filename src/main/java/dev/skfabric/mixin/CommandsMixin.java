package dev.skfabric.mixin;

import com.mojang.brigadier.ParseResults;
import dev.skfabric.mc.McEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** `on command`: runs before dispatch; cancel event stops the command. */
@Mixin(Commands.class)
public abstract class CommandsMixin {
    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$command(com.mojang.brigadier.ParseResults<net.minecraft.commands.CommandSourceStack> parse, java.lang.String command, CallbackInfo ci) {
        if (McEvents.onCommand(parse.getContext().getSource(), command)) ci.cancel();
    }
}

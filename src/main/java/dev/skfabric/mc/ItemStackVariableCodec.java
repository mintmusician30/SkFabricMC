package dev.skfabric.mc;

import dev.skfabric.engine.Vars;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

/** Registry-aware ItemStack variable codec. Encoding/decoding is performed on the server thread. */
public final class ItemStackVariableCodec implements Vars.Codec {
    @Override public String tag() { return "minecraft_itemstack_v1"; }

    private static RegistryOps<JsonElement> ops() {
        if (Mc.server == null) throw new IllegalStateException("Minecraft server registry access is not available yet");
        RegistryAccess access = Mc.server.registryAccess();
        return RegistryOps.create(JsonOps.INSTANCE, access);
    }

    @Override public String enc(Object value) {
        if (!(value instanceof ItemStack stack)) return null;
        if (stack.isEmpty()) return "{}";
        return ItemStack.CODEC.encodeStart(ops(), stack).getOrThrow(message -> new IllegalArgumentException("ItemStack encode failed: " + message)).toString();
    }

    @Override public Object dec(String encoded) {
        JsonElement json = JsonParser.parseString(encoded);
        return ItemStack.CODEC.parse(ops(), json).getOrThrow(message -> new IllegalArgumentException("ItemStack decode failed: " + message));
    }
}

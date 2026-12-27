package dev.skfabric.api;

/**
 * Entrypoint implemented by mods that extend SkFabric. Declare it in the addon's {@code fabric.mod.json}:
 * <pre>
 * "entrypoints": { "skfabric:addon": [ "com.example.MyAddon" ] },
 * "depends": { "skfabric": "*" }
 * </pre>
 * SkFabric calls {@link #onSkFabricLoad} once, after its built-in syntax is registered and before any script is parsed,
 * so scripts can use the addon's syntax from the very first load. Everything registered through the given
 * {@link AddonContext} is removed automatically when the addon is unloaded.
 */
public interface SkAddon {
    /** Register syntax, events, functions, types and placeholders. Runs on the main thread during mod initialization. */
    void onSkFabricLoad(AddonContext ctx);

    /** Called after every script (re)load has finished, e.g. to fire events or cache script-defined data. */
    default void onScriptsLoaded(AddonContext ctx) {}

    /** Called when the addon is being unloaded. Registrations made through the context are closed afterwards. */
    default void onSkFabricUnload(AddonContext ctx) {}
}

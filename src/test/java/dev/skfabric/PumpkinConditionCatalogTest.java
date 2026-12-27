package dev.skfabric;

import dev.skfabric.engine.Pat;

/** Pure parser-pattern regression checks for the exact catalog condition entries. */
public final class PumpkinConditionCatalogTest {
    private static int checks;
    private static void match(String pattern, String input) {
        checks++;
        if (new Pat(pattern).match(input) == null)
            throw new AssertionError("Pattern did not match: " + pattern + " <= " + input);
    }
    private static void noMatch(String pattern, String input) {
        checks++;
        if (new Pat(pattern).match(input) != null)
            throw new AssertionError("Pattern unexpectedly matched: " + pattern + " <= " + input);
    }
    public static void main(String[] args) {
        match("[the] event is cancel[l]ed", "the event is cancelled");
        match("[the] event (is not|isn't) cancel[l]ed", "event isn't cancelled");
        match("%strings% (is|are) alphanumeric", "abc123 is alphanumeric");
        match("%strings% (isn't|is not|aren't|are not) alphanumeric", "hello world is not alphanumeric");
        String going = "[creeper[s]] %livingentities% ((is|are)|1¦(isn't|is not|aren't|are not)) going to explode";
        String ignition = "[creeper[s]] %livingentities% ((is|are)|1¦(isn't|is not|aren't|are not)) in the (ignition|explosion) process";
        String ignited = "creeper[s] %livingentities% ((is|are)|1¦(isn't|is not|aren't|are not)) ignited";
        match(going, "creeper creeper is going to explode");
        match(going, "creeper creeper is not going to explode");
        match(ignition, "creeper creeper is in the ignition process");
        match(ignition, "creeper creeper isn't in the explosion process");
        match(ignited, "creeper creeper is ignited");
        match(ignited, "creeper creeper are not ignited");
        match("chunk [at] %number%, %number% (in|of) [world] %world% is[(1¦(n't| not))] loaded",
                "chunk at 1, 2 in world world is loaded");
        match("chunk [at] %number%, %number% (in|of) [world] %world% is[(1¦(n't| not))] loaded",
                "chunk 1, 2 of world world is not loaded");
        match("%scripts/worlds% (is|are)[1:(n't| not)] loaded", "world is loaded");
        match("script[s] %scripts% (is|are)[1:(n't| not)] loaded", "scripts test.sk are loaded");
        match("world[s] %worlds% (is|are)[1:(n't| not)] loaded", "worlds world are not loaded");
        checks++;
        String[] captured = new Pat("%strings% (is|are) alphanumeric").match("hello world is alphanumeric");
        if (captured == null || !"hello world".equals(captured[0]))
            throw new AssertionError("String argument capture failed for non-alphanumeric input");
        System.out.println("PumpkinConditionCatalogTest: " + checks + " checks passed");
    }
}

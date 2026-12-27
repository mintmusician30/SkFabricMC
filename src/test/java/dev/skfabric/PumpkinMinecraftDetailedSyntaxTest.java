package dev.skfabric;

import dev.skfabric.engine.*;

import java.util.concurrent.atomic.AtomicReference;

/** Verifies the source-aware handler path used by Pumpkin branch-sensitive effects/conditions. */
public final class PumpkinMinecraftDetailedSyntaxTest {
    public static void main(String[] args) {
        Syntax.clearAll();
        AtomicReference<String> effectSource = new AtomicReference<>();
        Syntax.effectDetailed("signal %string%", (ctx, values, source) -> effectSource.set(source));
        Syntax.Hit<Syntax.Eff> effect = Syntax.matchEffect("signal ready");
        if (effect == null) throw new AssertionError("detailed effect didn't match");
        effect.fn().run(new Ctx(), new Expr[]{Expr.constant("ready")}, "signal ready");
        if (!"signal ready".equals(effectSource.get())) throw new AssertionError("effect source text wasn't propagated");

        Syntax.condDetailed("%string% begins %string%", (ctx, values, source) -> source.contains("begins"));
        Syntax.Hit<Syntax.Cond> condition = Syntax.matchCond("hello begins he");
        if (condition == null) throw new AssertionError("detailed condition didn't match");
        if (!condition.fn().test(new Ctx(), new Expr[]{Expr.constant("hello"), Expr.constant("he")}, "hello begins he"))
            throw new AssertionError("condition source text wasn't propagated");
        System.out.println("PumpkinMinecraftDetailedSyntaxTest: source-aware effect and condition handlers passed");
    }
}

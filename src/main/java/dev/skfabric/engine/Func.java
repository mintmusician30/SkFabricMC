package dev.skfabric.engine;

import java.util.*;

/** A script function. Runs synchronously; a `wait` inside a function ends the synchronous part. */
public final class Func {
    public final String name;
    public final List<String> pnames = new ArrayList<>();
    public final List<String> ptypes = new ArrayList<>();
    public final List<Expr> defaults = new ArrayList<>();
    public String returnType;
    public Block body;
    public String script;

    public Func(String name) { this.name = name; }

    private Ctx prepare(List<List<Object>> args, Ctx parent, boolean inheritEvents) {
        if (args.size() > pnames.size() && pnames.size() == 1 && ptypes.get(0).endsWith("s")) {
            List<Object> merged = new ArrayList<>();
            for (List<Object> l : args) merged.addAll(l);
            args = new ArrayList<>(List.of(merged));
        }
        if (args.size() > pnames.size())
            throw new SkriptException("Function " + name + " expects at most " + pnames.size() + " parameter(s), got " + args.size());
        Ctx c = new Ctx();
        c.script = script;
        if (inheritEvents && parent != null) c.ev.putAll(parent.ev);
        for (int i = 0; i < pnames.size(); i++) {
            List<Object> v = i < args.size() ? args.get(i) : null;
            if ((v == null || v.isEmpty()) && defaults.get(i) != null) v = defaults.get(i).all(c);
            if (v == null) throw new SkriptException("Function " + name + " is missing parameter '" + pnames.get(i) + "'");
            String key = "_" + pnames.get(i);
            if (v.size() == 1 && !ptypes.get(i).endsWith("s")) c.locals.set(key, v.get(0));
            else { c.locals.clear(key + "::"); for (int k = 0; k < v.size(); k++) c.locals.set(key + "::" + (k + 1), v.get(k)); c.locals.set(key, v.isEmpty() ? null : v.get(0)); }
        }
        return c;
    }

    public List<Object> call(List<List<Object>> args) {
        Ctx c = prepare(args, null, false);
        Limits.enterCall(name);
        try { body.run(c, () -> {}); } finally { Limits.exitCall(); }
        return c.ret;
    }

    /** Statement-form invocation supports `wait` inside a function and resumes the caller afterwards.
     * Expression-form calls remain synchronous because expressions do not currently have continuations. */
    public void callAsync(List<List<Object>> args, Ctx parent, Runnable next) {
        Ctx c = prepare(args, parent, true);
        boolean[] initial = {true};
        boolean[] completed = {false};
        Runnable finish = () -> {
            if (completed[0]) return;
            completed[0] = true;
            if (initial[0]) { parent.ret = c.ret; next.run(); }
            else {
                Limits.enterCall(name);
                try { parent.ret = c.ret; next.run(); }
                finally { Limits.exitCall(); }
            }
        };
        Limits.enterCall(name);
        try { body.run(c, finish); }
        finally { Limits.exitCall(); initial[0] = false; }
    }
}

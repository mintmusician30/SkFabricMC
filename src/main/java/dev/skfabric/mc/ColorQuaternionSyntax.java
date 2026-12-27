package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Display;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;

import java.util.*;
import java.util.function.Function;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/**
 * Colour channel accessors and quaternion maths. Colours in this project are plain Integer 0xRRGGBB values (see McTypes.COLORS); script numbers are
 * Doubles, so only Integers are treated as colours here. Quaternions are JOML {@link Quaternionf} (the type Minecraft uses for display rotations).
 * Compiled against 26.3; the display setters need a level and have not been run.
 */
public final class ColorQuaternionSyntax {
    private ColorQuaternionSyntax() {}

    private static void chain(String names, Function<Object, Object> get) {
        for (String n : names.split("\\|")) {
            Props.Def old = Props.find(n);
            Props.defPriority(n, o -> { Object v = get.apply(o); return v != null || old == null || old.get() == null ? v : old.get().apply(o); }, old == null ? null : old.set());
        }
    }
    @SuppressWarnings("unchecked")
    private static Quaternionf rot(Display d, String f) {
        try { var fld = Display.class.getDeclaredField(f); fld.setAccessible(true); return new Quaternionf((Quaternionf) d.getEntityData().get((EntityDataAccessor<Quaternionf>) fld.get(null))); }
        catch (ReflectiveOperationException e) { throw new SkriptException("Display field " + f + " is not available in this version"); }
    }
    @SuppressWarnings("unchecked")
    private static void setRot(Display d, String f, Quaternionf q) {
        try { var fld = Display.class.getDeclaredField(f); fld.setAccessible(true); d.getEntityData().set((EntityDataAccessor<Quaternionf>) fld.get(null), q); }
        catch (ReflectiveOperationException e) { throw new SkriptException("Display field " + f + " is not available in this version"); }
    }
    private static Quaternionf rotate(Quaternionf q, char axis, double degrees, boolean local) {
        float r = (float) Math.toRadians(degrees); Quaternionf out = new Quaternionf(q);
        switch (axis) {
            case 'x' -> { if (local) out.rotateLocalX(r); else out.rotateX(r); }
            case 'y' -> { if (local) out.rotateLocalY(r); else out.rotateY(r); }
            default -> { if (local) out.rotateLocalZ(r); else out.rotateZ(r); }
        }
        return out;
    }
    private static Types.Vector rotated(Types.Vector v, char axis, double degrees) {
        double r = Math.toRadians(degrees), cos = Math.cos(r), sin = Math.sin(r);
        return switch (axis) {
            case 'x' -> new Types.Vector(v.x(), v.y() * cos - v.z() * sin, v.y() * sin + v.z() * cos);
            case 'y' -> new Types.Vector(v.x() * cos + v.z() * sin, v.y(), -v.x() * sin + v.z() * cos);
            default -> new Types.Vector(v.x() * cos - v.y() * sin, v.x() * sin + v.y() * cos, v.z());
        };
    }

    public static void register() {
        // ---- colours (Integer 0xRRGGBB)
        chain("red value|red component", o -> o instanceof Integer i ? (Object) (double) ((i >> 16) & 255) : null);
        chain("green value|green component", o -> o instanceof Integer i ? (Object) (double) ((i >> 8) & 255) : null);
        chain("blue value|blue component", o -> o instanceof Integer i ? (Object) (double) (i & 255) : null);
        chain("alpha value|alpha component", o -> o instanceof Integer ? (Object) 255.0 : null);
        chain("hex code|hexadecimal code|hex|hexadecimal", o -> o instanceof Integer i ? String.format("#%06X", i & 0xFFFFFF) : null);

        // ---- quaternions
        chain("rotation angle", o -> o instanceof Quaternionf q ? (Object) Math.toDegrees(new AxisAngle4f(q).angle) : null);
        chain("rotation axis", o -> { if (!(o instanceof Quaternionf q)) return null; var a = new AxisAngle4f(q); return new Types.Vector(a.x, a.y, a.z); });
        Props.defPriority("left rotation|left transformation rotation", o -> o instanceof Display d ? rot(d, "DATA_LEFT_ROTATION_ID") : null, (o, v) -> { if (o instanceof Display d && v instanceof Quaternionf q) setRot(d, "DATA_LEFT_ROTATION_ID", q); });
        Props.defPriority("right rotation|right transformation rotation", o -> o instanceof Display d ? rot(d, "DATA_RIGHT_ROTATION_ID") : null, (o, v) -> { if (o instanceof Display d && v instanceof Quaternionf q) setRot(d, "DATA_RIGHT_ROTATION_ID", q); });
        for (char ax : new char[]{'x', 'y', 'z'}) {
            final char axis = ax;
            // rotate quaternions (in place) or a display's left rotation around a local axis
            for (String sep : new String[]{"-", " "})
                effect("rotate %quaternions/displays% around [the|its|their] local " + ax + sep + "ax(i|e)s by %number%", (c, a) -> {
                    double deg = Types.toNum(a[1].one(c));
                    for (Object o : a[0].all(c)) {
                        if (o instanceof Quaternionf q) q.set(rotate(q, axis, deg, true));
                        else if (o instanceof Display d) setRot(d, "DATA_LEFT_ROTATION_ID", rotate(rot(d, "DATA_LEFT_ROTATION_ID"), axis, deg, true));
                    } });
            for (String sep : new String[]{"-", " "}) {
                expr("%quaternions% rotated around [the|its|their] local " + ax + sep + "ax(i|e)s by %number%", a -> c -> { List<Object> out = new ArrayList<>(); double deg = Types.toNum(a[1].one(c)); for (Object o : a[0].all(c)) if (o instanceof Quaternionf q) out.add(rotate(q, axis, deg, true)); return out; });
                expr("%quaternions/vectors% rotated around [the] [global] " + ax + sep + "axis by %number%", a -> c -> { List<Object> out = new ArrayList<>(); double deg = Types.toNum(a[1].one(c));
                    for (Object o : a[0].all(c)) { if (o instanceof Quaternionf q) out.add(rotate(q, axis, deg, false)); else if (o instanceof Types.Vector v) out.add(rotated(v, axis, deg)); } return out; });
            }
        }
    }
}

package dev.skfabric.engine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * Pumpkin syntax. Every registration below has an executable value
 * factory; no catalog-only or no-op registrations are added here.
 */
public final class ExtraBasicExpressions {
    private ExtraBasicExpressions() {}
    private static int lastRegistered;
    public static int registeredCount() { return lastRegistered; }

    private static double num(Expr e, Ctx c) { return Types.toNum(e.one(c)); }
    private static String str(Expr e, Ctx c) { return Types.str(e.one(c)); }
    private static List<Object> mapped(Expr e, Ctx c, java.util.function.Function<Object,Object> f) {
        List<Object> out = new ArrayList<>(); for (Object v : e.all(c)) out.add(f.apply(v)); return out;
    }
    private static String words(String s) {
        return s.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
    private static String title(String s) {
        StringBuilder b = new StringBuilder(); boolean start = true;
        for (int i=0;i<s.length();i++) { char ch=s.charAt(i); b.append(start?Character.toTitleCase(ch):Character.toLowerCase(ch)); start=!Character.isLetterOrDigit(ch); }
        return b.toString();
    }
    private static String camel(String s, boolean pascal) {
        String[] w=words(s).toLowerCase(Locale.ROOT).split("\\s+"); StringBuilder b=new StringBuilder();
        for(int i=0;i<w.length;i++) if(!w[i].isEmpty()) { String x=w[i]; if(i>0||pascal) b.append(Character.toUpperCase(x.charAt(0))).append(x.substring(1)); else b.append(x); }
        return b.toString();
    }
    private static String snake(String s, String mode) {
        String v=words(s).toLowerCase(Locale.ROOT).replace(' ','_');
        return switch(mode) { case "upper" -> v.toUpperCase(Locale.ROOT); case "capital" -> title(v.replace('_',' ')).replace(' ','_'); case "screaming" -> v.toUpperCase(Locale.ROOT); default -> v; };
    }
    private static String kebab(String s, String mode) {
        String v=words(s).toLowerCase(Locale.ROOT).replace(' ','-');
        return switch(mode) { case "upper" -> v.toUpperCase(Locale.ROOT); case "capital" -> title(v.replace('-',' ')).replace(' ','-'); default -> v; };
    }
    private static String hash(String s, String algorithm) {
        try { byte[] b=MessageDigest.getInstance(algorithm).digest(s.getBytes(StandardCharsets.UTF_8)); return HexFormat.of().formatHex(b); }
        catch (NoSuchAlgorithmException e) { throw new SkriptException("Hash algorithm unavailable: " + algorithm); }
    }
    private static String chars(String s, int from, int to) {
        int[] cps=s.codePoints().toArray(); int a=Math.max(1,from), b=Math.min(cps.length,to);
        if(a>b) return ""; return new String(cps,a-1,b-a+1);
    }
    private static List<Object> numberRange(double from, double to, double step) {
        List<Object> out=new ArrayList<>(); if(step==0) throw new SkriptException("Range step cannot be zero");
        if((to-from)*step<0) return out;
        for(double x=from; step>0?x<=to:x>=to; x+=step) { if(out.size()>=100000) throw new SkriptException("Range exceeds 100,000 values"); out.add(x); }
        return out;
    }

    public static int register() {
        int before=Syntax.counts()[3];
        // Pumpkin constant and numeric expressions.
        Syntax.expr("[a[n]] eternity", a -> Expr.constant(new Types.Timespan(Long.MAX_VALUE)));
        Syntax.expr("forever", a -> Expr.constant(new Types.Timespan(Long.MAX_VALUE)));
        Syntax.expr("[a[n]] indefinite duration", a -> Expr.constant(new Types.Timespan(Long.MAX_VALUE)));
        Syntax.expr("[the] minimum double value", a -> Expr.constant(-Double.MAX_VALUE));
        Syntax.expr("[the] maximum long value", a -> Expr.constant((double)Long.MAX_VALUE));
        Syntax.expr("positive infinity value", a -> Expr.constant(Double.POSITIVE_INFINITY));
        Syntax.expr("∞ value", a -> Expr.constant(Double.POSITIVE_INFINITY));
        Syntax.expr("infinity value", a -> Expr.constant(Double.POSITIVE_INFINITY));
        Syntax.expr("value of positive infinity", a -> Expr.constant(Double.POSITIVE_INFINITY));
        Syntax.expr("[the] minimum float value", a -> Expr.constant((double)-Float.MAX_VALUE));
        Syntax.expr("π", a -> Expr.constant(Math.PI));
        Syntax.expr("nl", a -> Expr.constant("\n"));
        Syntax.expr("new line", a -> Expr.constant("\n"));
        Syntax.expr("line break", a -> Expr.constant("\n"));
        Syntax.expr("negative infinity value", a -> Expr.constant(Double.NEGATIVE_INFINITY));
        Syntax.expr("value of negative infinity", a -> Expr.constant(Double.NEGATIVE_INFINITY));
        Syntax.expr("[the] minimum long value", a -> Expr.constant((double)Long.MIN_VALUE));
        Syntax.expr("[the] maximum integer value", a -> Expr.constant((double)Integer.MAX_VALUE));
        Syntax.expr("[the] maximum double value", a -> Expr.constant(Double.MAX_VALUE));
        Syntax.expr("[the] minimum integer value", a -> Expr.constant((double)Integer.MIN_VALUE));
        Syntax.expr("NaN value", a -> Expr.constant(Double.NaN));
        Syntax.expr("value of NaN", a -> Expr.constant(Double.NaN));
        Syntax.expr("[the] maximum float value", a -> Expr.constant((double)Float.MAX_VALUE));

        // Pumpkin string-analysis and ordering expressions.
        Syntax.expr("number of upper case characters in %string%", a -> Expr.fn(c -> (double)str(a[0],c).codePoints().filter(Character::isUpperCase).count()));
        Syntax.expr("number of lower case characters in %string%", a -> Expr.fn(c -> (double)str(a[0],c).codePoints().filter(Character::isLowerCase).count()));
        Syntax.expr("number of digit characters in %string%", a -> Expr.fn(c -> (double)str(a[0],c).codePoints().filter(Character::isDigit).count()));
        Syntax.expr("alphabetically sorted %strings%", a -> c -> { List<Object> l=new ArrayList<>(a[0].all(c)); l.sort(Comparator.comparing(Types::str,String.CASE_INSENSITIVE_ORDER)); return l; });
        Syntax.expr("%strings% hashed with MD5", a -> c -> mapped(a[0],c,v->hash(Types.str(v),"MD5")));
        Syntax.expr("%strings% hashed with SHA-256", a -> c -> mapped(a[0],c,v->hash(Types.str(v),"SHA-256")));
        Syntax.expr("%strings% hashed with SHA-384", a -> c -> mapped(a[0],c,v->hash(Types.str(v),"SHA-384")));
        Syntax.expr("%strings% hashed with SHA-512", a -> c -> mapped(a[0],c,v->hash(Types.str(v),"SHA-512")));
        Syntax.expr("%strings% repeated %integer% times", a -> c -> { int n=(int)num(a[1],c); if(n<0||n>10000) throw new SkriptException("Repeat count must be between 0 and 10000"); List<Object> out=new ArrayList<>(); for(Object v:a[0].all(c)) out.add(Types.str(v).repeat(n)); return out; });
        Syntax.expr("character from code point %integer%", a -> Expr.fn(c -> { int cp=(int)num(a[0],c); if(!Character.isValidCodePoint(cp)) return null; return new String(Character.toChars(cp)); }));
        Syntax.expr("%number% percent of %numbers%", a -> c -> mapped(a[1],c,v -> Types.toNum(v)*num(a[0],c)/100.0));
        Syntax.expr("once", a -> Expr.constant(1.0));
        Syntax.expr("twice", a -> Expr.constant(2.0));
        Syntax.expr("thrice", a -> Expr.constant(3.0));

        // Case-conversion family from Pumpkin's text expressions.
        Syntax.expr("%strings% in upper case", a -> c -> mapped(a[0],c,v->Types.str(v).toUpperCase(Locale.ROOT)));
        Syntax.expr("upper case %strings%", a -> c -> mapped(a[0],c,v->Types.str(v).toUpperCase(Locale.ROOT)));
        Syntax.expr("%strings% in lower case", a -> c -> mapped(a[0],c,v->Types.str(v).toLowerCase(Locale.ROOT)));
        Syntax.expr("lower case %strings%", a -> c -> mapped(a[0],c,v->Types.str(v).toLowerCase(Locale.ROOT)));
        Syntax.expr("capitalized %strings%", a -> c -> mapped(a[0],c,v->title(Types.str(v))));
        Syntax.expr("%strings% in proper case", a -> c -> mapped(a[0],c,v->title(Types.str(v))));
        Syntax.expr("proper case %strings%", a -> c -> mapped(a[0],c,v->title(Types.str(v))));
        Syntax.expr("%strings% in title case", a -> c -> mapped(a[0],c,v->title(Types.str(v))));
        Syntax.expr("title case %strings%", a -> c -> mapped(a[0],c,v->title(Types.str(v))));
        Syntax.expr("%strings% in camel case", a -> c -> mapped(a[0],c,v->camel(Types.str(v),false)));
        Syntax.expr("camel case %strings%", a -> c -> mapped(a[0],c,v->camel(Types.str(v),false)));
        Syntax.expr("%strings% in pascal case", a -> c -> mapped(a[0],c,v->camel(Types.str(v),true)));
        Syntax.expr("pascal case %strings%", a -> c -> mapped(a[0],c,v->camel(Types.str(v),true)));
        Syntax.expr("%strings% in snake case", a -> c -> mapped(a[0],c,v->snake(Types.str(v),"lower")));
        Syntax.expr("snake case %strings%", a -> c -> mapped(a[0],c,v->snake(Types.str(v),"lower")));
        Syntax.expr("%strings% in upper snake case", a -> c -> mapped(a[0],c,v->snake(Types.str(v),"upper")));
        Syntax.expr("upper snake case %strings%", a -> c -> mapped(a[0],c,v->snake(Types.str(v),"upper")));
        Syntax.expr("%strings% in capital snake case", a -> c -> mapped(a[0],c,v->snake(Types.str(v),"capital")));
        Syntax.expr("capital snake case %strings%", a -> c -> mapped(a[0],c,v->snake(Types.str(v),"capital")));
        Syntax.expr("%strings% in screaming snake case", a -> c -> mapped(a[0],c,v->snake(Types.str(v),"screaming")));
        Syntax.expr("screaming snake case %strings%", a -> c -> mapped(a[0],c,v->snake(Types.str(v),"screaming")));
        Syntax.expr("%strings% in kebab case", a -> c -> mapped(a[0],c,v->kebab(Types.str(v),"lower")));
        Syntax.expr("kebab case %strings%", a -> c -> mapped(a[0],c,v->kebab(Types.str(v),"lower")));
        Syntax.expr("%strings% in upper kebab case", a -> c -> mapped(a[0],c,v->kebab(Types.str(v),"upper")));
        Syntax.expr("upper kebab case %strings%", a -> c -> mapped(a[0],c,v->kebab(Types.str(v),"upper")));
        Syntax.expr("%strings% in capital kebab case", a -> c -> mapped(a[0],c,v->kebab(Types.str(v),"capital")));
        Syntax.expr("capital kebab case %strings%", a -> c -> mapped(a[0],c,v->kebab(Types.str(v),"capital")));

        // Substring, joining and splitting expressions.
        Syntax.expr("the first character of %strings%", a -> c -> mapped(a[0],c,v->chars(Types.str(v),1,1)));
        Syntax.expr("the last character of %strings%", a -> c -> mapped(a[0],c,v->{String s=Types.str(v);return chars(s,s.length(),s.length());}));
        Syntax.expr("the first %number% characters of %strings%", a -> c -> mapped(a[1],c,v->chars(Types.str(v),1,(int)num(a[0],c))));
        Syntax.expr("the last %number% characters of %strings%", a -> c -> mapped(a[1],c,v->{String s=Types.str(v);return chars(s,s.length()-(int)num(a[0],c)+1,s.length());}));
        Syntax.expr("%strings% substring from %number% to %number%", a -> c -> mapped(a[0],c,v->chars(Types.str(v),(int)num(a[1],c),(int)num(a[2],c))));
        Syntax.expr("the characters at index %numbers% in %strings%", a -> c -> { List<Object> out=new ArrayList<>(); for(Object s:a[1].all(c)) for(Object ix:a[0].all(c)) out.add(chars(Types.str(s),(int)Types.toNum(ix),(int)Types.toNum(ix))); return out; });
        Syntax.expr("concat %strings% with delimiter %string%", a -> Expr.fn(c -> String.join(str(a[1],c), a[0].all(c).stream().map(Types::str).toList())));
        Syntax.expr("join %strings% with delimiter %string%", a -> Expr.fn(c -> String.join(str(a[1],c), a[0].all(c).stream().map(Types::str).toList())));
        Syntax.expr("split %string% at delimiter %string%", a -> Expr.fn(c -> new ArrayList<Object>(Arrays.asList(str(a[0],c).split(Pattern.quote(str(a[1],c)),-1)))));
        Syntax.expr("%string% split at delimiter %string%", a -> Expr.fn(c -> new ArrayList<Object>(Arrays.asList(str(a[0],c).split(Pattern.quote(str(a[1],c)),-1)))));
        Syntax.expr("regex split %string% at delimiter %string%", a -> Expr.fn(c -> { try { return new ArrayList<Object>(Arrays.asList(str(a[0],c).split(str(a[1],c),-1))); } catch(RuntimeException e) { throw new SkriptException("Invalid split regular expression"); } }));
        Syntax.expr("%string% regex split at delimiter %string%", a -> Expr.fn(c -> { try { return new ArrayList<Object>(Arrays.asList(str(a[0],c).split(str(a[1],c),-1))); } catch(RuntimeException e) { throw new SkriptException("Invalid split regular expression"); } }));

        // Numeric ranges, conversions and date arithmetic.
        Syntax.expr("numbers between %number% and %number%", a -> c -> numberRange(num(a[0],c),num(a[1],c),1));
        Syntax.expr("integers between %number% and %number%", a -> c -> numberRange(Math.ceil(num(a[0],c)),Math.floor(num(a[1],c)),1));
        Syntax.expr("decimals between %number% and %number%", a -> c -> numberRange(num(a[0],c),num(a[1],c),0.1));
        Syntax.expr("%number% in degrees", a -> Expr.fn(c -> Math.toDegrees(num(a[0],c))));
        Syntax.expr("%number% in radians", a -> Expr.fn(c -> Math.toRadians(num(a[0],c))));
        Syntax.expr("%numbers% in degrees", a -> c -> mapped(a[0],c,v->Math.toDegrees(Types.toNum(v))));
        Syntax.expr("%numbers% in radians", a -> c -> mapped(a[0],c,v->Math.toRadians(Types.toNum(v))));
        Syntax.expr("the time since %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d ? new Types.Timespan(System.currentTimeMillis()-d.millis()) : null));
        Syntax.expr("the time remaining until %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d ? new Types.Timespan(d.millis()-System.currentTimeMillis()) : null));
        Syntax.expr("%timespan% ago before date %object%", a -> Expr.fn(c -> a[1].one(c) instanceof Types.Date d && a[0].one(c) instanceof Types.Timespan t ? new Types.Date(d.millis()-t.ticks()*50L) : null));
        Syntax.expr("%timespan% later from date %object%", a -> Expr.fn(c -> a[1].one(c) instanceof Types.Date d && a[0].one(c) instanceof Types.Timespan t ? new Types.Date(d.millis()+t.ticks()*50L) : null));
        Syntax.expr("(a|an) random uuid", a -> Expr.fn(c -> UUID.randomUUID().toString()));
        Syntax.expr("(a|an) random alphanumeric character from %string% to %string%", a -> Expr.fn(c -> randomChar(str(a[0],c),str(a[1],c))));
        Syntax.expr("shuffled %objects%", a -> c -> { List<Object> out=new ArrayList<>(a[0].all(c)); Collections.shuffle(out); return out; });
        Syntax.expr("any one of the %objects%", a -> Expr.fn(c -> { List<Object> l=a[0].all(c); return l.isEmpty()?null:l.get(ThreadLocalRandom.current().nextInt(l.size())); }));
        Syntax.expr("the amount of %objects%", a -> Expr.fn(c -> (double)a[0].all(c).size()));
        Syntax.expr("the number of %objects%", a -> Expr.fn(c -> (double)a[0].all(c).size()));
        Syntax.expr("the inverse of %booleans%", a -> c -> mapped(a[0],c,v->!Types.truthy(v)));
        Syntax.expr("inverse of %booleans%", a -> c -> mapped(a[0],c,v->!Types.truthy(v)));
        Syntax.expr("(a|an) random integer from %number% to %number%", a -> Expr.fn(c -> { long x=(long)num(a[0],c),y=(long)num(a[1],c); long lo=Math.min(x,y),hi=Math.max(x,y); if(hi==Long.MAX_VALUE) return (double)ThreadLocalRandom.current().nextLong(lo,hi); return (double)ThreadLocalRandom.current().nextLong(lo,hi+1); }));
        Syntax.expr("random integers from %number% to %number%", a -> c -> { long x=(long)num(a[0],c),y=(long)num(a[1],c); if(Math.abs((double)y-x)>100000) throw new SkriptException("Random integer range exceeds 100,000 values"); List<Object> out=new ArrayList<>(); for(long i=Math.min(x,y);i<=Math.max(x,y);i++) out.add((double)i); Collections.shuffle(out); return out; });
        Syntax.expr("first index of %string% in %string%", a -> Expr.fn(c -> { int i=str(a[1],c).indexOf(str(a[0],c)); return i<0?null:(double)i+1; }));
        Syntax.expr("last index of %string% in %string%", a -> Expr.fn(c -> { int i=str(a[1],c).lastIndexOf(str(a[0],c)); return i<0?null:(double)i+1; }));
        Syntax.expr("all positions of %string% in %string%", a -> Expr.fn(c -> { String needle=str(a[0],c),hay=str(a[1],c); List<Object> out=new ArrayList<>(); if(needle.isEmpty()) return out; for(int i=hay.indexOf(needle);i>=0;i=hay.indexOf(needle,i+1)) out.add((double)i+1); return out; }));

        lastRegistered=Syntax.counts()[3]-before;
        return lastRegistered;
    }

    private static String randomChar(String from, String to) {
        if(from.isEmpty()||to.isEmpty()) return "";
        int a=from.codePointAt(0), b=to.codePointAt(0), lo=Math.min(a,b), hi=Math.max(a,b);
        if(hi-lo>100000) throw new SkriptException("Character range is too large");
        List<Integer> allowed=new ArrayList<>();
        for(int cp=lo;cp<=hi;cp++) if(Character.isLetterOrDigit(cp)) allowed.add(cp);
        if(allowed.isEmpty()) return "";
        int cp=allowed.get(ThreadLocalRandom.current().nextInt(allowed.size()));
        return new String(Character.toChars(cp));
    }
}

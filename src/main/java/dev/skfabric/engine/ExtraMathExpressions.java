package dev.skfabric.engine;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;

/**
 * Pumpkin syntax. One hundred additional executable expression
 * registrations. These are implemented as pure engine expressions and are not
 * catalog-only aliases; Minecraft-dependent Pumpkin patterns remain separate work.
 */
public final class ExtraMathExpressions {
    private ExtraMathExpressions() {}
    private static int count;
    public static int registeredCount() { return count; }
    private static double n(Expr e, Ctx c) { return Types.toNum(e.one(c)); }
    private static String s(Expr e, Ctx c) { return Types.str(e.one(c)); }
    private static List<Object> map(Expr e, Ctx c, java.util.function.Function<Object,Object> f) {
        List<Object> out = new ArrayList<>(); for (Object v : e.all(c)) out.add(f.apply(v)); return out;
    }
    private static String digest(String value, String alg) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance(alg).digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception ex) { throw new SkriptException("Digest unavailable: " + alg); }
    }
    private static String pad(String value, int width, String fill, boolean left) {
        if (width <= value.length()) return value;
        if (width > 100000) throw new SkriptException("Padding width exceeds 100000");
        if (fill.isEmpty()) throw new SkriptException("Padding text cannot be empty");
        StringBuilder b = new StringBuilder(value);
        while (b.length() < width) { if (left) b.insert(0, fill); else b.append(fill); }
        return left ? b.substring(b.length()-width) : b.substring(0,width);
    }
    private static List<Object> sorted(Expr e, Ctx c, Comparator<Object> cmp) { List<Object> l=new ArrayList<>(e.all(c)); l.sort(cmp); return l; }
    private static List<Object> words(String text) {
        List<Object> out = new ArrayList<>(); Matcher m=Pattern.compile("[\\p{L}\\p{N}_']+").matcher(text);
        while(m.find()) out.add(m.group()); return out;
    }
    private static List<Object> unique(List<Object> in) { LinkedHashSet<Object> set=new LinkedHashSet<>(in); return new ArrayList<>(set); }
    private static String slug(String in) { return Normalizer.normalize(in, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "").replaceAll("[^\\p{Alnum}]+", "-").replaceAll("^-|-$", "").toLowerCase(Locale.ROOT); }

    public static int register() {
        int before=Syntax.counts()[3];
        // Numeric transforms and statistics (1-20).
        Syntax.expr("%number% squared", a -> Expr.fn(c -> Math.pow(n(a[0],c),2)));
        Syntax.expr("%number% cubed", a -> Expr.fn(c -> Math.pow(n(a[0],c),3)));
        Syntax.expr("quadratic mean of %number% and %number%", a -> Expr.fn(c -> Math.sqrt((n(a[0],c)*n(a[0],c)+n(a[1],c)*n(a[1],c))/2.0)));
        Syntax.expr("geometric mean of %number% and %number%", a -> Expr.fn(c -> Math.sqrt(n(a[0],c)*n(a[1],c))));
        Syntax.expr("reciprocal of %number%", a -> Expr.fn(c -> 1.0/n(a[0],c)));
        Syntax.expr("%number% to the power of %number%", a -> Expr.fn(c -> Math.pow(n(a[0],c),n(a[1],c))));
        Syntax.expr("remainder of %number% divided by %number%", a -> Expr.fn(c -> n(a[1],c)==0?Double.NaN:n(a[0],c)%n(a[1],c)));
        Syntax.expr("%number% as (a|an) percentage of %number%", a -> Expr.fn(c -> n(a[1],c)==0?Double.NaN:n(a[0],c)/n(a[1],c)*100));
        Syntax.expr("percentage increase from %number% to %number%", a -> Expr.fn(c -> n(a[0],c)==0?Double.NaN:(n(a[1],c)-n(a[0],c))/Math.abs(n(a[0],c))*100));
        Syntax.expr("percentage decrease from %number% to %number%", a -> Expr.fn(c -> n(a[0],c)==0?Double.NaN:(n(a[0],c)-n(a[1],c))/Math.abs(n(a[0],c))*100));
        Syntax.expr("distance between numbers %number% and %number%", a -> Expr.fn(c -> Math.abs(n(a[0],c)-n(a[1],c))));
        Syntax.expr("harmonic mean of %number% and %number%", a -> Expr.fn(c -> { double x=n(a[0],c),y=n(a[1],c); return x+y==0?Double.NaN:2*x*y/(x+y); }));
        Syntax.expr("linear interpolation between %number% and %number% at %number%", a -> Expr.fn(c -> n(a[0],c)+(n(a[1],c)-n(a[0],c))*n(a[2],c)));
        Syntax.expr("%number% clamped from %number% to %number%", a -> Expr.fn(c -> Math.max(Math.min(n(a[1],c),n(a[2],c)),Math.min(Math.max(n(a[1],c),n(a[2],c)),n(a[0],c)))));
        Syntax.expr("signum of %number%", a -> Expr.fn(c -> Math.signum(n(a[0],c))));
        Syntax.expr("ceiling of %number%", a -> Expr.fn(c -> Math.ceil(n(a[0],c))));
        Syntax.expr("truncated %number%", a -> Expr.fn(c -> (double)(long)n(a[0],c)));
        Syntax.expr("fractional part of %number%", a -> Expr.fn(c -> n(a[0],c)-Math.floor(n(a[0],c))));
        Syntax.expr("percentage remainder of %number%", a -> Expr.fn(c -> n(a[0],c)%100));
        Syntax.expr("Euclidean distance of %number% and %number%", a -> Expr.fn(c -> Math.hypot(n(a[0],c),n(a[1],c))));
        Syntax.expr("absolute difference of %number% and %number%", a -> Expr.fn(c -> Math.abs(n(a[0],c)-n(a[1],c))));

        // String inspection, transformation and formatting (21-45).
        Syntax.expr("word count of %string%", a -> Expr.fn(c -> (double)words(s(a[0],c)).size()));
        Syntax.expr("words in %string%", a -> c -> words(s(a[0],c)));
        Syntax.expr("string length in code points of %string%", a -> Expr.fn(c -> (double)s(a[0],c).codePointCount(0,s(a[0],c).length())));
        Syntax.expr("string length in bytes of %string%", a -> Expr.fn(c -> (double)s(a[0],c).getBytes(StandardCharsets.UTF_8).length));
        Syntax.expr("string reversed by words %string%", a -> Expr.fn(c -> String.join(" ", new StringBuilder(s(a[0],c)).reverse().toString().split("\\s+"))));
        Syntax.expr("remove whitespace from %string%", a -> Expr.fn(c -> s(a[0],c).replaceAll("\\s+","")));
        Syntax.expr("collapse whitespace in %string%", a -> Expr.fn(c -> s(a[0],c).trim().replaceAll("\\s+"," ")));
        Syntax.expr("remove punctuation from %string%", a -> Expr.fn(c -> s(a[0],c).replaceAll("[\\p{Punct}]","")));
        Syntax.expr("remove non letters from %string%", a -> Expr.fn(c -> s(a[0],c).replaceAll("[^\\p{L}]","")));
        Syntax.expr("remove non digits from %string%", a -> Expr.fn(c -> s(a[0],c).replaceAll("[^\\p{N}]","")));
        Syntax.expr("slug of %string%", a -> Expr.fn(c -> slug(s(a[0],c))));
        Syntax.expr("MD5 digest of %string%", a -> Expr.fn(c -> digest(s(a[0],c),"MD5")));
        Syntax.expr("SHA1 digest of %string%", a -> Expr.fn(c -> digest(s(a[0],c),"SHA-1")));
        Syntax.expr("SHA256 digest of %string%", a -> Expr.fn(c -> digest(s(a[0],c),"SHA-256")));
        Syntax.expr("SHA512 digest of %string%", a -> Expr.fn(c -> digest(s(a[0],c),"SHA-512")));
        Syntax.expr("left padded %string% with %string% to %number%", a -> Expr.fn(c -> pad(s(a[0],c),(int)n(a[2],c),s(a[1],c),true)));
        Syntax.expr("right padded %string% with %string% to %number%", a -> Expr.fn(c -> pad(s(a[0],c),(int)n(a[2],c),s(a[1],c),false)));
        Syntax.expr("string with first letter capitalized %string%", a -> Expr.fn(c -> { String v=s(a[0],c); return v.isEmpty()?v:v.substring(0,1).toUpperCase(Locale.ROOT)+v.substring(1); }));
        Syntax.expr("lowercase first letter of %string%", a -> Expr.fn(c -> { String v=s(a[0],c); return v.isEmpty()?v:v.substring(0,1).toLowerCase(Locale.ROOT)+v.substring(1); }));
        Syntax.expr("swap case of %string%", a -> Expr.fn(c -> { String v=s(a[0],c); StringBuilder b=new StringBuilder(); v.codePoints().forEach(cp -> b.appendCodePoint(Character.isUpperCase(cp)?Character.toLowerCase(cp):Character.toUpperCase(cp))); return b.toString(); }));
        Syntax.expr("repeat %string% with separator %string% %number% times", a -> Expr.fn(c -> { int x=(int)n(a[2],c); if(x<0||x>10000) throw new SkriptException("Repeat count must be between 0 and 10000"); return String.join(s(a[1],c),Collections.nCopies(x,s(a[0],c))); }));
        Syntax.expr("text before first %string% in %string%", a -> Expr.fn(c -> { String v=s(a[1],c); int i=v.indexOf(s(a[0],c)); return i<0?v:v.substring(0,i); }));
        Syntax.expr("text after first %string% in %string%", a -> Expr.fn(c -> { String v=s(a[1],c); int i=v.indexOf(s(a[0],c)); return i<0?"":v.substring(i+s(a[0],c).length()); }));
        Syntax.expr("text before last %string% in %string%", a -> Expr.fn(c -> { String v=s(a[1],c); int i=v.lastIndexOf(s(a[0],c)); return i<0?v:v.substring(0,i); }));
        Syntax.expr("text after last %string% in %string%", a -> Expr.fn(c -> { String v=s(a[1],c); int i=v.lastIndexOf(s(a[0],c)); return i<0?"":v.substring(i+s(a[0],c).length()); }));

        // Collection operations (46-70).
        Syntax.expr("unique values of %objects%", a -> c -> unique(a[0].all(c)));
        Syntax.expr("sorted ascending %numbers%", a -> c -> sorted(a[0],c,Comparator.comparingDouble(Types::toNum)));
        Syntax.expr("sorted descending %numbers%", a -> c -> sorted(a[0],c,Comparator.comparingDouble(Types::toNum).reversed()));
        Syntax.expr("sorted strings ascending %strings%", a -> c -> sorted(a[0],c,Comparator.comparing(Types::str,String.CASE_INSENSITIVE_ORDER)));
        Syntax.expr("sorted strings descending %strings%", a -> c -> sorted(a[0],c,Comparator.comparing(Types::str,String.CASE_INSENSITIVE_ORDER).reversed()));
        Syntax.expr("first unique values of %objects%", a -> c -> unique(a[0].all(c)));
        Syntax.expr("count unique values in %objects%", a -> Expr.fn(c -> (double)unique(a[0].all(c)).size()));
        Syntax.expr("second item of %objects%", a -> Expr.fn(c -> { List<Object> l=a[0].all(c); return l.size()>1?l.get(1):null; }));
        Syntax.expr("third item of %objects%", a -> Expr.fn(c -> { List<Object> l=a[0].all(c); return l.size()>2?l.get(2):null; }));
        Syntax.expr("middle item of %objects%", a -> Expr.fn(c -> { List<Object> l=a[0].all(c); return l.isEmpty()?null:l.get((l.size()-1)/2); }));
        Syntax.expr("items between index %number% and %number% of %objects%", a -> c -> { List<Object> l=a[2].all(c),o=new ArrayList<>(); int x=Math.max(1,(int)n(a[0],c)),y=Math.min(l.size(),(int)n(a[1],c)); for(int i=x-1;i<y;i++)o.add(l.get(i)); return o; });
        Syntax.expr("take first %number% items from %objects%", a -> c -> { List<Object> l=a[1].all(c); return new ArrayList<>(l.subList(0,Math.max(0,Math.min(l.size(),(int)n(a[0],c))))); });
        Syntax.expr("take last %number% items from %objects%", a -> c -> { List<Object> l=a[1].all(c); int x=Math.max(0,Math.min(l.size(),(int)n(a[0],c))); return new ArrayList<>(l.subList(l.size()-x,l.size())); });
        Syntax.expr("drop first %number% items from %objects%", a -> c -> { List<Object> l=a[1].all(c); int x=Math.max(0,Math.min(l.size(),(int)n(a[0],c))); return new ArrayList<>(l.subList(x,l.size())); });
        Syntax.expr("drop last %number% items from %objects%", a -> c -> { List<Object> l=a[1].all(c); int x=Math.max(0,Math.min(l.size(),(int)n(a[0],c))); return new ArrayList<>(l.subList(0,l.size()-x)); });
        Syntax.expr("index of last item in %objects%", a -> Expr.fn(c -> (double)a[0].all(c).size()));
        Syntax.expr("number of distinct items in %objects%", a -> Expr.fn(c -> (double)unique(a[0].all(c)).size()));
        Syntax.expr("joined %objects% using %string%", a -> Expr.fn(c -> String.join(s(a[1],c),a[0].all(c).stream().map(Types::str).toList())));
        Syntax.expr("comma separated %objects%", a -> Expr.fn(c -> String.join(", ",a[0].all(c).stream().map(Types::str).toList())));
        Syntax.expr("first matching string in %strings% containing %string%", a -> Expr.fn(c -> a[0].all(c).stream().filter(v->Types.str(v).contains(s(a[1],c))).findFirst().orElse(null)));
        Syntax.expr("strings in %strings% not containing %string%", a -> c -> { List<Object> o=new ArrayList<>(); for(Object v:a[0].all(c)) if(!Types.str(v).contains(s(a[1],c)))o.add(v); return o; });
        Syntax.expr("objects equal to %object% in %objects%", a -> c -> { List<Object> o=new ArrayList<>(); Object x=a[0].one(c); for(Object v:a[1].all(c))if(Types.equal(x,v))o.add(v); return o; });
        Syntax.expr("objects not equal to %object% in %objects%", a -> c -> { List<Object> o=new ArrayList<>(); Object x=a[0].one(c); for(Object v:a[1].all(c))if(!Types.equal(x,v))o.add(v); return o; });
        Syntax.expr("flattened %objects%", a -> c -> { List<Object> o=new ArrayList<>(); for(Object v:a[0].all(c)) if(v instanceof List<?> l)o.addAll(l); else o.add(v); return o; });
        Syntax.expr("reversed copy of %objects%", a -> c -> { List<Object> o=new ArrayList<>(a[0].all(c)); Collections.reverse(o); return o; });

        // Date/time and encoding helpers (71-100).
        Syntax.expr("current unix time in milliseconds", a -> Expr.fn(c -> (double)System.currentTimeMillis()));
        Syntax.expr("current unix time in seconds", a -> Expr.fn(c -> (double)(System.currentTimeMillis()/1000L)));
        Syntax.expr("current date in ISO format", a -> Expr.fn(c -> Instant.now().toString()));
        Syntax.expr("current date formatted as %string%", a -> Expr.fn(c -> {
            String f = s(a[0], c);
            try { return DateTimeFormatter.ofPattern(f).withZone(ZoneOffset.UTC).format(Instant.now()); }
            catch (IllegalArgumentException e) { throw new SkriptException("Invalid date format '" + f + "': " + e.getMessage()); }
        }));
        Syntax.expr("date %string% parsed as ISO instant", a -> Expr.fn(c -> { try{return new Types.Date(Instant.parse(s(a[0],c)).toEpochMilli());}catch(Exception e){return null;} }));
        Syntax.expr("date %string% parsed as ISO local date", a -> Expr.fn(c -> { try{return new Types.Date(LocalDate.parse(s(a[0],c)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());}catch(Exception e){return null;} }));
        Syntax.expr("year of date %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getYear():null));
        Syntax.expr("month of date %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getMonthValue():null));
        Syntax.expr("day of date %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getDayOfMonth():null));
        Syntax.expr("hour of date %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getHour():null));
        Syntax.expr("minute of date %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getMinute():null));
        Syntax.expr("second of date %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getSecond():null));
        Syntax.expr("day of week of date %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getDayOfWeek().getValue():null));
        Syntax.expr("days in month of date %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).toLocalDate().lengthOfMonth():null));
        Syntax.expr("base64 encoded %string%", a -> Expr.fn(c -> Base64.getEncoder().encodeToString(s(a[0],c).getBytes(StandardCharsets.UTF_8))));
        Syntax.expr("base64 decoded %string%", a -> Expr.fn(c -> { try{return new String(Base64.getDecoder().decode(s(a[0],c)),StandardCharsets.UTF_8);}catch(IllegalArgumentException e){throw new SkriptException("Invalid Base64 input");} }));
        Syntax.expr("URL encoded text %string%", a -> Expr.fn(c -> URLEncoder.encode(s(a[0],c),StandardCharsets.UTF_8)));
        Syntax.expr("URL decoded text %string%", a -> Expr.fn(c -> { try{return URLDecoder.decode(s(a[0],c),StandardCharsets.UTF_8);}catch(IllegalArgumentException e){throw new SkriptException("Invalid URL encoding");} }));
        Syntax.expr("JSON quoted string %string%", a -> Expr.fn(c -> "\""+s(a[0],c).replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r").replace("\t","\\t")+"\""));
        Syntax.expr("HTML escaped text %string%", a -> Expr.fn(c -> s(a[0],c).replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;")));
        Syntax.expr("HTML unescaped text %string%", a -> Expr.fn(c -> s(a[0],c).replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"").replace("&#39;","'").replace("&amp;","&")));
        Syntax.expr("URI scheme of %string%", a -> Expr.fn(c -> { try{return URI.create(s(a[0],c)).getScheme();}catch(Exception e){return null;} }));
        Syntax.expr("URI host of %string%", a -> Expr.fn(c -> { try{return URI.create(s(a[0],c)).getHost();}catch(Exception e){return null;} }));
        Syntax.expr("URI path of %string%", a -> Expr.fn(c -> { try{return URI.create(s(a[0],c)).getPath();}catch(Exception e){return null;} }));
        Syntax.expr("URI query of %string%", a -> Expr.fn(c -> { try{return URI.create(s(a[0],c)).getQuery();}catch(Exception e){return null;} }));
        Syntax.expr("random UUID string", a -> Expr.fn(c -> UUID.randomUUID().toString()));
        Syntax.expr("random boolean value", a -> Expr.fn(c -> java.util.concurrent.ThreadLocalRandom.current().nextBoolean()));
        Syntax.expr("random decimal between %number% and %number%", a -> Expr.fn(c -> { double x=n(a[0],c),y=n(a[1],c),lo=Math.min(x,y),hi=Math.max(x,y); return hi<=lo?lo:java.util.concurrent.ThreadLocalRandom.current().nextDouble(lo,hi); }));
        Syntax.expr("random choice from %objects%", a -> Expr.fn(c -> { List<Object> l=a[0].all(c); return l.isEmpty()?null:l.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(l.size())); }));

        count=Syntax.counts()[3]-before;
        if(count!=100) throw new IllegalStateException("Pumpkin syntax expected 100 registrations, got "+count);
        return count;
    }
}

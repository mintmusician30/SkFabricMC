package dev.skfabric.engine;

import java.math.BigInteger;
import java.net.IDN;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;
import java.util.concurrent.ThreadLocalRandom;

/** syntax set: one hundred additional executable core expressions. */
public final class ExtraUtilityExpressions {
    private ExtraUtilityExpressions() {}
    private static int count;
    public static int registeredCount() { return count; }
    private static double n(Expr e, Ctx c) { return Types.toNum(e.one(c)); }
    private static String s(Expr e, Ctx c) { return Types.str(e.one(c)); }
    private static List<Object> all(Expr e, Ctx c) { return new ArrayList<>(e.all(c)); }
    private static String base32(byte[] data) {
        final char[] alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
        StringBuilder out = new StringBuilder(); int buffer=0,bits=0;
        for(byte raw:data){ buffer=(buffer<<8)|(raw&255); bits+=8; while(bits>=5){out.append(alphabet[(buffer>>(bits-5))&31]);bits-=5;} }
        if(bits>0)out.append(alphabet[(buffer<<(5-bits))&31]);
        while(out.length()%8!=0)out.append('=');
        return out.toString();
    }
    private static String hash(String value, String algorithm) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception ex) { throw new SkriptException("Hash algorithm unavailable: " + algorithm); }
    }
    private static BigInteger integer(double value) {
        if (!Double.isFinite(value) || value != Math.rint(value) || Math.abs(value) > 9.0e15)
            throw new SkriptException("Expected a finite whole number");
        return BigInteger.valueOf((long)value);
    }
    private static BigInteger gcd(BigInteger a, BigInteger b) { return a.gcd(b); }
    private static List<Object> take(List<Object> in, int amount, boolean fromEnd) {
        int k=Math.max(0,Math.min(in.size(),amount));
        return new ArrayList<>(fromEnd ? in.subList(in.size()-k,in.size()) : in.subList(0,k));
    }
    private static String regexReplace(String input, String regex, String replacement, boolean first) {
        try { return first ? Pattern.compile(regex).matcher(input).replaceFirst(replacement) : Pattern.compile(regex).matcher(input).replaceAll(replacement); }
        catch (PatternSyntaxException ex) { throw new SkriptException("Invalid regular expression: " + ex.getDescription()); }
    }
    private static String camel(String input) {
        String[] parts=input.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+");
        StringBuilder out=new StringBuilder();
        for(int i=0;i<parts.length;i++) if(!parts[i].isEmpty()) out.append(i==0?parts[i]:Character.toUpperCase(parts[i].charAt(0))+parts[i].substring(1));
        return out.toString();
    }
    private static String title(String input) {
        Matcher m=Pattern.compile("\\b\\p{L}").matcher(input); StringBuffer b=new StringBuffer();
        while(m.find()) m.appendReplacement(b,Matcher.quoteReplacement(m.group().toUpperCase(Locale.ROOT)));
        m.appendTail(b); return b.toString();
    }
    private static List<Object> distinct(List<Object> values) { return new ArrayList<>(new LinkedHashSet<>(values)); }
    private static double percentile(List<Object> values,double p) {
        if(values.isEmpty()) return Double.NaN;
        List<Double> v=values.stream().map(Types::toNum).sorted().toList();
        double pos=Math.max(0,Math.min(1,p))*(v.size()-1); int lo=(int)Math.floor(pos),hi=(int)Math.ceil(pos);
        return v.get(lo)+(v.get(hi)-v.get(lo))*(pos-lo);
    }
    private static int add(String pattern, Syntax.Fac factory) { Syntax.expr(pattern,factory); count++; return 1; }

    public static int register() {
        count=0;
        // Integer and number utilities (1-20).
        add("factorial value of %number%", a -> Expr.fn(c -> { int x=integer(n(a[0],c)).intValueExact(); if(x<0||x>170) throw new SkriptException("Factorial input must be from 0 to 170"); double r=1; for(int i=2;i<=x;i++)r*=i; return r; }));
        add("is prime number %number%", a -> Expr.fn(c -> { long x=integer(n(a[0],c)).longValueExact(); if(x<2)return false; if(x%2==0)return x==2; for(long i=3;i<=x/i;i+=2)if(x%i==0)return false; return true; }));
        add("greatest common divisor between %number% and %number%", a -> Expr.fn(c -> (double)gcd(integer(n(a[0],c)).abs(),integer(n(a[1],c)).abs()).longValue()));
        add("least common multiple between %number% and %number%", a -> Expr.fn(c -> { BigInteger x=integer(n(a[0],c)),y=integer(n(a[1],c)); if(x.signum()==0||y.signum()==0)return 0.0; BigInteger z=x.divide(x.gcd(y)).multiply(y).abs(); return z.doubleValue(); }));
        add("nth root of %number% with degree %number%", a -> Expr.fn(c -> { double x=n(a[0],c),d=n(a[1],c); if(d==0)return Double.NaN; if(x<0&&d%2==0)return Double.NaN; return Math.copySign(Math.pow(Math.abs(x),1.0/d),x); }));
        add("natural log of %number%", a -> Expr.fn(c -> Math.log(n(a[0],c))));
        add("common logarithm of %number%", a -> Expr.fn(c -> Math.log10(n(a[0],c))));
        add("base two logarithm of %number%", a -> Expr.fn(c -> Math.log(n(a[0],c))/Math.log(2)));
        add("e raised to %number%", a -> Expr.fn(c -> Math.exp(n(a[0],c))));
        add("sine in degrees of %number%", a -> Expr.fn(c -> Math.sin(Math.toRadians(n(a[0],c)))));
        add("cosine in degrees of %number%", a -> Expr.fn(c -> Math.cos(Math.toRadians(n(a[0],c)))));
        add("tangent in degrees of %number%", a -> Expr.fn(c -> Math.tan(Math.toRadians(n(a[0],c)))));
        add("atan2 of %number% and %number% in degrees", a -> Expr.fn(c -> Math.toDegrees(Math.atan2(n(a[0],c),n(a[1],c)))));
        add("hypotenuse length from %number% and %number%", a -> Expr.fn(c -> Math.hypot(n(a[0],c),n(a[1],c))));
        add("third root of %number%", a -> Expr.fn(c -> Math.cbrt(n(a[0],c))));
        add("is even number %number%", a -> Expr.fn(c -> integer(n(a[0],c)).mod(BigInteger.TWO).signum()==0));
        add("is odd number %number%", a -> Expr.fn(c -> integer(n(a[0],c)).mod(BigInteger.TWO).signum()!=0));
        add("number of digits in integer %number%", a -> Expr.fn(c -> (double)integer(n(a[0],c)).abs().toString().length()));
        add("binary string for %number%", a -> Expr.fn(c -> integer(n(a[0],c)).toString(2)));
        add("octal representation of %number%", a -> Expr.fn(c -> integer(n(a[0],c)).toString(8)));
        add("hexadecimal string for %number%", a -> Expr.fn(c -> integer(n(a[0],c)).toString(16)));

        // String inspection and transforms (21-40).
        add("occurrence count of %string% inside %string%", a -> Expr.fn(c -> { String q=s(a[0],c),v=s(a[1],c); if(q.isEmpty())return 0.0; int k=0,at=0; while((at=v.indexOf(q,at))>=0){k++;at+=q.length();} return (double)k; }));
        add("replace first occurrence of %string% by %string% in %string%", a -> Expr.fn(c -> s(a[2],c).replaceFirst(Pattern.quote(s(a[0],c)),Matcher.quoteReplacement(s(a[1],c)))));
        add("replace last %string% with %string% in %string%", a -> Expr.fn(c -> { String v=s(a[2],c),q=s(a[0],c); int i=v.lastIndexOf(q); return i<0?v:v.substring(0,i)+s(a[1],c)+v.substring(i+q.length()); }));
        add("regex replace first occurrence of %string% by %string% in %string%", a -> Expr.fn(c -> regexReplace(s(a[2],c),s(a[0],c),s(a[1],c),true)));
        add("regex replace all %string% with %string% in %string%", a -> Expr.fn(c -> regexReplace(s(a[2],c),s(a[0],c),s(a[1],c),false)));
        add("does %string% match regex %string%", a -> Expr.fn(c -> { try{return Pattern.compile(s(a[1],c)).matcher(s(a[0],c)).matches();}catch(PatternSyntaxException ex){throw new SkriptException("Invalid regular expression");} }));
        add("does %string% contain regex %string%", a -> Expr.fn(c -> { try{return Pattern.compile(s(a[1],c)).matcher(s(a[0],c)).find();}catch(PatternSyntaxException ex){throw new SkriptException("Invalid regular expression");} }));
        add("camel case of %string%", a -> Expr.fn(c -> camel(s(a[0],c))));
        add("title-cased text of %string%", a -> Expr.fn(c -> title(s(a[0],c))));
        add("unicode normalized %string%", a -> Expr.fn(c -> Normalizer.normalize(s(a[0],c),Normalizer.Form.NFC)));
        add("ascii normalized %string%", a -> Expr.fn(c -> Normalizer.normalize(s(a[0],c),Normalizer.Form.NFKD).replaceAll("\\p{M}+","")));
        add("remove accents from %string%", a -> Expr.fn(c -> Normalizer.normalize(s(a[0],c),Normalizer.Form.NFD).replaceAll("\\p{M}+","")));
        add("count lines in %string%", a -> Expr.fn(c -> s(a[0],c).isEmpty()?0.0:(double)s(a[0],c).split("\\R",-1).length));
        add("first line of %string%", a -> Expr.fn(c -> s(a[0],c).split("\\R",-1)[0]));
        add("last line of %string%", a -> Expr.fn(c -> {String[]v=s(a[0],c).split("\\R",-1);return v[v.length-1];}));
        add("remove duplicate spaces from %string%", a -> Expr.fn(c -> s(a[0],c).replaceAll(" {2,}"," ")));
        add("is blank string %string%", a -> Expr.fn(c -> s(a[0],c).isBlank()));
        add("is palindrome string %string%", a -> Expr.fn(c -> {String v=s(a[0],c).replaceAll("[^\\p{Alnum}]","").toLowerCase(Locale.ROOT);return v.contentEquals(new StringBuilder(v).reverse());}));
        add("domain name from URL %string%", a -> Expr.fn(c -> {try{return URI.create(s(a[0],c)).getHost();}catch(Exception ex){return null;}}));
        add("internationalized domain name of %string%", a -> Expr.fn(c -> IDN.toASCII(s(a[0],c))));

        // Collection operations (41-60).
        add("second to last item of %objects%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);return v.size()<2?null:v.get(v.size()-2);}));
        add("third to last item of %objects%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);return v.size()<3?null:v.get(v.size()-3);}));
        add("take leading %number% items from %objects%", a -> c -> take(all(a[1],c),(int)n(a[0],c),false));
        add("take trailing %number% items from %objects%", a -> c -> take(all(a[1],c),(int)n(a[0],c),true));
        add("discard leading %number% items from %objects%", a -> c -> {List<Object>v=all(a[1],c);return take(v.subList(Math.max(0,Math.min(v.size(),(int)n(a[0],c))),v.size()),v.size(),false);});
        add("discard trailing %number% items from %objects%", a -> c -> {List<Object>v=all(a[1],c);return take(v.subList(0,Math.max(0,v.size()-Math.max(0,(int)n(a[0],c)))),v.size(),false);});
        add("distinct count of %objects%", a -> Expr.fn(c -> (double)distinct(all(a[0],c)).size()));
        add("contains duplicate values %objects%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);return new HashSet<>(v).size()!=v.size();}));
        add("frequency of %object% in %objects%", a -> Expr.fn(c -> (double)all(a[1],c).stream().filter(x->Types.equal(x,a[0].one(c))).count()));
        add("index of item %object% in %objects%", a -> Expr.fn(c -> {List<Object>v=all(a[1],c);for(int i=0;i<v.size();i++)if(Types.equal(v.get(i),a[0].one(c)))return (double)i+1;return 0.0;}));
        add("comma-separated text of %objects%", a -> Expr.fn(c -> String.join(", ",all(a[0],c).stream().map(Types::str).toList())));
        add("newline-separated text of %objects%", a -> Expr.fn(c -> String.join("\n",all(a[0],c).stream().map(Types::str).toList())));
        add("flatten one level of %objects%", a -> c -> {List<Object>o=new ArrayList<>();for(Object x:all(a[0],c))if(x instanceof Collection<?>q)o.addAll(q);else o.add(x);return o;});
        add("interleave %objects% and %objects%", a -> c -> {List<Object>x=all(a[0],c),y=all(a[1],c),o=new ArrayList<>();for(int i=0;i<Math.max(x.size(),y.size());i++){if(i<x.size())o.add(x.get(i));if(i<y.size())o.add(y.get(i));}return o;});
        add("union of %objects% and %objects%", a -> c -> {List<Object>o=all(a[0],c);o.addAll(all(a[1],c));return distinct(o);});
        add("intersection of %objects% and %objects%", a -> c -> {List<Object>y=all(a[1],c);return distinct(all(a[0],c)).stream().filter(y::contains).toList();});
        add("difference of %objects% and %objects%", a -> c -> {List<Object>y=all(a[1],c);return distinct(all(a[0],c)).stream().filter(x->!y.contains(x)).toList();});
        add("random sample of %number% items from %objects%", a -> c -> {List<Object>v=all(a[1],c);Collections.shuffle(v);return take(v,(int)n(a[0],c),false);});
        add("rotate %objects% left by %number%", a -> c -> {List<Object>v=all(a[0],c);if(!v.isEmpty())Collections.rotate(v,-Math.floorMod((int)n(a[1],c),v.size()));return v;});
        add("rotate %objects% right by %number%", a -> c -> {List<Object>v=all(a[0],c);if(!v.isEmpty())Collections.rotate(v,Math.floorMod((int)n(a[1],c),v.size()));return v;});

        // Statistics (61-75).
        add("population variance of %numbers%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);if(v.isEmpty())return Double.NaN;double m=v.stream().mapToDouble(Types::toNum).average().orElse(0);return v.stream().mapToDouble(x->Math.pow(Types.toNum(x)-m,2)).average().orElse(Double.NaN);}));
        add("sample variance of %numbers%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);if(v.size()<2)return Double.NaN;double m=v.stream().mapToDouble(Types::toNum).average().orElse(0);return v.stream().mapToDouble(x->Math.pow(Types.toNum(x)-m,2)).sum()/(v.size()-1);}));
        add("standard deviation of %numbers%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);if(v.isEmpty())return Double.NaN;double m=v.stream().mapToDouble(Types::toNum).average().orElse(0);return Math.sqrt(v.stream().mapToDouble(x->Math.pow(Types.toNum(x)-m,2)).average().orElse(Double.NaN));}));
        add("sample standard deviation of %numbers%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);if(v.size()<2)return Double.NaN;double m=v.stream().mapToDouble(Types::toNum).average().orElse(0);return Math.sqrt(v.stream().mapToDouble(x->Math.pow(Types.toNum(x)-m,2)).sum()/(v.size()-1));}));
        add("first quartile of %numbers%", a -> Expr.fn(c -> percentile(all(a[0],c),0.25)));
        add("third quartile of %numbers%", a -> Expr.fn(c -> percentile(all(a[0],c),0.75)));
        add("90th percentile of %numbers%", a -> Expr.fn(c -> percentile(all(a[0],c),0.90)));
        add("95th percentile of %numbers%", a -> Expr.fn(c -> percentile(all(a[0],c),0.95)));
        add("range of %numbers%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);if(v.isEmpty())return Double.NaN;double lo=v.stream().mapToDouble(Types::toNum).min().orElse(0),hi=v.stream().mapToDouble(Types::toNum).max().orElse(0);return hi-lo;}));
        add("root mean square of %numbers%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);return v.isEmpty()?Double.NaN:Math.sqrt(v.stream().mapToDouble(x->Math.pow(Types.toNum(x),2)).average().orElse(Double.NaN));}));
        add("sum of squares of %numbers%", a -> Expr.fn(c -> all(a[0],c).stream().mapToDouble(x->Math.pow(Types.toNum(x),2)).sum()));
        add("product of %numbers%", a -> Expr.fn(c -> all(a[0],c).stream().mapToDouble(Types::toNum).reduce(1,(x,y)->x*y)));
        add("geometric mean of %numbers%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);if(v.isEmpty())return Double.NaN;double product=v.stream().mapToDouble(Types::toNum).reduce(1,(x,y)->x*y);return Math.pow(product,1.0/v.size());}));
        add("harmonic mean of %numbers%", a -> Expr.fn(c -> {List<Object>v=all(a[0],c);if(v.isEmpty())return Double.NaN;double den=v.stream().mapToDouble(x->1.0/Types.toNum(x)).sum();return den==0?Double.NaN:v.size()/den;}));
        add("weighted average of %numbers% with weights %numbers%", a -> Expr.fn(c -> {List<Object>x=all(a[0],c),w=all(a[1],c);if(x.size()!=w.size()||x.isEmpty())return Double.NaN;double top=0,bottom=0;for(int i=0;i<x.size();i++){top+=Types.toNum(x.get(i))*Types.toNum(w.get(i));bottom+=Types.toNum(w.get(i));}return bottom==0?Double.NaN:top/bottom;}));

        // Date/time and encoding (76-100).
        add("current epoch milliseconds", a -> Expr.fn(c -> (double)System.currentTimeMillis()));
        add("current epoch nanoseconds", a -> Expr.fn(c -> System.currentTimeMillis()*1_000_000L));
        add("date from ISO string %string%", a -> Expr.fn(c -> {try{return new Types.Date(Instant.parse(s(a[0],c)).toEpochMilli());}catch(Exception ex){try{return new Types.Date(LocalDateTime.parse(s(a[0],c)).toInstant(ZoneOffset.UTC).toEpochMilli());}catch(Exception ignored){return null;}}}));
        add("ISO date string of %object%", a -> Expr.fn(c -> {Object v=a[0].one(c);if(v instanceof Types.Date d)return Instant.ofEpochMilli(d.millis()).toString();return null;}));
        add("UTC year of %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getYear():null));
        add("UTC month of %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getMonthValue():null));
        add("UTC day of month of %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getDayOfMonth():null));
        add("UTC hour of %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getHour():null));
        add("UTC minute of %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getMinute():null));
        add("UTC second of %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getSecond():null));
        add("day of week of %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).getDayOfWeek().getValue():null));
        add("days in month of %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d?(double)Instant.ofEpochMilli(d.millis()).atZone(ZoneOffset.UTC).toLocalDate().lengthOfMonth():null));
        add("is leap year %number%", a -> Expr.fn(c -> java.time.Year.isLeap((long)n(a[0],c))));
        add("Base32 encoded %string%", a -> Expr.fn(c -> base32(s(a[0],c).getBytes(StandardCharsets.UTF_8))));
        add("hex encoded %string%", a -> Expr.fn(c -> HexFormat.of().formatHex(s(a[0],c).getBytes(StandardCharsets.UTF_8))));
        add("hex decoded %string%", a -> Expr.fn(c -> {try{return new String(HexFormat.of().parseHex(s(a[0],c)),StandardCharsets.UTF_8);}catch(Exception ex){throw new SkriptException("Invalid hexadecimal input");}}));
        add("SHA-224 hash of %string%", a -> Expr.fn(c -> hash(s(a[0],c),"SHA-224")));
        add("SHA-384 hash of %string%", a -> Expr.fn(c -> hash(s(a[0],c),"SHA-384")));
        add("SHA3-256 hash of %string%", a -> Expr.fn(c -> hash(s(a[0],c),"SHA3-256")));
        add("SHA3-512 hash of %string%", a -> Expr.fn(c -> hash(s(a[0],c),"SHA3-512")));
        add("URL path of %string%", a -> Expr.fn(c -> {try{return URI.create(s(a[0],c)).getRawPath();}catch(Exception ex){return null;}}));
        add("URL query of %string%", a -> Expr.fn(c -> {try{return URI.create(s(a[0],c)).getRawQuery();}catch(Exception ex){return null;}}));
        add("URL fragment of %string%", a -> Expr.fn(c -> {try{return URI.create(s(a[0],c)).getRawFragment();}catch(Exception ex){return null;}}));
        add("URL scheme of %string%", a -> Expr.fn(c -> {try{return URI.create(s(a[0],c)).getScheme();}catch(Exception ex){return null;}}));
        if(count!=100) throw new IllegalStateException("syntax set must register 100 patterns, got "+count);
        return count;
    }
}

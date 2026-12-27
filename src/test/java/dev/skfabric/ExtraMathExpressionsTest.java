package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Parser-to-runtime regression coverage for ExtraMathExpressions. */
public final class ExtraMathExpressionsTest {
    private static final List<String> OUT=new ArrayList<>(), ERR=new ArrayList<>();
    private static int checks;
    private static void test(String name,String body,String expected) {
        Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder src=new StringBuilder("on mathtest:\n");
        for(String line:body.split("\\n")) src.append("    ").append(line).append('\n');
        List<String> errors=Parser.load("math.sk",src.toString());
        if(errors.isEmpty()) Bus.fire("mathtest",c->{});
        String actual=String.join("|",OUT);
        if(!errors.isEmpty() || !actual.equals(expected) || !ERR.isEmpty())
            throw new AssertionError(name+" load="+errors+" expected="+expected+" actual="+actual+" errors="+ERR);
        checks++;
    }
    public static void main(String[] args) {
        Bus.errorSink=(m,e)->ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("mathtest","mathtest",null);
        Syntax.effect("mathout %objects%",(c,a)->OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();
        if(ExtraMathExpressions.registeredCount()!=100) throw new AssertionError("Expected 100 registrations, got "+ExtraMathExpressions.registeredCount());
        test("square","mathout 5 squared","25");
        test("hypotenuse","mathout hypotenuse of 3 and 4","5");
        test("percentage increase","mathout percentage increase from 50 to 75","50");
        test("word count","mathout word count of \"one two three\"","3");
        test("slug","mathout slug of \"Hello, World!\"","hello-world");
        test("base64 decode","mathout base64 decoded \"SGVsbG8=\"","Hello");
        test("HTML escape","mathout HTML escaped text \"<a&b>\"","&lt;a&amp;b&gt;");
        test("take first","set {_items::*} to \"a\", \"b\", \"c\"\nmathout take first 2 items from {_items::*}","a and b");
        test("unique values","set {_items::*} to \"a\", \"b\", \"a\"\nmathout unique values of {_items::*}","a and b");
        test("URI host","mathout URI host of \"https://example.com/path\"","example.com");
        System.out.println("ExtraMathExpressionsTest: "+ExtraMathExpressions.registeredCount()+" registrations; "+checks+" parser/runtime checks passed");
    }
}

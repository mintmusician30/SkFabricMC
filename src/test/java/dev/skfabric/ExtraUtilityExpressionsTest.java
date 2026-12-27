package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Parser/runtime regression tests for the 100 utility expressions. */
public final class ExtraUtilityExpressionsTest {
    private static final List<String> OUT=new ArrayList<>(), ERR=new ArrayList<>();
    private static int checks;
    private static void test(String name,String body,String expected) {
        Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder src=new StringBuilder("on utiltest:\n");
        for(String line:body.split("\\n"))src.append("    ").append(line).append('\n');
        List<String> errors=Parser.load("util.sk",src.toString());
        if(errors.isEmpty())Bus.fire("utiltest",c->{});
        String actual=String.join("|",OUT);
        if(!errors.isEmpty()||!actual.equals(expected)||!ERR.isEmpty())
            throw new AssertionError(name+" load="+errors+" expected="+expected+" actual="+actual+" errors="+ERR);
        checks++;
    }
    public static void main(String[] args) {
        Bus.errorSink=(m,e)->ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("utiltest","utiltest",null);
        Syntax.effect("utilout %objects%",(c,a)->OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();
        if(ExtraUtilityExpressions.registeredCount()!=100)throw new AssertionError("Expected 100 syntax set registrations");
        test("factorial","utilout factorial value of 5","120");
        test("prime","utilout is prime number 29","true");
        test("root","utilout nth root of 27 with degree 3","3");
        test("hex encode","utilout hex encoded \"Hi\"","4869");
        test("base32 encode","utilout Base32 encoded \"Hi\"","JBUQ====");
        test("hex decode","utilout hex decoded \"4869\"","Hi");
        test("camel","utilout camel case of \"hello big world\"","helloBigWorld");
        test("regex","utilout does \"abc123\" match regex \"[a-z]+[0-9]+\"","true");
        test("palindrome","utilout is palindrome string \"A man, a plan, a canal: Panama\"","true");
        test("list leading","set {_v::*} to 1, 2, 3, 4\nutilout take leading 2 items from {_v::*}","1 and 2");
        test("flatten","set {_v::*} to 1, 2\nutilout flatten one level of {_v::*}","1 and 2");
        test("population variance","set {_v::*} to 2, 4, 6\nutilout population variance of {_v::*}","2.67");
        test("url scheme","utilout URL scheme of \"https://example.com/a?q=1\"","https");
        System.out.println("ExtraUtilityExpressionsTest: "+ExtraUtilityExpressions.registeredCount()+" registrations; "+checks+" parser/runtime checks passed");
    }
}

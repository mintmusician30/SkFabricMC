package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Behavioural checks for Pumpkin syntax. */
public final class ExtraBasicExpressionsTest {
    private static final List<String> OUT = new ArrayList<>();
    private static int failures;
    private static void test(String name, String script, String expected) {
        OUT.clear(); Bus.clear();
        StringBuilder src=new StringBuilder("on basictest:\n");
        for(String line:script.split("\\n")) src.append("    ").append(line).append('\n');
        List<String> errors=Parser.load("basic.sk",src.toString());
        if(errors.isEmpty()) Bus.fire("basictest", c -> {});
        String actual=String.join("|",OUT);
        if(!errors.isEmpty() || !actual.equals(expected)) { failures++; System.out.println("FAIL "+name+" load="+errors+" expected="+expected+" actual="+actual); }
        else System.out.println("ok   "+name);
    }
    public static void main(String[] args) {
        Bus.errorSink=(m,e)->{ failures++; System.out.println("ERR "+m); };
        CoreSyntax.registerBasics();
        int registered=ExtraBasicExpressions.registeredCount();
        if(registered!=100) { failures++; System.out.println("FAIL expected 100 registrationsistrations, got "+registered); }
        Syntax.event("basictest","basictest",null);
        Syntax.effect("out %objects%",(c,a)->OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();
        test("Pumpkin pi constant","out π","3.14");
        test("Pumpkin newline constant","out nl","\n");
        test("upper case character count","out number of upper case characters in \"HeLLo\"","3");
        test("lower case character count","out number of lower case characters in \"HeLLo\"","2");
        test("digit character count","out number of digit characters in \"a1b22\"","3");
        test("alphabetical sort","set {_s::*} to \"pear\", \"Apple\", \"banana\"\nloop alphabetically sorted {_s::*}:\n    out loop-value","Apple|banana|pear");
        test("repeat string","out \"ha\" repeated 3 times","hahaha");
        test("unicode code point","out character from code point 128512","😀");
        test("percent of list","set {_n::*} to 10, 20, 30\nloop 50 percent of {_n::*}:\n    out loop-value","5|10|15");
        test("camel case","out \"hello WORLD\" in camel case","helloWorld");
        test("pascal case","out \"hello world\" in pascal case","HelloWorld");
        test("snake case","out \"Hello world\" in snake case","hello_world");
        test("kebab case","out \"Hello world\" in kebab case","hello-world");
        test("substring range","out \"abcdef\" substring from 2 to 4","bcd");
        test("split delimiter","loop split \"a,b,c\" at delimiter \",\":\n    out loop-value","a|b|c");
        test("join delimiter","set {_s::*} to \"a\", \"b\", \"c\"\nout join {_s::*} with delimiter \",\"","a,b,c");
        test("number range","loop numbers between 2 and 4:\n    out loop-value","2|3|4");
        test("random uuid shape","set {_u} to a random uuid\nif {_u} matches \"[0-9a-f-]{36}\":\n    out \"valid\"","valid");
        test("inverse boolean list","set {_b::*} to true, false\nloop inverse of {_b::*}:\n    out loop-value","false|true");
        test("first position","out first index of \"na\" in \"banana\"","3");
        if(failures>0) throw new AssertionError(failures+" Pumpkin syntax test(s) failed");
        System.out.println("ExtraBasicExpressionsTest: 100 registrations; behavioural checks passed");
    }
}

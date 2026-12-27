package dev.skfabric.api;

import java.util.*;

/** Human-readable documentation for one syntax, shown by {@code /skript docs} and exported to Markdown. Immutable. */
public record Doc(String name, String description, List<String> examples, String since, List<String> returns) {
    public Doc {
        name = name == null ? "" : name;
        description = description == null ? "" : description;
        examples = examples == null ? List.of() : List.copyOf(examples);
        since = since == null ? "" : since;
        returns = returns == null ? List.of() : List.copyOf(returns);
    }
    public static Doc of(String name, String description, String... examples) { return new Doc(name, description, List.of(examples), "", List.of()); }
    public Doc since(String version) { return new Doc(name, description, examples, version, returns); }
    public Doc returns(String... types) { return new Doc(name, description, examples, since, List.of(types)); }
    public static final Doc NONE = new Doc("", "", List.of(), "", List.of());
}

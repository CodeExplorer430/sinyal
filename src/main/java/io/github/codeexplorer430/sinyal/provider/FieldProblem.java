package io.github.codeexplorer430.sinyal.provider;

import java.util.List;

/**
 * Something that keeps a profile from being saved or used.
 *
 * @param key of the {@link ProviderField}, {@link #NAME} for the profile's own name, or "" when no field is to blame
 */
public record FieldProblem(String key, String text) {

    public static final String NAME = "alias";

    static List<String> texts(List<FieldProblem> problems) {
        return problems.stream().map(FieldProblem::text).toList();
    }
}

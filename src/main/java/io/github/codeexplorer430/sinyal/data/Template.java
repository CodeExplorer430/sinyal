package io.github.codeexplorer430.sinyal.data;

/** A saved message text. Contents are the user's own words; never sent anywhere except by an explicit send. */
public record Template(String id, String name, String body) {

    public static final int MAX_NAME = 40;

    @Override
    public String toString() {
        return name;
    }
}

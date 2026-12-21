package me.bobulo.mine.pdam.config.preference;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Describes the value a preference accepts. The visitor lets consumers handle each value type without casts.
 */
@FunctionalInterface
public interface PreferenceType<T> {

    PreferenceType<Boolean> TOGGLE = Visitor::toggle;
    PreferenceType<Integer> COLOR = Visitor::color;

    void accept(Visitor visitor, Preference<T> preference);

    static PreferenceType<Integer> integer(int minimum) {
        return (visitor, preference) -> visitor.integer(preference, minimum);
    }

    static PreferenceType<Integer> range(int minimum, int maximum) {
        return (visitor, preference) -> visitor.range(preference, minimum, maximum);
    }

    static PreferenceType<Float> decimal(float minimum) {
        return (visitor, preference) -> visitor.decimal(preference, minimum);
    }

    static PreferenceType<String> choice(String keyPrefix, String... options) {
        Map<String, String> labelKeys = new LinkedHashMap<>();
        for (String option : options) {
            labelKeys.put(option, keyPrefix + option.toLowerCase(Locale.ROOT));
        }
        return choice(labelKeys);
    }

    static PreferenceType<Integer> indexedChoice(String... labelKeys) {
        Map<Integer, String> choices = new LinkedHashMap<>();
        for (int index = 0; index < labelKeys.length; index++) {
            choices.put(index, labelKeys[index]);
        }
        return choice(choices);
    }

    static <T> PreferenceType<T> choice(Map<T, String> choices) {
        Map<T, String> labelKeys = Collections.unmodifiableMap(new LinkedHashMap<>(choices));
        return (visitor, preference) -> visitor.choice(preference, labelKeys);
    }

    interface Visitor {
        void toggle(Preference<Boolean> preference);

        void color(Preference<Integer> preference);

        void integer(Preference<Integer> preference, int minimum);

        void range(Preference<Integer> preference, int minimum, int maximum);

        void decimal(Preference<Float> preference, float minimum);

        <T> void choice(Preference<T> preference, Map<T, String> choices);
    }
}

package me.bobulo.mine.pdam.feature.behavior;

import lombok.Getter;
import me.bobulo.mine.pdam.config.preference.Preference;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

/**
 * Exposes a group of preferences for the lifetime of its feature.
 */
@Getter
public final class FeaturePreferences extends AbstractFeatureBehavior {

    private final String nameKey;
    private final List<Preference<?>> preferences;

    public FeaturePreferences(Preference<?>... preferences) {
        this("", Arrays.asList(preferences));
    }

    public FeaturePreferences(String nameKey, Preference<?>... preferences) {
        this(nameKey, Arrays.asList(preferences));
    }

    public FeaturePreferences(String nameKey, List<Preference<?>> preferences) {
        this.nameKey = nameKey;
        this.preferences = Collections.unmodifiableList(new ArrayList<>(preferences));
    }

    public String getName() {
        return nameKey.isEmpty() ? "" : translateToLocal(nameKey);
    }
}

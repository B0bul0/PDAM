package me.bobulo.mine.pdam.feature;

import lombok.Getter;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

/**
 * Finds the registered preferences that match a query and the selected feature.
 */
public final class PreferenceSearch {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    private final String[] terms;
    private final String featureId;

    public PreferenceSearch(String query, String featureId) {
        String normalized = normalize(query.trim());
        this.terms = normalized.isEmpty() ? new String[0] : normalized.split("\\s+");
        this.featureId = featureId;
    }

    public boolean hasTerms() {
        return terms.length > 0;
    }

    public boolean includes(Feature feature) {
        return featureId == null || featureId.equals(feature.getId());
    }

    /**
     * Returns features matched by their metadata or by a registered preference, in the supplied order.
     */
    public List<FeatureMatch> findFeatures(List<Feature> features) {
        List<FeatureMatch> matches = new ArrayList<>();
        for (Feature feature : features) {
            if (!includes(feature)) {
                continue;
            }

            List<FeaturePreferences> groups = feature.getBehaviors(FeaturePreferences.class);
            String text = hasTerms() ? featureText(feature) : "";
            Map<FeaturePreferences, List<Preference<?>>> preferences = findPreferences(groups, text);
            if (!preferences.isEmpty() || matches(text)) {
                matches.add(new FeatureMatch(feature, preferences));
            }
        }
        return matches;
    }

    public Map<FeaturePreferences, List<Preference<?>>> find(Feature feature) {
        if (!includes(feature)) {
            return Collections.emptyMap();
        }

        List<FeaturePreferences> groups = feature.getBehaviors(FeaturePreferences.class);
        return findPreferences(groups, hasTerms() ? featureText(feature) : "");
    }

    private Map<FeaturePreferences, List<Preference<?>>> findPreferences(List<FeaturePreferences> groups, String featureText) {
        Map<FeaturePreferences, List<Preference<?>>> matches = new LinkedHashMap<>();
        for (FeaturePreferences group : groups) {
            List<Preference<?>> preferences = hasTerms() ? matchingPreferences(group, featureText) : group.getPreferences();
            if (!preferences.isEmpty()) {
                matches.put(group, preferences);
            }
        }
        return matches;
    }

    private List<Preference<?>> matchingPreferences(FeaturePreferences group, String featureText) {
        List<Preference<?>> matches = new ArrayList<>();
        String groupText = featureText + " " + group.getName();
        for (Preference<?> preference : group.getPreferences()) {
            if (matches(groupText + " " + preferenceText(preference))) {
                matches.add(preference);
            }
        }
        return matches;
    }

    private boolean matches(String text) {
        String normalized = normalize(text);
        for (String term : terms) {
            if (!normalized.contains(term)) {
                return false;
            }
        }
        return true;
    }

    private static String normalize(String text) {
        return DIACRITICS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private static String preferenceText(Preference<?> preference) {
        StringBuilder text = new StringBuilder(preference.getKey()).append(' ')
          .append(preference.getLabel()).append(' ').append(preference.getDescription());
        for (String labelKey : preference.getType().getOptions().values()) {
            text.append(' ').append(translateToLocal(labelKey));
        }
        return text.toString();
    }

    private static String featureText(Feature feature) {
        return feature.getId() + " " + feature.getId().replace('_', ' ') + " "
          + feature.getName() + " " + feature.getDescription();
    }

    @Getter
    public static final class FeatureMatch {
        private final Feature feature;
        private final Map<FeaturePreferences, List<Preference<?>>> groups;

        private FeatureMatch(Feature feature, Map<FeaturePreferences, List<Preference<?>>> groups) {
            this.feature = feature;
            this.groups = groups;
        }
    }
}

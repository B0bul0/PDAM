package me.bobulo.mine.pdam.feature;

import lombok.Getter;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finds the registered preferences that match a query and the selected feature.
 */
public final class PreferenceSearch {
    private final String[] terms;
    private final String featureId;

    public PreferenceSearch(String query, String featureId) {
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        this.terms = normalized.isEmpty() ? new String[0] : normalized.split("\\s+");
        this.featureId = featureId;
    }

    public boolean hasTerms() {
        return terms.length > 0;
    }

    public boolean includes(Feature feature) {
        return featureId == null || featureId.equals(feature.getId());
    }

    public boolean matchesFeature(Feature feature) {
        return includes(feature) && matches(featureText(feature));
    }

    /**
     * Returns features matched by their metadata or by a registered preference, in the supplied order.
     */
    public List<FeatureMatch> findFeatures(List<Feature> features) {
        List<FeatureMatch> matches = new ArrayList<>();
        for (Feature feature : features) {
            Map<FeaturePreferences, List<Preference<?>>> groups = find(feature);
            if (!groups.isEmpty() || matchesFeature(feature)) {
                matches.add(new FeatureMatch(feature, groups));
            }
        }
        return matches;
    }

    public Map<FeaturePreferences, List<Preference<?>>> find(Feature feature) {
        if (!includes(feature)) {
            return Collections.emptyMap();
        }

        Map<FeaturePreferences, List<Preference<?>>> matches = new LinkedHashMap<>();
        for (FeaturePreferences group : feature.getBehaviors(FeaturePreferences.class)) {
            List<Preference<?>> preferences = hasTerms() ? matchingPreferences(feature, group) : group.getPreferences();
            if (!preferences.isEmpty()) {
                matches.put(group, preferences);
            }
        }
        return matches;
    }

    private List<Preference<?>> matchingPreferences(Feature feature, FeaturePreferences group) {
        List<Preference<?>> matches = new ArrayList<>();
        String groupText = featureText(feature) + " " + group.getName();
        for (Preference<?> preference : group.getPreferences()) {
            if (matches(groupText + " " + preference.getKey() + " " + preference.getLabel() + " " + preference.getDescription())) {
                matches.add(preference);
            }
        }
        return matches;
    }

    private boolean matches(String text) {
        String normalized = text.toLowerCase(Locale.ROOT);
        for (String term : terms) {
            if (!normalized.contains(term)) {
                return false;
            }
        }
        return true;
    }

    private static String featureText(Feature feature) {
        return feature.getId() + " " + feature.getId().replace('_', ' ') + " " + feature.getName() + " " + feature.getDescription();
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

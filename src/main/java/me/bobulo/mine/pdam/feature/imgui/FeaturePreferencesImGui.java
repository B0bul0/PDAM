package me.bobulo.mine.pdam.feature.imgui;

import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;

import java.util.List;
import java.util.Map;

import static imgui.ImGui.*;

/** Draws the same registered preference controls in both settings entry points. */
public final class FeaturePreferencesImGui {

    private static final int SCROLLABLE_GROUP_SIZE = 12;
    private static final float SCROLLABLE_GROUP_HEIGHT = 240;

    private final PreferenceImGui editor = new PreferenceImGui();

    public void draw(Map<FeaturePreferences, List<Preference<?>>> groups, boolean searching) {
        for (Map.Entry<FeaturePreferences, List<Preference<?>>> group : groups.entrySet()) {
            drawGroup(group.getKey().getName(), group.getValue(), searching);
        }
    }

    private void drawGroup(String name, List<Preference<?>> preferences, boolean searching) {
        if (preferences.size() < SCROLLABLE_GROUP_SIZE || searching) {
            if (!name.isEmpty()) {
                separatorText(name);
            }
            preferences.forEach(editor::draw);
            return;
        }

        if (collapsingHeader(name)) {
            boolean visible = beginChild(name + "##Preferences", 0, SCROLLABLE_GROUP_HEIGHT, true);
            try {
                if (visible) {
                    preferences.forEach(editor::draw);
                }
            } finally {
                endChild();
            }
        }
    }
}

package me.bobulo.mine.pdam.feature.imgui;

import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.feature.Feature;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;
import java.util.Map;

import static imgui.ImGui.*;
import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

/** Draws the same registered preference controls in both settings entry points. */
public final class FeaturePreferencesImGui {

    private static final Logger log = LogManager.getLogger(FeaturePreferencesImGui.class);
    private static final int SCROLLABLE_GROUP_SIZE = 12;
    private static final float SCROLLABLE_GROUP_HEIGHT = 240;

    private final PreferenceImGui editor = new PreferenceImGui();
    private String failedResetFeatureId;

    public void draw(Map<FeaturePreferences, List<Preference<?>>> groups, boolean searching) {
        for (Map.Entry<FeaturePreferences, List<Preference<?>>> group : groups.entrySet()) {
            drawGroup(group.getKey().getName(), group.getValue(), searching);
        }
    }

    public float resetFooterHeight(Feature feature) {
        float height = getFrameHeightWithSpacing() + 2 * getStyle().getItemSpacingY();
        return hasResetError(feature) ? height + getTextLineHeightWithSpacing() : height;
    }

    public void drawReset(Feature feature) {
        separator();
        if (button(translateToLocal("pdam.gui.feature_config.reset_preferences") + "###ResetPreferences" + feature.getId())) {
            reset(feature);
        }
        if (hasResetError(feature)) {
            textDisabled(translateToLocal("pdam.gui.feature_config.reset_failed"));
        }
    }

    private boolean hasResetError(Feature feature) {
        return feature.getId().equals(failedResetFeatureId);
    }

    private void reset(Feature feature) {
        try {
            FeaturePreferences.resetFor(feature);
            failedResetFeatureId = null;
        } catch (RuntimeException exception) {
            failedResetFeatureId = feature.getId();
            log.error("Failed to reset preferences for feature {}.", feature.getId(), exception);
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

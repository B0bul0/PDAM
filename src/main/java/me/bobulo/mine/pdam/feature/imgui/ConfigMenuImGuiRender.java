package me.bobulo.mine.pdam.feature.imgui;

import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.feature.Feature;
import me.bobulo.mine.pdam.feature.PreferenceSearch;
import me.bobulo.mine.pdam.feature.behavior.AbstractFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;
import java.util.Map;

import static imgui.ImGui.*;
import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

/**
 * Renders a configuration menu for a feature using ImGui.
 */
public final class ConfigMenuImGuiRender extends AbstractFeatureBehavior implements MenuImGuiRender {

    private static final Logger log = LogManager.getLogger(ConfigMenuImGuiRender.class);
    private static final PreferenceSearch ALL_PREFERENCES = new PreferenceSearch("", null);

    private final boolean includeEnableToggle;
    private final FeaturePreferencesImGui preferenceEditor = new FeaturePreferencesImGui();

    public ConfigMenuImGuiRender() {
        this.includeEnableToggle = false;
    }

    public ConfigMenuImGuiRender(boolean includeEnableToggle) {
        this.includeEnableToggle = includeEnableToggle;
    }

    @Override
    public void draw() {
        Feature feature = getFeature();
        List<FeatureConfigImGuiRender> panels = feature.getBehaviors(FeatureConfigImGuiRender.class);
        Map<FeaturePreferences, List<Preference<?>>> groups = ALL_PREFERENCES.find(feature);
        boolean hasToggle = includeEnableToggle && feature.hasBehavior(EnabledFeatureBehavior.class);
        if (!hasToggle && panels.isEmpty() && groups.isEmpty()) {
            return;
        }

        if (beginMenu(feature.getName())) {
            try {
                if (hasToggle) {
                    drawToggle(feature);
                }
                preferenceEditor.draw(groups, false);
                drawPanels(feature, panels);
                if (!groups.isEmpty()) {
                    preferenceEditor.drawReset(feature);
                }
            } finally {
                endMenu();
            }
        }
    }

    private void drawToggle(Feature feature) {
        if (checkbox(translateToLocal(EnabledFeatureBehavior.LABEL_KEY) + "###Enabled", feature.isEnabled())) {
            try {
                feature.toggleEnabled();
            } catch (RuntimeException exception) {
                log.error("Failed to toggle feature {}.", feature.getId(), exception);
            }
        }
        separator();
    }

    private void drawPanels(Feature feature, List<FeatureConfigImGuiRender> panels) {
        beginDisabled(includeEnableToggle && !feature.isEnabled());
        try {
            for (FeatureConfigImGuiRender panel : panels) {
                panel.draw();
            }
        } finally {
            endDisabled();
        }
    }

}

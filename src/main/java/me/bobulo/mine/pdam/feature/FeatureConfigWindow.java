package me.bobulo.mine.pdam.feature;

import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiTreeNodeFlags;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImString;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import me.bobulo.mine.pdam.feature.imgui.FeatureConfigImGuiRender;
import me.bobulo.mine.pdam.feature.imgui.FeaturePreferencesImGui;
import me.bobulo.mine.pdam.imgui.util.ImGuiNotificationDrawer;
import me.bobulo.mine.pdam.imgui.window.AbstractRenderItemWindow;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;
import java.util.Map;

import static imgui.ImGui.*;
import static me.bobulo.mine.pdam.imgui.util.ImGuiHelper.keepInScreen;

public final class FeatureConfigWindow extends AbstractRenderItemWindow {

    private static final Logger log = LogManager.getLogger(FeatureConfigWindow.class);
    private static final String ALL_FEATURES = "All Features";
    private static final float SIDEBAR_WIDTH = 180;

    private final ImGuiNotificationDrawer notificationDrawer = new ImGuiNotificationDrawer();
    private final ImString featureSearchInput = new ImString(192);
    private final ImString preferenceSearchInput = new ImString(192);
    private final FeaturePreferencesImGui preferenceEditor = new FeaturePreferencesImGui();
    private final FeatureService featureService;
    private String selectedFeatureId;

    public FeatureConfigWindow(FeatureService featureService) {
        super("Features Configs");
        this.featureService = featureService;
    }

    @Override
    public void renderGui() {
        setNextWindowSize(640, 540, ImGuiCond.FirstUseEver);
        setNextWindowPos(100, 100, ImGuiCond.FirstUseEver);

        boolean visible = begin("Features Configs##FeatureConfigWindow", isVisible);
        try {
            if (visible) {
                keepInScreen();
                renderContent();
            }
        } finally {
            end();
        }
    }

    private void renderContent() {
        List<Feature> features = featureService.getSortedFeatures();
        if (selectedFeatureId != null && featureService.getFeature(selectedFeatureId) == null) {
            selectedFeatureId = null;
        }

        drawSidebar(features);
        sameLine();
        drawSettings(features);
    }

    private void drawSidebar(List<Feature> features) {
        float width = Math.min(SIDEBAR_WIDTH, getContentRegionAvailX() / 3);
        boolean visible = beginChild("FeatureSidebar", width, 0, false);
        try {
            if (!visible) {
                return;
            }

            setNextItemWidth(-1);
            inputTextWithHint("##FeatureSearch", "Search features", featureSearchInput);
            if (selectable(ALL_FEATURES, selectedFeatureId == null)) {
                selectedFeatureId = null;
            }
            separator();
            drawFeatureList(features);
        } finally {
            endChild();
        }
    }

    private void drawFeatureList(List<Feature> features) {
        PreferenceSearch search = new PreferenceSearch(featureSearchInput.get(), null);
        boolean visible = beginChild("FeaturesList", 0, 0, false, ImGuiWindowFlags.HorizontalScrollbar);
        try {
            if (!visible) {
                return;
            }

            for (Feature feature : features) {
                String id = feature.getId();
                if (search.matchesFeature(feature) && selectable(feature.getName() + "##" + id, id.equals(selectedFeatureId))) {
                    selectedFeatureId = id;
                }
            }
        } finally {
            endChild();
        }
    }

    private void drawSettings(List<Feature> features) {
        boolean visible = beginChild("FeatureSettings", 0, 0, true);
        try {
            if (!visible) {
                return;
            }

            setNextItemWidth(-1);
            inputTextWithHint("##PreferenceSearch", "Search preferences", preferenceSearchInput);
            separator();
            drawScrollableResults(features);
        } finally {
            endChild();
        }
    }

    private void drawScrollableResults(List<Feature> features) {
        PreferenceSearch search = new PreferenceSearch(preferenceSearchInput.get(), selectedFeatureId);
        boolean visible = beginChild("PreferenceResults", 0, 0, false, ImGuiWindowFlags.HorizontalScrollbar);
        try {
            if (visible) {
                drawResults(features, search);
            }
        } finally {
            endChild();
        }
    }

    private void drawResults(List<Feature> features, PreferenceSearch search) {
        boolean found = false;
        for (Feature feature : features) {
            if (!search.includes(feature)) {
                continue;
            }

            Map<FeaturePreferences, List<Preference<?>>> groups = search.find(feature);
            if (groups.isEmpty() && !search.matchesFeature(feature)) {
                continue;
            }

            found = true;
            drawFeature(feature, groups, search.hasTerms());
        }
        if (!found) {
            textDisabled("No matching preferences.");
        }
    }

    private void drawFeature(Feature feature, Map<FeaturePreferences, List<Preference<?>>> groups, boolean searching) {
        pushID(feature.getId());
        try {
            if (selectedFeatureId == null) {
                if (searching) {
                    setNextItemOpen(true, ImGuiCond.Always);
                }
                if (!collapsingHeader(feature.getName(), ImGuiTreeNodeFlags.None)) {
                    return;
                }
            }

            if (!searching && !feature.getDescription().isEmpty()) {
                textWrapped(feature.getDescription());
            }
            drawFeatureToggle(feature);
            preferenceEditor.draw(groups, searching);
            if (!searching) {
                drawFeaturePanels(feature);
            }
        } finally {
            popID();
        }
    }

    private void drawFeatureToggle(Feature feature) {
        if (feature.hasBehavior(EnabledFeatureBehavior.class)
          && checkbox("Enabled", feature.isEnabled())) {
            try {
                feature.toggleEnabled();
            } catch (RuntimeException exception) {
                log.error("Failed to toggle feature {}.", feature.getId(), exception);
                notificationDrawer.error("Failed to toggle feature " + feature.getName() + ".");
            }
        }
    }

    private void drawFeaturePanels(Feature feature) {
        beginDisabled(!feature.isEnabled());
        try {
            for (FeatureConfigImGuiRender panel : feature.getBehaviors(FeatureConfigImGuiRender.class)) {
                try {
                    panel.draw();
                } catch (RuntimeException exception) {
                    log.error("Failed to render a panel for feature {}.", feature.getId(), exception);
                }
            }
        } finally {
            endDisabled();
        }
    }
}

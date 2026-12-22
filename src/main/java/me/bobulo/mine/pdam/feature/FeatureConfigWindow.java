package me.bobulo.mine.pdam.feature;

import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiTreeNodeFlags;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImString;
import me.bobulo.mine.pdam.feature.PreferenceSearch.FeatureMatch;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.imgui.FeatureConfigImGuiRender;
import me.bobulo.mine.pdam.feature.imgui.FeaturePreferencesImGui;
import me.bobulo.mine.pdam.imgui.util.ImGuiNotificationDrawer;
import me.bobulo.mine.pdam.imgui.window.AbstractRenderItemWindow;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static imgui.ImGui.*;
import static me.bobulo.mine.pdam.imgui.util.ImGuiHelper.keepInScreen;
import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

public final class FeatureConfigWindow extends AbstractRenderItemWindow {

    private static final Logger log = LogManager.getLogger(FeatureConfigWindow.class);
    private static final float SIDEBAR_WIDTH = 180;

    private final ImGuiNotificationDrawer notificationDrawer = new ImGuiNotificationDrawer();
    private final ImString searchInput = new ImString(192);
    private final Set<String> initializedSearchHeaders = new HashSet<>();
    private final FeaturePreferencesImGui preferenceEditor = new FeaturePreferencesImGui();
    private final FeatureService featureService;
    private String currentQuery = "";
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
        drawSearchBar();

        String query = searchInput.get();
        if (!query.equals(currentQuery)) {
            currentQuery = query;
            initializedSearchHeaders.clear();
        }
        PreferenceSearch search = new PreferenceSearch(query, null);
        List<FeatureMatch> matches = search.findFeatures(featureService.getSortedFeatures());
        if (selectedFeatureId != null && matches.stream().noneMatch(match -> isSelected(match.getFeature()))) {
            selectedFeatureId = null;
        }

        drawSidebar(matches);
        sameLine();
        drawSettings(matches, search.hasTerms());
    }

    private void drawSearchBar() {
        setNextItemWidth(-1);
        inputTextWithHint("##SettingsSearch", translateToLocal("pdam.general.search"), searchInput);
        spacing();
        separator();
        spacing();
    }

    private void drawSidebar(List<FeatureMatch> matches) {
        float width = Math.min(SIDEBAR_WIDTH, getContentRegionAvailX() / 3);
        boolean visible = beginChild("FeaturesList", width, 0, false, ImGuiWindowFlags.HorizontalScrollbar);
        try {
            if (!visible) {
                return;
            }

            for (FeatureMatch match : matches) {
                Feature feature = match.getFeature();
                boolean selected = isSelected(feature);
                if (selectable(feature.getName() + "##" + feature.getId(), selected)) {
                    selectedFeatureId = selected ? null : feature.getId();
                }
            }
        } finally {
            endChild();
        }
    }

    private boolean isSelected(Feature feature) {
        return feature.getId().equals(selectedFeatureId);
    }

    private void drawSettings(List<FeatureMatch> matches, boolean searching) {
        FeatureMatch footerMatch = findFooterMatch(matches, searching);
        int flags = footerMatch == null ? ImGuiWindowFlags.HorizontalScrollbar : ImGuiWindowFlags.NoScrollbar;
        boolean visible = beginChild("FeatureSettings", 0, 0, true, flags);
        try {
            if (!visible) {
                return;
            }
            if (footerMatch == null) {
                drawResults(matches, searching);
            } else {
                drawSettingsWithFooter(footerMatch);
            }
        } finally {
            endChild();
        }
    }

    private FeatureMatch findFooterMatch(List<FeatureMatch> matches, boolean searching) {
        if (searching || selectedFeatureId == null) {
            return null;
        }
        for (FeatureMatch match : matches) {
            if (isSelected(match.getFeature()) && !match.getGroups().isEmpty()) {
                return match;
            }
        }
        return null;
    }

    private void drawSettingsWithFooter(FeatureMatch match) {
        Feature feature = match.getFeature();
        float footerHeight = preferenceEditor.resetFooterHeight(feature);
        boolean visible = beginChild("ScrollablePreferences##" + feature.getId(),
          0, -footerHeight, false, ImGuiWindowFlags.HorizontalScrollbar);
        try {
            if (visible) {
                drawFeature(match, false);
            }
        } finally {
            endChild();
        }
        preferenceEditor.drawReset(feature);
    }

    private void drawResults(List<FeatureMatch> matches, boolean searching) {
        if (matches.isEmpty()) {
            textDisabled(translateToLocal("pdam.general.no_results"));
            return;
        }
        for (FeatureMatch match : matches) {
            if (selectedFeatureId == null || isSelected(match.getFeature())) {
                drawFeature(match, searching);
            }
        }
    }

    private void drawFeature(FeatureMatch match, boolean searching) {
        Feature feature = match.getFeature();
        pushID(feature.getId());
        try {
            if (selectedFeatureId == null && !drawFeatureHeader(feature, searching)) {
                return;
            }

            String description = feature.getDescription();
            if (!description.isEmpty()) {
                textWrapped(description);
            }
            drawFeatureToggle(feature);
            preferenceEditor.draw(match.getGroups(), searching);
            if (!searching) {
                drawFeaturePanels(feature);
            }
        } finally {
            popID();
        }
    }

    private boolean drawFeatureHeader(Feature feature, boolean searching) {
        if (searching && initializedSearchHeaders.add(feature.getId())) {
            setNextItemOpen(true, ImGuiCond.Always);
        }
        String label = feature.getName() + (searching ? "###SearchFeature" : "");
        return collapsingHeader(label, ImGuiTreeNodeFlags.None);
    }

    private void drawFeatureToggle(Feature feature) {
        if (feature.hasBehavior(EnabledFeatureBehavior.class)
          && checkbox(translateToLocal(EnabledFeatureBehavior.LABEL_KEY) + "###Enabled", feature.isEnabled())) {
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

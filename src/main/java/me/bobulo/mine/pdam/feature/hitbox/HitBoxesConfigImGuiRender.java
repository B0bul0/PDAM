package me.bobulo.mine.pdam.feature.hitbox;

import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.feature.behavior.AbstractFeatureBehavior;
import me.bobulo.mine.pdam.feature.imgui.FeatureConfigImGuiRender;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static imgui.ImGui.*;
import static me.bobulo.mine.pdam.imgui.util.ImGuiHelper.tooltip;

public final class HitBoxesConfigImGuiRender extends AbstractFeatureBehavior implements FeatureConfigImGuiRender {

    private final List<Preference<Boolean>> entityToggles;

    public HitBoxesConfigImGuiRender(List<Preference<Boolean>> entityToggles) {
        this.entityToggles = Collections.unmodifiableList(new ArrayList<>(entityToggles));
    }

    @Override
    public void draw() {
        beginDisabled(!HitBoxesFeature.ENABLE_ENTITY_TYPES.get());
        try {
            if (button("Select All Entity Types")) {
                setEntityTypes(true);
            }
            tooltip("Enable hitboxes for entity types using personalized values.");
            sameLine();
            if (button("Deselect All Entity Types")) {
                setEntityTypes(false);
            }
            tooltip("Disable hitboxes for entity types using personalized values.");
        } finally {
            endDisabled();
        }
    }

    private void setEntityTypes(boolean enabled) {
        for (Preference<Boolean> preference : entityToggles) {
            if (!preference.usesDefault()) {
                preference.set(enabled);
            }
        }
    }
}

package me.bobulo.mine.pdam.feature.world;

import me.bobulo.mine.pdam.feature.behavior.AbstractFeatureBehavior;
import me.bobulo.mine.pdam.feature.imgui.FeatureConfigImGuiRender;
import net.minecraft.client.Minecraft;

import static imgui.ImGui.*;

public final class WorldTimeConfigImGuiRender extends AbstractFeatureBehavior implements FeatureConfigImGuiRender {

    @Override
    public void draw() {
        text("Current World Time: " + (Minecraft.getMinecraft().theWorld != null
          ? Minecraft.getMinecraft().theWorld.getWorldTime() : "N/A"));

        beginDisabled(WorldTimeFeature.WORLD_TIME.usesDefault());
        try {
            drawPreset("Sunrise", 0);
            sameLine();
            drawPreset("Noon", 6000);
            sameLine();
            drawPreset("Sunset", 12000);
            sameLine();
            drawPreset("Midnight", 18000);
        } finally {
            endDisabled();
        }
    }

    private void drawPreset(String label, int time) {
        if (button(label)) {
            WorldTimeFeature.WORLD_TIME.set(time);
        }
    }
}

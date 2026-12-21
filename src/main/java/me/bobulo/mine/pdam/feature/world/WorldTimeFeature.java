package me.bobulo.mine.pdam.feature.world;

import me.bobulo.mine.pdam.PDAM;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.config.preference.PreferenceType;
import me.bobulo.mine.pdam.feature.AbstractFeature;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import me.bobulo.mine.pdam.feature.context.FeatureInitializeContext;
import me.bobulo.mine.pdam.feature.imgui.ConfigMenuImGuiRender;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.NotNull;

import static me.bobulo.mine.pdam.util.LocaleUtils.featurePreferencesPrefix;

public final class WorldTimeFeature extends AbstractFeature {

    public static final String FEATURE_ID = "world_time";
    private static final String PREFERENCE_KEY_PREFIX = featurePreferencesPrefix(FEATURE_ID);

    public static final Preference<Integer> WORLD_TIME = Preference.of(FEATURE_ID + ".world_time", PREFERENCE_KEY_PREFIX + "time",
      PREFERENCE_KEY_PREFIX + "time.description", PreferenceType.range(0, 24000), 0)
      .onEffectiveChange(WorldTimeFeature::updateTime);

    public static boolean isFeatureEnabled() {
        return PDAM.getFeatureService().isFeatureEnabled(FEATURE_ID);
    }

    public WorldTimeFeature() {
        super(FEATURE_ID);
    }

    @Override
    protected void onInitialize(@NotNull FeatureInitializeContext context) {
        context.getScope().registerBehavior(new EnabledFeatureBehavior(false));
        context.getScope().registerBehavior(new FeaturePreferences(WORLD_TIME));
        context.getScope().registerBehavior(new WorldTimeConfigImGuiRender());
        context.getScope().registerBehavior(new ConfigMenuImGuiRender(true));
    }

    private static void updateTime(int time) {
        if (isFeatureEnabled() && Minecraft.getMinecraft().theWorld != null) {
            Minecraft.getMinecraft().theWorld.provider.setWorldTime(time);
        }
    }
}

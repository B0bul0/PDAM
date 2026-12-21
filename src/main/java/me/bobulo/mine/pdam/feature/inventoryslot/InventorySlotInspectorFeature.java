package me.bobulo.mine.pdam.feature.inventoryslot;

import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.config.preference.PreferenceType;
import me.bobulo.mine.pdam.feature.AbstractFeature;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import me.bobulo.mine.pdam.feature.context.FeatureInitializeContext;
import me.bobulo.mine.pdam.feature.imgui.ConfigMenuImGuiRender;
import org.jetbrains.annotations.NotNull;

import static me.bobulo.mine.pdam.util.LocaleUtils.featurePreferencesPrefix;

public final class InventorySlotInspectorFeature extends AbstractFeature {

    public static final String FEATURE_ID = "inventory_slot_inspector";
    private static final String PREFERENCE_KEY_PREFIX = featurePreferencesPrefix(FEATURE_ID);

    public static final int DEFAULT_COLOR = 0x6E373737;

    public static final Preference<Integer> COLOR = Preference.of(FEATURE_ID + ".color", PREFERENCE_KEY_PREFIX + "text_color",
      PreferenceType.COLOR, DEFAULT_COLOR);
    public static final Preference<Integer> OVERLAY_PRIORITY = Preference.of(FEATURE_ID + ".overlay_priority",
      PREFERENCE_KEY_PREFIX + "overlay_priority", PreferenceType.indexedChoice(PREFERENCE_KEY_PREFIX + "background", PREFERENCE_KEY_PREFIX + "foreground"), 0);

    public InventorySlotInspectorFeature() {
        super(FEATURE_ID);
    }

    @Override
    protected void onInitialize(@NotNull FeatureInitializeContext context) {
        context.getScope().registerBehavior(new EnabledFeatureBehavior(true));
        context.getScope().registerBehavior(new FeaturePreferences(COLOR, OVERLAY_PRIORITY));
        context.getScope().registerBehavior(new ConfigMenuImGuiRender(true));
    }
}

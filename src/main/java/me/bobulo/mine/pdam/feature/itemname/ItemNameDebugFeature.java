package me.bobulo.mine.pdam.feature.itemname;

import me.bobulo.mine.pdam.binding.ForgeListenerBinding;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.config.preference.PreferenceType;
import me.bobulo.mine.pdam.feature.AbstractFeature;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import me.bobulo.mine.pdam.feature.context.FeatureEnableContext;
import me.bobulo.mine.pdam.feature.context.FeatureInitializeContext;
import me.bobulo.mine.pdam.feature.itemname.mapper.ItemMapper;
import org.jetbrains.annotations.NotNull;

import static me.bobulo.mine.pdam.util.LocaleUtils.featurePreferencesPrefix;

/**
 * Feature for mapping Minecraft item names using different mappers.
 */
public final class ItemNameDebugFeature extends AbstractFeature {

    public static final String FEATURE_ID = "item_name_debug";
    private static final String PREFERENCE_KEY_PREFIX = featurePreferencesPrefix(FEATURE_ID);

    /**
     * The mapper configuration to use for mapping item names.
     */
    public static final Preference<String> MAPPER_CONFIG = Preference.of(FEATURE_ID + ".mapper", PREFERENCE_KEY_PREFIX + "mapper",
      PreferenceType.choice(PREFERENCE_KEY_PREFIX + "option.", "VANILLA", "ITEM_ID", "LOCALIZED_NAME", "BUKKIT_1_8"), "BUKKIT_1_8");

    /**
     * If true, the original item name in the tooltip will be replaced with the mapped name.
     * If false, the mapped name will be added below the original name.
     */
    public static final Preference<Boolean> OVERRIDE_ITEM_NAME = Preference.of(FEATURE_ID + ".override_name",
      PREFERENCE_KEY_PREFIX + "override", PREFERENCE_KEY_PREFIX + "override.description", PreferenceType.TOGGLE, true);

    /**
     * Retrieves the ItemMapper instance based on the current configuration.
     */
    public static ItemMapper getItemMapper() {
        String mapperName = MAPPER_CONFIG.get();
        switch (mapperName) {
            case "VANILLA":
                return ItemMapper.VANILLA;
            case "ITEM_ID":
                return ItemMapper.ITEM_ID;
            case "LOCALIZED_NAME":
                return ItemMapper.LOCALIZED_NAME;
            case "BUKKIT_1_8":
                return ItemMapper.BUKKIT_1_8;
            default:
                return null;
        }
    }

    private ForgeListenerBinding[] listeners;

    public ItemNameDebugFeature() {
        super(FEATURE_ID);
    }

    @Override
    protected void onInitialize(@NotNull FeatureInitializeContext context) {
        listeners = ForgeListenerBinding.of(new AdvancedItemTooltipsListener());
        context.getScope().registerBehavior(new EnabledFeatureBehavior(true));
        context.getScope().registerBehavior(new FeaturePreferences(MAPPER_CONFIG, OVERRIDE_ITEM_NAME));
    }

    @Override
    protected void onEnable(@NotNull FeatureEnableContext context) {
        context.getScope().registerBindings(listeners);
    }
}

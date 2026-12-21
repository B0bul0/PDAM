package me.bobulo.mine.pdam.feature.sign;

import me.bobulo.mine.pdam.PDAM;
import me.bobulo.mine.pdam.binding.ForgeListenerBinding;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.config.preference.PreferenceType;
import me.bobulo.mine.pdam.feature.AbstractFeature;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import me.bobulo.mine.pdam.feature.context.FeatureEnableContext;
import me.bobulo.mine.pdam.feature.context.FeatureInitializeContext;
import org.jetbrains.annotations.NotNull;

import static me.bobulo.mine.pdam.util.LocaleUtils.featurePreferencesPrefix;

/**
 * Feature that provides enhanced sign editing capabilities.
 */
public final class SignEditorFeature extends AbstractFeature {

    public static final String FEATURE_ID = "sign_editor";
    private static final String PREFERENCE_KEY_PREFIX = featurePreferencesPrefix(FEATURE_ID);

    /**
     * If true, overrides the default sign GUI with a custom one.
     */
    public static final Preference<Boolean> OVERRIDE_SIGN_GUI = Preference.of(FEATURE_ID + ".override_gui",
      PREFERENCE_KEY_PREFIX + "override_gui", PREFERENCE_KEY_PREFIX + "override_gui.description", PreferenceType.TOGGLE, true);

    /**
     * If true, enables the sign viewer GUI when right-clicking a sign while sneaking.
     */
    public static final Preference<Boolean> VIEW_GUI = Preference.of(FEATURE_ID + ".view_gui",
      PREFERENCE_KEY_PREFIX + "viewer", PREFERENCE_KEY_PREFIX + "viewer.description", PreferenceType.TOGGLE, true);

    public static boolean isFeatureEnabled() {
        return PDAM.getFeatureService().isFeatureEnabled(FEATURE_ID);
    }

    private ForgeListenerBinding[] listeners;

    public SignEditorFeature() {
        super(FEATURE_ID);
    }

    @Override
    protected void onInitialize(@NotNull FeatureInitializeContext context) {
        listeners = ForgeListenerBinding.of(new SignEditorListener());
        context.getScope().registerBehavior(new EnabledFeatureBehavior(true));
        context.getScope().registerBehavior(new FeaturePreferences(OVERRIDE_SIGN_GUI, VIEW_GUI));
    }

    @Override
    protected void onEnable(@NotNull FeatureEnableContext context) {
        context.getScope().registerBindings(listeners);
    }
}

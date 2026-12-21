package me.bobulo.mine.pdam.feature.update;

import me.bobulo.mine.pdam.PDAM;
import me.bobulo.mine.pdam.binding.ForgeListenerBinding;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.config.preference.PreferenceType;
import me.bobulo.mine.pdam.feature.AbstractFeature;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import me.bobulo.mine.pdam.feature.context.FeatureEnableContext;
import me.bobulo.mine.pdam.feature.context.FeatureInitializeContext;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.ModMetadata;
import org.jetbrains.annotations.NotNull;

import static me.bobulo.mine.pdam.util.LocaleUtils.featurePreferencesPrefix;

public final class UpdateFeature extends AbstractFeature {

    public static final String FEATURE_ID = "update";
    private static final String PREFERENCE_KEY_PREFIX = featurePreferencesPrefix(FEATURE_ID);

    public static final String GITHUB_USER = "B0bul0";
    public static final String GITHUB_REPO = "PDAM";
    public static final String GITHUB_URL_DOWNLOAD = "https://github.com/%s/%s/releases/latest";

    // Disable chat update warning
    public static final Preference<Boolean> CHAT_WARNING = Preference.of(FEATURE_ID + ".chat_warning",
      PREFERENCE_KEY_PREFIX + "chat_warning", PREFERENCE_KEY_PREFIX + "chat_warning.description", PreferenceType.TOGGLE, true);

    private UpdateChecker updateChecker;

    public UpdateFeature() {
        super(FEATURE_ID);
    }

    @Override
    protected void onInitialize(@NotNull FeatureInitializeContext context) {
        context.getScope().registerBehavior(new EnabledFeatureBehavior(true));
        context.getScope().registerBehavior(new FeaturePreferences(CHAT_WARNING));
        this.updateChecker = new UpdateChecker(getCurrentVersion());

        UpdateConfigImGuiRender config = new UpdateConfigImGuiRender(updateChecker);
        context.getScope().registerBehavior(config);
    }

    @Override
    protected void onEnable(@NotNull FeatureEnableContext context) {
        context.getScope().registerBinding(new ForgeListenerBinding(new ChatUpdateWarning(updateChecker)));
        this.updateChecker.asyncCheckForUpdates();
    }

    private static String getCurrentVersion() {
        ModContainer container = Loader.instance().getIndexedModList().get(PDAM.MOD_ID);

        if (container != null) {
            ModMetadata meta = container.getMetadata();
            return meta.version;
        }

        return "unknown";
    }

}

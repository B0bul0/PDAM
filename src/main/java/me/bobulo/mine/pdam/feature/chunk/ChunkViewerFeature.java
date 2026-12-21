package me.bobulo.mine.pdam.feature.chunk;

import me.bobulo.mine.pdam.binding.ForgeListenerBinding;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.config.preference.PreferenceType;
import me.bobulo.mine.pdam.feature.AbstractFeature;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import me.bobulo.mine.pdam.feature.context.FeatureEnableContext;
import me.bobulo.mine.pdam.feature.context.FeatureInitializeContext;
import me.bobulo.mine.pdam.feature.imgui.ToggleEnabledMenuImGuiRender;
import org.jetbrains.annotations.NotNull;

import java.awt.*;

import static me.bobulo.mine.pdam.util.LocaleUtils.featurePreferencesPrefix;

/**
 * Feature for visualizing chunk boundaries and sections in the Minecraft world.
 */
public final class ChunkViewerFeature extends AbstractFeature {

    public static final String FEATURE_ID = "chunk_viewer";
    private static final String PREFERENCE_KEY_PREFIX = featurePreferencesPrefix(FEATURE_ID);

    // Line Width
    public static final Preference<Float> LINE_WIDTH = Preference.of(FEATURE_ID + ".line_width", PREFERENCE_KEY_PREFIX + "line_width",
      PreferenceType.decimal(0.0f), 1.0f);

    // Current Chunk
    public static final Preference<Boolean> SHOW_CURRENT_CHUNK = Preference.of(FEATURE_ID + ".current_chunk.show",
      PREFERENCE_KEY_PREFIX + "show_current_chunk", PreferenceType.TOGGLE, true);
    public static final Preference<Integer> CURRENT_CHUNK_COLOR = Preference.of(FEATURE_ID + ".current_chunk.color",
      PREFERENCE_KEY_PREFIX + "current_chunk_color", PreferenceType.COLOR, Color.BLUE.getRGB()).editableWhen(SHOW_CURRENT_CHUNK::get);

    // Highlighting
    public static final Preference<Boolean> HIGHLIGHT_CURRENT_SECTION = Preference.of(FEATURE_ID + ".highlight.current_section",
      PREFERENCE_KEY_PREFIX + "highlight_section", PREFERENCE_KEY_PREFIX + "highlight_section.description", PreferenceType.TOGGLE, true);
    public static final Preference<Integer> HIGHLIGHT_COLOR = Preference.of(FEATURE_ID + ".highlight.color",
      PREFERENCE_KEY_PREFIX + "highlight_color", PreferenceType.COLOR, Color.BLUE.getRGB());

    // Surrounding chunks
    public static final Preference<Boolean> SHOW_SURROUNDING = Preference.of(FEATURE_ID + ".surrounding.show",
      PREFERENCE_KEY_PREFIX + "show_surrounding", PreferenceType.TOGGLE, true);
    public static final Preference<Integer> SURROUNDING_RADIUS = Preference.of(FEATURE_ID + ".surrounding.radius",
      PREFERENCE_KEY_PREFIX + "surrounding_radius", PreferenceType.integer(0), 1).editableWhen(SHOW_SURROUNDING::get);
    public static final Preference<Integer> SURROUNDING_COLOR = Preference.of(FEATURE_ID + ".surrounding.color",
      PREFERENCE_KEY_PREFIX + "surrounding_color", PreferenceType.COLOR, Color.RED.getRGB()).editableWhen(SHOW_SURROUNDING::get);

    // Sections
    public static final Preference<Boolean> SHOW_SECTIONS = Preference.of(FEATURE_ID + "section.show",
      PREFERENCE_KEY_PREFIX + "show_sections", PreferenceType.TOGGLE, true);
    public static final Preference<Integer> VERTICAL_SECTIONS = Preference.of(FEATURE_ID + ".section.vertical_sections",
      PREFERENCE_KEY_PREFIX + "vertical_sections", PreferenceType.range(0, 16), 16).editableWhen(SHOW_SECTIONS::get);
    public static final Preference<Integer> SECTION_COLOR = Preference.of(FEATURE_ID + ".section.color",
      PREFERENCE_KEY_PREFIX + "section_color", PreferenceType.COLOR, Color.YELLOW.getRGB()).editableWhen(SHOW_SECTIONS::get);

    private ForgeListenerBinding[] listeners;

    public ChunkViewerFeature() {
        super(FEATURE_ID);
    }

    @Override
    protected void onInitialize(@NotNull FeatureInitializeContext context) {
        listeners = ForgeListenerBinding.of(
          new ChunkBoundaryListener()
        );
        context.getScope().registerBehavior(new EnabledFeatureBehavior(false));
        context.getScope().registerBehavior(new FeaturePreferences(LINE_WIDTH));
        context.getScope().registerBehavior(new FeaturePreferences(PREFERENCE_KEY_PREFIX + "current_chunk", SHOW_CURRENT_CHUNK, CURRENT_CHUNK_COLOR));
        context.getScope().registerBehavior(new FeaturePreferences(PREFERENCE_KEY_PREFIX + "highlight_group", HIGHLIGHT_CURRENT_SECTION, HIGHLIGHT_COLOR));
        context.getScope().registerBehavior(new FeaturePreferences(PREFERENCE_KEY_PREFIX + "surrounding_group", SHOW_SURROUNDING, SURROUNDING_RADIUS, SURROUNDING_COLOR));
        context.getScope().registerBehavior(new FeaturePreferences(PREFERENCE_KEY_PREFIX + "sections", SHOW_SECTIONS, VERTICAL_SECTIONS, SECTION_COLOR));
        context.getScope().registerBehavior(new ToggleEnabledMenuImGuiRender());
    }

    @Override
    protected void onEnable(@NotNull FeatureEnableContext context) {
        context.getScope().registerBindings(listeners);
    }
}

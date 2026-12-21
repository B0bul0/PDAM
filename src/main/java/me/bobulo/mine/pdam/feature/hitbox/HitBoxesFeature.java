package me.bobulo.mine.pdam.feature.hitbox;

import me.bobulo.mine.pdam.binding.ForgeListenerBinding;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.config.preference.PreferenceType;
import me.bobulo.mine.pdam.feature.AbstractFeature;
import me.bobulo.mine.pdam.feature.behavior.EnabledFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import me.bobulo.mine.pdam.feature.context.FeatureEnableContext;
import me.bobulo.mine.pdam.feature.context.FeatureInitializeContext;
import me.bobulo.mine.pdam.feature.imgui.ConfigMenuImGuiRender;
import net.minecraft.entity.EntityList;
import org.jetbrains.annotations.NotNull;

import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Supplier;

import static me.bobulo.mine.pdam.util.LocaleUtils.featurePreferencesPrefix;
import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

public final class HitBoxesFeature extends AbstractFeature {

    public static final String FEATURE_ID = "hitboxes";
    private static final String PREFERENCE_KEY_PREFIX = featurePreferencesPrefix(FEATURE_ID);

    public static final int DEFAULT_COLOR = Color.WHITE.getRGB();

    // The color of the hitbox outline.
    public static final Preference<Integer> COLOR = Preference.of(FEATURE_ID + ".color", PREFERENCE_KEY_PREFIX + "color",
      PreferenceType.COLOR, DEFAULT_COLOR);

    // Whether to only render the hitbox of the entity the player is currently looking at, or all entities.
    public static final Preference<Boolean> ONLY_TARGET = Preference.of(FEATURE_ID + ".only_target", PREFERENCE_KEY_PREFIX + "only_target",
      PREFERENCE_KEY_PREFIX + "only_target.description", PreferenceType.TOGGLE, false);

    // Show the hitbox of invisible entities.
    public static final Preference<Boolean> SHOW_INVISIBLE = Preference.of(FEATURE_ID + ".show_invisible",
      PREFERENCE_KEY_PREFIX + "show_invisible", PREFERENCE_KEY_PREFIX + "show_invisible.description", PreferenceType.TOGGLE, false);

    // Show the expanded hitbox (bounding box + attack bounding box) for living entities.
    public static final Preference<Boolean> SHOW_EXPANDED = Preference.of(FEATURE_ID + ".show_expanded",
      PREFERENCE_KEY_PREFIX + "show_expanded", PREFERENCE_KEY_PREFIX + "show_expanded.description", PreferenceType.TOGGLE, true);

    public static final Preference<Boolean> ENABLE_ENTITY_TYPES = Preference.of(FEATURE_ID + ".entities.enabled",
      PREFERENCE_KEY_PREFIX + "enable_entity_types", PREFERENCE_KEY_PREFIX + "enable_entity_types.description", PreferenceType.TOGGLE, false);
    private static final Map<String, EntityConfig> ENTITIES = new HashMap<>();

    public static EntityConfig getByEntity(String entityType) {
        return ENTITIES.computeIfAbsent(entityType, EntityConfig::new);
    }

    public static boolean isEnabledForEntity(String entityType) {
        return ENABLE_ENTITY_TYPES.get() && getByEntity(entityType).enabled.get();
    }

    public static class EntityConfig {
        public final Preference<Boolean> enabled;
        public final Preference<Integer> color;

        public EntityConfig(String entityType) {
            String key = FEATURE_ID + ".entities." + entityType;
            Supplier<String> entityName = () -> translateEntityName(entityType);
            this.enabled = Preference.of(key + ".enabled", PREFERENCE_KEY_PREFIX + "show_entity", entityName, PreferenceType.TOGGLE, true)
              .editableWhen(ENABLE_ENTITY_TYPES::get);
            this.color = Preference.of(key + ".color", PREFERENCE_KEY_PREFIX + "entity_color", entityName, PreferenceType.COLOR, DEFAULT_COLOR)
              .editableWhen(ENABLE_ENTITY_TYPES::get);
        }
    }

    private static String translateEntityName(String entityType) {
        if ("Player".equals(entityType)) {
            return translateToLocal(PREFERENCE_KEY_PREFIX + "player");
        }
        String key = "entity." + entityType + ".name";
        String translated = translateToLocal(key);
        return key.equals(translated) ? entityType : translated;
    }

    private ForgeListenerBinding[] listeners;

    public HitBoxesFeature() {
        super(FEATURE_ID);
    }

    @Override
    protected void onInitialize(@NotNull FeatureInitializeContext context) {
        listeners = ForgeListenerBinding.of(
          new HitboxesListener()
        );
        context.getScope().registerBehavior(new EnabledFeatureBehavior(false));
        context.getScope().registerBehavior(new FeaturePreferences(COLOR, ONLY_TARGET, SHOW_INVISIBLE, SHOW_EXPANDED, ENABLE_ENTITY_TYPES));
        registerEntityPreferences(context);
        context.getScope().registerBehavior(new ConfigMenuImGuiRender(true));
    }

    private void registerEntityPreferences(FeatureInitializeContext context) {
        List<String> entityTypes = new ArrayList<>(new TreeSet<>(EntityList.getEntityNameList()));
        entityTypes.remove("Player");
        entityTypes.add(0, "Player");

        List<Preference<?>> preferences = new ArrayList<>();
        List<Preference<Boolean>> toggles = new ArrayList<>();
        for (String entityType : entityTypes) {
            EntityConfig entity = getByEntity(entityType);
            preferences.add(entity.enabled);
            preferences.add(entity.color);
            toggles.add(entity.enabled);
        }
        context.getScope().registerBehavior(new FeaturePreferences(PREFERENCE_KEY_PREFIX + "entity_types", preferences));
        context.getScope().registerBehavior(new HitBoxesConfigImGuiRender(toggles));
    }

    @Override
    protected void onEnable(@NotNull FeatureEnableContext context) {
        context.getScope().registerBindings(listeners);
    }
}

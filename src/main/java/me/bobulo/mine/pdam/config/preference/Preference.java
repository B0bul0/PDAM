package me.bobulo.mine.pdam.config.preference;

import lombok.Getter;
import me.bobulo.mine.pdam.PDAM;
import me.bobulo.mine.pdam.config.Config;
import me.bobulo.mine.pdam.config.ConfigProperty;
import me.bobulo.mine.pdam.config.ConfigValue;
import me.bobulo.mine.pdam.config.PersistentConfig;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

/**
 * A typed preference with a saved value and a default.
 */
public final class Preference<T> implements ConfigValue<T> {

    private static final String LEGACY_DEFAULT_MODE_PREFIX = "preference_defaults.";

    @Getter private final String key;
    private final String labelKey;
    private final Function<String, String> translate;
    @Getter private final PreferenceType<T> type;
    private final T defaultValue;
    private final Config config;
    private final ConfigValue<T> savedValue;
    private final String legacyDefaultModeKey;
    private final BooleanSupplier editable;
    private final Consumer<T> onChange;

    public static <T> Preference<T> of(String key, String labelKey, PreferenceType<T> type, T defaultValue) {
        Config config = PDAM.getConfigService().getMainConfig();
        return new Preference<>(key, labelKey, type, defaultValue, config);
    }

    public static <T> Preference<T> of(String key, String labelKey, Supplier<String> labelArgument,
                                       PreferenceType<T> type, T defaultValue) {
        Config config = PDAM.getConfigService().getMainConfig();
        return new Preference<>(key, labelKey, translationKey -> translateToLocal(translationKey, labelArgument.get()),
          type, defaultValue, config);
    }

    public Preference(String key, String labelKey, PreferenceType<T> type, T defaultValue, Config config) {
        this(key, labelKey, translationKey -> translateToLocal(translationKey), type, defaultValue, config);
    }

    private Preference(String key, String labelKey, Function<String, String> translate, PreferenceType<T> type, T defaultValue, Config config) {
        this(key, labelKey, translate, type, defaultValue, config, () -> true, value -> {});
    }

    private Preference(String key, String labelKey, Function<String, String> translate, PreferenceType<T> type, T defaultValue,
                       Config config, BooleanSupplier editable, Consumer<T> onChange) {
        this.key = key;
        this.labelKey = labelKey;
        this.translate = translate;
        this.type = type;
        this.defaultValue = defaultValue;
        this.config = config;
        this.savedValue = ConfigProperty.of(key, defaultValue, config);
        this.legacyDefaultModeKey = LEGACY_DEFAULT_MODE_PREFIX + key;
        this.editable = editable;
        this.onChange = onChange;
    }

    public String getLabel() {
        return translate.apply(labelKey);
    }

    public String getDescription() {
        String descriptionKey = labelKey + ".description";
        String description = translate.apply(descriptionKey);
        return descriptionKey.equals(description) ? "" : description;
    }

    public Preference<T> editableWhen(BooleanSupplier condition) {
        return new Preference<>(key, labelKey, translate, type, defaultValue, config, condition, onChange);
    }

    public Preference<T> onEffectiveChange(Consumer<T> callback) {
        return new Preference<>(key, labelKey, translate, type, defaultValue, config, editable, callback);
    }

    public boolean isEditable() {
        return editable.getAsBoolean();
    }

    /**
     * Clears saved values and persists all resets in one write per configuration.
     */
    public static void resetAll(List<Preference<?>> preferences) {
        Map<Config, List<Runnable>> notifications = new LinkedHashMap<>();
        for (Preference<?> preference : preferences) {
            notifications.computeIfAbsent(preference.config, config -> new ArrayList<>()).add(preference.updateSavedValue(null));
        }
        notifications.forEach((config, callbacks) -> {
            PersistentConfig.saveIfPersistent(config);
            callbacks.forEach(Runnable::run);
        });
    }

    @Override
    public T get() {
        return usesLegacyDefault() ? defaultValue : savedValue.get();
    }

    @Override
    public void set(T value) {
        Runnable notify = updateSavedValue(value);
        PersistentConfig.saveIfPersistent(config);
        notify.run();
    }

    private boolean usesLegacyDefault() {
        return Boolean.TRUE.equals(config.getValue(legacyDefaultModeKey, Boolean.class));
    }

    private Runnable updateSavedValue(T value) {
        T previous = get();
        config.setValue(key, value);
        // Preserve the old mode until the player explicitly edits or resets the preference.
        if (usesLegacyDefault()) {
            config.setValue(legacyDefaultModeKey, null);
        }
        return () -> notifyIfChanged(previous);
    }

    private void notifyIfChanged(T previous) {
        T current = get();
        if (!Objects.equals(previous, current)) {
            onChange.accept(current);
        }
    }
}

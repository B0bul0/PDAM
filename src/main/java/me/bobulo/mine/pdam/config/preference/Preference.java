package me.bobulo.mine.pdam.config.preference;

import lombok.Getter;
import me.bobulo.mine.pdam.PDAM;
import me.bobulo.mine.pdam.config.Config;
import me.bobulo.mine.pdam.config.ConfigProperty;
import me.bobulo.mine.pdam.config.ConfigValue;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

/**
 * A typed preference whose effective value can fall back to its default without removing a saved value.
 */
public final class Preference<T> implements ConfigValue<T> {

    private static final String DEFAULT_MODE_PREFIX = "preference_defaults.";

    @Getter private final String key;
    private final Supplier<String> label;
    private final String descriptionKey;
    @Getter private final PreferenceType<T> type;
    private final T defaultValue;
    private final ConfigValue<T> savedValue;
    private final ConfigValue<Boolean> defaultMode;
    private final BooleanSupplier editable;
    private final Consumer<T> onChange;

    public static <T> Preference<T> of(String key, String labelKey, PreferenceType<T> type, T defaultValue) {
        return of(key, labelKey, "", type, defaultValue);
    }

    public static <T> Preference<T> of(String key, String labelKey, String descriptionKey, PreferenceType<T> type, T defaultValue) {
        Config config = PDAM.getConfigService().getMainConfig();
        return new Preference<>(key, labelKey, descriptionKey, type, defaultValue, config);
    }

    public static <T> Preference<T> of(String key, String labelKey, Supplier<String> labelArgument,
                                       PreferenceType<T> type, T defaultValue) {
        Config config = PDAM.getConfigService().getMainConfig();
        return new Preference<>(key, () -> translateToLocal(labelKey, labelArgument.get()), "", type, defaultValue, config);
    }

    public Preference(String key, String labelKey, String descriptionKey, PreferenceType<T> type, T defaultValue, Config config) {
        this(key, () -> translateToLocal(labelKey), descriptionKey, type, defaultValue, config);
    }

    private Preference(String key, Supplier<String> label, String descriptionKey, PreferenceType<T> type, T defaultValue, Config config) {
        this(key, label, descriptionKey, type, defaultValue, ConfigProperty.of(key, defaultValue, config),
          ConfigProperty.of(DEFAULT_MODE_PREFIX + key, false, config), () -> true, value -> {});
    }

    private Preference(String key, Supplier<String> label, String descriptionKey, PreferenceType<T> type, T defaultValue,
                       ConfigValue<T> savedValue, ConfigValue<Boolean> defaultMode,
                       BooleanSupplier editable, Consumer<T> onChange) {
        this.key = key;
        this.label = label;
        this.descriptionKey = descriptionKey;
        this.type = type;
        this.defaultValue = defaultValue;
        this.savedValue = savedValue;
        this.defaultMode = defaultMode;
        this.editable = editable;
        this.onChange = onChange;
    }

    public String getLabel() {
        return label.get();
    }

    public String getDescription() {
        return descriptionKey.isEmpty() ? "" : translateToLocal(descriptionKey);
    }

    public Preference<T> editableWhen(BooleanSupplier condition) {
        return new Preference<>(key, label, descriptionKey, type, defaultValue, savedValue, defaultMode, condition, onChange);
    }

    public Preference<T> onEffectiveChange(Consumer<T> callback) {
        return new Preference<>(key, label, descriptionKey, type, defaultValue, savedValue, defaultMode, editable, callback);
    }

    public boolean isEditable() {
        return editable.getAsBoolean();
    }

    public boolean usesDefault() {
        return defaultMode.get();
    }

    public void useDefault(boolean enabled) {
        T previous = get();
        defaultMode.set(enabled ? true : null);
        notifyIfChanged(previous);
    }

    @Override
    public T get() {
        return usesDefault() ? defaultValue : savedValue.get();
    }

    @Override
    public void set(T value) {
        T previous = get();
        savedValue.set(value);
        notifyIfChanged(previous);
    }

    private void notifyIfChanged(T previous) {
        T current = get();
        if (!Objects.equals(previous, current)) {
            onChange.accept(current);
        }
    }
}

package me.bobulo.mine.pdam.config.preference;

import lombok.Getter;
import me.bobulo.mine.pdam.PDAM;
import me.bobulo.mine.pdam.config.Config;
import me.bobulo.mine.pdam.config.ConfigProperty;
import me.bobulo.mine.pdam.config.ConfigValue;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

/**
 * A typed preference whose effective value can fall back to its default without removing a saved value.
 */
public final class Preference<T> implements ConfigValue<T> {

    private static final String DEFAULT_MODE_PREFIX = "preference_defaults.";

    @Getter private final String key;
    private final String labelKey;
    private final Function<String, String> translate;
    @Getter private final PreferenceType<T> type;
    private final T defaultValue;
    private final ConfigValue<T> savedValue;
    private final ConfigValue<Boolean> defaultMode;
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
        this(key, labelKey, translate, type, defaultValue, ConfigProperty.of(key, defaultValue, config),
          ConfigProperty.of(DEFAULT_MODE_PREFIX + key, false, config), () -> true, value -> {});
    }

    private Preference(String key, String labelKey, Function<String, String> translate, PreferenceType<T> type, T defaultValue,
                       ConfigValue<T> savedValue, ConfigValue<Boolean> defaultMode,
                       BooleanSupplier editable, Consumer<T> onChange) {
        this.key = key;
        this.labelKey = labelKey;
        this.translate = translate;
        this.type = type;
        this.defaultValue = defaultValue;
        this.savedValue = savedValue;
        this.defaultMode = defaultMode;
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
        return new Preference<>(key, labelKey, translate, type, defaultValue, savedValue, defaultMode, condition, onChange);
    }

    public Preference<T> onEffectiveChange(Consumer<T> callback) {
        return new Preference<>(key, labelKey, translate, type, defaultValue, savedValue, defaultMode, editable, callback);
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

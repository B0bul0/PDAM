package me.bobulo.mine.pdam.feature.imgui;

import imgui.flag.ImGuiColorEditFlags;
import imgui.flag.ImGuiSliderFlags;
import imgui.type.ImFloat;
import imgui.type.ImInt;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.config.preference.PreferenceType;
import me.bobulo.mine.pdam.util.ColorUtil;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Map;
import java.util.Objects;

import static imgui.ImGui.*;
import static me.bobulo.mine.pdam.imgui.util.ImGuiHelper.tooltip;
import static me.bobulo.mine.pdam.util.LocaleUtils.translateToLocal;

final class PreferenceImGui implements PreferenceType.Visitor {

    private static final Logger log = LogManager.getLogger(PreferenceImGui.class);
    private static final float INPUT_WIDTH = 145;

    <T> void draw(Preference<T> preference) {
        pushID(preference.getKey());
        try {
            drawControls(preference);
        } catch (RuntimeException exception) {
            log.error("Failed to edit preference {}.", preference.getKey(), exception);
            textDisabled("Could not edit " + preference.getLabel());
        } finally {
            popID();
        }
    }

    private <T> void drawControls(Preference<T> preference) {
        beginDisabled(!preference.isEditable());
        try {
            drawDefaultMode(preference);
            sameLine();
            beginDisabled(preference.usesDefault());
            try {
                preference.getType().accept(this, preference);
            } finally {
                endDisabled();
            }
        } finally {
            endDisabled();
        }
    }

    private void drawDefaultMode(Preference<?> preference) {
        boolean usesDefault = preference.usesDefault();
        if (checkbox("Use Default", usesDefault)) {
            preference.useDefault(!usesDefault);
        }
        tooltip("Use the default for " + preference.getLabel() + " and keep your saved value.");
    }

    @Override
    public void toggle(Preference<Boolean> preference) {
        boolean value = preference.get();
        if (checkbox(preference.getLabel(), value)) {
            preference.set(!value);
        }
        tooltip(preference.getDescription());
    }

    @Override
    public void color(Preference<Integer> preference) {
        float[] rgba = ColorUtil.toRgba(preference.get());
        setNextItemWidth(INPUT_WIDTH);
        if (colorEdit4(preference.getLabel(), rgba, ImGuiColorEditFlags.AlphaBar | ImGuiColorEditFlags.AlphaPreview)) {
            preference.set(ColorUtil.toArgbInt(rgba));
        }
        tooltip(preference.getDescription());
        sameLine();
        if (button("Reset Color")) {
            preference.set(null);
        }
    }

    @Override
    public void integer(Preference<Integer> preference, int minimum) {
        ImInt value = new ImInt(preference.get());
        setNextItemWidth(INPUT_WIDTH);
        if (inputInt(preference.getLabel(), value)) {
            preference.set(Math.max(minimum, value.get()));
        }
        tooltip(preference.getDescription());
    }

    @Override
    public void range(Preference<Integer> preference, int minimum, int maximum) {
        int[] value = {preference.get()};
        setNextItemWidth(INPUT_WIDTH);
        if (sliderInt(preference.getLabel(), value, minimum, maximum, ImGuiSliderFlags.AlwaysClamp)) {
            preference.set(value[0]);
        }
        tooltip(preference.getDescription());
    }

    @Override
    public void decimal(Preference<Float> preference, float minimum) {
        ImFloat value = new ImFloat(preference.get());
        setNextItemWidth(INPUT_WIDTH);
        if (inputFloat(preference.getLabel(), value)) {
            preference.set(Math.max(minimum, value.get()));
        }
        tooltip(preference.getDescription());
    }

    @Override
    public <T> void choice(Preference<T> preference, Map<T, String> choices) {
        T value = preference.get();
        String labelKey = choices.get(value);
        String preview = labelKey == null ? String.valueOf(value) : translateToLocal(labelKey);
        setNextItemWidth(INPUT_WIDTH);
        if (beginCombo(preference.getLabel(), preview)) {
            try {
                for (Map.Entry<T, String> choice : choices.entrySet()) {
                    if (selectable(translateToLocal(choice.getValue()) + "###" + choice.getValue(),
                      Objects.equals(value, choice.getKey()))) {
                        preference.set(choice.getKey());
                    }
                }
            } finally {
                endCombo();
            }
        }
        tooltip(preference.getDescription());
    }
}

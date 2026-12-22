package me.bobulo.mine.pdam.config.preference;

import me.bobulo.mine.pdam.config.Config;
import me.bobulo.mine.pdam.config.GsonFileConfig;
import me.bobulo.mine.pdam.config.InMemoryConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static me.bobulo.mine.pdam.util.LocaleUtils.featurePreferencesPrefix;
import static org.junit.jupiter.api.Assertions.*;

class PreferenceTest {

    private static final String KEY = "sign_editor.view_gui";
    private static final String LEGACY_DEFAULT_MODE = "preference_defaults." + KEY;

    @Test
    void ca03ReadsTheOriginalKeyWithoutAPreferenceMigration() {
        Config config = new InMemoryConfig();
        config.setValue(KEY, false);

        Preference<Boolean> preference = signViewer(config);

        assertFalse(preference.get());
    }

    @Test
    void ca02KeepsTheDefaultAfterResetAcrossRestarts(@TempDir Path directory) {
        Path file = directory.resolve("settings.json");
        GsonFileConfig config = load(file);
        Preference<Boolean> preference = signViewer(config);
        preference.set(false);
        config.setValue(LEGACY_DEFAULT_MODE, true);

        Preference.resetAll(List.of(preference));

        GsonFileConfig reopened = load(file);
        assertTrue(signViewer(reopened).get());
        assertNull(reopened.getValue(KEY, Boolean.class));
        assertNull(reopened.getValue(LEGACY_DEFAULT_MODE, Boolean.class));
    }

    @Test
    void editingAnExistingDefaultModeAppliesTheNewValue() {
        Config config = new InMemoryConfig();
        config.setValue(KEY, false);
        config.setValue(LEGACY_DEFAULT_MODE, true);
        Preference<Boolean> preference = signViewer(config);
        assertTrue(preference.get());

        preference.set(false);

        assertFalse(preference.get());
        assertNull(config.getValue(LEGACY_DEFAULT_MODE, Boolean.class));
    }

    @Test
    void resettingMultiplePreferencesSavesTheConfigurationOnce(@TempDir Path directory) {
        RecordingFileConfig config = new RecordingFileConfig(directory.resolve("settings.json"));
        Preference<Boolean> viewer = signViewer(config);
        Preference<Integer> radius = new Preference<>("chunk_viewer.surrounding.radius",
          featurePreferencesPrefix("chunk_viewer") + "surrounding_radius", PreferenceType.integer(0), 1, config);
        config.setValue(viewer.getKey(), false);
        config.setValue(radius.getKey(), 4);

        Preference.resetAll(List.of(viewer, radius));

        assertTrue(viewer.get());
        assertEquals(1, radius.get());
        assertEquals(1, config.saves);
    }

    @Test
    void callbackReceivesOnlyEffectiveValueChanges() {
        List<Boolean> changes = new ArrayList<>();
        Preference<Boolean> preference = signViewer(new InMemoryConfig()).onEffectiveChange(changes::add);
        preference.set(false);

        Preference.resetAll(List.of(preference));
        Preference.resetAll(List.of(preference));

        assertEquals(List.of(false, true), changes);
    }

    private static Preference<Boolean> signViewer(Config config) {
        return new Preference<>(KEY, featurePreferencesPrefix("sign_editor") + "viewer", PreferenceType.TOGGLE, true, config);
    }

    private static GsonFileConfig load(Path file) {
        GsonFileConfig config = new GsonFileConfig(file.toFile());
        config.loadConfig();
        return config;
    }

    private static final class RecordingFileConfig extends GsonFileConfig {
        private int saves;

        private RecordingFileConfig(Path file) {
            super(file.toFile());
            loadConfig();
        }

        @Override
        public void saveConfig() {
            saves++;
            super.saveConfig();
        }
    }
}

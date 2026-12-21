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

    @Test
    void ca03ReadsTheOriginalKeyWithoutAPreferenceMigration() {
        Config config = new InMemoryConfig();
        config.setValue(KEY, false);

        Preference<Boolean> preference = signViewer(config);

        assertFalse(preference.get());
        assertFalse(preference.usesDefault());
    }

    @Test
    void ca02RestoresTheSavedPreferenceAfterUsingTheDefaultAcrossRestarts(@TempDir Path directory) {
        Path file = directory.resolve("settings.json");
        Preference<Boolean> firstSession = signViewer(load(file));
        firstSession.set(false);
        firstSession.useDefault(true);

        Preference<Boolean> secondSession = signViewer(load(file));
        assertTrue(secondSession.usesDefault());
        assertTrue(secondSession.get());
        secondSession.useDefault(false);

        Preference<Boolean> thirdSession = signViewer(load(file));
        assertFalse(thirdSession.usesDefault());
        assertFalse(thirdSession.get());
    }

    @Test
    void selectingDefaultOnlyChangesTheTargetPreference() {
        Config config = new InMemoryConfig();
        Preference<Boolean> viewer = signViewer(config);
        Preference<Integer> radius = new Preference<>("chunk_viewer.surrounding.radius",
          featurePreferencesPrefix("chunk_viewer") + "surrounding_radius", "", PreferenceType.integer(0), 1, config);
        viewer.set(false);
        radius.set(4);

        radius.useDefault(true);

        assertEquals(1, radius.get());
        assertFalse(viewer.get());
        assertEquals(4, config.getInt(radius.getKey()));
    }

    @Test
    void callbackReceivesOnlyEffectiveValueChanges() {
        List<Boolean> changes = new ArrayList<>();
        Preference<Boolean> preference = signViewer(new InMemoryConfig()).onEffectiveChange(changes::add);
        preference.set(false);

        preference.useDefault(true);
        preference.set(false);
        preference.useDefault(false);

        assertEquals(List.of(false, true, false), changes);
    }

    private static Preference<Boolean> signViewer(Config config) {
        return new Preference<>(KEY, featurePreferencesPrefix("sign_editor") + "viewer", "", PreferenceType.TOGGLE, true, config);
    }

    private static GsonFileConfig load(Path file) {
        GsonFileConfig config = new GsonFileConfig(file.toFile());
        config.loadConfig();
        return config;
    }
}

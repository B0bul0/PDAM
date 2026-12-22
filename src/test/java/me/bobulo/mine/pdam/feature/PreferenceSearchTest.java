package me.bobulo.mine.pdam.feature;

import me.bobulo.mine.pdam.config.InMemoryConfig;
import me.bobulo.mine.pdam.config.preference.Preference;
import me.bobulo.mine.pdam.config.preference.PreferenceType;
import me.bobulo.mine.pdam.feature.behavior.FeaturePreferences;
import me.bobulo.mine.pdam.feature.world.WorldTimeConfigImGuiRender;
import me.bobulo.mine.pdam.util.EventUtils;
import me.bobulo.mine.pdam.util.ThreadUtils;
import net.minecraft.client.resources.I18n;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Map;

import static me.bobulo.mine.pdam.util.LocaleUtils.featurePreferencesPrefix;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

class PreferenceSearchTest {

    private static final String SIGN_PREFERENCE_KEYS = featurePreferencesPrefix("sign_editor");
    private static final String VIEWER_LABEL = SIGN_PREFERENCE_KEYS + "viewer";
    private static final String VIEWER_DESCRIPTION = VIEWER_LABEL + ".description";
    private static final String EDITOR_LABEL = SIGN_PREFERENCE_KEYS + "override_gui";

    private MockedStatic<ThreadUtils> threads;
    private MockedStatic<EventUtils> events;
    private MockedStatic<I18n> translations;

    @BeforeEach
    void simulateGame() {
        threads = mockStatic(ThreadUtils.class);
        threads.when(ThreadUtils::isMainThread).thenReturn(true);
        events = mockStatic(EventUtils.class);
        translations = mockStatic(I18n.class);
        translations.when(() -> I18n.format(anyString())).thenAnswer(call -> call.getArgument(0));
        translations.when(() -> I18n.format(anyString(), anyString())).thenAnswer(call -> call.getArgument(1));
        translations.when(() -> I18n.format(VIEWER_LABEL)).thenReturn("Ativar visualizador de placas");
        translations.when(() -> I18n.format(VIEWER_DESCRIPTION)).thenReturn("Exibe o texto bruto da placa");
        translations.when(() -> I18n.format(EDITOR_LABEL)).thenReturn("Substituir editor de placas");
    }

    @AfterEach
    void releaseGame() {
        translations.close();
        events.close();
        threads.close();
    }

    @Test
    void ca01FindsAnIndividualOptionByTranslatedMetadataAndFeature() {
        Preference<Boolean> viewer = toggle("sign_editor.view_gui", VIEWER_LABEL);
        Preference<Boolean> editor = toggle("sign_editor.override_gui", EDITOR_LABEL);
        FeaturePreferences signs = new FeaturePreferences(viewer, editor);
        FeaturePreferences other = new FeaturePreferences(toggle("other.viewer", VIEWER_LABEL));
        TestFeature signFeature = featureWith("sign_editor", signs);
        TestFeature otherFeature = featureWith("other", other);
        PreferenceSearch search = new PreferenceSearch("VISUALIZADOR", "sign_editor");

        assertEquals(Map.of(signs, List.of(viewer)), search.find(signFeature));
        assertTrue(search.find(otherFeature).isEmpty());
        assertEquals(Map.of(signs, List.of(viewer)), new PreferenceSearch("bruto view_gui", null).find(signFeature));
        assertEquals("", editor.getDescription());
    }

    @Test
    void sharedSearchFindsFeaturesByTheirNameOrByAnIndividualPreference() {
        translations.when(() -> I18n.format("pdam.feature.entity_viewer.name", "entity_viewer"))
          .thenReturn("Visualizador de entidades");
        Preference<Boolean> viewer = toggle("sign_editor.view_gui", VIEWER_LABEL);
        Preference<Boolean> editor = toggle("sign_editor.override_gui", EDITOR_LABEL);
        FeaturePreferences signs = new FeaturePreferences(viewer, editor);
        TestFeature matchesName = featureWith("entity_viewer", new FeaturePreferences());
        TestFeature matchesPreference = featureWith("sign_editor", signs);
        TestFeature unrelated = featureWith("other", new FeaturePreferences());

        List<PreferenceSearch.FeatureMatch> matches = new PreferenceSearch("visualizador", null)
          .findFeatures(List.of(matchesName, matchesPreference, unrelated));

        assertEquals(2, matches.size());
        assertSame(matchesName, matches.get(0).getFeature());
        assertSame(matchesPreference, matches.get(1).getFeature());
        assertEquals(Map.of(signs, List.of(viewer)), matches.get(1).getGroups());
    }

    @Test
    void findsTranslatedChoiceOptionsWithoutRequiringAccents() {
        String optionLabel = "pdam.feature.inventory_slot_inspector.preferences.foreground";
        translations.when(() -> I18n.format(optionLabel)).thenReturn("Sobreposição em primeiro plano");
        Preference<Integer> priority = new Preference<>("inventory_slot_inspector.overlay_priority",
          "overlay_priority", PreferenceType.indexedChoice("background", optionLabel), 0, new InMemoryConfig());
        FeaturePreferences group = new FeaturePreferences(priority);
        TestFeature feature = featureWith("inventory_slot_inspector", group);

        assertEquals(Map.of(group, List.of(priority)), new PreferenceSearch("SOBREPOSICAO primeiro", null).find(feature));
    }

    @Test
    void usesCatalogMetadataInsteadOfResetButtonLabels() {
        translations.when(() -> I18n.format("pdam.gui.feature_config.reset_color")).thenReturn("Redefinir cor");
        translations.when(() -> I18n.format("pdam.gui.feature_config.reset_preferences")).thenReturn("Redefinir preferências");
        Preference<Integer> color = new Preference<>("hitboxes.color", "line_color",
          PreferenceType.COLOR, 0, new InMemoryConfig());
        FeaturePreferences group = new FeaturePreferences(color);
        TestFeature feature = featureWith("hitboxes", group);

        assertEquals(Map.of(group, List.of(color)), new PreferenceSearch("line_color", null).find(feature));
        assertTrue(new PreferenceSearch("redefinir cor", null).findFeatures(List.of(feature)).isEmpty());
        assertTrue(new PreferenceSearch("redefinir preferências", null).findFeatures(List.of(feature)).isEmpty());
    }

    @Test
    void leavesCustomPanelActionsOutsidePreferenceSearch() {
        WorldTimeConfigImGuiRender panel = new WorldTimeConfigImGuiRender();
        TestFeature worldTime = TestFeature.initialized("world_time", scope -> scope.registerBehavior(panel), scope -> {});
        List<PreferenceSearch.FeatureMatch> matches = new PreferenceSearch("midnight", null)
          .findFeatures(List.of(worldTime));

        assertTrue(matches.isEmpty());
    }

    @Test
    void ca04FilteredWindowAndUnfilteredMenuShareTheSamePreference() {
        Preference<Boolean> viewer = toggle("sign_editor.view_gui", VIEWER_LABEL);
        FeaturePreferences signs = new FeaturePreferences(viewer);
        TestFeature feature = featureWith("sign_editor", signs);
        viewer.set(false);

        Preference.resetAll(new PreferenceSearch("", null).find(feature).get(signs));

        Preference<?> windowPreference = new PreferenceSearch("visualizador", "sign_editor").find(feature).get(signs).get(0);
        assertSame(viewer, windowPreference);
        assertEquals(true, windowPreference.get());
    }

    @Test
    void ca02FeatureResetRestoresAllItsPreferenceGroups() {
        InMemoryConfig config = new InMemoryConfig();
        Preference<Boolean> viewer = new Preference<>("sign_editor.view_gui", VIEWER_LABEL, PreferenceType.TOGGLE, true, config);
        Preference<Boolean> editor = new Preference<>("sign_editor.override_gui", EDITOR_LABEL, PreferenceType.TOGGLE, true, config);
        Preference<Boolean> other = new Preference<>("other.enabled", VIEWER_LABEL, PreferenceType.TOGGLE, true, config);
        FeaturePreferences viewing = new FeaturePreferences(viewer);
        TestFeature feature = TestFeature.initialized("sign_editor", scope -> {
            scope.registerBehavior(viewing);
            scope.registerBehavior(new FeaturePreferences(editor));
        }, scope -> {});
        viewer.set(false);
        editor.set(false);
        other.set(false);
        config.setValue("sign_editor.enabled", true);

        FeaturePreferences.resetFor(feature);

        assertTrue(viewer.get());
        assertTrue(editor.get());
        assertFalse(other.get());
        assertTrue(config.getBoolean("sign_editor.enabled"));
    }

    @Test
    void settingsStaySearchableWhenTheFeatureIsDisabledAndLeaveWithItsScope() {
        Preference<Boolean> viewer = toggle("sign_editor.view_gui", VIEWER_LABEL);
        FeaturePreferences signs = new FeaturePreferences(viewer);
        TestFeature feature = featureWith("sign_editor", signs);
        PreferenceSearch search = new PreferenceSearch("visualizador", null);

        feature.enable();
        feature.disable();
        assertEquals(Map.of(signs, List.of(viewer)), search.find(feature));

        feature.uninitialize();
        assertTrue(search.find(feature).isEmpty());
    }

    private static Preference<Boolean> toggle(String key, String labelKey) {
        return new Preference<>(key, labelKey, PreferenceType.TOGGLE, true, new InMemoryConfig());
    }

    private static TestFeature featureWith(String id, FeaturePreferences group) {
        return TestFeature.initialized(id, scope -> scope.registerBehavior(group), scope -> {});
    }
}

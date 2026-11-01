package me.bobulo.mine.pdam.feature;

import me.bobulo.mine.pdam.feature.behavior.AbstractFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.context.FeatureBehaviorAttachContext;
import me.bobulo.mine.pdam.feature.behavior.context.FeatureBehaviorDetachContext;
import me.bobulo.mine.pdam.feature.behavior.context.FeatureBehaviorDisableContext;
import me.bobulo.mine.pdam.feature.behavior.context.FeatureBehaviorEnableContext;
import me.bobulo.mine.pdam.feature.module.AbstractFeatureModule;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleAttachContext;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleDetachContext;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleDisableContext;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleEnableContext;
import me.bobulo.mine.pdam.scope.Scope;
import me.bobulo.mine.pdam.support.RecordingBinding;
import me.bobulo.mine.pdam.util.EventUtils;
import me.bobulo.mine.pdam.util.ThreadUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;
import static org.mockito.Mockito.mockStatic;

class ComponentResourceLifecycleTest {
    private MockedStatic<ThreadUtils> threads;
    private MockedStatic<EventUtils> events;

    @BeforeEach
    void simulateGame() {
        threads = mockStatic(ThreadUtils.class);
        threads.when(ThreadUtils::isMainThread).thenReturn(true);
        events = mockStatic(EventUtils.class);
    }

    @AfterEach
    void releaseGame() {
        events.close();
        threads.close();
    }

    @TestFactory
    List<DynamicTest> ca22Through26ResourcesFollowTheirComponent() {
        return Arrays.asList(
                dynamicTest("module removal releases only its resources", () -> removal(new ModuleOwner())),
                dynamicTest("behavior removal releases only its resources", () -> removal(new BehaviorOwner())),
                dynamicTest("module disable preserves initialization", () -> reenable(new ModuleOwner())),
                dynamicTest("behavior disable preserves initialization", () -> reenable(new BehaviorOwner())),
                dynamicTest("module attach failure releases partial resources", () -> attachFailure(new ModuleOwner())),
                dynamicTest("behavior attach failure releases partial resources", () -> attachFailure(new BehaviorOwner())),
                dynamicTest("module enable failure releases partial resources", () -> enableFailure(new ModuleOwner())),
                dynamicTest("behavior enable failure releases partial resources", () -> enableFailure(new BehaviorOwner())),
                dynamicTest("module cleanup survives callback failures", () -> cleanupFailure(new ModuleOwner())),
                dynamicTest("behavior cleanup survives callback failures", () -> cleanupFailure(new BehaviorOwner())),
                dynamicTest("module removal releases nested components", () -> nestedRemoval(new ModuleOwner())),
                dynamicTest("behavior removal releases nested components", () -> nestedRemoval(new BehaviorOwner())),
                dynamicTest("module scopes reject late registration", () -> expiredContexts(new ModuleOwner())),
                dynamicTest("behavior scopes reject late registration", () -> expiredContexts(new BehaviorOwner())),
                dynamicTest("direct module activation rolls back resources", () -> directActivationFailure(new ModuleOwner())),
                dynamicTest("direct behavior activation rolls back resources", () -> directActivationFailure(new BehaviorOwner()))
        );
    }

    private void removal(Owner owner) {
        TestFeature feature = TestFeature.of("individual_removal");
        RecordingBinding shared = new RecordingBinding("shared", new ArrayList<>());
        feature.getLoadScope().registerBinding(shared);
        owner.add(feature);
        feature.enable();

        owner.remove(feature);

        assertEquals(1, owner.resources().load.getClosures());
        assertEquals(1, owner.resources().activation.getClosures());
        assertEquals(0, shared.getClosures());
        assertEquals(Collections.singletonList("shared"), feature.getBoundValues(String.class));
        feature.uninitialize();
        assertEquals(1, shared.getClosures());
    }

    private void reenable(Owner owner) {
        TestFeature feature = TestFeature.of("component_reenable");
        owner.add(feature);
        feature.enable();
        Scope first = owner.resources().enableScope;
        RecordingBinding previous = owner.resources().activation;

        feature.disable();
        feature.enable();

        assertEquals(1, previous.getClosures());
        assertEquals(0, owner.resources().load.getClosures());
        assertNotSame(first, owner.resources().enableScope);
        assertEquals(Arrays.asList("load", "activation"), feature.getBoundValues(String.class));
        feature.uninitialize();
    }

    private void attachFailure(Owner owner) {
        TestFeature feature = TestFeature.of("failed_attach");
        RuntimeException failure = new IllegalStateException("attach failed");
        owner.resources().attachFailure = failure;

        assertSame(failure, assertThrows(IllegalStateException.class, () -> owner.add(feature)));

        assertEquals(0, owner.resources().load.getInitializations());
        assertEquals(0, owner.resources().load.getClosures());
        assertTrue(feature.getBoundValues(String.class).isEmpty());
        assertTrue(feature.getModules().isEmpty());
        assertTrue(feature.getBehaviors(FeatureBehavior.class).isEmpty());
    }

    private void enableFailure(Owner owner) {
        TestFeature feature = TestFeature.of("failed_component_enable");
        feature.enable();
        RuntimeException failure = new IllegalStateException("enable failed");
        owner.resources().enableFailure = failure;

        assertSame(failure, assertThrows(IllegalStateException.class, () -> owner.add(feature)));

        assertEquals(1, owner.resources().load.getClosures());
        assertEquals(0, owner.resources().activation.getInitializations());
        assertEquals(0, owner.resources().activation.getClosures());
        assertTrue(feature.getBoundValues(String.class).isEmpty());
        assertTrue(feature.isEnabled());
        feature.uninitialize();
    }

    private void cleanupFailure(Owner owner) {
        TestFeature feature = TestFeature.of("component_cleanup_failure");
        owner.add(feature);
        feature.enable();
        owner.resources().disableFailure = new IllegalStateException("disable failed");
        owner.resources().detachFailure = new IllegalStateException("detach failed");

        RuntimeException failure = assertThrows(IllegalStateException.class, () -> owner.remove(feature));

        assertSame(owner.resources().disableFailure, failure);
        assertSame(owner.resources().detachFailure, failure.getSuppressed()[0]);
        assertEquals(1, owner.resources().load.getClosures());
        assertEquals(1, owner.resources().activation.getClosures());
        assertTrue(feature.getBoundValues(String.class).isEmpty());
        feature.uninitialize();
    }

    private void nestedRemoval(Owner owner) {
        TestFeature feature = TestFeature.of("nested_components");
        owner.add(feature);
        BehaviorOwner nested = new BehaviorOwner();
        NestedModule module = new NestedModule();
        owner.resources().loadScope.registerBehavior(nested);
        owner.resources().loadScope.registerModule(module);
        feature.enable();
        assertTrue(feature.hasBehavior(BehaviorOwner.class));
        assertSame(module, feature.getModule(NestedModule.class));
        assertTrue(feature.getModules().contains(module));
        assertThrows(IllegalArgumentException.class, () -> feature.addModule(new NestedModule()));

        owner.remove(feature);

        assertNull(nested.getFeature());
        assertNull(module.getFeature());
        assertNull(feature.getModule(NestedModule.class));
        assertFalse(feature.hasBehavior(BehaviorOwner.class));
        assertTrue(feature.getBoundValues(String.class).isEmpty());
        feature.addModule(new NestedModule());
        feature.uninitialize();
    }

    private void expiredContexts(Owner owner) {
        TestFeature feature = TestFeature.of("expired_component_contexts");
        owner.add(feature);
        feature.enable();
        Scope activation = owner.resources().enableScope;
        feature.disable();
        RecordingBinding late = new RecordingBinding("late", new ArrayList<>());

        assertThrows(IllegalStateException.class, () -> activation.registerBinding(late));
        owner.remove(feature);
        assertThrows(IllegalStateException.class, () -> owner.resources().loadScope.registerBinding(late));
        assertEquals(0, late.getInitializations());
        feature.uninitialize();
    }

    private void directActivationFailure(Owner owner) {
        TestFeature feature = TestFeature.of("direct_activation_failure");
        owner.add(feature);
        feature.initialize();
        RuntimeException failure = new IllegalStateException("direct activation failed");
        owner.resources().enableFailure = failure;

        assertSame(failure, assertThrows(IllegalStateException.class, feature.getLoadScope()::activate));

        assertFalse(feature.getLoadScope().isActive());
        assertEquals(0, owner.resources().activation.getInitializations());
        assertEquals(0, owner.resources().activation.getClosures());
        assertEquals(0, owner.resources().load.getClosures());
        feature.uninitialize();
        assertEquals(1, owner.resources().load.getClosures());
    }

    private interface Owner {
        void add(Feature feature);
        void remove(Feature feature);
        Resources resources();
    }

    private static final class Resources {
        private final List<String> calls = new ArrayList<>();
        private RecordingBinding load;
        private RecordingBinding activation;
        private Scope loadScope;
        private Scope enableScope;
        private RuntimeException attachFailure;
        private RuntimeException enableFailure;
        private RuntimeException disableFailure;
        private RuntimeException detachFailure;

        void initialize(Scope scope) {
            loadScope = scope;
            load = new RecordingBinding("load", calls);
            scope.registerBinding(load);
            if (attachFailure != null) {
                throw attachFailure;
            }
        }

        void enable(Scope scope) {
            enableScope = scope;
            activation = new RecordingBinding("activation", calls);
            scope.registerBinding(activation);
            if (enableFailure != null) {
                throw enableFailure;
            }
        }

        void disable() {
            assertEquals(0, activation.getClosures());
            if (disableFailure != null) {
                throw disableFailure;
            }
        }

        void detach() {
            assertEquals(0, load.getClosures());
            if (detachFailure != null) {
                throw detachFailure;
            }
        }
    }

    private static final class ModuleOwner extends AbstractFeatureModule implements Owner {
        private final Resources resources = new Resources();

        @Override public void add(Feature feature) { feature.addModule(this); }
        @Override public void remove(Feature feature) { feature.removeModule(this); }
        @Override public Resources resources() { return resources; }
        @Override protected void onInitialize(FeatureModuleAttachContext context) { resources.initialize(context.getScope()); }
        @Override protected void onEnable(FeatureModuleEnableContext context) { resources.enable(context.getScope()); }
        @Override protected void onDisable(FeatureModuleDisableContext context) { resources.disable(); }
        @Override protected void onUninitialize(FeatureModuleDetachContext context) { resources.detach(); }
    }

    private static final class BehaviorOwner extends AbstractFeatureBehavior implements Owner {
        private final Resources resources = new Resources();

        @Override public void add(Feature feature) { feature.addBehavior(this); }
        @Override public void remove(Feature feature) { feature.removeBehavior(this); }
        @Override public Resources resources() { return resources; }
        @Override protected void onInitialize(FeatureBehaviorAttachContext context) { resources.initialize(context.getScope()); }
        @Override protected void onEnable(FeatureBehaviorEnableContext context) { resources.enable(context.getScope()); }
        @Override protected void onDisable(FeatureBehaviorDisableContext context) { resources.disable(); }
        @Override protected void onUninitialize(FeatureBehaviorDetachContext context) { resources.detach(); }
    }

    private static final class NestedModule extends AbstractFeatureModule {
    }
}

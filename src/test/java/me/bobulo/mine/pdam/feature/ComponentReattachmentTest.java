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
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;
import static org.mockito.Mockito.mockStatic;

class ComponentReattachmentTest {
    private static final Runnable NO_ACTION = () -> {};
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
    List<DynamicTest> ca38ComponentsRemainReservedUntilRemovalFinishes() {
        return Arrays.asList(
                dynamicTest("module rejects reattachment during detach", () -> rejectReattachment(new ModuleProbe(),
                        trace -> trace.duringDetach = trace::attemptRegistration)),
                dynamicTest("behavior rejects reattachment during detach", () -> rejectReattachment(new BehaviorProbe(),
                        trace -> trace.duringDetach = trace::attemptRegistration)),
                dynamicTest("module rejects reattachment during disable", () -> rejectReattachment(new ModuleProbe(),
                        trace -> trace.duringDisable = trace::attemptRegistration)),
                dynamicTest("behavior rejects reattachment during disable", () -> rejectReattachment(new BehaviorProbe(),
                        trace -> trace.duringDisable = trace::attemptRegistration)),
                dynamicTest("module remains reserved during resource cleanup", () -> rejectReattachment(new ModuleProbe(),
                        trace -> trace.duringCleanup = trace::attemptRegistration)),
                dynamicTest("behavior remains reserved during resource cleanup", () -> rejectReattachment(new BehaviorProbe(),
                        trace -> trace.duringCleanup = trace::attemptRegistration)),
                dynamicTest("module cannot move from enable to load during detach", () -> rejectScopeTransfer(new ModuleProbe())),
                dynamicTest("behavior cannot move from enable to load during detach", () -> rejectScopeTransfer(new BehaviorProbe())),
                dynamicTest("independent scope module rejects reattachment during detach", () -> rejectIndependentScopeTransfer(new ModuleProbe())),
                dynamicTest("independent scope behavior rejects reattachment during detach", () -> rejectIndependentScopeTransfer(new BehaviorProbe())),
                dynamicTest("failed module detach still releases its reservation", () -> failedDetachReleasesReservation(new ModuleProbe())),
                dynamicTest("failed behavior detach still releases its reservation", () -> failedDetachReleasesReservation(new BehaviorProbe())),
                dynamicTest("module can be reused after normal removal", () -> reuseAfterRemoval(new ModuleProbe())),
                dynamicTest("behavior can be reused after normal removal", () -> reuseAfterRemoval(new BehaviorProbe())),
                dynamicTest("module type remains reserved during detach", this::rejectModuleTypeReplacement),
                dynamicTest("another behavior of the same type can attach during detach", this::allowDifferentBehaviorDuringDetach)
        );
    }

    private void rejectReattachment(ComponentProbe component, Consumer<ComponentTrace> configure) {
        TestFeature feature = TestFeature.of("reattachment");
        Scope owner = feature.getLoadScope();
        component.register(owner);
        feature.enable();
        ComponentTrace trace = component.trace();
        RecordingBinding load = trace.load;
        RecordingBinding activation = trace.activation;
        trace.registration = () -> component.register(owner);
        configure.accept(trace);

        component.unregister(owner);

        assertInstanceOf(IllegalArgumentException.class, trace.rejection);
        assertReleased(component, load, activation);
        trace.clearCallbacks();
        component.register(owner);
        assertSame(feature, component.getFeature());
        assertTrue(component.isEnabled());
        assertEquals(2, trace.initializations);
        component.unregister(owner);
        feature.uninitialize();
    }

    private void rejectScopeTransfer(ComponentProbe component) {
        TestFeature feature = TestFeature.of("scope_transfer");
        feature.enable();
        Scope source = feature.getEnableScope();
        Scope target = feature.getLoadScope();
        component.register(source);
        ComponentTrace trace = component.trace();
        RecordingBinding load = trace.load;
        RecordingBinding activation = trace.activation;
        trace.registration = () -> component.register(target);
        trace.duringDetach = trace::attemptRegistration;

        component.unregister(source);

        assertInstanceOf(IllegalArgumentException.class, trace.rejection);
        assertReleased(component, load, activation);
        trace.clearCallbacks();
        component.register(target);
        assertSame(feature, component.getFeature());
        assertTrue(component.isEnabled());
        assertEquals(2, trace.initializations);
        component.unregister(target);
        feature.uninitialize();
    }

    private void rejectIndependentScopeTransfer(ComponentProbe component) {
        TestFeature feature = TestFeature.of("independent_transfer");
        feature.initialize();
        Scope source = new Scope(feature);
        Scope target = feature.getLoadScope();
        component.register(source);
        source.activate();
        ComponentTrace trace = component.trace();
        RecordingBinding load = trace.load;
        RecordingBinding activation = trace.activation;
        trace.registration = () -> component.register(target);
        trace.duringDetach = trace::attemptRegistration;

        component.unregister(source);

        assertInstanceOf(IllegalArgumentException.class, trace.rejection);
        assertReleased(component, load, activation);
        trace.clearCallbacks();
        component.register(target);
        assertSame(feature, component.getFeature());
        assertFalse(component.isEnabled());
        assertEquals(2, trace.initializations);
        component.unregister(target);
        source.cleanup();
        feature.uninitialize();
    }

    private void failedDetachReleasesReservation(ComponentProbe component) {
        TestFeature feature = TestFeature.of("failed_detach");
        Scope owner = feature.getLoadScope();
        component.register(owner);
        feature.enable();
        ComponentTrace trace = component.trace();
        RecordingBinding load = trace.load;
        RecordingBinding activation = trace.activation;
        RuntimeException failure = new IllegalStateException("detach failed");
        trace.registration = () -> component.register(owner);
        trace.duringDetach = () -> {
            trace.attemptRegistration();
            throw failure;
        };

        assertSame(failure, assertThrows(IllegalStateException.class, () -> component.unregister(owner)));

        assertInstanceOf(IllegalArgumentException.class, trace.rejection);
        assertReleased(component, load, activation);
        trace.clearCallbacks();
        component.register(owner);
        assertSame(feature, component.getFeature());
        assertTrue(component.isEnabled());
        assertEquals(2, trace.initializations);
        component.unregister(owner);
        feature.uninitialize();
    }

    private void reuseAfterRemoval(ComponentProbe component) {
        TestFeature feature = TestFeature.of("normal_reuse");
        Scope owner = feature.getLoadScope();
        component.register(owner);
        feature.enable();
        ComponentTrace trace = component.trace();
        Scope previous = trace.attachment;
        RecordingBinding load = trace.load;
        RecordingBinding activation = trace.activation;

        component.unregister(owner);

        assertReleased(component, load, activation);
        component.register(owner);
        assertSame(feature, component.getFeature());
        assertTrue(component.isEnabled());
        assertEquals(2, trace.initializations);
        assertNotSame(previous, trace.attachment);
        component.unregister(owner);
        feature.uninitialize();
    }

    private void rejectModuleTypeReplacement() {
        TestFeature feature = TestFeature.of("reserved_module_type");
        Scope owner = feature.getLoadScope();
        ModuleProbe first = new ModuleProbe();
        ModuleProbe second = new ModuleProbe();
        first.register(owner);
        feature.enable();
        first.trace.registration = () -> second.register(owner);
        first.trace.duringDetach = first.trace::attemptRegistration;

        first.unregister(owner);

        assertInstanceOf(IllegalArgumentException.class, first.trace.rejection);
        assertNull(first.getFeature());
        assertNull(second.getFeature());
        assertNull(feature.getModule(ModuleProbe.class));
        assertEquals(0, second.trace.initializations);
        second.register(owner);
        assertSame(second, feature.getModule(ModuleProbe.class));
        second.unregister(owner);
        feature.uninitialize();
    }

    private void allowDifferentBehaviorDuringDetach() {
        TestFeature feature = TestFeature.of("different_behavior");
        Scope owner = feature.getLoadScope();
        BehaviorProbe first = new BehaviorProbe();
        BehaviorProbe second = new BehaviorProbe();
        first.register(owner);
        feature.enable();
        first.trace.duringDetach = () -> second.register(owner);

        first.unregister(owner);

        assertNull(first.getFeature());
        assertSame(feature, second.getFeature());
        assertTrue(second.isEnabled());
        assertEquals(Collections.singletonList(second), feature.getBehaviors(BehaviorProbe.class));
        second.unregister(owner);
        feature.uninitialize();
    }

    private static void assertReleased(ComponentProbe component, RecordingBinding load, RecordingBinding activation) {
        assertNull(component.getFeature());
        assertFalse(component.isEnabled());
        assertTrue(component.trace().attachment.isClosed());
        assertEquals(1, load.getClosures());
        assertEquals(1, activation.getClosures());
    }

    private interface ComponentProbe {
        void register(Scope owner);
        void unregister(Scope owner);
        Feature getFeature();
        boolean isEnabled();
        ComponentTrace trace();
    }

    private static final class ComponentTrace {
        private int initializations;
        private Scope attachment;
        private RecordingBinding load;
        private RecordingBinding activation;
        private Runnable registration;
        private Runnable duringDisable = NO_ACTION;
        private Runnable duringDetach = NO_ACTION;
        private Runnable duringCleanup = NO_ACTION;
        private RuntimeException rejection;

        private void initialize(Scope scope) {
            initializations++;
            attachment = scope;
            load = new RecordingBinding("load", new ArrayList<>());
            scope.registerBinding(load);
            scope.onCleanup(() -> duringCleanup.run());
        }

        private void enable(Scope scope) {
            activation = new RecordingBinding("activation", new ArrayList<>());
            scope.registerBinding(activation);
        }

        private void attemptRegistration() {
            try {
                registration.run();
            } catch (RuntimeException failure) {
                rejection = failure;
            }
        }

        private void clearCallbacks() {
            duringDisable = NO_ACTION;
            duringDetach = NO_ACTION;
            duringCleanup = NO_ACTION;
        }
    }

    private static final class ModuleProbe extends AbstractFeatureModule implements ComponentProbe {
        private final ComponentTrace trace = new ComponentTrace();

        @Override public void register(Scope owner) { owner.registerModule(this); }
        @Override public void unregister(Scope owner) { owner.unregisterModule(this); }
        @Override public ComponentTrace trace() { return trace; }
        @Override protected void onInitialize(FeatureModuleAttachContext context) { trace.initialize(context.getScope()); }
        @Override protected void onEnable(FeatureModuleEnableContext context) { trace.enable(context.getScope()); }
        @Override protected void onDisable(FeatureModuleDisableContext context) { trace.duringDisable.run(); }
        @Override protected void onUninitialize(FeatureModuleDetachContext context) { trace.duringDetach.run(); }
    }

    private static final class BehaviorProbe extends AbstractFeatureBehavior implements ComponentProbe {
        private final ComponentTrace trace = new ComponentTrace();

        @Override public void register(Scope owner) { owner.registerBehavior(this); }
        @Override public void unregister(Scope owner) { owner.unregisterBehavior(this); }
        @Override public ComponentTrace trace() { return trace; }
        @Override protected void onInitialize(FeatureBehaviorAttachContext context) { trace.initialize(context.getScope()); }
        @Override protected void onEnable(FeatureBehaviorEnableContext context) { trace.enable(context.getScope()); }
        @Override protected void onDisable(FeatureBehaviorDisableContext context) { trace.duringDisable.run(); }
        @Override protected void onUninitialize(FeatureBehaviorDetachContext context) { trace.duringDetach.run(); }
    }
}

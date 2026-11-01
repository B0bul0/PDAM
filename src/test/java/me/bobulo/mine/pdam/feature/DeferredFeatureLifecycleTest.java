package me.bobulo.mine.pdam.feature;

import me.bobulo.mine.pdam.binding.context.BindingContext;
import me.bobulo.mine.pdam.feature.behavior.AbstractFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.context.FeatureBehaviorAttachContext;
import me.bobulo.mine.pdam.feature.behavior.context.FeatureBehaviorEnableContext;
import me.bobulo.mine.pdam.feature.context.FeatureDisableContext;
import me.bobulo.mine.pdam.feature.context.FeatureEnableContext;
import me.bobulo.mine.pdam.feature.context.FeatureInitializeContext;
import me.bobulo.mine.pdam.feature.event.FeatureEnabledEvent;
import me.bobulo.mine.pdam.feature.module.AbstractFeatureModule;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleEnableContext;
import me.bobulo.mine.pdam.scope.Scope;
import me.bobulo.mine.pdam.support.RecordingBinding;
import me.bobulo.mine.pdam.util.EventUtils;
import me.bobulo.mine.pdam.util.ThreadUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DeferredFeatureLifecycleTest {
    private MockedStatic<ThreadUtils> threads;
    private MockedStatic<EventUtils> events;
    private final DeferredFeature feature = new DeferredFeature();
    private final List<String> calls = new ArrayList<>();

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

    @Test
    void ca28LoadResourcesAndAttachedChildrenWaitForTheEntireFeatureHook() {
        RecordingBinding parent = new RecordingBinding("parent", calls);
        RegisteringBehavior child = new RegisteringBehavior(calls);
        feature.initializer = context -> {
            context.getScope().registerBinding(parent);
            context.getScope().registerBehavior(child);
            assertEquals(0, parent.getInitializations());
            assertEquals(0, child.load.getInitializations());
            assertNull(context.getScope().get(String.class));
        };

        feature.initialize();

        assertEquals(Arrays.asList("init:parent", "init:load"), calls);
        assertTrue(feature.getLoadScope().isReady());
        assertTrue(child.loadScope.isReady());
        assertFalse(feature.isEnabled());
        feature.uninitialize();
    }

    @Test
    void ca29AFailedInitializationHookDoesNotStartAnyPendingResource() {
        RecordingBinding parent = new RecordingBinding("parent", calls);
        RegisteringBehavior child = new RegisteringBehavior(calls);
        RuntimeException failure = new IllegalStateException("initialize failed");
        feature.initializer = context -> {
            context.onCleanup(() -> calls.add("state"));
            context.getScope().registerBinding(parent);
            context.getScope().registerBehavior(child);
            throw failure;
        };

        assertSame(failure, assertThrows(IllegalStateException.class, feature::initialize));

        assertEquals(Collections.singletonList("state"), calls);
        assertEquals(0, parent.getClosures());
        assertEquals(0, child.load.getClosures());
        assertNull(child.getFeature());
        assertTrue(feature.getLoadScope().isClosed());
    }

    @Test
    void ca27BindingsStartBeforeConsumersEvenWhenConsumersAreRegisteredFirst() {
        RecordingBinding binding = new RecordingBinding("window", calls);
        SnapshotBehavior temporary = new SnapshotBehavior();
        SnapshotBehavior persistent = new SnapshotBehavior();
        feature.initializer = context -> context.getScope().registerBehavior(persistent);
        feature.enabler = context -> {
            context.getScope().registerBehavior(temporary);
            context.getScope().registerBinding(binding);
            assertFalse(temporary.isEnabled());
            assertEquals(0, binding.getInitializations());
        };
        events.when(() -> EventUtils.callEvent(any(FeatureEnabledEvent.class))).thenAnswer(invocation -> {
            assertEquals(Collections.singletonList("window"), temporary.values);
            assertEquals(Collections.singletonList("window"), persistent.values);
            return null;
        });

        feature.enable();

        assertTrue(feature.isEnabled());
        assertEquals(Collections.singletonList("window"), temporary.values);
        assertEquals(Collections.singletonList("window"), persistent.values);
        feature.uninitialize();
    }

    @Test
    void ca29AFailedEnableHookDiscardsPendingBindingsAndStillCleansState() {
        RecordingBinding binding = new RecordingBinding("pending", calls);
        RuntimeException failure = new IllegalStateException("enable hook failed");
        feature.enabler = context -> {
            context.onCleanup(() -> calls.add("state"));
            context.getScope().registerBinding(binding);
            throw failure;
        };

        assertSame(failure, assertThrows(IllegalStateException.class, feature::enable));

        assertEquals(Collections.singletonList("state"), calls);
        assertEquals(0, binding.getInitializations());
        assertEquals(0, binding.getClosures());
        assertNull(feature.getEnableScope());
        events.verify(() -> EventUtils.callEvent(any(FeatureEnabledEvent.class)), never());
        feature.uninitialize();
    }

    @Test
    void ca29BindingFailureClosesStartedResourcesAndReleasesUnstartedReservations() {
        RuntimeException failure = new IllegalStateException("binding init failed");
        RecordingBinding first = new RecordingBinding("first", calls);
        FailingInitializationBinding failing = new FailingInitializationBinding(calls, failure);
        RecordingBinding pending = new RecordingBinding("pending", calls);
        feature.enabler = context -> {
            context.getScope().registerBindings(first, failing, pending);
            context.onCleanup(() -> calls.add("state"));
        };
        feature.disabler = context -> {
            calls.add("disable");
            assertEquals(0, first.getClosures());
        };

        assertSame(failure, assertThrows(IllegalStateException.class, feature::enable));

        assertEquals(Arrays.asList("init:first", "init:failing", "close:failing", "disable", "close:first", "state"), calls);
        assertEquals(0, pending.getInitializations());
        assertEquals(0, pending.getClosures());
        assertNull(feature.getEnableScope());
        feature.enabler = context -> context.getScope().registerBinding(pending);
        feature.disabler = context -> {};
        feature.enable();
        assertEquals(1, pending.getInitializations());
        feature.uninitialize();
    }

    @Test
    void ca30DynamicallyAddedBehaviorCompletesEachHookBeforeStartingItsBindings() {
        feature.enable();
        RegisteringBehavior behavior = new RegisteringBehavior(calls);

        feature.addBehavior(behavior);

        assertEquals(Arrays.asList("init:load", "init:activation"), calls);
        assertEquals(1, behavior.load.getInitializations());
        assertEquals(1, behavior.activation.getInitializations());
        feature.removeBehavior(behavior);
        assertEquals(1, behavior.load.getClosures());
        assertEquals(1, behavior.activation.getClosures());
        feature.uninitialize();
    }

    @Test
    void ca27ModuleHooksRegisterTheirOwnBindingsAfterParentDependenciesAreReady() {
        DeferredModule module = new DeferredModule(calls);
        feature.addModule(module);
        feature.enabler = context -> context.getScope().registerBinding(new RecordingBinding("parent", calls));

        feature.enable();

        assertEquals(Arrays.asList("init:parent", "init:module"), calls);
        assertEquals(1, module.binding.getInitializations());
        feature.uninitialize();
    }

    @Test
    void ca29FailedBehaviorEnableKeepsLoadAndDoesNotStartActivationBindings() {
        RegisteringBehavior behavior = new RegisteringBehavior(calls);
        RuntimeException failure = new IllegalStateException("behavior enable failed");
        behavior.failure = failure;
        feature.addBehavior(behavior);

        assertSame(failure, assertThrows(IllegalStateException.class, feature::enable));

        assertEquals(Collections.singletonList("init:load"), calls);
        assertEquals(0, behavior.activation.getInitializations());
        assertEquals(0, behavior.activation.getClosures());
        assertEquals(0, behavior.load.getClosures());
        assertSame(feature, behavior.getFeature());
        feature.uninitialize();
        assertEquals(1, behavior.load.getClosures());
    }

    @Test
    void ca27AnActivationRequestedDuringCollectionCanBeRetriedAfterConsumerFailure() {
        Scope owner = Scope.preparing(feature);
        RegisteringBehavior behavior = new RegisteringBehavior(calls);
        RuntimeException failure = new IllegalStateException("consumer failed");
        behavior.failure = failure;
        owner.registerBehavior(behavior);
        owner.activate();

        assertSame(failure, assertThrows(IllegalStateException.class, owner::completeInitialization));

        assertTrue(owner.isReady());
        assertFalse(owner.isActive());
        assertEquals(0, behavior.load.getClosures());
        behavior.failure = null;
        owner.activate();
        assertTrue(behavior.isEnabled());
        owner.cleanup();
    }

    private static final class DeferredFeature extends AbstractFeature {
        private Consumer<FeatureInitializeContext> initializer = context -> {};
        private Consumer<FeatureEnableContext> enabler = context -> {};
        private Consumer<FeatureDisableContext> disabler = context -> {};

        private DeferredFeature() {
            super("deferred_feature");
        }

        @Override protected void onInitialize(FeatureInitializeContext context) { initializer.accept(context); }
        @Override protected void onEnable(FeatureEnableContext context) { enabler.accept(context); }
        @Override protected void onDisable(FeatureDisableContext context) { disabler.accept(context); }
    }

    private static final class SnapshotBehavior extends AbstractFeatureBehavior {
        private List<String> values;

        @Override
        protected void onEnable(FeatureBehaviorEnableContext context) {
            values = context.getFeature().getBoundValues(String.class);
        }
    }

    private static final class RegisteringBehavior extends AbstractFeatureBehavior {
        private final List<String> calls;
        private RecordingBinding load;
        private RecordingBinding activation;
        private Scope loadScope;
        private RuntimeException failure;

        private RegisteringBehavior(List<String> calls) {
            this.calls = calls;
        }

        @Override
        protected void onInitialize(FeatureBehaviorAttachContext context) {
            loadScope = context.getScope();
            load = new RecordingBinding("load", calls);
            context.getScope().registerBinding(load);
            assertEquals(0, load.getInitializations());
        }

        @Override
        protected void onEnable(FeatureBehaviorEnableContext context) {
            activation = new RecordingBinding("activation", calls);
            context.getScope().registerBinding(activation);
            assertEquals(0, activation.getInitializations());
            if (failure != null) {
                throw failure;
            }
        }
    }

    private static final class DeferredModule extends AbstractFeatureModule {
        private final List<String> calls;
        private RecordingBinding binding;

        private DeferredModule(List<String> calls) {
            this.calls = calls;
        }

        @Override
        protected void onEnable(FeatureModuleEnableContext context) {
            assertEquals(Collections.singletonList("parent"), context.getFeature().getBoundValues(String.class));
            binding = new RecordingBinding("module", calls);
            context.getScope().registerBinding(binding);
            assertEquals(0, binding.getInitializations());
        }
    }

    private static final class FailingInitializationBinding extends RecordingBinding {
        private final RuntimeException failure;

        private FailingInitializationBinding(List<String> calls, RuntimeException failure) {
            super("failing", calls);
            this.failure = failure;
        }

        @Override
        public void init(BindingContext context) {
            super.init(context);
            throw failure;
        }
    }
}

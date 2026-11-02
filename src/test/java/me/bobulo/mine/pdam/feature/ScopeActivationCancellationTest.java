package me.bobulo.mine.pdam.feature;

import me.bobulo.mine.pdam.feature.behavior.AbstractFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.CallbackFeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.context.FeatureBehaviorDisableContext;
import me.bobulo.mine.pdam.feature.behavior.context.FeatureBehaviorEnableContext;
import me.bobulo.mine.pdam.feature.event.FeatureModuleEnabledEvent;
import me.bobulo.mine.pdam.feature.module.AbstractFeatureModule;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleDisableContext;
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
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mockStatic;

class ScopeActivationCancellationTest {

    private final TestFeature feature = TestFeature.of("activation_cancellation");
    private final Scope owner = feature.getLoadScope();
    private MockedStatic<ThreadUtils> threads;
    private MockedStatic<EventUtils> events;
    private int cleanups;

    @BeforeEach
    void simulateGame() {
        threads = mockStatic(ThreadUtils.class);
        threads.when(ThreadUtils::isMainThread).thenReturn(true);
        events = mockStatic(EventUtils.class);
    }

    @AfterEach
    void releaseGame() {
        try {
            feature.uninitialize();
        } finally {
            events.close();
            threads.close();
        }
    }

    @Test
    void ca37ModuleCancellationStopsTheNextModuleAndReleasesItsOwnAttempt() {
        CancellingModule first = new CancellingModule(owner);
        RecordingModule second = new RecordingModule();
        owner.registerModule(first).registerModule(second);
        feature.initialize();

        owner.activate();
        owner.deactivate();

        assertFalse(owner.isActive());
        assertFalse(first.isEnabled());
        assertFalse(second.isEnabled());
        assertEquals(1, first.trace.enables);
        assertEquals(1, first.trace.disables);
        assertEquals(1, first.trace.cleanups);
        assertTrue(first.trace.activation.isClosed());
        assertEquals(0, first.trace.binding.getInitializations());
        assertEquals(0, first.trace.binding.getClosures());
        assertEquals(0, second.trace.enables);
    }

    @Test
    void ca37BehaviorCancellationStopsTheNextBehavior() {
        CancellingBehavior first = new CancellingBehavior(owner);
        RecordingBehavior second = new RecordingBehavior();
        owner.registerBehavior(first).registerBehavior(second);
        feature.initialize();

        owner.activate();

        assertFalse(owner.isActive());
        assertFalse(first.isEnabled());
        assertFalse(second.isEnabled());
        assertEquals(1, first.trace.disables);
        assertEquals(1, first.trace.cleanups);
        assertTrue(first.trace.activation.isClosed());
        assertEquals(0, second.trace.enables);
    }

    @Test
    void ca37ModuleCancellationDoesNotStartTheBehaviorRegistry() {
        CancellingModule module = new CancellingModule(owner);
        RecordingBehavior behavior = new RecordingBehavior();
        owner.registerModule(module).registerBehavior(behavior);
        feature.initialize();

        owner.activate();

        assertFalse(owner.isActive());
        assertFalse(module.isEnabled());
        assertFalse(behavior.isEnabled());
        assertEquals(0, behavior.trace.enables);
    }

    @Test
    void ca37CancellationFromTheModuleEnabledEventStopsRemainingConsumers() {
        RecordingModule first = new RecordingModule();
        OtherRecordingModule second = new OtherRecordingModule();
        RecordingBehavior behavior = new RecordingBehavior();
        owner.registerModule(first).registerModule(second).registerBehavior(behavior);
        feature.initialize();
        events.when(() -> EventUtils.callEvent(argThat(event -> event instanceof FeatureModuleEnabledEvent
                && ((FeatureModuleEnabledEvent) event).getModule() == first)))
                .thenAnswer(invocation -> {
                    owner.deactivate();
                    return null;
                });

        owner.activate();

        assertFalse(owner.isActive());
        assertFalse(first.isEnabled());
        assertFalse(second.isEnabled());
        assertFalse(behavior.isEnabled());
        assertEquals(1, first.trace.binding.getInitializations());
        assertEquals(1, first.trace.binding.getClosures());
        assertEquals(1, first.trace.cleanups);
        assertEquals(0, second.trace.enables);
        assertEquals(0, behavior.trace.enables);
    }

    @Test
    void ca37AnExplicitRetryUsesFreshActivationResourcesAndKeepsPreparedBindings() {
        RecordingBinding load = new RecordingBinding("load", new ArrayList<>());
        CancellingModule first = new CancellingModule(owner);
        RecordingModule second = new RecordingModule();
        owner.registerBinding(load).registerModule(first).registerModule(second);
        feature.initialize();
        owner.activate();
        Scope cancelled = first.trace.activation;
        assertFalse(owner.isActive());
        assertEquals(0, second.trace.enables);
        assertEquals(Collections.singletonList("load"), owner.gets(String.class));

        owner.activate();

        assertTrue(owner.isActive());
        assertTrue(first.isEnabled());
        assertTrue(second.isEnabled());
        assertEquals(2, first.trace.enables);
        assertEquals(1, second.trace.enables);
        assertNotSame(cancelled, first.trace.activation);
        assertTrue(cancelled.isClosed());
        assertEquals(1, load.getInitializations());
        assertEquals(0, load.getClosures());
        owner.deactivate();
        assertEquals(2, first.trace.cleanups);
        assertEquals(1, second.trace.cleanups);
    }

    @Test
    void ca37AnActivationRequestedDuringPreparationCanBeCancelledAndRetried() {
        CancellingBehavior first = new CancellingBehavior(owner);
        RecordingBehavior second = new RecordingBehavior();
        owner.registerBehavior(first).registerBehavior(second);
        owner.activate();
        assertEquals(0, first.trace.enables);

        feature.initialize();

        assertTrue(owner.isReady());
        assertFalse(owner.isActive());
        assertFalse(first.isEnabled());
        assertFalse(second.isEnabled());
        assertEquals(0, second.trace.enables);
        owner.activate();
        assertTrue(owner.isActive());
        assertTrue(first.isEnabled());
        assertTrue(second.isEnabled());
        assertEquals(2, first.trace.enables);
        assertEquals(1, second.trace.enables);
    }

    @Test
    void ca37FailureAfterCancellationPreservesTheCauseWithoutRepeatingCleanup() {
        RuntimeException failure = new IllegalStateException("enable failed after cancellation");
        CallbackFeatureBehavior first = CallbackFeatureBehavior.enableOnly(context -> {
            context.onCleanup(() -> cleanups++);
            owner.deactivate();
            throw failure;
        });
        RecordingBehavior second = new RecordingBehavior();
        owner.registerBehavior(first).registerBehavior(second);
        feature.initialize();

        assertSame(failure, assertThrows(IllegalStateException.class, owner::activate));

        assertFalse(owner.isActive());
        assertFalse(first.isEnabled());
        assertFalse(second.isEnabled());
        assertEquals(0, second.trace.enables);
        assertEquals(1, cleanups);
        assertTrue(owner.isReady());
    }

    private static final class ActivationTrace {
        private int enables;
        private int disables;
        private int cleanups;
        private Scope activation;
        private RecordingBinding binding;

        private void enable(Scope scope) {
            enables++;
            activation = scope;
            binding = new RecordingBinding("activation", new ArrayList<>());
            scope.registerBinding(binding);
            scope.onCleanup(() -> cleanups++);
        }

        private void disable() {
            disables++;
        }
    }

    private static class RecordingModule extends AbstractFeatureModule {
        final ActivationTrace trace = new ActivationTrace();

        @Override
        protected void onEnable(FeatureModuleEnableContext context) {
            trace.enable(context.getScope());
        }

        @Override
        protected void onDisable(FeatureModuleDisableContext context) {
            trace.disable();
        }
    }

    private static final class OtherRecordingModule extends RecordingModule {
    }

    private static final class CancellingModule extends RecordingModule {
        private final Scope owner;
        private boolean cancel = true;

        private CancellingModule(Scope owner) {
            this.owner = owner;
        }

        @Override
        protected void onEnable(FeatureModuleEnableContext context) {
            super.onEnable(context);
            if (cancel) {
                cancel = false;
                owner.deactivate();
            }
        }
    }

    private static class RecordingBehavior extends AbstractFeatureBehavior {
        final ActivationTrace trace = new ActivationTrace();

        @Override
        protected void onEnable(FeatureBehaviorEnableContext context) {
            trace.enable(context.getScope());
        }

        @Override
        protected void onDisable(FeatureBehaviorDisableContext context) {
            trace.disable();
        }
    }

    private static final class CancellingBehavior extends RecordingBehavior {
        private final Scope owner;
        private boolean cancel = true;

        private CancellingBehavior(Scope owner) {
            this.owner = owner;
        }

        @Override
        protected void onEnable(FeatureBehaviorEnableContext context) {
            super.onEnable(context);
            if (cancel) {
                cancel = false;
                owner.deactivate();
            }
        }
    }
}

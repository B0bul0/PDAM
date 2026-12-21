package me.bobulo.mine.pdam.scope;

import me.bobulo.mine.pdam.binding.context.BindingContext;
import me.bobulo.mine.pdam.support.RecordingBinding;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DeferredBindingsTest {
    private final List<String> calls = new ArrayList<>();

    @Test
    void ca27CollectingDoesNotInitializeOrResolvePendingValues() {
        Scope scope = Scope.preparing();
        ResolvingBinding binding = new ResolvingBinding(calls);
        scope.registerBinding(binding);

        assertEquals(0, binding.getInitializations());
        assertNull(scope.get(String.class));
        assertTrue(scope.gets(String.class).isEmpty());
        assertEquals(0, binding.resolutions);
        assertFalse(scope.isReady());

        scope.completeInitialization();

        assertTrue(scope.isReady());
        assertEquals("value", scope.get(String.class));
        assertEquals(1, binding.getInitializations());
        assertEquals(1, binding.resolutions);
        scope.cleanup();
    }

    @Test
    void ca28ACompletedChildWaitsForTheParentAndStartsAfterItsBindings() {
        Scope parent = Scope.preparing();
        Scope child = parent.createPreparingChild();
        RecordingBinding childBinding = new RecordingBinding("child", calls);
        child.registerBinding(childBinding);
        child.completeInitialization();
        parent.registerBinding(new RecordingBinding("parent", calls));

        assertEquals(0, childBinding.getInitializations());
        assertFalse(child.isReady());

        parent.completeInitialization();

        assertEquals(Arrays.asList("init:parent", "init:child"), calls);
        assertTrue(parent.isReady());
        assertTrue(child.isReady());
        parent.cleanup();
    }

    @Test
    void ca28TheParentDoesNotCompleteAChildWhoseHookIsStillCollecting() {
        Scope parent = Scope.preparing();
        Scope child = parent.createPreparingChild();
        RecordingBinding binding = new RecordingBinding("child", calls);
        child.registerBinding(binding);

        parent.completeInitialization();

        assertEquals(0, binding.getInitializations());
        assertFalse(child.isReady());
        child.completeInitialization();
        assertEquals(1, binding.getInitializations());
        parent.cleanup();
    }

    @Test
    void ca28OrdinaryChildrenAlsoWaitForACollectingParent() {
        Scope parent = Scope.preparing();
        Scope child = parent.createChild();
        RecordingBinding binding = new RecordingBinding("child", calls);
        child.registerBinding(binding);

        assertEquals(0, binding.getInitializations());
        parent.completeInitialization();

        assertEquals(1, binding.getInitializations());
        parent.cleanup();
    }

    @Test
    void ca29RemovingAPendingBindingOnlyReleasesItsReservation() {
        Scope pending = Scope.preparing();
        Scope ready = new Scope();
        RecordingBinding binding = new RecordingBinding("resource", calls);
        pending.registerBinding(binding);

        pending.unregisterBinding(binding);

        assertEquals(0, binding.getInitializations());
        assertEquals(0, binding.getClosures());
        ready.registerBinding(binding);
        assertEquals(1, binding.getInitializations());
        pending.completeInitialization();
        assertEquals(1, binding.getInitializations());
        ready.cleanup();
        pending.cleanup();
        assertEquals(1, binding.getClosures());
    }

    @Test
    void ca29CleanupDiscardsPendingBindingsAndStillReleasesState() {
        Scope scope = Scope.preparing();
        Scope child = scope.createPreparingChild();
        RecordingBinding first = new RecordingBinding("first", calls);
        RecordingBinding second = new RecordingBinding("second", calls);
        scope.registerBinding(first);
        child.registerBinding(second);
        scope.onCleanup(() -> calls.add("state"));

        scope.cleanup();

        assertEquals(Collections.singletonList("state"), calls);
        assertEquals(0, first.getClosures());
        assertEquals(0, second.getClosures());
        Scope replacement = new Scope();
        replacement.registerBindings(first, second);
        replacement.cleanup();
    }

    @Test
    void ca29PendingBindingsRejectDuplicateOwnershipBeforeAnyInitialization() {
        Scope first = Scope.preparing();
        Scope second = Scope.preparing();
        RecordingBinding binding = new RecordingBinding("pending", calls);
        first.registerBinding(binding);

        assertThrows(IllegalArgumentException.class, () -> second.registerBinding(binding));
        assertEquals(0, binding.getInitializations());
        assertEquals(0, binding.getClosures());
        first.cleanup();
        second.cleanup();
    }

    @Test
    void ca30ReadyScopesStartLaterRegistrationsImmediately() {
        Scope scope = Scope.preparing();
        scope.completeInitialization();
        RecordingBinding binding = new RecordingBinding("late", calls);

        scope.registerBinding(binding);

        assertEquals(1, binding.getInitializations());
        assertEquals("late", scope.get(String.class));
        scope.completeInitialization();
        assertEquals(1, binding.getInitializations());
        scope.cleanup();
    }

    @Test
    void ca30BindingsAddedByInitStartAfterTheCurrentInitializerReturns() {
        Scope scope = Scope.preparing();
        RecordingBinding nested = new RecordingBinding("nested", calls);
        scope.registerBinding(new AddingBinding(calls, nested));

        scope.completeInitialization();

        assertEquals(Arrays.asList("init:outer", "end:outer", "init:nested"), calls);
        scope.cleanup();
    }

    @Test
    void ca30AReadyScopeRollsBackTheNewChainWithoutClosingExistingResources() {
        Scope scope = new Scope();
        RecordingBinding existing = new RecordingBinding("existing", calls);
        RuntimeException failure = new IllegalStateException("nested init failed");
        RecordingBinding nested = new FailingBinding(calls, failure);
        AddingBinding outer = new AddingBinding(calls, nested);
        scope.registerBinding(existing);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> scope.registerBinding(outer)));

        assertEquals(Collections.singletonList("existing"), scope.gets(String.class));
        assertEquals(0, existing.getClosures());
        assertEquals(1, outer.getClosures());
        assertEquals(1, nested.getClosures());
        Scope replacement = Scope.preparing();
        replacement.registerBindings(outer, nested);
        replacement.cleanup();
        scope.cleanup();
    }

    @Test
    void ca30AFailedDynamicInitializerDiscardsItsNestedPendingRegistrations() {
        Scope scope = new Scope();
        RecordingBinding nested = new RecordingBinding("nested", calls);
        RuntimeException failure = new IllegalStateException("outer init failed");
        RecordingBinding outer = new FailingAfterAddingBinding(calls, nested, failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> scope.registerBinding(outer)));

        assertTrue(scope.getBindings().isEmpty());
        assertEquals(0, nested.getInitializations());
        assertEquals(0, nested.getClosures());
        Scope replacement = new Scope();
        replacement.registerBinding(nested);
        replacement.cleanup();
        scope.cleanup();
    }

    @Test
    void ca27AnActivationRequestWaitsForInitialization() {
        Scope scope = Scope.preparing();
        scope.activate();
        assertFalse(scope.isActive());

        scope.completeInitialization();

        assertTrue(scope.isActive());
        scope.cleanup();
    }

    @Test
    void ca27ADeactivationCancelsAnActivationRequestedDuringCollection() {
        Scope scope = Scope.preparing();
        scope.activate();
        scope.deactivate();

        scope.completeInitialization();

        assertTrue(scope.isReady());
        assertFalse(scope.isActive());
        scope.cleanup();
    }

    private static final class ResolvingBinding extends RecordingBinding {
        private int resolutions;

        private ResolvingBinding(List<String> calls) {
            super("value", calls);
        }

        @Override
        public String get() {
            resolutions++;
            return super.get();
        }
    }

    private static final class AddingBinding extends RecordingBinding {
        private final List<String> calls;
        private final RecordingBinding nested;

        private AddingBinding(List<String> calls, RecordingBinding nested) {
            super("outer", calls);
            this.calls = calls;
            this.nested = nested;
        }

        @Override
        public void init(BindingContext context) {
            super.init(context);
            context.getScope().registerBinding(nested);
            calls.add("end:outer");
        }
    }

    private static final class FailingBinding extends RecordingBinding {
        private final RuntimeException failure;

        private FailingBinding(List<String> calls, RuntimeException failure) {
            super("failing", calls);
            this.failure = failure;
        }

        @Override
        public void init(BindingContext context) {
            super.init(context);
            throw failure;
        }
    }

    private static final class FailingAfterAddingBinding extends RecordingBinding {
        private final RecordingBinding nested;
        private final RuntimeException failure;

        private FailingAfterAddingBinding(List<String> calls, RecordingBinding nested, RuntimeException failure) {
            super("outer", calls);
            this.nested = nested;
            this.failure = failure;
        }

        @Override
        public void init(BindingContext context) {
            super.init(context);
            context.getScope().registerBinding(nested);
            throw failure;
        }
    }
}

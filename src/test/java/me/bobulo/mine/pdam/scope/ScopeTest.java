package me.bobulo.mine.pdam.scope;

import me.bobulo.mine.pdam.feature.Feature;
import me.bobulo.mine.pdam.support.RecordingBinding;
import me.bobulo.mine.pdam.util.ThreadUtils;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

public class ScopeTest {

    @Test
    public void ca01RegistersBindingsInItsOwnContext() {
        Scope scope = new Scope();
        RecordingBinding binding = new RecordingBinding("resource", new ArrayList<>());

        assertSame(scope, scope.registerBinding(binding));
        assertSame(scope, binding.getContext().getScope());
        assertEquals(Collections.singletonList(binding), scope.getBindings());
    }

    @Test
    public void ca02UnregistersABindingAndSupportsFluentRegistration() {
        Scope scope = new Scope();
        RecordingBinding binding = new RecordingBinding("resource", new ArrayList<>());
        scope.registerBinding(binding);

        assertSame(scope, scope.unregisterBinding(binding));
        assertEquals(1, binding.getClosures());
        assertTrue(scope.getBindings().isEmpty());
    }

    @Test
    public void ca02CleanupClosesBindingsOnlyOnceAndAllowsAnIndependentScope() {
        Scope first = new Scope();
        Scope second = new Scope();
        RecordingBinding binding = new RecordingBinding("resource", new ArrayList<>());
        RecordingBinding independent = new RecordingBinding("independent", new ArrayList<>());
        first.registerBinding(binding);
        second.registerBinding(independent);

        first.cleanup();
        first.cleanup();

        assertEquals(1, binding.getClosures());
        assertTrue(first.getBindings().isEmpty());
        assertEquals(0, independent.getClosures());
        assertEquals(Collections.singletonList(independent), second.getBindings());
    }

    @Test
    void ca25StateCleanupRunsAfterChildrenAndBindingsOnlyOnce() {
        Scope scope = new Scope();
        List<String> calls = new ArrayList<>();
        Scope child = scope.createChild();
        scope.onCleanup(() -> calls.add("state"));
        child.registerBinding(new RecordingBinding("child", calls));
        scope.registerBinding(new RecordingBinding("parent", calls));
        calls.clear();

        scope.cleanup();
        scope.cleanup();

        assertEquals(Arrays.asList("close:child", "close:parent", "state"), calls);
        assertTrue(scope.isClosed());
        assertTrue(child.isClosed());
    }

    @Test
    void ca25CleanupAttemptsStateActionsAfterBindingAndActionFailures() {
        Scope scope = new Scope();
        List<String> calls = new ArrayList<>();
        RuntimeException closeFailure = new IllegalStateException("close failed");
        RuntimeException stateFailure = new IllegalStateException("state failed");
        scope.registerBinding(new FailingCloseBinding(closeFailure));
        scope.onCleanup(() -> calls.add("remaining state"));
        scope.onCleanup(() -> {throw stateFailure;});

        RuntimeException failure = assertThrows(IllegalStateException.class, scope::cleanup);

        assertSame(closeFailure, failure);
        assertSame(stateFailure, failure.getSuppressed()[0]);
        assertEquals(Collections.singletonList("remaining state"), calls);
        assertTrue(scope.isClosed());
    }

    @Test
    void ca35ChildCleanupCanCloseItsParentAndEverySiblingOnlyOnce() {
        CleanupThreadGuard thread = new CleanupThreadGuard();
        try (MockedStatic<ThreadUtils> threads = mockStatic(ThreadUtils.class)) {
            threads.when(ThreadUtils::isMainThread).thenAnswer(invocation -> thread.isMainThread());
            Scope parent = new Scope(mock(Feature.class));
            Scope first = parent.createChild();
            Scope child = parent.createChild();
            Scope last = parent.createChild();
            List<String> calls = new ArrayList<>();
            parent.registerBinding(new RecordingBinding("parent", calls));
            first.registerBinding(new RecordingBinding("first", calls));
            child.registerBinding(new RecordingBinding("child", calls));
            last.registerBinding(new RecordingBinding("last", calls));
            child.onCleanup(parent::cleanup);
            calls.clear();

            assertDoesNotThrow(child::cleanup);
            parent.cleanup();
            child.cleanup();

            assertEquals(Arrays.asList("close:child", "close:last", "close:first", "close:parent"), calls);
            assertTrue(parent.isClosed());
            assertTrue(first.isClosed());
            assertTrue(child.isClosed());
            assertTrue(last.isClosed());
        }
    }

    @Test
    void ca35ReentrantParentCleanupPreservesFailureAndClosesRemainingResources() {
        CleanupThreadGuard thread = new CleanupThreadGuard();
        try (MockedStatic<ThreadUtils> threads = mockStatic(ThreadUtils.class)) {
            threads.when(ThreadUtils::isMainThread).thenAnswer(invocation -> thread.isMainThread());
            Scope parent = new Scope(mock(Feature.class));
            Scope first = parent.createChild();
            Scope child = parent.createChild();
            Scope last = parent.createChild();
            List<String> calls = new ArrayList<>();
            RuntimeException closeFailure = new IllegalStateException("sibling close failed");
            parent.registerBinding(new RecordingBinding("parent", calls));
            first.registerBinding(new RecordingBinding("first", calls));
            child.registerBinding(new RecordingBinding("child", calls));
            FailingCloseBinding failing = new FailingCloseBinding(closeFailure);
            last.registerBinding(failing);
            child.onCleanup(parent::cleanup);
            calls.clear();

            RuntimeException failure = assertThrows(IllegalStateException.class, child::cleanup);

            assertSame(closeFailure, failure);
            assertEquals(Arrays.asList("close:child", "close:first", "close:parent"), calls);
            assertEquals(1, failing.getClosures());
            assertTrue(parent.isClosed());
            assertTrue(first.isClosed());
            assertTrue(child.isClosed());
            assertTrue(last.isClosed());
        }
    }

    @Test
    void ca35CleanupKeepsRemainingChildrenWhenACallbackClosesAnEarlierSibling() {
        Scope parent = new Scope();
        Scope first = parent.createChild();
        Scope middle = parent.createChild();
        Scope last = parent.createChild();
        List<String> calls = new ArrayList<>();
        parent.registerBinding(new RecordingBinding("parent", calls));
        first.registerBinding(new RecordingBinding("first", calls));
        middle.registerBinding(new RecordingBinding("middle", calls));
        last.registerBinding(new RecordingBinding("last", calls));
        last.onCleanup(first::cleanup);
        calls.clear();

        parent.cleanup();

        assertEquals(Arrays.asList("close:last", "close:first", "close:middle", "close:parent"), calls);
        assertTrue(parent.isClosed());
        assertTrue(first.isClosed());
        assertTrue(middle.isClosed());
        assertTrue(last.isClosed());
    }

    @Test
    void ca24ClosedScopesRejectRegistrationsThroughTheirRegistries() {
        Scope scope = new Scope();
        RecordingBinding binding = new RecordingBinding("late", new ArrayList<>());
        scope.cleanup();

        assertThrows(IllegalStateException.class, () -> scope.getBindingRegistry().registerBinding(binding));
        assertThrows(IllegalStateException.class, () -> scope.onCleanup(() -> {}));
        assertThrows(IllegalStateException.class, scope::createChild);
        assertThrows(IllegalStateException.class, scope::activate);
        assertEquals(0, binding.getInitializations());
    }

    @Test
    void ca23SiblingScopesCannotOwnTheSameBindingAtOnce() {
        Scope scope = new Scope();
        Scope first = scope.createChild();
        Scope second = scope.createChild();
        RecordingBinding binding = new RecordingBinding("shared instance", new ArrayList<>());
        first.registerBinding(binding);

        assertThrows(IllegalArgumentException.class, () -> second.registerBinding(binding));
        assertEquals(1, binding.getInitializations());
        first.cleanup();
        second.registerBinding(binding);
        scope.cleanup();
        assertEquals(2, binding.getClosures());
    }

    /**
     * Bounds a stalled cleanup without sleeps or an abandoned spinning thread.
     */
    private static final class CleanupThreadGuard {
        private static final int MAX_THREAD_CHECKS = 128;
        private int checks;

        private boolean isMainThread() {
            if (++checks > MAX_THREAD_CHECKS) {
                throw new AssertionError("Scope cleanup stopped making progress");
            }
            return true;
        }
    }

    private static final class FailingCloseBinding extends RecordingBinding {
        private final RuntimeException failure;

        private FailingCloseBinding(RuntimeException failure) {
            super("failing", new ArrayList<>());
            this.failure = failure;
        }

        @Override
        public void close() {
            super.close();
            throw failure;
        }
    }
}

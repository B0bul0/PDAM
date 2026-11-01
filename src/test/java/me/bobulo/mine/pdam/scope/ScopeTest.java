package me.bobulo.mine.pdam.scope;

import me.bobulo.mine.pdam.support.RecordingBinding;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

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
        scope.onCleanup(() -> { throw stateFailure; });

        RuntimeException failure = assertThrows(IllegalStateException.class, scope::cleanup);

        assertSame(closeFailure, failure);
        assertSame(stateFailure, failure.getSuppressed()[0]);
        assertEquals(Collections.singletonList("remaining state"), calls);
        assertTrue(scope.isClosed());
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

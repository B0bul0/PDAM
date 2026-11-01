package me.bobulo.mine.pdam.binding.registry;

import me.bobulo.mine.pdam.binding.Binding;
import me.bobulo.mine.pdam.binding.context.BindingContext;
import me.bobulo.mine.pdam.scope.LifecycleCleanup;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reserves bindings during collection, starts them after hooks, and owns their disposal.
 */
public final class BindingRegistry {

    private final BindingContext context;
    private final List<Binding<?>> bindings = new ArrayList<>();
    private final Map<Binding<?>, Registration> registrations = new IdentityHashMap<>();
    private final Deque<Registration> pending = new ArrayDeque<>();
    private List<Registration> attempt;
    private boolean initializing;
    private boolean rollingBack;

    /**
     * Creates a registry, for example {@code new BindingRegistry(new BindingContext(scope))}.
     */
    public BindingRegistry(@NotNull BindingContext context) {
        this.context = Objects.requireNonNull(context, "Binding context");
    }

    /**
     * Reserves a binding; ready scopes also initialize it before this call returns.
     */
    public void registerBinding(@NotNull Binding<?> binding) {
        Objects.requireNonNull(binding, "Binding");
        context.getScope().requireRegistration();
        if (rollingBack) {
            throw new IllegalStateException("Cannot register bindings during initialization rollback");
        }
        BindingOwnership.claim(binding, this);
        bindings.add(binding);
        Registration registration = new Registration(binding);
        registrations.put(binding, registration);
        pending.addLast(registration);
        if (context.getScope().shouldInitializeBindings()) {
            initializePending();
        }
    }

    /**
     * Starts queued bindings in order once their scope permits initialization.
     * Registrations made by init are processed after the current initializer returns.
     */
    public void initializePending() {
        context.getScope().requireRegistration();
        if (initializing || !context.getScope().allowsBindingInitialization()) {
            return;
        }
        initializing = true;
        if (context.getScope().isReady() && attempt == null) {
            attempt = new ArrayList<>();
        }
        try {
            initializeQueued();
        } catch (RuntimeException failure) {
            if (attempt != null) {
                rollbackAttempt(failure);
            }
            throw failure;
        } finally {
            initializing = false;
            if (attempt != null) {
                attempt.clear();
            }
        }
    }

    private void initializeQueued() {
        while (!pending.isEmpty()) {
            Registration registration = pending.removeFirst();
            if (attempt != null) {
                attempt.add(registration);
            }
            initialize(registration);
        }
    }

    private void rollbackAttempt(RuntimeException failure) {
        rollingBack = true;
        try {
            while (!pending.isEmpty()) {
                rollback(pending.removeLast(), failure);
            }
            for (int index = attempt.size() - 1; index >= 0; index--) {
                rollback(attempt.get(index), failure);
            }
        } finally {
            rollingBack = false;
        }
    }

    private void rollback(Registration registration, RuntimeException failure) {
        if (registrations.get(registration.binding) != registration) {
            return;
        }
        remove(registration);
        try {
            dispose(registration);
        } catch (RuntimeException cleanupFailure) {
            LifecycleCleanup.aggregate(failure, cleanupFailure);
        }
    }

    private void initialize(Registration registration) {
        if (registration == null || registration.state != State.PENDING) {
            return;
        }
        registration.state = State.STARTING;
        try {
            registration.binding.init(context);
            if (registration.state == State.STARTING) {
                registration.state = State.STARTED;
            }
        } catch (RuntimeException failure) {
            if (registrations.get(registration.binding) == registration) {
                remove(registration);
                try {
                    dispose(registration);
                } catch (RuntimeException cleanupFailure) {
                     LifecycleCleanup.aggregate(failure, cleanupFailure);
                }
            }
            throw failure;
        }
    }

    /**
     * Registers bindings in order, for example {@code registry.registerBindings(first, second)}.
     */
    public void registerBindings(@NotNull Binding<?>... bindings) {
        for (Binding<?> binding : bindings) {
            registerBinding(binding);
        }
    }

    /**
     * Registers a collection in order, for example {@code registry.registerBindings(bindings)}.
     */
    public void registerBindings(@NotNull Collection<? extends Binding<?>> bindings) {
        for (Binding<?> binding : bindings) {
            registerBinding(binding);
        }
    }

    /**
     * Removes the first exact class match, for example {@code registry.unregisterBinding(type)}.
     */
    public void unregisterBinding(@NotNull Class<? extends Binding<?>> bindingClass) {
        for (Binding<?> binding : bindings) {
            if (binding.getClass().equals(bindingClass)) {
                unregisterBinding(binding);
                return;
            }
        }

        throw new IllegalArgumentException("Binding not registered: " + bindingClass.getName());
    }

    /**
     * Removes a binding, closing started resources or only releasing a pending reservation.
     */
    public void unregisterBinding(@NotNull Binding<?> binding) {
        context.getScope().requireMutation();
        int index = indexOf(binding);
        if (index < 0) {
            throw new IllegalArgumentException("Binding not registered: " + binding);
        }

        Registration registration = registrations.get(binding);
        remove(registration);
        dispose(registration);
    }

    private void remove(Registration registration) {
        registrations.remove(registration.binding);
        int index = indexOf(registration.binding);
        if (index >= 0) {
            bindings.remove(index);
        }
    }

    private void dispose(Registration registration) {
        State previous = registration.state;
        registration.state = State.REMOVED;
        if (previous == State.PENDING) {
            pending.remove(registration);
        }
        try {
            if (previous == State.STARTING || previous == State.STARTED) {
                registration.binding.close();
            }
        } finally {
            BindingOwnership.release(registration.binding, this);
        }
    }

    private int indexOf(Binding<?> binding) {
        for (int i = 0; i < bindings.size(); i++) {
            if (bindings.get(i) == binding) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Removes bindings in order, for example {@code registry.unregisterBindings(first, second)}.
     */
    public void unregisterBindings(@NotNull Binding<?>... bindings) {
        for (Binding<?> binding : bindings) {
            unregisterBinding(binding);
        }
    }

    /**
     * Removes a collection in order, for example {@code registry.unregisterBindings(bindings)}.
     */
    public void unregisterBindings(@NotNull Collection<? extends Binding<?>> bindings) {
        for (Binding<?> binding : bindings) {
            unregisterBinding(binding);
        }
    }

    /**
     * Closes started bindings and releases pending ones, for example during scope.cleanup().
     */
    public void unregisterAll() {
        context.getScope().requireMutation();
        pending.clear();
        RuntimeException failure = null;
        while (!bindings.isEmpty()) {
            Registration registration = registrations.get(bindings.get(0));
            remove(registration);
            try {
                dispose(registration);
            } catch (RuntimeException exception) {
                failure = LifecycleCleanup.aggregate(failure, exception);
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    /**
     * Returns the first initialized bound value, e.g. registry.get(Listener.class), or null.
     */
    public <T> T get(@NotNull Class<T> type) {
        Objects.requireNonNull(type, "Bound value type");
        for (Binding<?> binding : bindings) {
            if (registrations.get(binding).state != State.STARTED) {
                continue;
            }
            Object value = binding.get();
            if (type.isInstance(value)) {
                return type.cast(value);
            }
        }
        return null;
    }

    /**
     * Returns all assignable bound values in registration order, e.g. registry.gets(Listener.class).
     */
    public <T> List<T> gets(@NotNull Class<T> type) {
        Objects.requireNonNull(type, "Bound value type");
        List<T> values = new ArrayList<>();
        collectValues(type, values);
        return values;
    }

    /**
     * Appends bound values without allocating intermediate lists for child scopes.
     */
    public <T> void collectValues(@NotNull Class<T> type, Collection<? super T> values) {
        Objects.requireNonNull(type, "Bound value type");
        for (Binding<?> binding : bindings) {
            if (registrations.get(binding).state != State.STARTED) {
                continue;
            }
            Object value = binding.get();
            if (type.isInstance(value)) {
                values.add(type.cast(value));
            }
        }
    }

    /**
     * Returns pending and started bindings for inspection, e.g. registry.getBindings().size().
     * Do not modify it directly: registration methods own initialization and disposal.
     */
    public @NotNull List<Binding<?>> getBindings() {
        return bindings;
    }

    private enum State { PENDING, STARTING, STARTED, REMOVED }

    private static final class Registration {
        private final Binding<?> binding;
        private State state = State.PENDING;

        private Registration(Binding<?> binding) {
            this.binding = binding;
        }
    }
}

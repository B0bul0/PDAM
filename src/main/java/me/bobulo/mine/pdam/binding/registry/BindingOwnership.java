package me.bobulo.mine.pdam.binding.registry;

import me.bobulo.mine.pdam.binding.Binding;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

/**
 * Reserves binding instances before init, so rollback cannot close another scope's resource.
 * Weak keys and owners keep abandoned registries out of the application's retention graph.
 */
final class BindingOwnership {
    private static final ReferenceQueue<Binding<?>> collected = new ReferenceQueue<>();
    private static final Map<IdentityReference, WeakReference<BindingRegistry>> owners = new HashMap<>();

    private BindingOwnership() {
    }

    static synchronized void claim(Binding<?> binding, BindingRegistry owner) {
        purgeCollected();
        IdentityReference key = new IdentityReference(binding, collected);
        WeakReference<BindingRegistry> reference = owners.get(key);
        if (reference != null && reference.get() != null) {
            throw new IllegalArgumentException("Binding already registered: " + binding);
        }
        owners.put(key, new WeakReference<>(owner));
    }

    static synchronized void release(Binding<?> binding, BindingRegistry owner) {
        purgeCollected();
        IdentityReference key = new IdentityReference(binding, null);
        WeakReference<BindingRegistry> reference = owners.get(key);
        if (reference != null && reference.get() == owner) {
            owners.remove(key);
        }
    }

    private static void purgeCollected() {
        IdentityReference reference;
        while ((reference = (IdentityReference) collected.poll()) != null) {
            owners.remove(reference);
        }
    }

    private static final class IdentityReference extends WeakReference<Binding<?>> {
        private final int hash;

        private IdentityReference(Binding<?> binding, ReferenceQueue<Binding<?>> queue) {
            super(binding, queue);
            hash = System.identityHashCode(binding);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            Binding<?> binding = get();
            return binding != null && other instanceof IdentityReference
                    && binding == ((IdentityReference) other).get();
        }
    }
}

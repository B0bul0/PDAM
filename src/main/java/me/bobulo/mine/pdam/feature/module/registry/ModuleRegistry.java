package me.bobulo.mine.pdam.feature.module.registry;

import me.bobulo.mine.pdam.feature.Feature;
import me.bobulo.mine.pdam.feature.event.FeatureModuleDisabledEvent;
import me.bobulo.mine.pdam.feature.event.FeatureModuleEnabledEvent;
import me.bobulo.mine.pdam.feature.module.FeatureModule;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleAttachContext;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleDetachContext;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleDisableContext;
import me.bobulo.mine.pdam.feature.module.context.FeatureModuleEnableContext;
import me.bobulo.mine.pdam.scope.LifecycleCleanup;
import me.bobulo.mine.pdam.scope.ComponentScopes;
import me.bobulo.mine.pdam.scope.Scope;
import me.bobulo.mine.pdam.util.EventUtils;

import java.util.*;

/**
 * Owns unique modules indexed by concrete type for one scope.
 */
public final class ModuleRegistry {

    private final Scope scope;
    private final List<FeatureModule> modules = new ArrayList<>();
    private final Map<FeatureModule, ComponentScopes> resources = new IdentityHashMap<>();
    private final Map<Class<? extends FeatureModule>, FeatureModule> byType = new HashMap<>();

    /**
     * Creates a scope registry, e.g. new ModuleRegistry(scope).
     */
    public ModuleRegistry(Scope scope) {
        this.scope = Objects.requireNonNull(scope, "Scope");
    }

    /**
     * Attaches and, when active, enables an instance, e.g. registerModule(module).
     */
    public void registerModule(FeatureModule module) {
        scope.requireRegistration();
        Feature feature = scope.requireFeature();
        Objects.requireNonNull(module, "Module");
        if (byType.containsKey(module.getClass()) || feature.getModule(module.getClass()) != null) {
            throw new IllegalArgumentException("Module already registered: " + module);
        }
        scope.indexModule(module);
        byType.put(module.getClass(), module);
        ComponentScopes owned = new ComponentScopes(scope);
        resources.put(module, owned);
        boolean initialized = false;
        try {
            module.onAttach(new FeatureModuleAttachContext(owned.getAttachment()));
            initialized = true;
            modules.add(module);
            owned.getAttachment().completeInitialization();
            if (scope.isActive()) {
                enable(module);
            }
        } catch (RuntimeException failure) {
            try {
                if (initialized && byType.get(module.getClass()) == module) {
                    LifecycleCleanup.run(() -> disable(module),
                      () -> module.onDetach(new FeatureModuleDetachContext(owned.getAttachment())),
                      owned.getAttachment()::cleanup);
                } else {
                    owned.getAttachment().cleanup();
                }
            } catch (RuntimeException cleanupFailure) {
                LifecycleCleanup.aggregate(failure, cleanupFailure);
            }
            removeIdentity(module);
            resources.remove(module);
            if (byType.get(module.getClass()) == module) {
                byType.remove(module.getClass());
            }
            scope.unindexModule(module);
            throw failure;
        }
    }

    /**
     * Removes one exact instance, e.g. unregisterModule(module).
     * Keeps its type reserved until all teardown callbacks and resources finish.
     */
    public void unregisterModule(FeatureModule module) {
        scope.requireFeature();
        if (module == null || byType.get(module.getClass()) != module || !removeIdentity(module)) {
            throw new IllegalArgumentException("Module not registered: " + module);
        }
        ComponentScopes owned = resources.get(module);
        try {
            LifecycleCleanup.run(() -> disable(module, owned),
              () -> module.onDetach(new FeatureModuleDetachContext(owned.getAttachment())),
              owned.getAttachment()::cleanup);
        } finally {
            resources.remove(module);
            byType.remove(module.getClass());
            scope.unindexModule(module);
        }
    }

    /**
     * Tests ownership by exact instance, e.g. before routing an individual removal.
     */
    public boolean owns(FeatureModule module) {
        return module != null && byType.get(module.getClass()) == module;
    }

    private boolean removeIdentity(FeatureModule module) {
        for (int i = 0; i < modules.size(); i++) {
            if (modules.get(i) == module) {
                modules.remove(i);
                return true;
            }
        }
        return false;
    }

    /**
     * Looks up an exact registered type in constant time, e.g. getModule(MyModule.class).
     */
    public <T extends FeatureModule> T getModule(Class<T> type) {
        return scope.getModule(type);
    }

    /**
     * Returns the live registration list for inspection; mutate through the registry only.
     */
    public List<FeatureModule> getModules() {
        return modules;
    }

    /**
     * Activates attached instances once, e.g. when the owning scope activates.
     * Stops when a lifecycle callback deactivates the owning scope.
     */
    public void enableAll() {
        if (!modules.isEmpty()) {
            scope.requireFeature();
        }
        int index = 0;
        while (scope.isActive() && index < modules.size()) {
            FeatureModule module = modules.get(index);
            enable(module);
            if (index < modules.size() && modules.get(index) == module) {
                index++;
            }
        }
    }

    private void enable(FeatureModule module) {
        ComponentScopes owned = resources.get(module);
        if (owned != null && !owned.isActive()) {
            owned.enable(getActivationScope(), activation -> module.enable(new FeatureModuleEnableContext(activation)));
            if (resources.get(module) == owned && owned.isActive()) {
                EventUtils.callEvent(new FeatureModuleEnabledEvent(scope.requireFeature(), module));
            }
        }
    }

    private void disable(FeatureModule module) {
        ComponentScopes owned = resources.get(module);
        if (owned != null) {
            disable(module, owned);
        }
    }

    private void disable(FeatureModule module, ComponentScopes owned) {
        owned.disable(activation -> {
            module.disable(new FeatureModuleDisableContext(activation));
            EventUtils.callEvent(new FeatureModuleDisabledEvent(scope.requireFeature(), module));
        });
    }

    private Scope getActivationScope() {
        Scope activation = scope.requireFeature().getEnableScope();
        // Explicit Scope.activate() can also run without enabling the feature itself.
        return activation != null ? activation : scope;
    }

    /**
     * Deactivates every enabled instance, propagating failures after all callbacks run.
     */
    public void disableAll() {
        if (!modules.isEmpty()) {
            scope.requireFeature();
        }
        RuntimeException failure = null;
        int index = 0;
        while (index < modules.size()) {
            FeatureModule module = modules.get(index);
            try {
                disable(module);
            } catch (RuntimeException exception) {
                if (failure == null) {
                    failure = exception;
                } else if (failure != exception) {
                    failure.addSuppressed(exception);
                }
            }
            if (index < modules.size() && modules.get(index) == module) {
                index++;
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    /**
     * Detaches all registered instances before the owning scope releases bindings.
     */
    public void unregisterAll() {
        if (!modules.isEmpty()) {
            scope.requireFeature();
        }
        RuntimeException failure = null;
        while (!modules.isEmpty()) {
            try {
                unregisterModule(modules.get(0));
            } catch (RuntimeException exception) {
                if (failure == null) {
                    failure = exception;
                } else if (failure != exception) {
                    failure.addSuppressed(exception);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}

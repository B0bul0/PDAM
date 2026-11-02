package me.bobulo.mine.pdam.scope;

import me.bobulo.mine.pdam.binding.Binding;
import me.bobulo.mine.pdam.binding.context.BindingContext;
import me.bobulo.mine.pdam.binding.registry.BindingRegistry;
import me.bobulo.mine.pdam.feature.Feature;
import me.bobulo.mine.pdam.feature.FeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.registry.BehaviorRegistry;
import me.bobulo.mine.pdam.feature.module.FeatureModule;
import me.bobulo.mine.pdam.feature.module.registry.ModuleRegistry;
import me.bobulo.mine.pdam.util.ThreadUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Owns module, behavior and binding registrations for one lifecycle.
 */
public final class Scope {

    private final Feature feature;
    private final Scope parent;
    private final ScopeStartup startup;
    private ModuleRegistry moduleRegistry;
    private BehaviorRegistry behaviorRegistry;
    private BindingRegistry bindingRegistry;
    private List<Scope> children;
    private List<Runnable> cleanupActions;
    private Map<Class<? extends FeatureModule>, FeatureModule> moduleIndex;
    private boolean active;
    private boolean cleaning;
    private boolean closed;

    /**
     * Creates an independent resource scope, e.g. new Scope().
     */
    public Scope() {
        this(null);
    }

    /**
     * Creates a feature scope, e.g. new Scope(feature).
     */
    public Scope(Feature feature) {
        this(feature, null, ScopeStartup.Phase.READY);
    }

    private Scope(Feature feature, Scope parent, ScopeStartup.Phase phase) {
        this.feature = feature;
        this.parent = parent;
        startup = new ScopeStartup(this, phase);
    }

    /** Creates a scope that collects bindings until completeInitialization(). */
    public static Scope preparing() {
        return preparing(null);
    }

    /** Creates a collecting feature scope, e.g. Scope.preparing(feature). */
    public static Scope preparing(Feature feature) {
        return new Scope(feature, null, ScopeStartup.Phase.COLLECTING);
    }

    /**
     * Creates an owned lifecycle, e.g. a module's initialization scope.
     */
    public Scope createChild() {
        return createChild(allowsChildInitialization() ? ScopeStartup.Phase.READY : ScopeStartup.Phase.WAITING);
    }

    /** Creates a child whose hook must complete before its bindings can start. */
    public Scope createPreparingChild() {
        return createChild(ScopeStartup.Phase.COLLECTING);
    }

    private Scope createChild(ScopeStartup.Phase phase) {
        requireRegistration();
        Scope child = new Scope(feature, this, phase);
        if (children == null) {
            children = new ArrayList<>();
        }
        children.add(child);
        return child;
    }

    /** Returns the owning scope, e.g. context.getScope().getParent(). */
    public Scope getParent() {
        return parent;
    }

    /** Whether cleanup has ended this lifecycle; closed scopes cannot be reused. */
    public boolean isClosed() {
        return closed;
    }

    /**
     * Rejects late registration and off-thread mutations before external effects.
     */
    public void requireRegistration() {
        requireMutation();
        if (closed || cleaning || startup.hasFailed()) {
            throw new IllegalStateException("Cannot register resources in an ending or closed scope");
        }
    }

    /**
     * Validates the lifecycle thread, including removals during cleanup.
     */
    public void requireMutation() {
        if (feature != null) {
            requireFeature();
        }
    }

    /**
     * Lifecycle owner boundary: starts collected resources once the parent permits startup.
     * Feature/component callbacks leave this call to the framework after returning.
     * On failure, the owner must clean up the scope, preserving its own teardown callbacks.
     */
    public void completeInitialization() {
        requireRegistration();
        startup.complete();
    }

    /** Whether this scope has completed its bindings and waiting child scopes. */
    public boolean isReady() {
        return !closed && !cleaning && startup.isReady();
    }

    /** Internal registration gate; bindings registered by an initializer remain queued. */
    public boolean shouldInitializeBindings() {
        return !closed && !cleaning && startup.permitsChildren();
    }

    /** Internal startup gate, also preventing registry callers from bypassing a parent hook. */
    public boolean allowsBindingInitialization() {
        return !closed && !cleaning && startup.permitsBindings();
    }

    boolean allowsChildInitialization() {
        return !closed && !cleaning && startup.permitsChildren();
    }

    void initializeBindings() {
        if (bindingRegistry != null) {
            bindingRegistry.initializePending();
        }
    }

    void initializeChildren() {
        ScopeHierarchy.initializeChildren(children);
    }

    void initializeWhenReady() {
        startup.initializeWhenReady();
    }

    /**
     * Records state cleanup after components and bindings, e.g. scope.onCleanup(history::clear).
     */
    public void onCleanup(Runnable action) {
        requireRegistration();
        Objects.requireNonNull(action, "Cleanup action");
        if (cleanupActions == null) {
            cleanupActions = new ArrayList<>();
        }
        cleanupActions.add(action);
    }

    /**
     * Returns the module registry, e.g. scope.getModuleRegistry().getModule(MyModule.class).
     */
    public ModuleRegistry getModuleRegistry() {
        if (moduleRegistry == null) {
            moduleRegistry = new ModuleRegistry(this);
        }
        return moduleRegistry;
    }

    /**
     * Returns the behavior registry, e.g. scope.getBehaviorRegistry().getBehaviors(MyBehavior.class).
     */
    public BehaviorRegistry getBehaviorRegistry() {
        if (behaviorRegistry == null) {
            behaviorRegistry = new BehaviorRegistry(this);
        }
        return behaviorRegistry;
    }

    /**
     * Returns the binding registry, e.g. scope.getBindingRegistry().gets(Listener.class).
     */
    public BindingRegistry getBindingRegistry() {
        if (bindingRegistry == null) {
            bindingRegistry = new BindingRegistry(new BindingContext(this));
        }
        return bindingRegistry;
    }

    /**
     * Registers a unique module, e.g. scope.registerModule(module).
     */
    public Scope registerModule(FeatureModule module) {
        getModuleRegistry().registerModule(module);
        return this;
    }

    /**
     * Removes a module and releases its callbacks.
     */
    public Scope unregisterModule(FeatureModule module) {
        if (moduleRegistry != null && moduleRegistry.owns(module)) {
            moduleRegistry.unregisterModule(module);
        } else if (children != null) {
            for (Scope child : children) {
                if (child.getModule(module.getClass()) == module) {
                    child.unregisterModule(module);
                    return this;
                }
            }
            throw new IllegalArgumentException("Module not registered: " + module);
        } else {
            throw new IllegalArgumentException("Module not registered: " + module);
        }
        return this;
    }

    /**
     * Registers a repeatable behavior, e.g. scope.registerBehavior(behavior).
     */
    public Scope registerBehavior(FeatureBehavior behavior) {
        getBehaviorRegistry().registerBehavior(behavior);
        return this;
    }

    /**
     * Removes a behavior and releases its callbacks.
     */
    public Scope unregisterBehavior(FeatureBehavior behavior) {
        if (behaviorRegistry != null && behaviorRegistry.contains(behavior)) {
            behaviorRegistry.unregisterBehavior(behavior);
        } else if (children != null) {
            for (Scope child : children) {
                if (child.containsBehavior(behavior)) {
                    child.unregisterBehavior(behavior);
                    return this;
                }
            }
            throw new IllegalArgumentException("Behavior not registered: " + behavior);
        } else {
            throw new IllegalArgumentException("Behavior not registered: " + behavior);
        }
        return this;
    }

    /**
     * Registers a binding; collecting scopes defer init until their hook completes.
     */
    public Scope registerBinding(Binding<?> binding) {
        getBindingRegistry().registerBinding(binding);
        return this;
    }

    /**
     * Registers several bindings, e.g. scope.registerBindings(first, second).
     */
    public Scope registerBindings(Binding<?>... bindings) {
        getBindingRegistry().registerBindings(bindings);
        return this;
    }

    /**
     * Removes a binding, closing it only if init started, e.g. scope.unregisterBinding(binding).
     */
    public Scope unregisterBinding(Binding<?> binding) {
        getBindingRegistry().unregisterBinding(binding);
        return this;
    }

    /**
     * Returns bindings for inspection; registration methods own mutation.
     */
    public List<Binding<?>> getBindings() {
        return getBindingRegistry().getBindings();
    }

    /**
     * Looks up a unique module, e.g. scope.getModule(MyModule.class).
     */
    public <T extends FeatureModule> T getModule(Class<T> type) {
        Objects.requireNonNull(type, "Module type");
        return moduleIndex == null ? null : type.cast(moduleIndex.get(type));
    }

    /**
     * Internal index update, preserving constant-time lookup throughout the owning tree.
     */
    public void indexModule(FeatureModule module) {
        requireRegistration();
        for (Scope owner = this; owner != null; owner = owner.parent) {
            if (owner.getModule(module.getClass()) != null) {
                throw new IllegalArgumentException("Module already registered: " + module);
            }
        }
        for (Scope owner = this; owner != null; owner = owner.parent) {
            if (owner.moduleIndex == null) {
                owner.moduleIndex = new HashMap<>();
            }
            owner.moduleIndex.put(module.getClass(), module);
        }
    }

    /**
     * Internal index removal; exact identity protects a replacement registration.
     */
    public void unindexModule(FeatureModule module) {
        requireMutation();
        for (Scope owner = this; owner != null; owner = owner.parent) {
            if (owner.moduleIndex != null && owner.moduleIndex.get(module.getClass()) == module) {
                owner.moduleIndex.remove(module.getClass());
            }
        }
    }

    /**
     * Appends modules owned by this scope and its children without intermediate lists.
     */
    public void collectModules(Collection<FeatureModule> result) {
        ScopeHierarchy.collectModules(moduleRegistry, children, result);
    }

    /**
     * Looks up every behavior of a type, e.g. scope.getBehaviors(MyBehavior.class).
     */
    public <T extends FeatureBehavior> List<T> getBehaviors(Class<T> type) {
        List<T> result = new ArrayList<>();
        collectBehaviors(type, result);
        return result;
    }

    /**
     * Appends matching behaviors, including registrations made by child components.
     */
    public <T extends FeatureBehavior> void collectBehaviors(Class<T> type, Collection<? super T> result) {
        ScopeHierarchy.collectBehaviors(behaviorRegistry, children, type, result);
    }

    /**
     * Finds an exact behavior instance in the owning subtree, including pending attach.
     */
    public boolean containsBehavior(FeatureBehavior behavior) {
        return ScopeHierarchy.containsBehavior(behaviorRegistry, children, behavior);
    }

    /**
     * Checks assignable behavior types without allocating a query result.
     */
    public boolean hasBehavior(Class<? extends FeatureBehavior> type) {
        return ScopeHierarchy.hasBehavior(behaviorRegistry, children, type);
    }

    /**
     * Looks up a bound value, searching ancestors when this subtree has none.
     */
    public <T> T get(Class<T> type) {
        T value = findBoundValue(type);
        return value != null || parent == null ? value : parent.get(type);
    }

    <T> T findBoundValue(Class<T> type) {
        return ScopeHierarchy.findBoundValue(bindingRegistry, children, type);
    }

    /**
     * Looks up all assignable bound values, e.g. scope.gets(Listener.class).
     */
    public <T> List<T> gets(Class<T> type) {
        Objects.requireNonNull(type, "Bound value type");
        List<T> result = new ArrayList<>();
        collectBoundValues(type, result);
        return result;
    }

    <T> void collectBoundValues(Class<T> type, List<T> result) {
        ScopeHierarchy.collectBoundValues(bindingRegistry, children, type, result);
    }

    /**
     * Internal feature lifecycle context; also enforces game-thread mutations.
     */
    public Feature requireFeature() {
        if (feature == null) {
            throw new IllegalStateException("Module and behavior callbacks require a feature scope");
        }
        if (!ThreadUtils.isMainThread()) {
            throw new IllegalArgumentException("Feature scopes require the main thread");
        }
        return feature;
    }

    /**
     * Whether this scope currently activates its registered components.
     */
    public boolean isActive() {
        return active;
    }

    /**
     * Activates consumers after binding initialization; requests during collection wait.
     * Deactivation from a callback stops the remaining consumers.
     */
    public void activate() {
        requireRegistration();
        if (!startup.isReady()) {
            startup.requestActivation();
            return;
        }
        if (active) {
            return;
        }
        active = true;
        try {
            if (moduleRegistry != null) {
                moduleRegistry.enableAll();
            }
            if (active && behaviorRegistry != null) {
                behaviorRegistry.enableAll();
            }
        } catch (RuntimeException failure) {
            try {
                deactivate();
            } catch (RuntimeException cleanupFailure) {
                LifecycleCleanup.aggregate(failure, cleanupFailure);
            }
            throw failure;
        }
    }

    /**
     * Deactivates components while keeping their registrations and bindings.
     */
    public void deactivate() {
        if (feature != null) {
            requireFeature();
        }
        startup.cancelActivation();
        if (!active) {
            return;
        }
        active = false;
        LifecycleCleanup.run(() -> {
            if (moduleRegistry != null) {
                moduleRegistry.disableAll();
            }
        }, () -> {
            if (behaviorRegistry != null) {
                behaviorRegistry.disableAll();
            }
        });
    }

    /**
     * Releases components before bindings, attempting every cleanup even after a failure.
     */
    public void cleanup() {
        if (feature != null) {
            requireFeature();
        }
        if (closed || cleaning) {
            return;
        }
        cleaning = true;
        try {
            LifecycleCleanup.run(this::deactivate, () -> {
                if (moduleRegistry != null) {
                    moduleRegistry.unregisterAll();
                }
            }, () -> {
                if (behaviorRegistry != null) {
                    behaviorRegistry.unregisterAll();
                }
            }, this::cleanupChildren, () -> {
                if (bindingRegistry != null) {
                    bindingRegistry.unregisterAll();
                }
            }, () -> LifecycleCleanup.drain(cleanupActions));
        } finally {
            closed = true;
            cleaning = false;
            if (parent != null && parent.children != null) {
                parent.children.remove(this);
            }
        }
    }

    private void cleanupChildren() {
        ScopeHierarchy.cleanupChildren(children);
    }
}

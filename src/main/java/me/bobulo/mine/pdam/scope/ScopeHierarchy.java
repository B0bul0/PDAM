package me.bobulo.mine.pdam.scope;

import me.bobulo.mine.pdam.binding.registry.BindingRegistry;
import me.bobulo.mine.pdam.feature.FeatureBehavior;
import me.bobulo.mine.pdam.feature.behavior.registry.BehaviorRegistry;
import me.bobulo.mine.pdam.feature.module.FeatureModule;
import me.bobulo.mine.pdam.feature.module.registry.ModuleRegistry;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Traverses owned scopes without allocating intermediate collections.
 */
final class ScopeHierarchy {

    private ScopeHierarchy() {
    }

    static void initializeChildren(List<Scope> children) {
        int index = 0;
        while (children != null && index < children.size()) {
            Scope child = children.get(index);
            child.initializeWhenReady();
            if (index < children.size() && children.get(index) == child) {
                index++;
            }
        }
    }

    static void cleanupChildren(List<Scope> children) {
        RuntimeException failure = null;
        // A reentrant child can remain registered until its outer cleanup finishes.
        int index = children == null ? -1 : children.size() - 1;
        while (index >= 0) {
            try {
                children.get(index).cleanup();
            } catch (RuntimeException exception) {
                failure = LifecycleCleanup.aggregate(failure, exception);
            }
            index = Math.min(index - 1, children.size() - 1);
        }
        if (failure != null) {
            throw failure;
        }
    }

    static void collectModules(ModuleRegistry registry, List<Scope> children, Collection<FeatureModule> result) {
        if (registry != null) {
            result.addAll(registry.getModules());
        }
        if (children != null) {
            for (Scope child : children) {
                child.collectModules(result);
            }
        }
    }

    static <T extends FeatureBehavior> void collectBehaviors(BehaviorRegistry registry, List<Scope> children,
                                                             Class<T> type, Collection<? super T> result) {
        Objects.requireNonNull(type, "Behavior type");
        if (registry != null) {
            registry.collectBehaviors(type, result);
        }
        if (children != null) {
            for (Scope child : children) {
                child.collectBehaviors(type, result);
            }
        }
    }

    static boolean containsBehavior(BehaviorRegistry registry, List<Scope> children, FeatureBehavior behavior) {
        if (registry != null && registry.contains(behavior)) {
            return true;
        }
        if (children != null) {
            for (Scope child : children) {
                if (child.containsBehavior(behavior)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean hasBehavior(BehaviorRegistry registry, List<Scope> children, Class<? extends FeatureBehavior> type) {
        if (registry != null) {
            for (FeatureBehavior behavior : registry.getBehaviors()) {
                if (type.isInstance(behavior)) {
                    return true;
                }
            }
        }
        if (children != null) {
            for (Scope child : children) {
                if (child.hasBehavior(type)) {
                    return true;
                }
            }
        }
        return false;
    }

    static <T> T findBoundValue(BindingRegistry registry, List<Scope> children, Class<T> type) {
        T value = registry == null ? null : registry.get(type);
        if (value != null) {
            return value;
        }
        if (children != null) {
            for (Scope child : children) {
                value = child.findBoundValue(type);
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }

    static <T> void collectBoundValues(BindingRegistry registry, List<Scope> children, Class<T> type, List<T> result) {
        if (registry != null) {
            registry.collectValues(type, result);
        }
        if (children != null) {
            for (Scope child : children) {
                child.collectBoundValues(type, result);
            }
        }
    }
}

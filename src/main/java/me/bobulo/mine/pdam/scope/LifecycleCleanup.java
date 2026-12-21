package me.bobulo.mine.pdam.scope;

import java.util.List;

/**
 * Completes every cleanup action and propagates failures with their suppressed causes.
 */
public final class LifecycleCleanup {
    private LifecycleCleanup() {
    }

    /**
     * Runs all actions, for example run(first::close, second::close).
     */
    public static void run(Runnable... actions) {
        RuntimeException failure = null;
        for (Runnable action : actions) {
            try {
                action.run();
            } catch (RuntimeException exception) {
                failure = aggregate(failure, exception);
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    /**
     * Preserves the first failure while retaining subsequent cleanup failures.
     */
    public static RuntimeException aggregate(RuntimeException first, RuntimeException next) {
        if (first == null) {
            return next;
        }
        if (first != next) {
            first.addSuppressed(next);
        }
        return first;
    }

    /**
     * Runs and removes state cleanup actions in reverse registration order.
     */
    public static void drain(List<Runnable> actions) {
        RuntimeException failure = null;
        while (actions != null && !actions.isEmpty()) {
            Runnable action = actions.remove(actions.size() - 1);
            try {
                action.run();
            } catch (RuntimeException exception) {
                failure = aggregate(failure, exception);
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}

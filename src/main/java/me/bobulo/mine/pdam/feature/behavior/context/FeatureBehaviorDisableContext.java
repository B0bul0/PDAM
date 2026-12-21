package me.bobulo.mine.pdam.feature.behavior.context;

import me.bobulo.mine.pdam.scope.Scope;
import org.jetbrains.annotations.NotNull;

/**
 * Disables a behavior before its own activation resources are released.
 */
public final class FeatureBehaviorDisableContext extends FeatureBehaviorContext {

    /**
     * Creates a deactivation context, e.g. {@code new FeatureBehaviorDisableContext(enableScope)}.
     */
    public FeatureBehaviorDisableContext(@NotNull Scope scope) {
        super(scope);
    }
}

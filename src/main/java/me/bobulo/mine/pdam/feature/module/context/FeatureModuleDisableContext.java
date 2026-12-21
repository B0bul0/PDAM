package me.bobulo.mine.pdam.feature.module.context;

import me.bobulo.mine.pdam.scope.Scope;
import org.jetbrains.annotations.NotNull;

/**
 * Disables a module before its own activation resources are released.
 */
public final class FeatureModuleDisableContext extends FeatureModuleContext {

    /**
     * Creates a deactivation context, e.g. {@code new FeatureModuleDisableContext(enableScope)}.
     */
    public FeatureModuleDisableContext(@NotNull Scope scope) {
        super(scope);
    }
}

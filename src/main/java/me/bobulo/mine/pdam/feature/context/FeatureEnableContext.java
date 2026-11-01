package me.bobulo.mine.pdam.feature.context;

import me.bobulo.mine.pdam.scope.Scope;
import org.jetbrains.annotations.NotNull;

/**
 * Collects resources in a fresh scope; bindings start after the enable hook returns.
 */
public final class FeatureEnableContext extends FeatureLifecycleContext {

    /**
     * Creates the phase context, e.g. {@code new FeatureEnableContext(scope)}.
     */
    public FeatureEnableContext(@NotNull Scope scope) {
        super(scope);
    }
}

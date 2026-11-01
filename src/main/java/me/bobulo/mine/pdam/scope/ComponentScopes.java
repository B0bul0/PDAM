package me.bobulo.mine.pdam.scope;

import java.util.function.Consumer;

/**
 * Owns a component's persistent resources and the resources of its current activation.
 * Registries retain their separate module and behavior contracts.
 */
public final class ComponentScopes {
    private final Scope attachment;
    private Scope activation;

    public ComponentScopes(Scope owner) {
        attachment = owner.createPreparingChild();
    }

    public Scope getAttachment() {
        return attachment;
    }

    public boolean isActive() {
        return activation != null;
    }

    /**
     * Starts an activation, e.g. scopes.enable(owner, scope -> behavior.enable(context)).
     */
    public void enable(Scope owner, Consumer<Scope> callback) {
        if (activation != null) {
            return;
        }
        Scope current = owner.createPreparingChild();
        activation = current;
        callback.accept(current);
        // A component may remove itself from inside its enable callback.
        if (activation == current) {
            current.completeInitialization();
        }
        if (activation == current) {
            current.activate();
        }
        if (activation == current) {
            attachment.activate();
        }
    }

    /**
     * Runs disable before releasing activation resources, retaining initialization.
     */
    public void disable(Consumer<Scope> callback) {
        Scope current = activation;
        if (current == null) {
            return;
        }
        activation = null;
        LifecycleCleanup.run(() -> callback.accept(current), attachment::deactivate, current::cleanup);
    }
}

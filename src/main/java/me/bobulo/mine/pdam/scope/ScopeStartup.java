package me.bobulo.mine.pdam.scope;

/**
 * Separates hook collection, binding initialization and preparation of child scopes.
 */
final class ScopeStartup {
    enum Phase { COLLECTING, WAITING, BINDINGS, CHILDREN, READY, FAILED }

    private final Scope scope;
    private Phase phase;
    private boolean activationRequested;

    ScopeStartup(Scope scope, Phase phase) {
        this.scope = scope;
        this.phase = phase;
    }

    boolean isReady() {
        return phase == Phase.READY;
    }

    boolean hasFailed() {
        return phase == Phase.FAILED;
    }

    boolean permitsChildren() {
        return phase == Phase.CHILDREN || phase == Phase.READY;
    }

    boolean permitsBindings() {
        return phase == Phase.BINDINGS || permitsChildren();
    }

    void requestActivation() {
        activationRequested = true;
    }

    void cancelActivation() {
        activationRequested = false;
    }

    void complete() {
        if (phase == Phase.COLLECTING) {
            phase = Phase.WAITING;
        }
        initializeWhenReady();
    }

    void initializeWhenReady() {
        Scope parent = scope.getParent();
        if (phase != Phase.WAITING || (parent != null && !parent.allowsChildInitialization())) {
            return;
        }
        try {
            phase = Phase.BINDINGS;
            scope.initializeBindings();
            if (scope.isClosed()) {
                return;
            }
            phase = Phase.CHILDREN;
            scope.initializeChildren();
            if (scope.isClosed()) {
                return;
            }
            phase = Phase.READY;
        } catch (RuntimeException failure) {
            phase = Phase.FAILED;
            throw failure;
        }
        // Consumer failure rolls back activation without invalidating prepared load resources.
        if (activationRequested) {
            scope.activate();
        }
    }
}

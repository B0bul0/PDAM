package me.bobulo.mine.pdam.binding;

import me.bobulo.mine.pdam.binding.context.BindingContext;
import me.bobulo.mine.pdam.imgui.ImGuiRenderer;
import me.bobulo.mine.pdam.scope.Scope;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class ListenerBindingsTest {
    @Test
    void ca12ForgeBindingRegistersAndUnregistersOneArbitraryObjectPerLifecycle() {
        EventBus bus = mock(EventBus.class);
        Object listener = new Object();
        ForgeListenerBinding binding = new ForgeListenerBinding(listener, bus);
        Scope scope = new Scope();
        scope.registerBinding(binding);
        assertSame(listener, binding.get());
        assertSame(listener, scope.get(Object.class));
        verify(bus).register(listener);
        assertThrows(IllegalStateException.class, () -> binding.init(new BindingContext(scope)));
        scope.cleanup();
        binding.close();
        verify(bus).unregister(listener);
        Scope next = new Scope();
        next.registerBinding(binding);
        next.cleanup();
        verify(bus, times(2)).register(listener);
        verify(bus, times(2)).unregister(listener);
    }

    @Test
    void ca12ImGuiBindingRegistersAndUnregistersOneArbitraryObject() {
        ImGuiRenderer renderer = mock(ImGuiRenderer.class);
        Object listener = new Object();
        ImGuiListenerBinding binding = new ImGuiListenerBinding(listener, renderer);
        Scope scope = new Scope();
        scope.registerBinding(binding);
        assertSame(listener, binding.get());
        verify(renderer).registerWindow(listener);
        assertThrows(IllegalStateException.class, () -> binding.init(new BindingContext(scope)));
        scope.cleanup();
        binding.close();
        verify(renderer).unregisterWindow(listener);
    }

    @Test
    void ca12BindingRejectsNullListenersAndRegistrationServices() {
        EventBus bus = mock(EventBus.class);
        ImGuiRenderer renderer = mock(ImGuiRenderer.class);
        assertThrows(NullPointerException.class, () -> new ForgeListenerBinding(null, bus));
        assertThrows(NullPointerException.class, () -> new ForgeListenerBinding(new Object(), null));
        assertThrows(NullPointerException.class, () -> new ImGuiListenerBinding(null, renderer));
        assertThrows(NullPointerException.class, () -> new ImGuiListenerBinding(new Object(), null));
    }

    @Test
    void ca23ForgeRegistrationFailureAttemptsToRemoveAPartialListener() {
        EventBus bus = mock(EventBus.class);
        Object listener = new Object();
        RuntimeException failure = new IllegalStateException("registration failed");
        doThrow(failure).when(bus).register(listener);
        Scope scope = new Scope();

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> scope.registerBinding(new ForgeListenerBinding(listener, bus))));

        verify(bus).unregister(listener);
        assertNull(scope.get(Object.class));
    }

    @Test
    void ca23ImGuiRegistrationFailureAttemptsToRemoveAPartialWindow() {
        ImGuiRenderer renderer = mock(ImGuiRenderer.class);
        Object window = new Object();
        RuntimeException failure = new IllegalStateException("registration failed");
        doThrow(failure).when(renderer).registerWindow(window);
        Scope scope = new Scope();

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> scope.registerBinding(new ImGuiListenerBinding(window, renderer))));

        verify(renderer).unregisterWindow(window);
        assertNull(scope.get(Object.class));
    }

    @Test
    void ca23DuplicateBindingInAnotherScopeDoesNotCloseItsOriginalRegistration() {
        EventBus bus = mock(EventBus.class);
        Object listener = new Object();
        ForgeListenerBinding binding = new ForgeListenerBinding(listener, bus);
        Scope first = new Scope();
        Scope second = new Scope();
        first.registerBinding(binding);

        assertThrows(IllegalArgumentException.class, () -> second.registerBinding(binding));

        verify(bus, never()).unregister(listener);
        assertSame(listener, first.get(Object.class));
        second.cleanup();
        first.cleanup();
        verify(bus).unregister(listener);
    }
}

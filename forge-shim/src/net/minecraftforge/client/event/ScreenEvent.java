/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.client.event;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Forge's client screen input events (1.21.1 shape).
 *
 * <p>Mouse input events are fired by {@code net.minecraftforge.impl.ForgeScreenEvents} around the
 * vanilla {@code Screen} / {@code ContainerEventHandler} input methods. The {@code Pre} variants
 * are annotated {@link Cancelable}, matching Forge's event bus which derives cancellability from
 * that annotation.</p>
 */
public abstract class ScreenEvent extends Event {

    private final Screen screen;

    protected ScreenEvent(Screen screen) {
        this.screen = screen;
    }

    public Screen getScreen() {
        return screen;
    }

    /**
     * Fired when a screen is being initialized. See the two subclasses for listening before and
     * after the initialization.
     *
     * <p>Listeners added through this event may also be marked as renderable or narratable, if they
     * inherit from {@link net.minecraft.client.gui.components.Renderable} and
     * {@link net.minecraft.client.gui.narration.NarratableEntry} respectively.</p>
     */
    public static abstract class Init extends ScreenEvent {

        private final Consumer<GuiEventListener> add;
        private final Consumer<GuiEventListener> remove;
        private final List<GuiEventListener> listenerList;

        protected Init(Screen screen, List<GuiEventListener> listenerList,
                       Consumer<GuiEventListener> add, Consumer<GuiEventListener> remove) {
            super(screen);
            this.listenerList = Collections.unmodifiableList(listenerList);
            this.add = add;
            this.remove = remove;
        }

        /** @return unmodifiable view of list of event listeners on the screen */
        public List<GuiEventListener> getListenersList() {
            return listenerList;
        }

        /** Adds the given {@link GuiEventListener} to the screen. */
        public void addListener(GuiEventListener listener) {
            add.accept(listener);
        }

        /** Removes the given {@link GuiEventListener} from the screen. */
        public void removeListener(GuiEventListener listener) {
            remove.accept(listener);
        }

        /**
         * Fired before the screen's overridable initialization method is fired.
         *
         * <p>This event is {@linkplain Cancelable cancellable}. If the event is cancelled, the
         * initialization method will not be called, and the widgets and children lists will not be
         * cleared.</p>
         */
        @Cancelable
        public static class Pre extends Init {
            public Pre(Screen screen, List<GuiEventListener> list,
                       Consumer<GuiEventListener> add, Consumer<GuiEventListener> remove) {
                super(screen, list, add, remove);
            }
        }

        /**
         * Fired after the screen's overridable initialization method is called.
         *
         * <p>This event is not {@linkplain Cancelable cancellable}.</p>
         */
        public static class Post extends Init {
            public Post(Screen screen, List<GuiEventListener> list,
                        Consumer<GuiEventListener> add, Consumer<GuiEventListener> remove) {
                super(screen, list, add, remove);
            }
        }
    }

    /** Common base of the mouse input events. */
    public abstract static class MouseInput extends ScreenEvent {

        protected final double mouseX;
        protected final double mouseY;

        protected MouseInput(Screen screen, double mouseX, double mouseY) {
            super(screen);
            this.mouseX = mouseX;
            this.mouseY = mouseY;
        }

        public double getMouseX() {
            return mouseX;
        }

        public double getMouseY() {
            return mouseY;
        }
    }

    public abstract static class MouseButtonPressed extends MouseInput {

        private final int button;

        protected MouseButtonPressed(Screen screen, double mouseX, double mouseY, int button) {
            super(screen, mouseX, mouseY);
            this.button = button;
        }

        public int getButton() {
            return button;
        }

        @Cancelable
        public static class Pre extends MouseButtonPressed {
            public Pre(Screen screen, double mouseX, double mouseY, int button) {
                super(screen, mouseX, mouseY, button);
            }
        }

        public static class Post extends MouseButtonPressed {
            private final boolean handled;

            public Post(Screen screen, double mouseX, double mouseY, int button, boolean handled) {
                super(screen, mouseX, mouseY, button);
                this.handled = handled;
            }

            public boolean wasHandled() {
                return handled;
            }
        }
    }

    public abstract static class MouseButtonReleased extends MouseInput {

        private final int button;

        protected MouseButtonReleased(Screen screen, double mouseX, double mouseY, int button) {
            super(screen, mouseX, mouseY);
            this.button = button;
        }

        public int getButton() {
            return button;
        }

        @Cancelable
        public static class Pre extends MouseButtonReleased {
            public Pre(Screen screen, double mouseX, double mouseY, int button) {
                super(screen, mouseX, mouseY, button);
            }
        }

        public static class Post extends MouseButtonReleased {
            private final boolean handled;

            public Post(Screen screen, double mouseX, double mouseY, int button, boolean handled) {
                super(screen, mouseX, mouseY, button);
                this.handled = handled;
            }

            public boolean wasHandled() {
                return handled;
            }
        }
    }

    public abstract static class MouseDragged extends MouseInput {

        private final int mouseButton;
        private final double dragX;
        private final double dragY;

        protected MouseDragged(Screen screen, double mouseX, double mouseY, int mouseButton,
                               double dragX, double dragY) {
            super(screen, mouseX, mouseY);
            this.mouseButton = mouseButton;
            this.dragX = dragX;
            this.dragY = dragY;
        }

        public int getMouseButton() {
            return mouseButton;
        }

        public double getDragX() {
            return dragX;
        }

        public double getDragY() {
            return dragY;
        }

        @Cancelable
        public static class Pre extends MouseDragged {
            public Pre(Screen screen, double mouseX, double mouseY, int mouseButton,
                       double dragX, double dragY) {
                super(screen, mouseX, mouseY, mouseButton, dragX, dragY);
            }
        }

        public static class Post extends MouseDragged {
            public Post(Screen screen, double mouseX, double mouseY, int mouseButton,
                        double dragX, double dragY) {
                super(screen, mouseX, mouseY, mouseButton, dragX, dragY);
            }
        }
    }

    public abstract static class MouseScrolled extends MouseInput {

        private final double deltaX;
        private final double deltaY;

        protected MouseScrolled(Screen screen, double mouseX, double mouseY,
                                double deltaX, double deltaY) {
            super(screen, mouseX, mouseY);
            this.deltaX = deltaX;
            this.deltaY = deltaY;
        }

        public double getDeltaX() {
            return deltaX;
        }

        public double getDeltaY() {
            return deltaY;
        }

        @Cancelable
        public static class Pre extends MouseScrolled {
            public Pre(Screen screen, double mouseX, double mouseY, double deltaX, double deltaY) {
                super(screen, mouseX, mouseY, deltaX, deltaY);
            }
        }

        public static class Post extends MouseScrolled {
            public Post(Screen screen, double mouseX, double mouseY, double deltaX, double deltaY) {
                super(screen, mouseX, mouseY, deltaX, deltaY);
            }
        }
    }

    /** Common base of the keyboard input events. */
    public abstract static class KeyInput extends ScreenEvent {

        private final int keyCode;
        private final int scanCode;
        private final int modifiers;

        protected KeyInput(Screen screen, int keyCode, int scanCode, int modifiers) {
            super(screen);
            this.keyCode = keyCode;
            this.scanCode = scanCode;
            this.modifiers = modifiers;
        }

        public int getKeyCode() {
            return keyCode;
        }

        public int getScanCode() {
            return scanCode;
        }

        public int getModifiers() {
            return modifiers;
        }
    }

    public abstract static class KeyPressed extends KeyInput {

        protected KeyPressed(Screen screen, int keyCode, int scanCode, int modifiers) {
            super(screen, keyCode, scanCode, modifiers);
        }

        @Cancelable
        public static class Pre extends KeyPressed {
            public Pre(Screen screen, int keyCode, int scanCode, int modifiers) {
                super(screen, keyCode, scanCode, modifiers);
            }
        }

        @Cancelable
        public static class Post extends KeyPressed {
            public Post(Screen screen, int keyCode, int scanCode, int modifiers) {
                super(screen, keyCode, scanCode, modifiers);
            }
        }
    }

    public abstract static class KeyReleased extends KeyInput {

        protected KeyReleased(Screen screen, int keyCode, int scanCode, int modifiers) {
            super(screen, keyCode, scanCode, modifiers);
        }

        @Cancelable
        public static class Pre extends KeyReleased {
            public Pre(Screen screen, int keyCode, int scanCode, int modifiers) {
                super(screen, keyCode, scanCode, modifiers);
            }
        }

        @Cancelable
        public static class Post extends KeyReleased {
            public Post(Screen screen, int keyCode, int scanCode, int modifiers) {
                super(screen, keyCode, scanCode, modifiers);
            }
        }
    }
}
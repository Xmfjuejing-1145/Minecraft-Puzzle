/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.client.event;

import net.minecraft.client.KeyMapping;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * Fired when an input is detected from the user's input devices.
 *
 * <p>Shape mirrors Forge 1.21.1 ({@code forge-1.21.1-52.1.21}): see {@link Key},
 * {@link MouseButton}, {@link MouseScrollingEvent} and {@link InteractionKeyMappingTriggered}.
 * Events are posted to {@code MinecraftForge.EVENT_BUS} on the logical client only.</p>
 */
public abstract class InputEvent extends Event {

    protected InputEvent() {
    }

    /**
     * Fired when a mouse button is pressed/released. Sub-events get fired {@link Pre before}
     * and {@link Post after} this happens.
     */
    public static abstract class MouseButton extends InputEvent {

        private final int button;
        private final int action;
        private final int modifiers;

        protected MouseButton(int button, int action, int modifiers) {
            this.button = button;
            this.action = action;
            this.modifiers = modifiers;
        }

        /** {@return the mouse button's input code} (GLFW {@code GLFW_MOUSE_BUTTON_*} constants). */
        public int getButton() {
            return this.button;
        }

        /** {@return the mouse button's action} ({@code InputConstants.PRESS} / {@code RELEASE}). */
        public int getAction() {
            return this.action;
        }

        /** {@return a bit field representing the active modifier keys}. */
        public int getModifiers() {
            return this.modifiers;
        }

        /**
         * Fired before vanilla processes the mouse button. Cancelling this event skips the
         * vanilla handling (keymappings and screens).
         */
        @Cancelable
        public static class Pre extends MouseButton {

            public Pre(int button, int action, int modifiers) {
                super(button, action, modifiers);
            }
        }

        /** Fired after vanilla has processed the mouse button. Not cancellable. */
        public static class Post extends MouseButton {

            public Post(int button, int action, int modifiers) {
                super(button, action, modifiers);
            }
        }
    }

    /**
     * Fired when the mouse scroll wheel is used outside of a screen and a player is loaded,
     * before being processed by vanilla.
     */
    @Cancelable
    public static class MouseScrollingEvent extends InputEvent {

        private final double deltaX;
        private final double deltaY;
        private final double mouseX;
        private final double mouseY;
        private final boolean leftDown;
        private final boolean middleDown;
        private final boolean rightDown;

        public MouseScrollingEvent(double deltaX, double deltaY, boolean leftDown, boolean middleDown,
                                   boolean rightDown, double mouseX, double mouseY) {
            this.deltaX = deltaX;
            this.deltaY = deltaY;
            this.leftDown = leftDown;
            this.middleDown = middleDown;
            this.rightDown = rightDown;
            this.mouseX = mouseX;
            this.mouseY = mouseY;
        }

        public double getDeltaX() {
            return this.deltaX;
        }

        public double getDeltaY() {
            return this.deltaY;
        }

        public boolean isLeftDown() {
            return this.leftDown;
        }

        public boolean isRightDown() {
            return this.rightDown;
        }

        public boolean isMiddleDown() {
            return this.middleDown;
        }

        public double getMouseX() {
            return this.mouseX;
        }

        public double getMouseY() {
            return this.mouseY;
        }
    }

    /**
     * Fired when a keyboard key input occurs, such as pressing, releasing, or repeating a key.
     * Not cancellable in Forge 1.21.1.
     */
    public static class Key extends InputEvent {

        private final int key;
        private final int scanCode;
        private final int action;
        private final int modifiers;

        public Key(int key, int scanCode, int action, int modifiers) {
            this.key = key;
            this.scanCode = scanCode;
            this.action = action;
            this.modifiers = modifiers;
        }

        /** {@return the GLFW (platform-agnostic) key code}. */
        public int getKey() {
            return this.key;
        }

        /** {@return the platform-specific scan code}. */
        public int getScanCode() {
            return this.scanCode;
        }

        /** {@return the action} ({@code InputConstants.PRESS} / {@code RELEASE} / {@code REPEAT}). */
        public int getAction() {
            return this.action;
        }

        /** {@return a bit field representing the active modifier keys}. */
        public int getModifiers() {
            return this.modifiers;
        }
    }

    /**
     * Fired when a keymapping that by default involves clicking the mouse buttons is triggered.
     */
    @Cancelable
    public static class InteractionKeyMappingTriggered extends InputEvent {

        private final int button;
        private final KeyMapping keyMapping;
        private final InteractionHand hand;
        private boolean handSwing = true;

        public InteractionKeyMappingTriggered(int button, KeyMapping keyMapping, InteractionHand hand) {
            this.button = button;
            this.keyMapping = keyMapping;
            this.hand = hand;
        }

        /** Sets whether to swing the hand. This takes effect whether or not the event is cancelled. */
        public void setSwingHand(boolean value) {
            handSwing = value;
        }

        /** {@return whether to swing the hand; always takes effect, regardless of cancellation}. */
        public boolean shouldSwingHand() {
            return handSwing;
        }

        /** {@return the hand that caused the input}. */
        public InteractionHand getHand() {
            return hand;
        }

        /** {@return {@code true} if the mouse button is the left mouse button}. */
        public boolean isAttack() {
            return button == 0;
        }

        /** {@return {@code true} if the mouse button is the right mouse button}. */
        public boolean isUseItem() {
            return button == 1;
        }

        /** {@return {@code true} if the mouse button is the middle mouse button}. */
        public boolean isPickBlock() {
            return button == 2;
        }

        /** {@return the key mapping which triggered this event}. */
        public KeyMapping getKeyMapping() {
            return keyMapping;
        }
    }
}

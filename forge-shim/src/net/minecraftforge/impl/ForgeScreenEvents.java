/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.impl;

import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * Bridges vanilla screen input methods into Forge's shared event bus ({@code MinecraftForge.EVENT_BUS}).
 *
 * <p>Glue code (see {@code net.fabricmc.fabric.impl.mixin.ForgeScreenInputMixin} and
 * {@code ForgeContainerInputMixin}) calls the {@code *Pre} helper at method entry and the
 * {@code *Post} helper before every return. A screen method that overrides another (for example
 * {@code AbstractContainerScreen.mouseClicked} calling {@code super.mouseClicked}) would otherwise
 * fire the Forge event twice; {@link #ACTIVE} keeps only the outermost invocation as the owner of
 * the event pair, nested calls pass through untouched.</p>
 *
 * <p>Only loaded on the client (the glue classes are in the client-only mixin list).</p>
 */
public final class ForgeScreenEvents {

    private static final ThreadLocal<Object> ACTIVE = new ThreadLocal<>();

    private ForgeScreenEvents() {
    }

    private static boolean debug() {
        return Boolean.getBoolean("puzzle.debug.forge.screen") || Boolean.getBoolean("puzzle.debug.events");
    }

    private static void report(String phase, Throwable failure) {
        System.out.println("[Puzzle] Forge ScreenEvent " + phase + " bridge failed: " + failure);
        if (debug()) {
            failure.printStackTrace(System.out);
        }
    }

    public static boolean mouseClickedPre(Object self, double mouseX, double mouseY, int button) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != null) {
            return false;
        }
        ACTIVE.set(self);
        try {
            boolean canceled = MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.MouseButtonPressed.Pre(screen, mouseX, mouseY, button));
            if (canceled) {
                ACTIVE.remove();
            } else if (debug()) {
                System.out.println("[Puzzle] forge screen click pre " + screen.getClass().getSimpleName()
                        + " at " + mouseX + "," + mouseY + " button=" + button);
            }
            return canceled;
        } catch (Throwable failure) {
            ACTIVE.remove();
            report("MouseButtonPressed.Pre", failure);
            return false;
        }
    }

    public static void mouseClickedPost(Object self, double mouseX, double mouseY, int button,
                                        boolean handled) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != self) {
            return;
        }
        ACTIVE.remove();
        try {
            MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.MouseButtonPressed.Post(screen, mouseX, mouseY, button, handled));
        } catch (Throwable failure) {
            report("MouseButtonPressed.Post", failure);
        }
    }

    public static boolean mouseReleasedPre(Object self, double mouseX, double mouseY, int button) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != null) {
            return false;
        }
        ACTIVE.set(self);
        try {
            boolean canceled = MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.MouseButtonReleased.Pre(screen, mouseX, mouseY, button));
            if (canceled) {
                ACTIVE.remove();
            }
            return canceled;
        } catch (Throwable failure) {
            ACTIVE.remove();
            report("MouseButtonReleased.Pre", failure);
            return false;
        }
    }

    public static void mouseReleasedPost(Object self, double mouseX, double mouseY, int button,
                                         boolean handled) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != self) {
            return;
        }
        ACTIVE.remove();
        try {
            MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.MouseButtonReleased.Post(screen, mouseX, mouseY, button, handled));
        } catch (Throwable failure) {
            report("MouseButtonReleased.Post", failure);
        }
    }

    public static boolean mouseDraggedPre(Object self, double mouseX, double mouseY, int button,
                                          double dragX, double dragY) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != null) {
            return false;
        }
        ACTIVE.set(self);
        try {
            boolean canceled = MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.MouseDragged.Pre(screen, mouseX, mouseY, button, dragX, dragY));
            if (canceled) {
                ACTIVE.remove();
            }
            return canceled;
        } catch (Throwable failure) {
            ACTIVE.remove();
            report("MouseDragged.Pre", failure);
            return false;
        }
    }

    public static void mouseDraggedPost(Object self, double mouseX, double mouseY, int button,
                                        double dragX, double dragY) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != self) {
            return;
        }
        ACTIVE.remove();
        try {
            MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.MouseDragged.Post(screen, mouseX, mouseY, button, dragX, dragY));
        } catch (Throwable failure) {
            report("MouseDragged.Post", failure);
        }
    }

    public static boolean mouseScrolledPre(Object self, double mouseX, double mouseY,
                                           double deltaX, double deltaY) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != null) {
            return false;
        }
        ACTIVE.set(self);
        try {
            boolean canceled = MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.MouseScrolled.Pre(screen, mouseX, mouseY, deltaX, deltaY));
            if (canceled) {
                ACTIVE.remove();
            }
            return canceled;
        } catch (Throwable failure) {
            ACTIVE.remove();
            report("MouseScrolled.Pre", failure);
            return false;
        }
    }

    public static void mouseScrolledPost(Object self, double mouseX, double mouseY,
                                         double deltaX, double deltaY) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != self) {
            return;
        }
        ACTIVE.remove();
        try {
            MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.MouseScrolled.Post(screen, mouseX, mouseY, deltaX, deltaY));
        } catch (Throwable failure) {
            report("MouseScrolled.Post", failure);
        }
    }

    public static boolean keyPressedPre(Object self, int keyCode, int scanCode, int modifiers) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != null) {
            return false;
        }
        ACTIVE.set(self);
        try {
            boolean canceled = MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.KeyPressed.Pre(screen, keyCode, scanCode, modifiers));
            if (canceled) {
                ACTIVE.remove();
            } else if (debug()) {
                System.out.println("[Puzzle] forge screen keyPressed pre "
                        + screen.getClass().getSimpleName() + " key=" + keyCode);
            }
            return canceled;
        } catch (Throwable failure) {
            ACTIVE.remove();
            report("KeyPressed.Pre", failure);
            return false;
        }
    }

    /** @return {@code true} when the (cancelable) Post event asks for the key press to count as handled. */
    public static boolean keyPressedPost(Object self, int keyCode, int scanCode, int modifiers,
                                         boolean handled) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != self) {
            return false;
        }
        ACTIVE.remove();
        if (handled) {
            return false;
        }
        try {
            return MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.KeyPressed.Post(screen, keyCode, scanCode, modifiers));
        } catch (Throwable failure) {
            report("KeyPressed.Post", failure);
            return false;
        }
    }

    public static boolean keyReleasedPre(Object self, int keyCode, int scanCode, int modifiers) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != null) {
            return false;
        }
        ACTIVE.set(self);
        try {
            boolean canceled = MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.KeyReleased.Pre(screen, keyCode, scanCode, modifiers));
            if (canceled) {
                ACTIVE.remove();
            }
            return canceled;
        } catch (Throwable failure) {
            ACTIVE.remove();
            report("KeyReleased.Pre", failure);
            return false;
        }
    }

    /** @return {@code true} when the (cancelable) Post event asks for the key release to count as handled. */
    public static boolean keyReleasedPost(Object self, int keyCode, int scanCode, int modifiers,
                                          boolean handled) {
        if (!(self instanceof Screen screen) || ACTIVE.get() != self) {
            return false;
        }
        ACTIVE.remove();
        if (handled) {
            return false;
        }
        try {
            return MinecraftForge.EVENT_BUS.post(
                    new ScreenEvent.KeyReleased.Post(screen, keyCode, scanCode, modifiers));
        } catch (Throwable failure) {
            report("KeyReleased.Post", failure);
            return false;
        }
    }
}
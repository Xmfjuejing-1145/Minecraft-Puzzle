/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** In-memory InterModComms queue (messages persist for the lifetime of the process). */
public class InterModComms {

    private static final List<IMCMessage> MESSAGES = new ArrayList<>();

    public static boolean sendTo(String modId, String method, Supplier<?> message) {
        return sendTo("puzzle", modId, method, message);
    }

    public static boolean sendTo(String modId, String method, String senderModId, Supplier<?> message) {
        if (modId == null || method == null || message == null) {
            return false;
        }
        synchronized (MESSAGES) {
            MESSAGES.add(new IMCMessage(senderModId == null ? "puzzle" : senderModId, modId, method, message));
        }
        return true;
    }

    public static Stream<IMCMessage> getMessages(String modId, Predicate<String> methodFilter) {
        synchronized (MESSAGES) {
            return MESSAGES.stream()
                    .filter(message -> message.getModId().equals(modId))
                    .filter(message -> methodFilter == null || methodFilter.test(message.getMethod()))
                    .toList().stream();
        }
    }

    public static Stream<IMCMessage> getMessages(String modId) {
        return getMessages(modId, method -> true);
    }

    public record IMCMessage(String senderModId, String modId, String method, Supplier<?> messageSupplier) {

        public String getSenderModId() {
            return senderModId;
        }

        public String getModId() {
            return modId;
        }

        public String getMethod() {
            return method;
        }

        @SuppressWarnings("unchecked")
        public <T> Supplier<T> getMessageSupplier() {
            return (Supplier<T>) messageSupplier;
        }
    }
}
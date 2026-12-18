/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package forgedemo;

import net.minecraftforge.eventbus.api.Event;

/** F1 acceptance event: after {@code unregister} the subscriber must no longer receive it. */
public class UnregisterDemoEvent extends Event {
}

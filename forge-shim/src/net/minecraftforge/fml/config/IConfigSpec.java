/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;

/** Forge config spec contract (1.21.1 shape, NightConfig based). */
public interface IConfigSpec<T extends IConfigSpec<T>> extends UnmodifiableConfig {

    @SuppressWarnings("unchecked")
    default T self() {
        return (T) this;
    }

    void acceptConfig(CommentedConfig config);

    boolean isCorrecting();

    boolean isCorrect(CommentedConfig config);

    int correct(CommentedConfig config);

    void afterReload();
}
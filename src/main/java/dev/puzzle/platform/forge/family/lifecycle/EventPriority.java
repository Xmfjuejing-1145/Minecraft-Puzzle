/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family.lifecycle;

/**
 * Forge 系事件优先级（重构方案 §3.5 / §4.1-5）：声明顺序即分发顺序，
 * {@link #HIGHEST} 最先执行、{@link #MONITOR} 最后执行，与 Forge EventBus 的
 * {@code EventPriority} 枚举顺序一致。
 *
 * <p>{@link #weight()} 给出与 {@link EventBus} 整数优先级字段互通的权重：
 * 数值越大越先执行（HIGHEST=200 → MONITOR=-300）。</p>
 */
public enum EventPriority {

    HIGHEST(200),
    HIGH(100),
    NORMAL(0),
    LOW(-100),
    LOWEST(-200),
    MONITOR(-300);

    private final int weight;

    EventPriority(int weight) {
        this.weight = weight;
    }

    /** Integer priority understood by {@link EventBus}: larger runs first. */
    public int weight() {
        return weight;
    }

    /** Map an integer priority to the nearest declared priority (ties resolve to the earlier one). */
    public static EventPriority nearest(int weight) {
        EventPriority best = NORMAL;
        int bestDistance = Integer.MAX_VALUE;
        for (EventPriority priority : values()) {
            int distance = Math.abs(priority.weight - weight);
            if (distance < bestDistance) {
                best = priority;
                bestDistance = distance;
            }
        }
        return best;
    }
}
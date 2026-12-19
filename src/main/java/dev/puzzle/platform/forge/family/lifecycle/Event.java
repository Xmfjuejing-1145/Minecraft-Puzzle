/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family.lifecycle;

import java.util.Objects;

/**
 * 平台无关的事件基类（重构方案 §3.5）：携带可取消状态与可选的 {@link Result} 返回值，
 * 语义对齐 Forge EventBus 的 {@code Event}（不可取消事件调用 {@link #setCanceled(boolean)}
 * 抛 {@link UnsupportedOperationException}；无返回值事件调用 {@link #getResult()} /
 * {@link #setResult(Result)} 抛 {@link UnsupportedOperationException}）。
 *
 * <p>本类属于 {@code platform-forge-family} 自己的事件模型，不依赖任何平台/原版类型（I1 精神）。</p>
 */
public class Event {

    /** Event result for events that declare one (Forge {@code Event.Result} shape). */
    public enum Result {
        DENY,
        DEFAULT,
        ALLOW
    }

    private boolean cancelable;
    private boolean canceled;
    private boolean hasResult;
    private Result result = Result.DEFAULT;

    /** Non-cancelable event without a result. */
    public Event() {
    }

    /** Event without a result; {@code cancelable} controls {@link #setCanceled(boolean)}. */
    public Event(boolean cancelable) {
        this(cancelable, false);
    }

    public Event(boolean cancelable, boolean hasResult) {
        this.cancelable = cancelable;
        this.hasResult = hasResult;
    }

    public boolean isCancelable() {
        return cancelable;
    }

    /** Subclass hook to mark the event cancelable (typically called from a constructor). */
    protected void setCancelable(boolean cancelable) {
        this.cancelable = cancelable;
    }

    public boolean isCanceled() {
        return canceled;
    }

    public void setCanceled(boolean canceled) {
        if (!cancelable) {
            throw new UnsupportedOperationException(
                    getClass().getSimpleName() + " is not cancelable");
        }
        this.canceled = canceled;
    }

    public boolean hasResult() {
        return hasResult;
    }

    /** Subclass hook to declare a result value (typically called from a constructor). */
    protected void setHasResult(boolean hasResult) {
        this.hasResult = hasResult;
    }

    public Result getResult() {
        if (!hasResult) {
            throw new UnsupportedOperationException(
                    getClass().getSimpleName() + " does not have a result");
        }
        return result;
    }

    public void setResult(Result result) {
        if (!hasResult) {
            throw new UnsupportedOperationException(
                    getClass().getSimpleName() + " does not have a result");
        }
        this.result = Objects.requireNonNull(result, "result");
    }
}
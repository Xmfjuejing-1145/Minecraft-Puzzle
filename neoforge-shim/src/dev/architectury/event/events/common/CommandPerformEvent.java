/*
 * Minecraft Puzzle
 * Copyright (C) 2026 OMS Work!
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * WIP / experimental: this project is incomplete; do not use for daily play.
 */
package dev.architectury.event.events.common;

import com.mojang.brigadier.ParseResults;
import dev.architectury.event.Event;
import dev.architectury.event.EventActor;
import dev.architectury.event.EventFactory;
import net.minecraft.commands.CommandSourceStack;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.CommandPerformEvent}
 * (shape verified against {@code architectury-13.0.8-neoforge.jar} with {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.EventHandler.init()} from the Forge-family command
 * event when the runtime exposes one: an interrupting-false actor result cancels the command, and
 * the (possibly rewritten) {@link #getResults()} / {@link #getThrowable()} are written back to the
 * Forge event. The current forge-shim has no {@code net.minecraftforge.event.CommandEvent}, so the
 * bridge for this event has no trigger yet (recorded residual).</p>
 */
public class CommandPerformEvent {

    public static final Event<EventActor<CommandPerformEvent>> EVENT =
            EventFactory.createEventActorLoop(CommandPerformEvent.class);

    private ParseResults<CommandSourceStack> results;
    private Throwable throwable;

    public CommandPerformEvent(ParseResults<CommandSourceStack> results, Throwable throwable) {
        this.results = results;
        this.throwable = throwable;
    }

    public ParseResults<CommandSourceStack> getResults() {
        return results;
    }

    public void setResults(ParseResults<CommandSourceStack> results) {
        this.results = results;
    }

    public Throwable getThrowable() {
        return throwable;
    }

    public void setThrowable(Throwable throwable) {
        this.throwable = throwable;
    }
}
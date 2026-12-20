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
package net.minecraftforge.event;

import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge command event fired before a parsed command is executed (1.21.1 shape).
 *
 * <p>Carries the command source, the Brigadier parse results and any exception produced during
 * execution. The Architectury bridge builds a {@code CommandPerformEvent} from the parse results +
 * throwable, runs the registered actor, and writes the interruption/throwable back onto this event.</p>
 */
public class CommandEvent extends Event {

    private final CommandSourceStack source;
    private ParseResults<CommandSourceStack> parseResults;
    private Throwable exception;

    public CommandEvent(CommandSourceStack source, ParseResults<CommandSourceStack> parseResults) {
        this.source = source;
        this.parseResults = parseResults;
    }

    public CommandSourceStack getCommandSource() {
        return source;
    }

    public ParseResults<CommandSourceStack> getParseResults() {
        return parseResults;
    }

    public void setParseResults(ParseResults<CommandSourceStack> parseResults) {
        this.parseResults = parseResults;
    }

    public Throwable getException() {
        return exception;
    }

    public void setException(Throwable exception) {
        this.exception = exception;
    }
}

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
package net.minecraftforge.eventbus.api;

import net.minecraftforge.eventbus.ListenerList;

/**
 * Caches the {@link ListenerList} per event class, mirrored after
 * {@code net.minecraftforge.eventbus.api.EventListenerHelper} in {@code eventbus-6.2.33.jar}
 * (shape verified with {@code javap}).
 *
 * <p>Each event class's list is linked to its superclass list, matching the reference parent chain
 * that lets a subclass event see the parent's registered listeners.</p>
 */
public final class EventListenerHelper {

    private static final ListenerList EVENTS_LIST = new ListenerList();

    private static final ClassValue<ListenerList> LISTS = new ClassValue<>() {
        @Override
        protected ListenerList computeValue(Class<?> type) {
            return computeListenerList(type);
        }
    };

    private EventListenerHelper() {
    }

    /** Returns the cached listener list for the given event class. */
    public static ListenerList getListenerList(Class<?> type) {
        return getListenerListInternal(type, false);
    }

    static ListenerList getListenerListInternal(Class<?> type, boolean child) {
        if (type == Event.class) {
            return EVENTS_LIST;
        }
        ListenerList parent = LISTS.get(type);
        return child ? new ListenerList(parent) : parent;
    }

    private static ListenerList computeListenerList(Class<?> type) {
        Class<?> superType = type.getSuperclass();
        ListenerList parent = superType != null && Event.class.isAssignableFrom(superType)
                ? getListenerListInternal(superType, false)
                : null;
        return new ListenerList(parent);
    }
}

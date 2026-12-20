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
package net.minecraftforge.eventbus;

import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;

/**
 * Internal listener registry for one event class, mirrored after the real
 * {@code net.minecraftforge.eventbus.ListenerList} in {@code eventbus-6.2.33.jar} (shapes verified
 * with {@code javap}).
 *
 * <p>Each {@link ListenerList} keeps a {@link ListenerListInst} per bus id; the instance groups its
 * listeners by {@link EventPriority} and merges them with the parent instance's listeners, so an
 * event class that extends another event class sees the parent's listeners first. Bus ids are
 * assigned by {@link EventBus} through the static {@link #resize(int)} / {@link #clearBusID(int)}
 * lifecycle hooks the reference bus uses.</p>
 *
 * <p>The shim does not generate ASM dispatchers, but the registration, priority ordering, parent
 * chain and per-bus-id lookup paths are real: {@link #getListeners(int)} returns the listeners a
 * post for this bus id will dispatch, in the same HIGHEST → MONITOR order as the reference bus.</p>
 */
public class ListenerList {

    private static final List<ListenerList> ALL_LISTS = Collections.synchronizedList(new ArrayList<>());
    private static int maxSize;

    private final ListenerList parent;
    private volatile ListenerListInst[] lists;

    public ListenerList() {
        this(null);
    }

    public ListenerList(ListenerList parent) {
        this.parent = parent;
        ALL_LISTS.add(this);
        resizeLists(maxSize);
    }

    private synchronized void resizeLists(int size) {
        ListenerListInst[] grown = new ListenerListInst[Math.max(1, size)];
        if (lists != null) {
            System.arraycopy(lists, 0, grown, 0, Math.min(lists.length, grown.length));
        }
        lists = grown;
    }

    /** Grows the shared bus-id capacity so {@code busID} can be addressed. */
    static void resize(int busID) {
        if (busID < maxSize) {
            return;
        }
        int grown = busID + 1;
        synchronized (ListenerList.class) {
            maxSize = grown;
            for (ListenerList list : ALL_LISTS) {
                list.resizeLists(grown);
            }
        }
    }

    /** Removes every listener registered for {@code busID} across all event-class lists. */
    public static synchronized void clearBusID(int busID) {
        for (ListenerList list : ALL_LISTS) {
            ListenerListInst inst = list.lists[busID];
            if (inst != null) {
                inst.dispose();
            }
        }
    }

    protected ListenerListInst getInstance(int busID) {
        ListenerListInst inst = lists[busID];
        if (inst == null) {
            synchronized (this) {
                inst = lists[busID];
                if (inst == null) {
                    ListenerListInst parentInst = parent == null ? null : parent.getInstance(busID);
                    inst = new ListenerListInst(parentInst);
                    lists[busID] = inst;
                }
            }
        }
        return inst;
    }

    /** Listeners registered for {@code busID}, priority order, including the parent chain. */
    public IEventListener[] getListeners(int busID) {
        return getInstance(busID).getListeners();
    }

    public void register(int busID, EventPriority priority, IEventListener listener) {
        getInstance(busID).register(priority, listener);
    }

    public void register(int busID, EventBus bus, EventPriority priority, IEventListener listener) {
        getInstance(busID).register(priority, listener);
    }

    public void unregister(int busID, IEventListener listener) {
        ListenerListInst inst = lists[busID];
        if (inst != null) {
            inst.unregister(listener);
        }
    }

    /** Removes {@code listener} from every event-class list that registered it for {@code busID}. */
    public static synchronized void unregisterAll(int busID, IEventListener listener) {
        for (ListenerList list : ALL_LISTS) {
            list.unregister(busID, listener);
        }
    }

    /** Per-bus-id listener instance with priority buckets, mirroring the reference inner class. */
    static final class ListenerListInst {
        private static final EventPriority[] ORDER = EventPriority.values();

        private final ListenerListInst parent;
        private final List<ListenerListInst> children = new CopyOnWriteArrayList<>();
        private final Semaphore writeLock = new Semaphore(1);
        @SuppressWarnings("unchecked")
        private final List<IEventListener>[] priorities = new List[ORDER.length];
        private volatile IEventListener[] cached;

        ListenerListInst(ListenerListInst parent) {
            this.parent = parent;
            if (parent != null) {
                parent.children.add(this);
            }
            for (int i = 0; i < ORDER.length; i++) {
                priorities[i] = new CopyOnWriteArrayList<>();
            }
        }

        void register(EventPriority priority, IEventListener listener) {
            writeLock.acquireUninterruptibly();
            try {
                priorities[priority.ordinal()].add(listener);
                cached = null;
            } finally {
                writeLock.release();
            }
        }

        void unregister(IEventListener listener) {
            writeLock.acquireUninterruptibly();
            try {
                for (List<IEventListener> bucket : priorities) {
                    bucket.remove(listener);
                }
                cached = null;
            } finally {
                writeLock.release();
            }
        }

        IEventListener[] getListeners() {
            IEventListener[] snapshot = cached;
            if (snapshot != null) {
                return snapshot;
            }
            writeLock.acquireUninterruptibly();
            try {
                if (cached == null) {
                    List<IEventListener> merged = new ArrayList<>();
                    if (parent != null) {
                        Collections.addAll(merged, parent.getListeners());
                    }
                    for (EventPriority priority : ORDER) {
                        merged.addAll(priorities[priority.ordinal()]);
                    }
                    cached = merged.toArray(new IEventListener[0]);
                }
                return cached;
            } finally {
                writeLock.release();
            }
        }

        void dispose() {
            writeLock.acquireUninterruptibly();
            try {
                for (List<IEventListener> bucket : priorities) {
                    bucket.clear();
                }
                cached = new IEventListener[0];
            } finally {
                writeLock.release();
            }
        }
    }
}

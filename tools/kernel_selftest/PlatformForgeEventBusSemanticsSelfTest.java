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
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.eventbus.AsmListenerFactory;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.EventBusEngine;
import net.minecraftforge.eventbus.ListenerList;
import net.minecraftforge.eventbus.NamedEventListener;
import net.minecraftforge.eventbus.ReflectionListenerFactory;
import net.minecraftforge.eventbus.api.BusBuilder;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.IEventListener;
import net.minecraftforge.eventbus.api.IEventExceptionHandler;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

/**
 * Self-test for the Forge eventbus lifecycle / builder / dispatch semantics that the real
 * {@code eventbus-6.2.33.jar} bytecode pins down:
 *
 * <ol>
 *   <li>bus shut-down state: {@code shutdown()} drops future posts (return {@code false}, no
 *       listener runs); {@code start()} re-opens the bus; {@code BusBuilder.startShutdown()} builds
 *       a bus that starts shut down;</li>
 *   <li>{@code checkTypesOnDispatch()} + {@code markerType(interface)} guard: non-marker events are
 *       rejected with {@link IllegalArgumentException}; a class marker type is rejected at build
 *       time;</li>
 *   <li>the {@link IEventExceptionHandler} receives the real bus, event, listener array, failing
 *       listener index and throwable (both the consumer and reflection-annotated listener paths);</li>
 *   <li>dispatch snapshot semantics: listeners added or removed during a post do not change the
 *       listener set that post sees;</li>
 *   <li>{@code @Cancelable} is recognized through the superclass chain.</li>
 * </ol>
 *
 * <p>Run: java -cp build/classes:libs/*:run-test/.puzzle/game/minecraft-1.21.1-mojmap.jar
 * tools/kernel_selftest/PlatformForgeEventBusSemanticsSelfTest.java</p>
 */
public final class PlatformForgeEventBusSemanticsSelfTest {

    private static int passed;
    private static int failed;

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failed++;
            System.out.println("  FAIL " + name);
        }
    }

    // ============================== probe events ==============================

    static class ProbeEvent extends Event {
    }

    @Cancelable
    static class CancelableBaseEvent extends Event {
    }

    static class CancelableSubEvent extends CancelableBaseEvent {
    }

    static interface MarkerEvent {
    }

    static class MarkedProbeEvent extends Event implements MarkerEvent {
    }

    static class PlainProbeEvent extends Event {
    }

    // ============================ lifecycle tests ============================

    private static void verifyLifecycle() {
        System.out.println("  -- lifecycle: shutdown/start/startShutdown");
        EventBus bus = new EventBus();
        List<String> calls = new ArrayList<>();
        bus.addListener(EventPriority.NORMAL, false, ProbeEvent.class, e -> calls.add("open"));

        check("open bus dispatches listener", bus.post(new ProbeEvent()) == false
                && calls.equals(List.of("open")));

        bus.shutdown();
        calls.clear();
        check("shut bus post returns false", bus.post(new ProbeEvent()) == false);
        check("shut bus invokes no listener", calls.isEmpty());

        bus.start();
        check("restarted bus dispatches again", bus.post(new ProbeEvent()) == false
                && calls.equals(List.of("open")));

        IEventBus starting = BusBuilder.builder().startShutdown().build();
        List<String> startingCalls = new ArrayList<>();
        starting.addListener(EventPriority.NORMAL, false, ProbeEvent.class,
                e -> startingCalls.add("starting"));
        check("startShutdown bus ignores first post", starting.post(new ProbeEvent()) == false
                && startingCalls.isEmpty());
        starting.start();
        check("startShutdown bus resumes after start", starting.post(new ProbeEvent()) == false
                && startingCalls.equals(List.of("starting")));
    }

    // ========================== type-check builder tests ========================

    private static void verifyTypeCheck() {
        System.out.println("  -- builder: checkTypesOnDispatch / markerType");
        boolean classMarkerRejected = false;
        try {
            BusBuilder.builder().markerType(PlainProbeEvent.class).build();
        } catch (IllegalArgumentException ex) {
            classMarkerRejected = true;
        }
        check("builder rejects a class marker type", classMarkerRejected);

        EventBus typed = (EventBus) BusBuilder.builder()
                .checkTypesOnDispatch()
                .markerType(MarkerEvent.class)
                .build();
        List<String> calls = new ArrayList<>();
        typed.addListener(EventPriority.NORMAL, false, MarkedProbeEvent.class,
                e -> calls.add("marked"));
        check("typed bus dispatches marker instance", typed.post(new MarkedProbeEvent()) == false
                && calls.equals(List.of("marked")));

        boolean wrongTypeRejected = false;
        try {
            typed.post(new PlainProbeEvent());
        } catch (IllegalArgumentException ex) {
            wrongTypeRejected = true;
        }
        check("typed bus rejects non-marker event", wrongTypeRejected);
    }

    // ====================== exception handler callback tests ====================

    /** Reflection-annotated subscriber whose listener throws. */
    static final class ThrowingSubscriber {
        @SubscribeEvent
        public void onProbe(ProbeEvent event) {
            throw new IllegalStateException("mh-boom");
        }
    }

    private static void verifyExceptionHandler() {
        System.out.println("  -- exception handler: bus/event/array/index/throwable args");
        List<Object[]> records = new ArrayList<>();
        IEventExceptionHandler handler = (hBus, hEvent, hListeners, hIndex, hThrowable) ->
                records.add(new Object[]{hBus, hEvent, hListeners, hIndex, hThrowable});

        EventBus bus = (EventBus) BusBuilder.builder().setExceptionHandler(handler).build();
        ProbeEvent badEvent = new ProbeEvent();
        bus.addListener(EventPriority.HIGHEST, false, ProbeEvent.class, e -> {
            throw new IllegalStateException("boom");
        });
        List<String> survivor = new ArrayList<>();
        bus.addListener(EventPriority.NORMAL, false, ProbeEvent.class, e -> survivor.add("survivor"));
        // Reference eventbus-6.2.33 catch block: report to the handler, then rethrow and abort
        // dispatch (later listeners are not invoked).
        boolean aborted = false;
        try {
            bus.post(badEvent);
        } catch (IllegalStateException ex) {
            aborted = "boom".equals(ex.getMessage());
        }

        check("consumer listener failure reported to handler once", records.size() == 1);
        if (records.size() == 1) {
            Object[] rec = records.get(0);
            check("handler receives the bus", rec[0] == bus);
            check("handler receives the event", rec[1] == badEvent);
            check("handler receives a one-element listener array",
                    rec[2] instanceof IEventListener[] && ((IEventListener[]) rec[2]).length == 1);
            check("handler receives failing listener index 0", Integer.valueOf(0).equals(rec[3]));
            check("handler receives the throwable",
                    rec[4] instanceof IllegalStateException
                            && "boom".equals(((Throwable) rec[4]).getMessage()));
        }
        check("dispatch aborts after listener failure (handler reported then rethrown)", aborted);
        check("later listeners are not invoked after the failure", survivor.isEmpty());

        List<Object[]> mhRecords = new ArrayList<>();
        IEventExceptionHandler mhHandler = (mBus, mEvent, mListeners, mIndex, mThrowable) ->
                mhRecords.add(new Object[]{mEvent, mListeners, mIndex, mThrowable});
        EventBus mhBus = new EventBus();
        mhBus.setExceptionHandler(mhHandler);
        mhBus.register(new ThrowingSubscriber());
        boolean mhAborted = false;
        try {
            mhBus.post(new ProbeEvent());
        } catch (IllegalStateException ex) {
            mhAborted = "mh-boom".equals(ex.getMessage());
        }
        check("reflection listener failure reported to handler", mhRecords.size() == 1);
        check("reflection dispatch aborts after failure", mhAborted);
        if (mhRecords.size() == 1) {
            Object[] rec = mhRecords.get(0);
            check("reflection handler receives event", rec[0] instanceof ProbeEvent);
            check("reflection handler receives listener array",
                    rec[1] instanceof IEventListener[] && ((IEventListener[]) rec[1]).length == 1);
            check("reflection handler receives index 0", Integer.valueOf(0).equals(rec[2]));
            check("reflection handler receives throwable",
                    rec[3] instanceof IllegalStateException
                            && "mh-boom".equals(((Throwable) rec[3]).getMessage()));
        }
    }

    // ========================== dispatch snapshot tests ========================

    static final class FirstSnapshotSubscriber {
        final EventBus bus;
        final Object other;
        final List<String> calls;

        FirstSnapshotSubscriber(EventBus bus, Object other, List<String> calls) {
            this.bus = bus;
            this.other = other;
            this.calls = calls;
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onProbe(ProbeEvent event) {
            calls.add("first");
            bus.unregister(other);
        }
    }

    static final class SecondSnapshotSubscriber {
        final List<String> calls;

        SecondSnapshotSubscriber(List<String> calls) {
            this.calls = calls;
        }

        @SubscribeEvent
        public void onProbe(ProbeEvent event) {
            calls.add("second");
        }
    }

    private static void verifySnapshot() {
        System.out.println("  -- dispatch snapshot: add/remove during post");
        EventBus bus = new EventBus();
        List<String> calls = new ArrayList<>();
        bus.addListener(EventPriority.HIGHEST, false, ProbeEvent.class, e -> {
            bus.addListener(EventPriority.NORMAL, false, ProbeEvent.class, x -> calls.add("late"));
            calls.add("first");
        });
        bus.addListener(EventPriority.NORMAL, false, ProbeEvent.class, e -> calls.add("second"));
        bus.post(new ProbeEvent());
        check("listener added mid-dispatch is not called by the current post",
                calls.equals(List.of("first", "second")));
        bus.post(new ProbeEvent());
        check("mid-dispatch added listener runs on the next post",
                calls.size() == 5 && "late".equals(calls.get(calls.size() - 1)));

        EventBus bus2 = new EventBus();
        List<String> ownerCalls = new ArrayList<>();
        SecondSnapshotSubscriber second = new SecondSnapshotSubscriber(ownerCalls);
        FirstSnapshotSubscriber first = new FirstSnapshotSubscriber(bus2, second, ownerCalls);
        bus2.register(first);
        bus2.register(second);
        bus2.post(new ProbeEvent());
        check("listener removed mid-dispatch still runs in the current post",
                ownerCalls.equals(List.of("first", "second")));
        bus2.post(new ProbeEvent());
        check("removed listener does not run on the next post",
                ownerCalls.equals(List.of("first", "second", "first")));
    }

    // ====================== cancelable inheritance tests ========================

    static class SubProbeEvent extends ProbeEvent {
    }

    static final class RegistrySubscriber {
        final List<String> calls = new ArrayList<>();

        @SubscribeEvent
        public void onProbe(ProbeEvent event) {
            calls.add("anno");
        }
    }

    public static final class PublicAsmEvent extends ProbeEvent {
    }

    public static final class PublicAsmSubscriber {
        final List<String> calls = new ArrayList<>();

        @SubscribeEvent
        public void onProbe(PublicAsmEvent event) {
            calls.add("asm");
        }
    }

    private static void verifyCancelableInheritance() {
        System.out.println("  -- @Cancelable superclass-chain recognition");
        check("cancelable annotation inherited from superclass",
                new CancelableSubEvent().isCancelable());
        check("plain event is not cancelable", !new PlainProbeEvent().isCancelable());
        CancelableSubEvent inherited = new CancelableSubEvent();
        inherited.setCanceled(true);
        check("inherited cancelable event cancels successfully", inherited.isCanceled());
    }

    // ==================== ListenerList registry / engine / factory ====================

    private static int busId(EventBus bus) {
        try {
            java.lang.reflect.Field field = EventBus.class.getDeclaredField("busID");
            field.setAccessible(true);
            return field.getInt(bus);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void verifyListenerRegistry() {
        System.out.println("  -- ListenerList: per-event registry + parent chain");
        EventBus bus = new EventBus();
        bus.addListener(EventPriority.NORMAL, false, ProbeEvent.class, e -> {
        });
        RegistrySubscriber subscriber = new RegistrySubscriber();
        bus.register(subscriber);

        ListenerList list = new ProbeEvent().getListenerList();
        check("event exposes a non-null ListenerList", list != null);

        int id = busId(bus);
        check("registered listeners appear in the bus ListenerList",
                list.getListeners(id).length == 2);
        check("registry entries are IEventListener",
                list.getListeners(id)[0] instanceof IEventListener
                        && list.getListeners(id)[1] instanceof IEventListener);

        ListenerList subList = new SubProbeEvent().getListenerList();
        check("subclass list inherits the parent listener",
                subList.getListeners(id).length == 2);

        bus.unregister(subscriber);
        check("unregister removes the listener from the ListenerList",
                list.getListeners(id).length == 1);
    }

    private static void verifyEngineAndFactory() {
        System.out.println("  -- EventBusEngine classification + IEventListenerFactory path");
        EventBusEngine engine = new EventBusEngine();
        Type demoType = Type.getType("Lnet/demo/Mod;");
        Type mcType = Type.getType("Lnet/minecraft/Mod;");
        Type mojangType = Type.getType("Lcom/mojang/Mod;");
        check("engine accepts mod classes", engine.handlesClass(demoType));
        check("engine rejects vanilla classes",
                !engine.handlesClass(mcType) && !engine.handlesClass(mojangType));
        check("engine reports no pending ASM dispatcher without a generated wrapper",
                !engine.findASMEventDispatcher(demoType));
        check("engine leaves an unwrapped class node untouched",
                engine.processClass(new ClassNode(), demoType) == 0);

        ReflectionListenerFactory factory = new ReflectionListenerFactory();
        RegistrySubscriber subscriber = new RegistrySubscriber();
        Method method;
        IEventListener listener;
        try {
            method = RegistrySubscriber.class.getMethod("onProbe", ProbeEvent.class);
            listener = factory.create(method, subscriber);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        check("reflective factory produces an IEventListener", listener != null);
        listener.invoke(new ProbeEvent());
        check("reflective factory listener invokes the subscriber method",
                subscriber.calls.equals(List.of("anno")));
        String uniqueName = factory.getUniqueName(method);
        check("factory unique name carries class/method/param",
                uniqueName.contains("RegistrySubscriber") && uniqueName.contains("onProbe")
                        && uniqueName.contains("ProbeEvent"));

        NamedEventListener named = new NamedEventListener(listener, "probe-named");
        check("named wrapper reports the explicit name", "probe-named".equals(named.listenerName()));
        named.invoke(new ProbeEvent());
        check("named wrapper delegates to its delegate", subscriber.calls.size() == 2);

        // ASM wrapper generation: the factory emits a real wrapper class from ASM bytecode,
        // defines it through the dedicated ASM class loader, instantiates it and dispatches.
        AsmListenerFactory asmFactory = new AsmListenerFactory();
        PublicAsmSubscriber asmSubscriber = new PublicAsmSubscriber();
        Method asmMethod;
        IEventListener asmListener;
        try {
            asmMethod = PublicAsmSubscriber.class.getMethod("onProbe", PublicAsmEvent.class);
            asmListener = asmFactory.create(asmMethod, asmSubscriber);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        check("ASM factory produces an IEventListener", asmListener != null);
        Class<?> wrapperClass = asmListener == null ? null : asmListener.getClass();
        check("ASM wrapper class is generated and recorded",
                wrapperClass != null
                        && AsmListenerFactory.generatedWrapperClasses().contains(wrapperClass));
        check("ASM wrapper class implements IEventListener",
                wrapperClass != null && IEventListener.class.isAssignableFrom(wrapperClass));
        check("ASM wrapper is the generated bytecode class (not the reflective fallback)",
                wrapperClass != null && wrapperClass.getName().startsWith("__"));
        asmListener.invoke(new PublicAsmEvent());
        check("ASM wrapper dispatches to the subscriber method",
                asmSubscriber.calls.equals(List.of("asm")));

        Type subscriberType = Type.getType(PublicAsmSubscriber.class);
        check("engine finds the generated ASM dispatcher for the subscriber class",
                engine.findASMEventDispatcher(subscriberType));
        check("engine reports the built-wrapper flag for the subscriber class",
                engine.processClass(new ClassNode(), subscriberType) == 2);
    }

    public static void main(String[] args) {
        System.out.println("[platform-forge-eventbus-semantics] lifecycle/builder/dispatch self-test");
        verifyLifecycle();
        verifyTypeCheck();
        verifyExceptionHandler();
        verifySnapshot();
        verifyCancelableInheritance();
        verifyListenerRegistry();
        verifyEngineAndFactory();

        System.out.println("[platform-forge-eventbus-semantics] " + passed + " passed, "
                + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }
}

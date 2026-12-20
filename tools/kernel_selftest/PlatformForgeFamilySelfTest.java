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
import dev.puzzle.kernel.ClassTransformer;
import dev.puzzle.kernel.TransformStage;
import dev.puzzle.kernel.patch.PatchRule;
import dev.puzzle.kernel.patch.PatchRules;
import dev.puzzle.kernel.patch.ProvidedMember;
import dev.puzzle.kernel.spi.PlatformAdapter;
import dev.puzzle.kernel.spi.PlatformAdapters;
import dev.puzzle.kernel.spi.RegistryMode;
import dev.puzzle.platform.PlatformProfiles;
import dev.puzzle.platform.forge.ForgeProfile;
import dev.puzzle.platform.forge.family.FamilyProfile;
import dev.puzzle.platform.forge.family.FamilyProfileSpec;
import dev.puzzle.platform.forge.family.FamilyRuntime;
import dev.puzzle.platform.forge.family.ForgePlatformFamily;
import dev.puzzle.platform.forge.family.bridge.AccessChangeTable;
import dev.puzzle.platform.forge.family.bridge.AccessChangeTransformer;
import dev.puzzle.platform.forge.family.bridge.AccessTransformerBridge;
import dev.puzzle.platform.forge.family.bridge.SyntheticMemberBridge;
import dev.puzzle.platform.forge.family.lifecycle.BusKind;
import dev.puzzle.platform.forge.family.lifecycle.DualBus;
import dev.puzzle.platform.forge.family.lifecycle.Event;
import dev.puzzle.platform.forge.family.lifecycle.EventBus;
import dev.puzzle.platform.forge.family.lifecycle.EventPriority;
import dev.puzzle.platform.forge.family.lifecycle.LifecyclePhase;
import dev.puzzle.platform.forge.family.lifecycle.LifecyclePhaseEvent;
import dev.puzzle.platform.forge.family.lifecycle.Subscribe;
import dev.puzzle.platform.neoforge.NeoForgeProfile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class PlatformForgeFamilySelfTest {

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

    // ----- event model fixtures (section F) -----

    static class DispatchEvent extends Event {
        DispatchEvent() {
            super(true);
        }
    }

    static class SubDispatchEvent extends DispatchEvent {
    }

    interface MarkerEvent {
    }

    static class MarkedEvent extends Event implements MarkerEvent {
    }

    static class PlainEvent extends Event {
    }

    static class ResultEvent extends Event {
        ResultEvent() {
            super(true, true);
        }
    }

    static final List<String> STATIC_CALLS = new ArrayList<>();

    static final class AnnotatedSubscriber {
        final List<String> calls = new ArrayList<>();

        @Subscribe(priority = EventPriority.HIGH)
        void onHigh(DispatchEvent event) {
            calls.add("high-annotated");
        }

        @Subscribe(priority = EventPriority.LOWEST, receiveCancelled = true)
        void onLowest(DispatchEvent event) {
            calls.add("lowest-annotated");
            event.setCanceled(true);
        }

        @Subscribe
        void onPlain(PlainEvent event) {
            calls.add("plain-annotated");
        }

        void notAnnotated(DispatchEvent event) {
            calls.add("should-not-run");
        }

        @Subscribe
        static void onStatic(PlainEvent event) {
            STATIC_CALLS.add("static-annotated");
        }
    }

    public static void main(String[] args) {
        System.out.println("[platform-forge-family] P4 self-test");

        // --- A. family descriptor (locked MC 1.21.1 / Forge 52.x, STAGED) ---
        ForgePlatformFamily family = ForgePlatformFamily.instance();
        check("family instance present", family != null);
        check("id = forge", "forge".equals(family.id()));
        check("familyId = forge-family", "forge-family".equals(family.familyId()));
        check("mcVersion locked 1.21.1", "1.21.1".equals(family.mcVersion()));
        check("forge version line locked 52.x", "52.x".equals(family.forgeVersionLine()));
        check("jdk version locked 21", "21".equals(family.jdkVersion()));
        check("registryMode = STAGED", family.registryMode() == RegistryMode.STAGED);
        check("displayName carries version line",
                family.displayName().contains("1.21.1") && family.displayName().contains("52.x"));
        check("matches forge", family.matches("forge"));
        check("does not match neoforge", !family.matches("neoforge"));
        check("does not match null", !family.matches(null));
        check("pipeline stages non-empty (SPI default)", !family.pipelineStages().isEmpty());

        // Coexistence guarantee: the family descriptor is NOT registered into the adapter table.
        boolean registered = false;
        for (var adapter : PlatformAdapters.all()) {
            if (adapter instanceof ForgePlatformFamily) {
                registered = true;
            }
        }
        check("family descriptor not registered in PlatformAdapters", !registered);

        // --- B. synthetic-member bridge delegates to kernel.patch.PatchRules ---
        check("bridge ruleSet delegates to PatchRules.current()",
                SyntheticMemberBridge.ruleSet() == PatchRules.current());
        check("bridge rules mirror kernel rule count",
                SyntheticMemberBridge.rules().size() == PatchRules.current().rules().size());
        List<ClassTransformer> bridgeTransformers = SyntheticMemberBridge.transformers();
        check("bridge transformers mirror kernel transformer count",
                bridgeTransformers.size() == PatchRules.transformers().size());

        String bucketOwner = "net/minecraft/world/item/BucketItem";
        String bucketDesc = "()Lnet/minecraft/world/level/material/Fluid;";
        check("bridge covers Forge BucketItem.getFluid",
                SyntheticMemberBridge.covers("method", bucketOwner, "getFluid", bucketDesc));
        var bucketRule = SyntheticMemberBridge.ruleProviding("method", bucketOwner, "getFluid", bucketDesc);
        check("bridge resolves rule bucketitem-get-fluid",
                bucketRule.isPresent() && "bucketitem-get-fluid".equals(bucketRule.get().id()));
        check("bridge does not claim an unrelated member",
                SyntheticMemberBridge.ruleProviding("method", bucketOwner, "noSuchMember", "()V").isEmpty());

        List<ProvidedMember> members = SyntheticMemberBridge.providedMembers();
        check("bridge exposes non-empty provided-member list", !members.isEmpty());
        boolean membersResolvable = true;
        Set<String> bridgeIds = new HashSet<>();
        for (PatchRule rule : SyntheticMemberBridge.rules()) {
            bridgeIds.add(rule.id());
            for (ProvidedMember m : rule.provides()) {
                membersResolvable &= SyntheticMemberBridge.covers(m.kind(), m.owner(), m.name(), m.desc());
            }
        }
        check("every bridged member resolves via kernel rules", membersResolvable);

        Set<String> kernelIds = new HashSet<>();
        for (PatchRule rule : PatchRules.current().rules()) {
            kernelIds.add(rule.id());
        }
        check("bridge declares no rule ids of its own", bridgeIds.equals(kernelIds));

        List<PatchRule> kmRules = SyntheticMemberBridge.rulesForOwner("net.minecraft.client.KeyMapping");
        check("rulesForOwner finds the KeyMapping rule",
                kmRules.size() == 1 && "keymapping-forge-api".equals(kmRules.get(0).id()));
        check("rulesForOwner returns empty for unknown owner",
                SyntheticMemberBridge.rulesForOwner("com.example.Unknown").isEmpty());

        Map<String, Object> manifest = SyntheticMemberBridge.manifest();
        check("manifest mirrors kernel manifest",
                manifest.get("name").equals(SyntheticMemberBridge.ruleSet().name())
                        && manifest.get("rules") instanceof List<?> l
                        && l.size() == SyntheticMemberBridge.rules().size());
        check("manifest deterministic", manifest.toString().equals(SyntheticMemberBridge.manifest().toString()));

        // --- C. AT bridge parse/apply contract skeleton ---
        List<String> atLines = List.of(
                "# comment line",
                "// another comment",
                "public net.minecraft.world.entity.Entity field_xxx",
                "private net/minecraft/world/level/Level fld_junk ()I",
                "protected net.minecraft.world.entity.Entity",
                "",
                "package-private net.minecraft.world.entity.player.Player fld_default ()Lnet/minecraft/world/entity/player/Player;");
        AccessTransformerBridge.ParseResult parsed = AccessTransformerBridge.parse(atLines);
        check("AT: 4 valid entries parsed", parsed.entries().size() == 4);
        check("AT: comments/blank skipped with no diagnostics", parsed.ok());
        AccessTransformerBridge.AtEntry first = parsed.entries().get(0);
        check("AT: owner normalized to internal form",
                "net/minecraft/world/entity/Entity".equals(first.owner()));
        check("AT: member name kept", "field_xxx".equals(first.name()));
        check("AT: whole-class entry has empty name/desc",
                parsed.entries().get(2).name().isEmpty() && parsed.entries().get(2).desc().isEmpty());
        check("AT: public flag maps to Modifier.PUBLIC",
                first.access().flag() == Modifier.PUBLIC);
        check("AT: package-private flag maps to 0",
                parsed.entries().get(3).access().flag() == 0);

        List<String> badLines = List.of(
                "public",
                "bogus net.minecraft.world.entity.Entity",
                "private ");
        AccessTransformerBridge.ParseResult bad = AccessTransformerBridge.parse(badLines);
        check("AT: malformed lines collected as diagnostics",
                bad.entries().isEmpty() && bad.diagnostics().size() == 3);
        check("AT: parseLine rejects null", AccessTransformerBridge.parseLine(null) == null);
        check("AT: entries list is immutable",
                immutable(parsed.entries()));

        // --- D. dual bus: mod bus / game bus registration, phases, freeze ---
        DualBus buses = new DualBus();
        check("mod bus kind = MOD_BUS", buses.modBus().kind() == BusKind.MOD_BUS);
        check("game bus kind = GAME_BUS", buses.gameBus().kind() == BusKind.GAME_BUS);
        check("bus(MODE_BUS) routes to mod bus", buses.bus(BusKind.MOD_BUS) == buses.modBus());
        check("bus(GAME_BUS) routes to game bus", buses.bus(BusKind.GAME_BUS) == buses.gameBus());

        Object modInstance = new Object();
        Object playerSubscriber = new Object();
        buses.modBus().register(modInstance, "RegisterEvent");
        buses.gameBus().register(playerSubscriber, "PlayerInteractEvent", 10, true);
        check("mod bus holds 1 handler", buses.modBus().size() == 1);
        check("game bus holds 1 handler", buses.gameBus().size() == 1);
        check("mod bus resolves RegisterEvent handler",
                buses.modBus().handlersFor("RegisterEvent").size() == 1
                        && buses.modBus().handlersFor("RegisterEvent").get(0).subscriber() == modInstance);
        check("game bus resolves PlayerInteractEvent handler with priority",
                buses.gameBus().handlersFor("PlayerInteractEvent").size() == 1
                        && buses.gameBus().handlersFor("PlayerInteractEvent").get(0).priority() == 10
                        && buses.gameBus().handlersFor("PlayerInteractEvent").get(0).receiveCancelled());
        check("buses are disjoint: mod bus has no game event",
                buses.modBus().handlersFor("PlayerInteractEvent").isEmpty());
        check("buses are disjoint: game bus has no mod event",
                buses.gameBus().handlersFor("RegisterEvent").isEmpty());

        check("initial phase = CONSTRUCT", buses.phase() == LifecyclePhase.CONSTRUCT);
        buses.advanceTo(LifecyclePhase.REGISTRY);
        check("advanceTo REGISTRY accepted", buses.phase() == LifecyclePhase.REGISTRY);
        boolean backward = false;
        try {
            buses.advanceTo(LifecyclePhase.CONSTRUCT);
        } catch (IllegalStateException e) {
            backward = true;
        }
        check("phase cannot go backward", backward);
        check("REGISTRY is after CONSTRUCT", LifecyclePhase.REGISTRY.isAfter(LifecyclePhase.CONSTRUCT));
        check("phase order follows declaration",
                LifecyclePhase.CONSTRUCT.order() < LifecyclePhase.COMPLETE.order());

        buses.freezeAll();
        check("freezeAll freezes both buses", buses.allFrozen());
        boolean modFrozenReject = false;
        boolean gameFrozenReject = false;
        try {
            buses.modBus().register(new Object(), "UnregisteredEvent");
        } catch (IllegalStateException e) {
            modFrozenReject = true;
        }
        try {
            buses.gameBus().register(new Object(), "UnregisteredGameEvent");
        } catch (IllegalStateException e) {
            gameFrozenReject = true;
        }
        check("frozen mod bus rejects registration", modFrozenReject);
        check("frozen game bus rejects registration", gameFrozenReject);

        // --- E. RegistryService staged/frozen snapshot model ---
        RegistryServiceHolder.verify();

        // --- F. event dispatch semantics (P4 phase C) ---
        verifyEventDispatch();
        verifyForgeBusResultSemantics();
        verifyModListSpi();
        verifyModBusLifecycle();

        // --- G. AT access-change table + ACCESS-stage transformer (P4 phase B) ---
        verifyAccessTransformer();

        // --- H. platform-forge / platform-neoforge profiles (P4 phase H) ---
        verifyProfiles();

        System.out.println("[platform-forge-family] " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ===================== E helper wrapper kept separate for readability =====================

    private static final class RegistryServiceHolder {
        static void verify() {
            dev.puzzle.platform.forge.family.registry.RegistryService<String> registry =
                    new dev.puzzle.platform.forge.family.registry.RegistryService<>(RegistryMode.STAGED);
            check("registry mode = STAGED", registry.mode() == RegistryMode.STAGED);
            registry.register("items", "probe_item", "value-a");
            registry.register("items", "probe_block", "value-b");
            registry.register("blocks", "probe_block", "value-c");
            check("staged registrations counted", registry.size() == 3);
            check("lookup finds staged entry",
                    registry.lookup("items", "probe_item").isPresent()
                            && "value-a".equals(registry.lookup("items", "probe_item").get().value()));
            check("snapshot empty before freeze", registry.snapshot().isEmpty());

            registry.freeze();
            check("registry frozen", registry.isFrozen());
            var snapshot = registry.snapshot();
            check("snapshot holds all staged entries", snapshot.size() == 3);
            check("snapshot preserves declaration order",
                    "probe_item".equals(snapshot.get(0).id())
                            && "probe_block".equals(snapshot.get(1).id())
                            && "probe_block".equals(snapshot.get(2).id()));
            check("snapshot is immutable", immutable(snapshot));
            boolean frozenReject = false;
            try {
                registry.register("items", "late_item", "value-d");
            } catch (IllegalStateException e) {
                frozenReject = true;
            }
            check("post-freeze registration rejected", frozenReject);
            check("lookup still works after freeze",
                    registry.lookup("blocks", "probe_block").isPresent());
            registry.freeze();
            check("second freeze idempotent", registry.snapshot().size() == 3);
        }
    }

    // ===================== F. event dispatch =====================

    private static void verifyEventDispatch() {
        // priorities: HIGHEST(200) first .. MONITOR(-300) last; higher number runs first
        check("EventPriority.HIGHEST weight 200", EventPriority.HIGHEST.weight() == 200);
        check("EventPriority.MONITOR weight -300", EventPriority.MONITOR.weight() == -300);
        check("EventPriority.nearest(95) = HIGH", EventPriority.nearest(95) == EventPriority.HIGH);
        check("EventPriority.NORMAL weight 0", EventPriority.NORMAL.weight() == 0);

        DualBus dual = new DualBus();
        EventBus game = dual.gameBus();
        List<String> order = new ArrayList<>();
        game.register((Consumer<Event>) e -> order.add("low"), "DispatchEvent", EventPriority.LOW.weight(), false);
        game.register((Consumer<Event>) e -> order.add("highest"), "DispatchEvent", EventPriority.HIGHEST.weight(), false);
        game.register((Consumer<Event>) e -> order.add("normal-1"), "DispatchEvent", EventPriority.NORMAL.weight(), false);
        game.register((Consumer<Event>) e -> order.add("normal-2"), "DispatchEvent", EventPriority.NORMAL.weight(), false);
        game.register((Consumer<Event>) e -> {
            order.add("lowest-cancel");
            e.setCanceled(true);
        }, "DispatchEvent", EventPriority.LOWEST.weight(), true);
        game.register((Consumer<Event>) e -> order.add("monitor-skip"), "DispatchEvent", EventPriority.MONITOR.weight(), false);
        game.register((Consumer<Event>) e -> order.add("monitor-recv"), "DispatchEvent", EventPriority.MONITOR.weight(), true);

        DispatchEvent event = new DispatchEvent();
        boolean canceled = game.post(event);
        check("post returns canceled state (true)", canceled && event.isCanceled());
        check("handlers run HIGHEST -> NORMAL -> LOW -> LOWEST -> MONITOR",
                List.of("highest", "normal-1", "normal-2", "low", "lowest-cancel", "monitor-recv").equals(order));
        check("cancelled non-receiving MONITOR handler skipped", !order.contains("monitor-skip"));
        check("same-priority handlers keep registration order",
                order.indexOf("normal-1") < order.indexOf("normal-2"));

        List<String> uncanceled = new ArrayList<>();
        EventBus fresh = new EventBus(BusKind.GAME_BUS);
        fresh.register((Consumer<Event>) e -> uncanceled.add("run"), "PlainEvent");
        PlainEvent plain = new PlainEvent();
        check("post returns false for uncancelled event", !fresh.post(plain) && !plain.isCanceled());
        check("plain handler invoked once", uncanceled.size() == 1 && "run".equals(uncanceled.get(0)));
        boolean cancelRejected = false;
        try {
            plain.setCanceled(true);
        } catch (UnsupportedOperationException e) {
            cancelRejected = true;
        }
        check("non-cancelable event rejects setCanceled", cancelRejected);

        ResultEvent resultEvent = new ResultEvent();
        check("result event hasResult", resultEvent.hasResult() && resultEvent.getResult() == Event.Result.DEFAULT);
        resultEvent.setResult(Event.Result.ALLOW);
        check("result event stores ALLOW", resultEvent.getResult() == Event.Result.ALLOW);
        boolean resultRejected = false;
        try {
            plain.getResult();
        } catch (UnsupportedOperationException e) {
            resultRejected = true;
        }
        check("no-result event rejects getResult", resultRejected);

        // hierarchy matching: superclass token + interface token + FQN token + simple-name token
        EventBus hierarchy = new EventBus(BusKind.GAME_BUS);
        List<String> hits = new ArrayList<>();
        hierarchy.register((Consumer<Event>) e -> hits.add("super-simple"), "DispatchEvent");
        hierarchy.register((Consumer<Event>) e -> hits.add("marker-interface"), "PlatformForgeFamilySelfTest$MarkerEvent");
        hierarchy.register((Consumer<Event>) e -> hits.add("marked-simple"), "MarkedEvent");
        hierarchy.register((Consumer<Event>) e -> hits.add("unrelated"), "PlainEvent");
        hierarchy.post(new SubDispatchEvent());
        check("subclass event matches superclass handler", hits.contains("super-simple"));
        check("unrelated event type not invoked", !hits.contains("unrelated"));
        hits.clear();
        hierarchy.post(new MarkedEvent());
        check("interface token matches implemented interface",
                hits.contains("marker-interface") && hits.contains("marked-simple"));

        // annotated reflection registration
        STATIC_CALLS.clear();
        AnnotatedSubscriber subscriber = new AnnotatedSubscriber();
        EventBus annotated = new EventBus(BusKind.GAME_BUS);
        int instanceHandlers = annotated.registerAnnotated(subscriber);
        int staticHandlers = annotated.registerAnnotatedClass(AnnotatedSubscriber.class);
        check("registerAnnotated registers 3 methods", instanceHandlers == 3);
        check("registerAnnotatedClass registers 1 static method", staticHandlers == 1);
        check("annotated handlers counted", annotated.size() == 4);
        boolean annotatedCanceled = annotated.post(new PlainEvent());
        check("annotated plain handler invoked (instance + static)",
                !annotatedCanceled
                        && List.of("plain-annotated").equals(subscriber.calls)
                        && List.of("static-annotated").equals(STATIC_CALLS));
        subscriber.calls.clear();
        DispatchEvent dispatch = new DispatchEvent();
        boolean annotatedResult = annotated.post(dispatch);
        check("annotated dispatch priority HIGH before LOWEST",
                List.of("high-annotated", "lowest-annotated").equals(subscriber.calls));
        check("annotated receiveCancelled handler can cancel", annotatedResult && dispatch.isCanceled());
        check("non-annotated method never invoked", !subscriber.calls.contains("should-not-run"));
        check("unregister removes subscriber handlers", annotated.unregister(subscriber) == 3 && annotated.size() == 1);
        subscriber.calls.clear();
        annotated.post(new DispatchEvent());
        check("unregistered subscriber no longer invoked", subscriber.calls.isEmpty());

        // exception isolation
        EventBus faulty = new EventBus(BusKind.GAME_BUS);
        List<Throwable> failures = new ArrayList<>();
        faulty.setExceptionHandler((BiConsumer<EventBus.Handler, Throwable>) (h, t) -> failures.add(t));
        List<String> after = new ArrayList<>();
        faulty.register((Consumer<Event>) e -> {
            throw new IllegalStateException("boom");
        }, "PlainEvent", EventPriority.HIGHEST.weight(), false);
        faulty.register((Consumer<Event>) e -> after.add("survivor"), "PlainEvent");
        check("handler exception does not abort dispatch",
                !faulty.post(new PlainEvent()) && List.of("survivor").equals(after));
        check("handler exception reported to exception handler",
                failures.size() == 1 && failures.get(0) instanceof IllegalStateException);

        // lifecycle phase events go to the mod bus only
        DualBus lifecycle = new DualBus();
        List<String> modPhases = new ArrayList<>();
        List<String> gamePhases = new ArrayList<>();
        lifecycle.modBus().register((Consumer<Event>) e -> {
            LifecyclePhaseEvent phaseEvent = (LifecyclePhaseEvent) e;
            modPhases.add(phaseEvent.previous() + "->" + phaseEvent.current() + "@" + lifecycle.phase());
        }, "LifecyclePhaseEvent");
        lifecycle.gameBus().register((Consumer<Event>) e -> gamePhases.add("game"), "LifecyclePhaseEvent");
        lifecycle.advanceTo(LifecyclePhase.REGISTRY);
        lifecycle.advanceTo(LifecyclePhase.COMPLETE);
        check("advanceTo posts LifecyclePhaseEvent on mod bus in order",
                List.of("CONSTRUCT->REGISTRY@REGISTRY", "REGISTRY->COMPLETE@COMPLETE").equals(modPhases));
        check("lifecycle phase events never reach the game bus", gamePhases.isEmpty());
        check("phase events are not cancelable",
                new LifecyclePhaseEvent(LifecyclePhase.CONSTRUCT, LifecyclePhase.REGISTRY).isCancelable() == false);
    }

    // ===================== F2. forge-shim bus result/cancel semantics =====================

    @net.minecraftforge.eventbus.api.Event.HasResult
    static final class ForgeResultEvent extends net.minecraftforge.eventbus.api.Event {
    }

    @net.minecraftforge.eventbus.api.Cancelable
    static final class ForgeCancelableEvent extends net.minecraftforge.eventbus.api.Event {
    }

    static final class ForgePlainEvent extends net.minecraftforge.eventbus.api.Event {
    }

    /**
     * Forge eventbus 6.2.x semantics (verified against eventbus-6.2.33.jar: {@code EventBusEngine}
     * holds no {@code Result} reference). The bus never merges DENY/ALLOW across listeners; each
     * listener reads and writes the mutable result field, and the consumer's {@code getResult()}
     * reads whatever the last listener wrote.
     */
    private static void verifyForgeBusResultSemantics() {
        net.minecraftforge.eventbus.EventBus bus = new net.minecraftforge.eventbus.EventBus();
        List<net.minecraftforge.eventbus.api.Event.Result> writes = new ArrayList<>();
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGH, false, ForgeResultEvent.class,
                e -> {
                    e.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
                    writes.add(net.minecraftforge.eventbus.api.Event.Result.DENY);
                });
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, ForgeResultEvent.class,
                e -> {
                    e.setResult(net.minecraftforge.eventbus.api.Event.Result.ALLOW);
                    writes.add(net.minecraftforge.eventbus.api.Event.Result.ALLOW);
                });
        ForgeResultEvent event = new ForgeResultEvent();
        check("forge bus: post returns false for non-cancelable", !bus.post(event));
        check("forge bus: listeners run HIGH then NORMAL",
                writes.equals(List.of(net.minecraftforge.eventbus.api.Event.Result.DENY,
                        net.minecraftforge.eventbus.api.Event.Result.ALLOW)));
        check("forge bus: result is last-written (no cross-listener merge)",
                event.getResult() == net.minecraftforge.eventbus.api.Event.Result.ALLOW);
        check("forge bus: consumer reads stored result via isAllowed", event.getResult().isAllowed());

        net.minecraftforge.eventbus.EventBus cancelBus = new net.minecraftforge.eventbus.EventBus();
        List<String> calls = new ArrayList<>();
        cancelBus.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGHEST, true,
                ForgeCancelableEvent.class, e -> { e.setCanceled(true); calls.add("canceler"); });
        cancelBus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false,
                ForgeCancelableEvent.class, e -> calls.add("skipped"));
        cancelBus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, true,
                ForgeCancelableEvent.class, e -> calls.add("receiving"));
        boolean canceled = cancelBus.post(new ForgeCancelableEvent());
        check("forge bus: post returns canceled", canceled);
        check("forge bus: canceled non-receiving listener skipped",
                List.of("canceler", "receiving").equals(calls));

        boolean rejected = false;
        try {
            new ForgePlainEvent().setCanceled(true);
        } catch (UnsupportedOperationException e) {
            rejected = true;
        }
        check("forge bus: non-cancelable event rejects setCanceled", rejected);

        // FMLClientSetupEvent.enqueueWork: in the headless self-test there is no Minecraft
        // instance, so the supplier runs inline and the future is already completed; a failing
        // supplier must complete exceptionally rather than throw out of enqueueWork.
        net.minecraftforge.fml.ModContainer container =
                new net.minecraftforge.fml.ModContainer("probe",
                        new net.minecraftforge.eventbus.EventBus());
        net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent setup =
                new net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent(container);
        java.util.concurrent.CompletableFuture<Integer> ok = setup.enqueueWork(() -> 42);
        check("enqueueWork inline completes with value",
                ok.isDone() && !ok.isCompletedExceptionally() && ok.join() == 42);
        java.util.concurrent.CompletableFuture<Void> bad = setup.enqueueWork(
                () -> { throw new IllegalStateException("boom"); });
        check("enqueueWork exceptional completes exceptionally",
                bad.isDone() && bad.isCompletedExceptionally());
    }

    // ===================== FML ModList SPI snapshots =====================

    private static void verifyModListSpi() {
        System.out.println("  -- ModList mod-file / scan-data snapshots (FML SPI)");
        net.minecraftforge.fml.ModList.primeMetadata("r14c-probe", "R14C Probe", "2.3.4",
                "scan-data probe");
        net.minecraftforge.fml.ModList.register("r14c-probe");
        net.minecraftforge.fml.ModList list = net.minecraftforge.fml.ModList.get();

        List<Object> files = list.getModFiles();
        check("ModList exposes a file per registered mod", files.stream().anyMatch(file ->
                file instanceof net.minecraftforge.fml.ModList.ModFileInfoSnapshot snap
                        && "r14c-probe".equals(snap.getMods().get(0).getModId())));

        Object file = list.getModFileById("r14c-probe");
        check("getModFileById returns the owning file",
                file instanceof net.minecraftforge.fml.ModList.ModFileInfoSnapshot);
        if (file instanceof net.minecraftforge.fml.ModList.ModFileInfoSnapshot snap) {
            check("file snapshot carries display name",
                    "R14C Probe".equals(snap.getMods().get(0).getDisplayName()));
            check("file snapshot carries version", "2.3.4".equals(snap.versionString()));
            check("file snapshot carries description",
                    "scan-data probe".equals(snap.getMods().get(0).getDescription()));
        }
        check("getModFileById misses an unknown mod", list.getModFileById("no-such-mod") == null);

        List<Object> scanData = list.getAllScanData();
        check("ModList exposes scan data", !scanData.isEmpty());
        check("scan data references the registered mod file", scanData.stream().anyMatch(entry ->
                entry instanceof net.minecraftforge.fml.ModList.ModFileScanDataSnapshot snap
                        && snap.getIModInfoData().stream().anyMatch(owned ->
                                "r14c-probe".equals(owned.getMods().get(0).getModId()))));

        List<String> mapped = list.applyForEachModFile(
                owned -> ((net.minecraftforge.fml.ModList.ModFileInfoSnapshot) owned).getMods()
                        .get(0).getModId()).toList();
        check("applyForEachModFile maps registered files", mapped.contains("r14c-probe"));

        List<String> iterated = new ArrayList<>();
        list.forEachModFile(owned -> iterated.add(
                ((net.minecraftforge.fml.ModList.ModFileInfoSnapshot) owned).getMods().get(0).getModId()));
        check("forEachModFile visits registered files", iterated.contains("r14c-probe"));

        // Scan-data: reflection-discovered annotated subscriber method and class populate the
        // annotations/classes sets (reference: ModFileScanData after jar scanning).
        net.minecraftforge.fml.ModList.scanModClass("r14c-probe", ScanProbeSubscriber.class);
        List<Object> rescan = list.getAllScanData();
        check("scan data carries the discovered subscriber annotation", rescan.stream().anyMatch(entry ->
                entry instanceof net.minecraftforge.fml.ModList.ModFileScanDataSnapshot snap
                        && snap.getAnnotations().stream().anyMatch(a ->
                                "onProbe".equals(a.memberName())
                                        && a.annotationType().equals(
                                                net.minecraftforge.eventbus.api.SubscribeEvent.class.getName()))));
        check("scan data carries the discovered subscriber class", rescan.stream().anyMatch(entry ->
                entry instanceof net.minecraftforge.fml.ModList.ModFileScanDataSnapshot snap
                        && snap.getClasses().stream().anyMatch(c ->
                                ScanProbeSubscriber.class.getName().equals(c.clazz()))));
        check("scan annotation records the method target and values", rescan.stream().anyMatch(entry ->
                entry instanceof net.minecraftforge.fml.ModList.ModFileScanDataSnapshot snap
                        && snap.getAnnotations().stream().anyMatch(a ->
                                a.targetType() == java.lang.annotation.ElementType.METHOD
                                        && a.annotationData().containsKey("priority"))));
    }

    // ===================== FML mod-bus shutdown/start lifecycle =====================

    static class LifecycleProbeEvent extends net.minecraftforge.eventbus.api.Event {
    }

    static final class ScanProbeSubscriber {
        final List<String> calls = new ArrayList<>();

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public void onProbe(net.minecraftforge.eventbus.api.Event event) {
            calls.add("scan");
        }
    }

    private static void verifyModBusLifecycle() {
        System.out.println("  -- mod bus shutdown/start wired to the FML load-complete stage");
        String modId = "r15c-lifecycle-probe";
        net.minecraftforge.fml.ModContainer container = net.minecraftforge.fml.ModList.register(modId);
        net.minecraftforge.eventbus.EventBus bus = new net.minecraftforge.eventbus.EventBus();
        container.setEventBus(bus);
        List<String> calls = new ArrayList<>();
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false,
                LifecycleProbeEvent.class, e -> calls.add("open"));

        check("open mod bus dispatches before the lifecycle stage",
                bus.post(new LifecycleProbeEvent()) == false && calls.equals(List.of("open")));

        // Load-complete stage hook shuts every mod bus: future posts are dropped (return false,
        // no listener runs); the shared game bus is not shut here.
        net.minecraftforge.fml.event.lifecycle.ForgeLifecycleDriver.shutdownModBuses();
        boolean dropped = !bus.post(new LifecycleProbeEvent());
        check("shut mod bus drops post after the lifecycle stage", dropped);
        check("shut mod bus invokes no further listener", calls.size() == 1);

        // Recovery / test re-entry hook re-opens the mod bus and dispatch resumes.
        net.minecraftforge.fml.event.lifecycle.ForgeLifecycleDriver.resumeModBuses();
        check("restarted mod bus dispatches again",
                bus.post(new LifecycleProbeEvent()) == false && calls.size() == 2);
    }

    // ===================== G. AT access-change table + transformer =====================

    private static void verifyAccessTransformer() {
        // real Forge AT syntax: trailing comment + compact name(desc) token + -f suffix
        AccessTransformerBridge.AtEntry compact = AccessTransformerBridge.parseLine(
                "public net.minecraft.world.Foo bar(Ljava/lang/String;)V # comment");
        check("AT compact method token parsed",
                compact != null && "bar".equals(compact.name())
                        && "(Ljava/lang/String;)V".equals(compact.desc()) && compact.isMethodEntry());
        AccessTransformerBridge.AtEntry withSuffix = AccessTransformerBridge.parseLine("public-f test.Target secret");
        check("AT public-f suffix parsed",
                withSuffix != null && withSuffix.access() == AccessTransformerBridge.Access.PUBLIC
                        && withSuffix.removeFinal() && !withSuffix.addFinal());
        AccessTransformerBridge.AtEntry classSuffix = AccessTransformerBridge.parseLine("protected-f test.Target");
        check("AT class entry with -f parsed",
                classSuffix != null && classSuffix.isClassEntry() && classSuffix.removeFinal());
        AccessTransformerBridge.AtEntry addFinal = AccessTransformerBridge.parseLine("public+f test.Target flag");
        check("AT +f suffix parsed", addFinal != null && addFinal.addFinal() && !addFinal.removeFinal());
        AccessTransformerBridge.AtEntry ctor = AccessTransformerBridge.parseLine("public test.Target <init>()V");
        check("AT constructor entry parsed",
                ctor != null && "<init>".equals(ctor.name()) && "()V".equals(ctor.desc()));

        List<String> lines = List.of(
                "public-f test.Target",
                "public-f test.Target secret",
                "public-f test.Target hidden()V",
                "public test.Target <init>()V",
                "private-f test.Target other",
                "public test.Other missing",
                "default test.Target ignored");
        AccessChangeTable table = AccessChangeTable.fromAtLines(lines);
        check("table targets 2 classes", table.size() == 2 && table.entryCount() == 6);
        check("table targets immutable",
                throwsUnsupported(() -> table.targets().add("x")));
        check("table hasRulesFor accepts dotted and internal names",
                table.hasRulesFor("test.Target") && table.hasRulesFor("test/Target")
                        && !table.hasRulesFor("test.Untouched"));
        AccessChangeTable.OwnerRules target = table.rulesFor("test.Target");
        check("class rules: widen + remove final",
                target != null && target.widenClass() && target.removeFinalClass());
        var secret = target.fieldChange("secret");
        check("field rule public-f: widen + remove final",
                secret != null && secret.widen() && secret.removeFinal());
        var other = target.fieldChange("other");
        check("field rule private-f: only final removal (never narrows)",
                other != null && !other.widen() && other.removeFinal());
        check("package-private entry without flags ignored", target.fieldChange("ignored") == null);
        var hidden = target.methodChange("hidden", "()V");
        check("method rule public-f: widen + remove final", hidden != null && hidden.widen() && hidden.removeFinal());
        check("method rule is descriptor-exact", target.methodChange("hidden", "(I)V") == null);
        var init = target.methodChange("<init>", "()V");
        check("constructor rule public: widen", init != null && init.widen());

        // bytecode application
        byte[] sample = sampleTargetClass();
        AccessChangeTransformer transformer = new AccessChangeTransformer(table);
        check("transformer stage = ACCESS", transformer.stage() == TransformStage.ACCESS);
        check("transformer priority = 100", transformer.priority() == 100);
        check("transformer owner = platform:forge-family", "platform:forge-family".equals(transformer.owner()));
        check("transformer name = access-transformer", "access-transformer".equals(transformer.name()));
        check("appliesTo uses dotted/internal names",
                transformer.appliesTo("test.Target") && transformer.appliesTo("test/Target")
                        && !transformer.appliesTo("test.Untouched"));
        byte[] untouchedBytes = sampleTargetClass();
        check("untouched class returned unchanged (same reference)",
                transformer.transform("test.Untouched", untouchedBytes) == untouchedBytes);

        byte[] out = transformer.transform("test/Target", sample);
        ClassNode node = readClass(out);
        check("class widened to public", (node.access & Opcodes.ACC_PUBLIC) != 0);
        check("class ACC_FINAL removed", (node.access & Opcodes.ACC_FINAL) == 0);
        FieldNode secretField = field(node, "secret");
        check("field secret widened to public", secretField != null
                && (secretField.access & Opcodes.ACC_PUBLIC) != 0
                && (secretField.access & Opcodes.ACC_PRIVATE) == 0);
        check("field secret ACC_FINAL removed", secretField != null
                && (secretField.access & Opcodes.ACC_FINAL) == 0);
        FieldNode otherField = field(node, "other");
        check("field other stays private, ACC_FINAL removed", otherField != null
                && (otherField.access & Opcodes.ACC_PUBLIC) == 0
                && (otherField.access & Opcodes.ACC_PRIVATE) != 0
                && (otherField.access & Opcodes.ACC_FINAL) == 0);
        FieldNode untouchedField = field(node, "untouched");
        check("unlisted field untouched", untouchedField != null
                && untouchedField.access == (Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL));
        MethodNode hiddenMethod = method(node, "hidden", "()V");
        check("method hidden widened + final removed", hiddenMethod != null
                && (hiddenMethod.access & Opcodes.ACC_PUBLIC) != 0
                && (hiddenMethod.access & Opcodes.ACC_FINAL) == 0);
        MethodNode ctorMethod = method(node, "<init>", "()V");
        check("constructor widened to public",
                ctorMethod != null && (ctorMethod.access & Opcodes.ACC_PUBLIC) != 0);
        byte[] again = transformer.transform("test.Target", out);
        check("transform is idempotent", Arrays.equals(out, again));

        // real Forge-family resources: opt-in transformer built from the bundled AT
        check("family runtime access opt-in default off", !FamilyRuntime.accessTransformersEnabled());
        AccessChangeTable bundled = FamilyRuntime.bundledAtTable();
        check("bundled AT table parsed (>= 100 classes)", bundled.size() >= 100);
        AccessChangeTable.OwnerRules options = bundled.rulesFor("net/minecraft/client/Options");
        check("bundled AT covers Options.keyMappings (public-f)",
                options != null && options.fieldChange("keyMappings") != null
                        && options.fieldChange("keyMappings").widen()
                        && options.fieldChange("keyMappings").removeFinal());
        AccessChangeTransformer runtimeTransformer = FamilyRuntime.accessTransformer();
        check("runtime transformer applies to bundled target",
                runtimeTransformer.appliesTo("net.minecraft.client.Options")
                        && runtimeTransformer.stage() == TransformStage.ACCESS);
        check("runtime transformer owner = platform:forge-family",
                "platform:forge-family".equals(runtimeTransformer.owner()));
    }

    private static byte[] sampleTargetClass() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, "test/Target", null,
                "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "secret", "I", null, null).visitEnd();
        cw.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "other", "I", null, null).visitEnd();
        cw.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "untouched", "I", null, null).visitEnd();
        var ctor = cw.visitMethod(Opcodes.ACC_PRIVATE, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(1, 1);
        ctor.visitEnd();
        var hidden = cw.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "hidden", "()V", null, null);
        hidden.visitCode();
        hidden.visitInsn(Opcodes.RETURN);
        hidden.visitMaxs(0, 1);
        hidden.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static ClassNode readClass(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static FieldNode field(ClassNode node, String name) {
        for (FieldNode f : node.fields) {
            if (f.name.equals(name)) {
                return f;
            }
        }
        return null;
    }

    private static MethodNode method(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) {
            if (m.name.equals(name) && m.desc.equals(desc)) {
                return m;
            }
        }
        return null;
    }

    // ===================== H. profiles =====================

    private static void verifyProfiles() {
        FamilyProfile forge = ForgeProfile.instance();
        FamilyProfile neo = NeoForgeProfile.instance();
        check("Forge profile id = forge", "forge".equals(forge.id()) && forge.matches("forge"));
        check("Forge profile loader line 52.x", "52.x".equals(forge.loaderVersionLine()));
        check("Forge profile descriptor META-INF/mods.toml",
                "META-INF/mods.toml".equals(forge.descriptorFile()));
        check("Forge profile api package net.minecraftforge", "net.minecraftforge".equals(forge.apiPackage()));
        check("Forge profile subscribe annotation",
                "net.minecraftforge.eventbus.api.SubscribeEvent".equals(forge.subscribeAnnotation()));
        check("Forge profile inherits family and MC line",
                forge.family() == ForgePlatformFamily.instance()
                        && "forge-family".equals(forge.familyId()) && "1.21.1".equals(forge.mcVersion()));
        check("Forge profile STAGED registry mode", forge.registryMode() == RegistryMode.STAGED);
        check("Forge profile does not match neoforge", !forge.matches("neoforge") && !forge.matches(null));

        check("NeoForge profile id = neoforge", "neoforge".equals(neo.id()) && neo.matches("neoforge"));
        check("NeoForge profile loader line 21.1.x", "21.1.x".equals(neo.loaderVersionLine()));
        check("NeoForge profile descriptor META-INF/neoforge.mods.toml",
                "META-INF/neoforge.mods.toml".equals(neo.descriptorFile()));
        check("NeoForge profile api package net.neoforged", "net.neoforged".equals(neo.apiPackage()));
        check("NeoForge profile subscribe annotation",
                "net.neoforged.bus.api.SubscribeEvent".equals(neo.subscribeAnnotation()));
        check("profiles are distinct and share the family", forge != neo
                && neo.family() == forge.family());
        check("profile display names carry version lines",
                forge.displayName().contains("52.x") && neo.displayName().contains("21.1.x"));

        check("Forge profile carries one default transformer", forge.defaultTransformers().size() == 1);
        ClassTransformer profileTransformer = forge.defaultTransformers().get(0);
        check("profile default transformer is ACCESS AccessChangeTransformer",
                profileTransformer instanceof AccessChangeTransformer
                        && profileTransformer.stage() == TransformStage.ACCESS
                        && "platform:forge-family".equals(profileTransformer.owner())
                        && profileTransformer.appliesTo("net.minecraft.client.Options"));
        check("profile AT table non-empty", forge.accessChangeTable().size() >= 100);
        check("NeoForge profile transformer also resolves bundled AT",
                neo.defaultTransformers().size() == 1
                        && neo.defaultTransformers().get(0).appliesTo("net.minecraft.client.Options"));

        boolean badSpec = false;
        try {
            new FamilyProfileSpec("x", "x", "", "1", "d", "a", "/r");
        } catch (IllegalArgumentException expected) {
            badSpec = true;
        }
        check("profile spec rejects blank fields", badSpec);
        boolean badAt = false;
        try {
            new FamilyProfileSpec("x", "x", "p", "1", "d", "a", "relative.cfg");
        } catch (IllegalArgumentException expected) {
            badAt = true;
        }
        check("profile spec requires absolute AT resource", badAt);

        // opt-in assembly: nothing registered until explicitly enabled / registered
        check("profiles not registered by default", PlatformAdapters.byId("forge").isEmpty()
                && PlatformAdapters.byId("neoforge").isEmpty());
        check("PlatformProfiles.registrationEnabled default off", !PlatformProfiles.registrationEnabled());
        check("registerIfEnabled is a no-op without the property", !PlatformProfiles.registerIfEnabled()
                && PlatformAdapters.byId("forge").isEmpty());
        check("PlatformProfiles.profiles lists both profiles",
                PlatformProfiles.profiles().size() == 2
                        && PlatformProfiles.profiles().get(0) instanceof ForgeProfile
                        && PlatformProfiles.profiles().get(1) instanceof NeoForgeProfile);
        PlatformProfiles.register();
        PlatformAdapter registeredForge = PlatformAdapters.byId("forge").orElse(null);
        PlatformAdapter registeredNeo = PlatformAdapters.byId("neoforge").orElse(null);
        check("register() publishes Forge profile", registeredForge == ForgeProfile.instance());
        check("register() publishes NeoForge profile", registeredNeo == NeoForgeProfile.instance());
        PlatformProfiles.register();
        check("register() is idempotent", PlatformAdapters.byId("forge").orElse(null) == ForgeProfile.instance());
        check("registered profiles expose STAGED timing",
                PlatformAdapters.byId("forge").get().registryMode() == RegistryMode.STAGED
                        && PlatformAdapters.byId("neoforge").get().registryMode() == RegistryMode.STAGED);
    }

    private static boolean throwsUnsupported(Runnable action) {
        try {
            action.run();
            return false;
        } catch (UnsupportedOperationException expected) {
            return true;
        }
    }

    private static boolean immutable(List<?> list) {
        try {
            list.add(null);
            return false;
        } catch (UnsupportedOperationException e) {
            return true;
        }
    }

    private PlatformForgeFamilySelfTest() {
    }
}

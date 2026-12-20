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
package dev.architectury.registry.registries;

import dev.puzzle.platform.forge.family.registry.RegistryService;
import net.minecraftforge.registries.ForgeRegistryBridge;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Landing replay for Architectury deferred-entry listeners (round14-A).
 *
 * <p>{@link VanillaBackedRegistrar#listen(net.minecraft.resources.ResourceLocation, java.util.function.Consumer)}
 * called before the entry resolves stores the listener as pending. When the shared family
 * {@code RegistryService} later lands the entry through its {@code LandingHandler}, this wrapper
 * runs the original handler first (the real "write into the platform registry" step) and then
 * replays the accepted value to every pending listener of the matching registrar/id.</p>
 *
 * <p>Idempotent and self-healing: {@link #track(VanillaBackedRegistrar)} installs the wrapper in
 * front of whatever handler is currently installed on {@link ForgeRegistryBridge#service()},
 * re-wraps when the service instance is swapped ({@code resetForTests()}) or when another handler
 * replaced the wrapper. The original handler is always preserved as the delegate.</p>
 */
final class LandingReplay {

    private static final List<VanillaBackedRegistrar<?>> REGISTRARS = new CopyOnWriteArrayList<>();

    private LandingReplay() {
    }

    /** Track a registrar and make sure the shared service's landing handler replays to it. */
    static synchronized void track(VanillaBackedRegistrar<?> registrar) {
        if (registrar != null && !REGISTRARS.contains(registrar)) {
            REGISTRARS.add(registrar);
        }
        RegistryService<Object> service = ForgeRegistryBridge.service();
        RegistryService.LandingHandler<Object> current = service.landingHandler();
        if (!(current instanceof ReplayHandler)) {
            service.setLandingHandler(new ReplayHandler(current));
        }
    }

    /** Number of registrars currently tracked (diagnostics/self-test). */
    static int trackedRegistrars() {
        return REGISTRARS.size();
    }

    /** Whether the shared service currently routes landings through the replay wrapper. */
    static boolean installed() {
        return ForgeRegistryBridge.service().landingHandler() instanceof ReplayHandler;
    }

    private static final class ReplayHandler implements RegistryService.LandingHandler<Object> {

        private final RegistryService.LandingHandler<Object> delegate;

        private ReplayHandler(RegistryService.LandingHandler<Object> delegate) {
            this.delegate = delegate;
        }

        @Override
        public Object land(String registryKey, String id, Object value) {
            Object accepted = delegate == null ? null : delegate.land(registryKey, id, value);
            Object effective = accepted != null ? accepted : value;
            for (VanillaBackedRegistrar<?> registrar : REGISTRARS) {
                registrar.onLanded(registryKey, id, effective);
            }
            return accepted;
        }
    }
}
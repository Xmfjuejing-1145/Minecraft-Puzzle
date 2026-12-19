/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family;

import dev.puzzle.kernel.ClassTransformer;
import dev.puzzle.kernel.spi.PlatformAdapter;
import dev.puzzle.kernel.spi.RegistryMode;
import dev.puzzle.platform.forge.family.bridge.AccessChangeTable;
import dev.puzzle.platform.forge.family.bridge.AccessChangeTransformer;
import dev.puzzle.platform.forge.family.bridge.AccessTransformerBridge;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/**
 * Forge 系配置档基类（重构方案 §3.1 / §3.4）：共享 {@link ForgePlatformFamily} 的版本线与语义
 * （MC 1.21.1 / JDK 21 / {@link RegistryMode#STAGED}），把 Forge 与 NeoForge 的差异收敛到
 * {@link FamilyProfileSpec}。
 *
 * <p>配置档实现 {@link PlatformAdapter} 并携带平台默认 transformer（ACCESS 阶段的
 * {@link AccessChangeTransformer}，规则来自配置档的 AT 资源）。与家族描述符一样，配置档默认
 * <b>不</b>注册进 {@code PlatformAdapters}，只有显式 opt-in
 * （{@code -Dpuzzle.platform.family.profiles=true} 或调用
 * {@code dev.puzzle.platform.PlatformProfiles.register()}）才装配。</p>
 */
public class FamilyProfile implements PlatformAdapter {

    private final FamilyProfileSpec spec;
    private final AccessChangeTable accessChangeTable;
    private final List<ClassTransformer> defaultTransformers;

    protected FamilyProfile(FamilyProfileSpec spec) {
        this.spec = Objects.requireNonNull(spec, "spec");
        this.accessChangeTable = AccessChangeTable.fromParseResult(
                AccessTransformerBridge.parse(readResourceLines(spec.atResource())));
        this.defaultTransformers = List.of(new AccessChangeTransformer(accessChangeTable));
    }

    /** Profile configuration record (version-line / descriptor / annotation / AT differences). */
    public final FamilyProfileSpec spec() {
        return spec;
    }

    @Override
    public String id() {
        return spec.id();
    }

    @Override
    public String displayName() {
        return spec.displayName();
    }

    @Override
    public RegistryMode registryMode() {
        return ForgePlatformFamily.instance().registryMode();
    }

    /** Shared family descriptor this profile instantiates. */
    public ForgePlatformFamily family() {
        return ForgePlatformFamily.instance();
    }

    /** Family id shared across profiles ({@code forge-family}). */
    public String familyId() {
        return ForgePlatformFamily.FAMILY_ID;
    }

    /** Locked Minecraft version line inherited from the family descriptor. */
    public String mcVersion() {
        return ForgePlatformFamily.MC_VERSION;
    }

    /** Locked loader version line of this profile ({@code 52.x} for Forge, {@code 21.1.x} for NeoForge). */
    public String loaderVersionLine() {
        return spec.loaderVersionLine();
    }

    /** Platform API root package ({@code net.minecraftforge} / {@code net.neoforged}). */
    public String apiPackage() {
        return spec.apiPackage();
    }

    /** Mod descriptor path inside a mod jar. */
    public String descriptorFile() {
        return spec.descriptorFile();
    }

    /** Fully-qualified event-handler annotation recognised by this profile. */
    public String subscribeAnnotation() {
        return spec.subscribeAnnotation();
    }

    /** Classpath resource of the bundled AT consumed by {@link #defaultTransformers()}. */
    public String atResource() {
        return spec.atResource();
    }

    /** Access-change table parsed from this profile's AT resource (immutable). */
    public AccessChangeTable accessChangeTable() {
        return accessChangeTable;
    }

    /** Platform-default transformers: the ACCESS-stage AccessTransformer applier for this profile. */
    @Override
    public List<ClassTransformer> defaultTransformers() {
        return defaultTransformers;
    }

    /** Does this profile describe the given platform id? */
    public boolean matches(String platformId) {
        return spec.id().equals(platformId);
    }

    private static List<String> readResourceLines(String resource) {
        try (InputStream in = FamilyProfile.class.getResourceAsStream(resource)) {
            if (in == null) {
                return List.of();
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        } catch (Throwable failure) {
            return List.of();
        }
    }

    @Override
    public String toString() {
        return spec.displayName();
    }
}
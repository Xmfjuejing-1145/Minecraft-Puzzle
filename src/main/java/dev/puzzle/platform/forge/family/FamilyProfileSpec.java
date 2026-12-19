/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family;

import java.util.Objects;

/**
 * 版本配置档描述（重构方案 §3.1 {@code platform-forge} / {@code platform-neoforge}）：
 * 把 Forge 系各版本线之间的差异（API 包名、加载器版本线、模组描述符文件名、事件订阅注解、
 * AT 资源）做成数据配置，而不是散落在核心逻辑里的硬编码。
 *
 * @param id                 platform id ({@code forge} / {@code neoforge})
 * @param displayName        human readable name carrying the locked version line
 * @param apiPackage         platform API root package ({@code net.minecraftforge} / {@code net.neoforged})
 * @param loaderVersionLine  locked loader version line ({@code 52.x} / {@code 21.1.x})
 * @param descriptorFile     mod descriptor path inside a mod jar
 * @param subscribeAnnotation fully-qualified event-handler annotation name
 * @param atResource         classpath resource of the bundled access transformer
 */
public record FamilyProfileSpec(
        String id,
        String displayName,
        String apiPackage,
        String loaderVersionLine,
        String descriptorFile,
        String subscribeAnnotation,
        String atResource) {

    public FamilyProfileSpec {
        requireText(id, "id");
        requireText(displayName, "displayName");
        requireText(apiPackage, "apiPackage");
        requireText(loaderVersionLine, "loaderVersionLine");
        requireText(descriptorFile, "descriptorFile");
        requireText(subscribeAnnotation, "subscribeAnnotation");
        requireText(atResource, "atResource");
        if (!atResource.startsWith("/")) {
            throw new IllegalArgumentException("atResource must be an absolute classpath resource: " + atResource);
        }
    }

    private static void requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }
}
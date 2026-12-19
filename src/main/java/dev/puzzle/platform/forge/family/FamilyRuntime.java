/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family;

import dev.puzzle.platform.forge.family.bridge.AccessChangeTable;
import dev.puzzle.platform.forge.family.bridge.AccessChangeTransformer;
import dev.puzzle.platform.forge.family.bridge.AccessTransformerBridge;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * opt-in 的家族运行时装配入口（P4 阶段 B）。默认全部关闭，不改变既有启动链路行为；
 * 由系统属性显式开启：
 *
 * <ul>
 *   <li>{@code -Dpuzzle.platform.family.access=true}：把 {@link AccessChangeTransformer}
 *       （ACCESS / priority 100）挂进类加载流水线，在 AccessWidener（ACCESS / 0）之后、Mixin 之前
 *       应用 Forge AT 访问变更表；</li>
 *   <li>{@code -Dpuzzle.platform.family.at.file=<path>[;<path>...]}：额外加载的 AT 文件
 *       （Forge {@code accesstransformer.cfg} 语法，多路径用平台路径分隔符分隔）。</li>
 * </ul>
 */
public final class FamilyRuntime {

    /** System property: opt-in the family ACCESS-stage transformer. */
    public static final String ACCESS_PROPERTY = "puzzle.platform.family.access";
    /** System property: extra AT files (platform path separator delimited). */
    public static final String AT_FILE_PROPERTY = "puzzle.platform.family.at.file";
    /** Classpath resource holding the bundled Forge-family access transformer. */
    public static final String BUNDLED_AT_RESOURCE = "/dev/puzzle/aw/neoforge.accesstransformer.cfg";

    private FamilyRuntime() {
    }

    /** Whether the family ACCESS-stage transformer is opted in for this JVM. */
    public static boolean accessTransformersEnabled() {
        return Boolean.getBoolean(ACCESS_PROPERTY);
    }

    /** Lines of the bundled AT resource (empty when the resource is missing). */
    public static List<String> bundledAtLines() {
        try (InputStream in = FamilyRuntime.class.getResourceAsStream(BUNDLED_AT_RESOURCE)) {
            if (in == null) {
                return List.of();
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        } catch (Throwable failure) {
            return List.of();
        }
    }

    /**
     * Lines of the bundled AT plus every file named by {@link #AT_FILE_PROPERTY}. Missing or
     * unreadable files are reported and skipped; this method never throws.
     */
    public static List<String> atLines() {
        List<String> lines = new ArrayList<>(bundledAtLines());
        String extra = System.getProperty(AT_FILE_PROPERTY, "");
        if (extra.isBlank()) {
            return lines;
        }
        for (String part : extra.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                lines.addAll(Files.readAllLines(Path.of(trimmed), StandardCharsets.UTF_8));
            } catch (Throwable failure) {
                System.out.println("[Puzzle] family AT file ignored (" + trimmed + "): " + failure);
            }
        }
        return lines;
    }

    /** Access-change table built from the bundled AT resource only. */
    public static AccessChangeTable bundledAtTable() {
        return AccessChangeTable.fromAtLines(bundledAtLines());
    }

    /**
     * Build the ACCESS-stage transformer from the bundled AT resource plus any configured extra
     * AT files. Parsing diagnostics are printed; malformed lines never abort the build.
     */
    public static AccessChangeTransformer accessTransformer() {
        AccessTransformerBridge.ParseResult parsed = AccessTransformerBridge.parse(atLines());
        for (String diagnostic : parsed.diagnostics()) {
            System.out.println("[Puzzle] family AT " + diagnostic);
        }
        AccessChangeTable table = parsed.toChangeTable();
        System.out.println("[Puzzle] platform-forge-family access transformer: "
                + parsed.entries().size() + " AT entries, " + table.size() + " classes, "
                + table.entryCount() + " effective rules");
        return new AccessChangeTransformer(table);
    }
}
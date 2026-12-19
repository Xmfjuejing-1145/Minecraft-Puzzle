/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family.bridge;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * AccessTransformer 桥接（重构方案 §3.3 / §4.1-2）：解析 Forge AT 语法行并产出不可变的访问变更表
 * （{@link AccessChangeTable}），由 ACCESS 阶段的 {@link AccessChangeTransformer} 应用。
 *
 * <p>Forge AT 行格式：{@code <access[-f|+f]> <owner> [<member>[<descriptor>] | <name>(<descriptor>)]}，
 * 其中 member 与 descriptor 可缺省（整类放宽）；{@code #} 之后为行尾注释；修饰符可带
 * {@code -f}（移除 final，如 {@code public-f}）或 {@code +f}（加 final）后缀。AT 与 AW 各自解析后落到
 * 同一访问变更表（方案 §3.3）。</p>
 *
 * <p><b>只放宽、不收窄</b>：与现有兼容层一致，{@code private}/{@code default} 目标仅被解析记录，
 * 不会把成员收窄到更低的访问级别。</p>
 */
public final class AccessTransformerBridge {

    private AccessTransformerBridge() {
    }

    /** Target access level of an AT entry. */
    public enum Access {
        PUBLIC(Modifier.PUBLIC),
        PROTECTED(Modifier.PROTECTED),
        PRIVATE(Modifier.PRIVATE),
        PACKAGE_PRIVATE(0);

        private final int flag;

        Access(int flag) {
            this.flag = flag;
        }

        /** JVM access flag constant ({@link Modifier} value); 0 for package-private. */
        public int flag() {
            return flag;
        }

        /** Whether this access level widens a member (public / protected targets only). */
        public boolean widens() {
            return this == PUBLIC || this == PROTECTED;
        }
    }

    /**
     * One AT entry.
     *
     * @param access      target access level
     * @param owner       class internal name ({@code net/minecraft/world/entity/Entity})
     * @param name        member name (may be {@code <init>}), empty for whole-class entries
     * @param desc        JVM descriptor, empty for whole-class and field entries
     * @param source      original AT line, kept for attribution reports
     * @param removeFinal {@code -f} suffix present: clear {@code ACC_FINAL}
     * @param addFinal    {@code +f} suffix present: set {@code ACC_FINAL}
     */
    public record AtEntry(Access access, String owner, String name, String desc, String source,
                          boolean removeFinal, boolean addFinal) {
        public AtEntry {
            Objects.requireNonNull(access, "access");
            Objects.requireNonNull(owner, "owner");
            owner = owner.replace('.', '/');
            name = name == null ? "" : name;
            desc = desc == null ? "" : desc;
            source = source == null ? "" : source;
        }

        /** Backwards-compatible constructor without final-modifier flags. */
        public AtEntry(Access access, String owner, String name, String desc, String source) {
            this(access, owner, name, desc, source, false, false);
        }

        /** Whole-class entry (no member). */
        public boolean isClassEntry() {
            return name.isEmpty();
        }

        /** Method / constructor entry (JVM descriptor starts with {@code (}). */
        public boolean isMethodEntry() {
            return desc.startsWith("(");
        }
    }

    /** Parsed batch result: accepted entries plus diagnostics for malformed lines. */
    public static final class ParseResult {
        private final List<AtEntry> entries;
        private final List<String> diagnostics;

        ParseResult(List<AtEntry> entries, List<String> diagnostics) {
            this.entries = List.copyOf(entries);
            this.diagnostics = List.copyOf(diagnostics);
        }

        public List<AtEntry> entries() {
            return entries;
        }

        public List<String> diagnostics() {
            return diagnostics;
        }

        public boolean ok() {
            return diagnostics.isEmpty();
        }

        /** Build the immutable access-change table for the accepted entries. */
        public AccessChangeTable toChangeTable() {
            return AccessChangeTable.fromParseResult(this);
        }
    }

    /**
     * Parse a batch of Forge AT lines. Blank lines and {@code #}/ {@code //} comments are skipped;
     * malformed lines are collected as diagnostics rather than aborting the batch.
     */
    public static ParseResult parse(Iterable<String> lines) {
        List<AtEntry> entries = new ArrayList<>();
        List<String> diagnostics = new ArrayList<>();
        for (String raw : lines) {
            String line = raw == null ? "" : raw.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) {
                continue;
            }
            AtEntry entry = parseLine(line);
            if (entry == null) {
                diagnostics.add("malformed AT line: " + line);
            } else {
                entries.add(entry);
            }
        }
        return new ParseResult(entries, diagnostics);
    }

    /**
     * Parse one AT line: {@code <access[-f|+f]> <owner> [<member> [<descriptor>]]}.
     * Method entries accept either the classic {@code name descriptor} form or the compact
     * {@code name(descriptor)returnType} token used by Forge {@code accesstransformer.cfg} files.
     * Returns {@code null} when the line cannot be parsed.
     */
    public static AtEntry parseLine(String line) {
        if (line == null) {
            return null;
        }
        String source = line.trim();
        int hash = source.indexOf('#');
        String body = (hash >= 0 ? source.substring(0, hash) : source).trim();
        if (body.isEmpty()) {
            return null;
        }
        String[] parts = body.split("\\s+");
        if (parts.length < 2) {
            return null;
        }
        String modifier = parts[0];
        boolean removeFinal = false;
        boolean addFinal = false;
        if (modifier.endsWith("-f")) {
            removeFinal = true;
            modifier = modifier.substring(0, modifier.length() - 2);
        } else if (modifier.endsWith("+f")) {
            addFinal = true;
            modifier = modifier.substring(0, modifier.length() - 2);
        }
        Access access = parseAccess(modifier);
        if (access == null) {
            return null;
        }
        String owner = parts[1];
        if (owner.isEmpty()) {
            return null;
        }
        String name = "";
        String desc = "";
        if (parts.length >= 3) {
            String member = parts[2];
            int paren = member.indexOf('(');
            if (paren >= 0) {
                name = member.substring(0, paren);
                desc = member.substring(paren);
                if (name.isEmpty()) {
                    return null;
                }
            } else {
                name = member;
                if (parts.length >= 4) {
                    desc = parts[3];
                }
            }
        }
        return new AtEntry(access, owner, name, desc, source, removeFinal, addFinal);
    }

    private static Access parseAccess(String token) {
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "public" -> Access.PUBLIC;
            case "protected" -> Access.PROTECTED;
            case "private" -> Access.PRIVATE;
            case "default", "package-private" -> Access.PACKAGE_PRIVATE;
            default -> null;
        };
    }
}
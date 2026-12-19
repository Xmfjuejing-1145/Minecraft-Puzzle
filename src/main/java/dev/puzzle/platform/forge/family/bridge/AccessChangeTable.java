/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family.bridge;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 统一的访问变更表（重构方案 §3.3）：Forge AT 行经 {@link AccessTransformerBridge} 解析后落到本表，
 * 由 ACCESS 阶段的 {@link AccessChangeTransformer} 消费。不可变、线程安全、可重放。
 *
 * <p>表按类内部名（{@code net/minecraft/...}）索引，记录：类级放宽/去 final，字段级（按名字匹配）
 * 与方法级（按 {@code name + descriptor} 精确匹配，构造器为 {@code <init>}）的访问级别与 final 变更。
 * 只表达“放宽/改 final”，不收窄访问级别。</p>
 */
public final class AccessChangeTable {

    /** Access change for one class member. */
    public record MemberChange(boolean widen, boolean removeFinal, boolean addFinal) {
        public static final MemberChange NONE = new MemberChange(false, false, false);

        public MemberChange {
            if (removeFinal && addFinal) {
                throw new IllegalArgumentException("removeFinal and addFinal are mutually exclusive");
            }
        }

        /** Whether applying this change can alter the class file. */
        public boolean changesAnything() {
            return widen || removeFinal || addFinal;
        }
    }

    /** Immutable rules for one owner class. */
    public static final class OwnerRules {
        private final boolean widenClass;
        private final boolean removeFinalClass;
        private final boolean addFinalClass;
        private final Map<String, MemberChange> fields;
        private final Map<String, MemberChange> methods;

        OwnerRules(boolean widenClass, boolean removeFinalClass, boolean addFinalClass,
                   Map<String, MemberChange> fields, Map<String, MemberChange> methods) {
            this.widenClass = widenClass;
            this.removeFinalClass = removeFinalClass;
            this.addFinalClass = addFinalClass;
            this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
            this.methods = Collections.unmodifiableMap(new LinkedHashMap<>(methods));
        }

        public boolean widenClass() {
            return widenClass;
        }

        public boolean removeFinalClass() {
            return removeFinalClass;
        }

        public boolean addFinalClass() {
            return addFinalClass;
        }

        /** Field rule keyed by field name (fields have no descriptor in AT syntax). */
        public MemberChange fieldChange(String name) {
            return fields.get(name);
        }

        /** Method / constructor rule keyed by {@code name + descriptor}. */
        public MemberChange methodChange(String name, String descriptor) {
            return methods.get(name + descriptor);
        }

        public Map<String, MemberChange> fields() {
            return fields;
        }

        public Map<String, MemberChange> methods() {
            return methods;
        }

        /** Whether this owner has any effective change at all. */
        public boolean isEmpty() {
            return !widenClass && !removeFinalClass && !addFinalClass && fields.isEmpty() && methods.isEmpty();
        }
    }

    private static final AccessChangeTable EMPTY = new AccessChangeTable(Map.of(), 0);

    private final Map<String, OwnerRules> rules;
    private final int entryCount;

    private AccessChangeTable(Map<String, OwnerRules> rules, int entryCount) {
        this.rules = Collections.unmodifiableMap(new LinkedHashMap<>(rules));
        this.entryCount = entryCount;
    }

    /** Empty table (no class is touched). */
    public static AccessChangeTable empty() {
        return EMPTY;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Build a table from raw Forge AT lines; malformed lines are ignored. */
    public static AccessChangeTable fromAtLines(Iterable<String> lines) {
        return fromParseResult(AccessTransformerBridge.parse(lines));
    }

    /** Build a table from the accepted entries of a parsed AT batch. */
    public static AccessChangeTable fromParseResult(AccessTransformerBridge.ParseResult result) {
        Builder builder = builder();
        for (AccessTransformerBridge.AtEntry entry : result.entries()) {
            builder.add(entry);
        }
        return builder.build();
    }

    /** Immutable rules for the given internal name, or {@code null} when the class is not targeted. */
    public OwnerRules rulesFor(String internalName) {
        return internalName == null ? null : rules.get(internalName.replace('.', '/'));
    }

    public boolean hasRulesFor(String internalName) {
        return internalName != null && rules.containsKey(internalName.replace('.', '/'));
    }

    /** Targeted class internal names (immutable, declaration order). */
    public Set<String> targets() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(rules.keySet()));
    }

    /** Number of targeted classes. */
    public int size() {
        return rules.size();
    }

    /** Number of AT entries that produced an effective change. */
    public int entryCount() {
        return entryCount;
    }

    /** Mutable builder; one AT entry may be added at a time. Not thread-safe. */
    public static final class Builder {
        private final Map<String, MutableRules> rules = new LinkedHashMap<>();
        private int entryCount;

        private Builder() {
        }

        /**
         * Apply one parsed AT entry.
         *
         * @return {@code true} when the entry produced an effective change (widening or final change)
         */
        public Builder add(AccessTransformerBridge.AtEntry entry) {
            Objects.requireNonNull(entry, "entry");
            boolean widen = entry.access().widens();
            if (!widen && !entry.removeFinal() && !entry.addFinal()) {
                return this; // narrowing / no-op entries are recorded by the parser but never applied
            }
            MutableRules owner = rules.computeIfAbsent(entry.owner(), key -> new MutableRules());
            if (entry.isClassEntry()) {
                owner.widenClass = owner.widenClass || widen;
                owner.applyFinal(entry.removeFinal(), entry.addFinal());
            } else if (entry.isMethodEntry()) {
                String key = entry.name() + entry.desc();
                owner.methods.put(key, merge(owner.methods.get(key), widen, entry.removeFinal(), entry.addFinal()));
            } else {
                owner.fields.put(entry.name(), merge(owner.fields.get(entry.name()), widen,
                        entry.removeFinal(), entry.addFinal()));
            }
            entryCount++;
            return this;
        }

        public Builder addAll(Iterable<AccessTransformerBridge.AtEntry> entries) {
            for (AccessTransformerBridge.AtEntry entry : entries) {
                add(entry);
            }
            return this;
        }

        private static MemberChange merge(MemberChange existing, boolean widen, boolean removeFinal,
                                          boolean addFinal) {
            boolean mergedWiden = widen || (existing != null && existing.widen());
            boolean mergedRemove = existing == null ? removeFinal : false;
            boolean mergedAdd = existing == null ? addFinal : false;
            if (existing != null) {
                // last final-modifier directive wins
                if (removeFinal) {
                    mergedRemove = true;
                } else if (addFinal) {
                    mergedAdd = true;
                } else {
                    mergedRemove = existing.removeFinal();
                    mergedAdd = existing.addFinal();
                }
            }
            if (!mergedWiden && !mergedRemove && !mergedAdd) {
                return existing == null ? MemberChange.NONE : existing;
            }
            return new MemberChange(mergedWiden, mergedRemove, mergedAdd);
        }

        public AccessChangeTable build() {
            Map<String, OwnerRules> built = new LinkedHashMap<>();
            for (Map.Entry<String, MutableRules> entry : rules.entrySet()) {
                OwnerRules owner = entry.getValue().toImmutable();
                if (!owner.isEmpty()) {
                    built.put(entry.getKey(), owner);
                }
            }
            return built.isEmpty() ? EMPTY : new AccessChangeTable(built, entryCount);
        }
    }

    private static final class MutableRules {
        boolean widenClass;
        boolean removeFinalClass;
        boolean addFinalClass;
        final Map<String, MemberChange> fields = new LinkedHashMap<>();
        final Map<String, MemberChange> methods = new LinkedHashMap<>();

        void applyFinal(boolean removeFinal, boolean addFinal) {
            if (removeFinal) {
                removeFinalClass = true;
                addFinalClass = false;
            } else if (addFinal) {
                addFinalClass = true;
                removeFinalClass = false;
            }
        }

        OwnerRules toImmutable() {
            return new OwnerRules(widenClass, removeFinalClass, addFinalClass, fields, methods);
        }
    }
}
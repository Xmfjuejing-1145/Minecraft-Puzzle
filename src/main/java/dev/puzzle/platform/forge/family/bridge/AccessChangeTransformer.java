/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family.bridge;

import dev.puzzle.kernel.ClassTransformer;
import dev.puzzle.kernel.TransformStage;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.Objects;

/**
 * ACCESS 阶段的 AccessTransformer 应用器（重构方案 §3.3 / §4.1-2）：消费 {@link AccessChangeTable}，
 * 在类加载流水线的 {@link TransformStage#ACCESS} 阶段按规则放宽类/字段/方法访问级别并调整
 * {@code ACC_FINAL}。
 *
 * <p>归因固定为 {@code stage=ACCESS / priority=100 / owner=platform:forge-family / name=access-transformer}，
 * 由内核 {@code TransformPipeline} 自动纳入变换归因报告与 dump。无规则命中时原样返回输入字节（幂等）。</p>
 */
public final class AccessChangeTransformer implements ClassTransformer {

    /** Attribution owner of the family access transformer. */
    public static final String OWNER = "platform:forge-family";
    /** Runs after the kernel access-widener (ACCESS / priority 0) and before MIXIN. */
    public static final int PRIORITY = 100;
    /** Default transformer name used in attribution reports. */
    public static final String NAME = "access-transformer";

    private final AccessChangeTable table;
    private final String name;

    public AccessChangeTransformer(AccessChangeTable table) {
        this(table, NAME);
    }

    public AccessChangeTransformer(AccessChangeTable table, String name) {
        this.table = Objects.requireNonNull(table, "table");
        this.name = Objects.requireNonNull(name, "name");
    }

    /** The immutable access-change table consumed by this transformer. */
    public AccessChangeTable table() {
        return table;
    }

    @Override
    public TransformStage stage() {
        return TransformStage.ACCESS;
    }

    @Override
    public int priority() {
        return PRIORITY;
    }

    @Override
    public String owner() {
        return OWNER;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public boolean appliesTo(String name) {
        return table.hasRulesFor(name);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        AccessChangeTable.OwnerRules rules = table.rulesFor(name);
        if (rules == null) {
            return bytes;
        }
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(0);
            boolean[] changed = {false};
            ClassVisitor visitor = new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public void visit(int version, int access, String className, String signature,
                                  String superName, String[] interfaces) {
                    int updated = access;
                    if (rules.widenClass()) {
                        updated = widen(updated);
                    }
                    updated = applyFinal(updated, rules.removeFinalClass(), rules.addFinalClass());
                    changed[0] |= updated != access;
                    super.visit(version, updated, className, signature, superName, interfaces);
                }

                @Override
                public FieldVisitor visitField(int access, String fieldName, String descriptor,
                                               String signature, Object value) {
                    AccessChangeTable.MemberChange change = rules.fieldChange(fieldName);
                    int updated = access;
                    if (change != null) {
                        if (change.widen()) {
                            updated = widen(updated);
                        }
                        updated = applyFinal(updated, change.removeFinal(), change.addFinal());
                    }
                    changed[0] |= updated != access;
                    return super.visitField(updated, fieldName, descriptor, signature, value);
                }

                @Override
                public MethodVisitor visitMethod(int access, String methodName, String descriptor,
                                                 String signature, String[] exceptions) {
                    AccessChangeTable.MemberChange change = rules.methodChange(methodName, descriptor);
                    int updated = access;
                    if (change != null) {
                        if (change.widen()) {
                            updated = widen(updated);
                        }
                        updated = applyFinal(updated, change.removeFinal(), change.addFinal());
                    }
                    changed[0] |= updated != access;
                    return super.visitMethod(updated, methodName, descriptor, signature, exceptions);
                }
            };
            reader.accept(visitor, 0);
            if (!changed[0]) {
                return bytes;
            }
            System.out.println("[Puzzle] family AT applied to " + name.replace('/', '.'));
            return writer.toByteArray();
        } catch (Throwable failure) {
            // like the legacy access widener: a broken rule must never break class loading
            return bytes;
        }
    }

    private static int widen(int access) {
        return (access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
    }

    private static int applyFinal(int access, boolean removeFinal, boolean addFinal) {
        if (removeFinal) {
            return access & ~Opcodes.ACC_FINAL;
        }
        if (addFinal) {
            return access | Opcodes.ACC_FINAL;
        }
        return access;
    }
}
/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.compat;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Fires Forge's {@code TagsUpdatedEvent} at the tail of
 * {@code ReloadableServerResources.updateRegistryTags()} — the same method Forge patches.
 */
public final class ForgeTagsUpdatedCompat {

    private static final String TARGET = "net.minecraft.server.ReloadableServerResources";
    private static final String FORGE = "net/minecraftforge/impl/ForgeEvents";

    private ForgeTagsUpdatedCompat() {
    }

    public static boolean appliesTo(String name) {
        return TARGET.equals(name.replace('/', '.'));
    }

    public static byte[] patch(String name, byte[] bytes, ClassLoader loader) {
        if (!appliesTo(name)) {
            return bytes;
        }
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!"updateRegistryTags".equals(method.name) || !"()V".equals(method.desc)) {
                continue;
            }
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, "onTagsUpdated",
                    "(Ljava/lang/Object;)V", false));
            int returns = 0;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.RETURN) {
                    InsnList copy = new InsnList();
                    for (AbstractInsnNode c : call.toArray()) {
                        copy.add(c.clone(null));
                    }
                    method.instructions.insertBefore(insn, copy);
                    returns++;
                }
            }
            if (returns == 0) {
                method.instructions.add(call);
            }
            method.maxStack = Math.max(method.maxStack, 2);
            changed = true;
        }
        if (!changed) {
            return bytes;
        }
        FrameSafeWriter writer = new FrameSafeWriter(bytes, loader);
        node.accept(writer);
        System.out.println("[Puzzle] compat: forge TagsUpdatedEvent wired into "
                + TARGET.replace('/', '.'));
        return writer.toByteArray();
    }
}
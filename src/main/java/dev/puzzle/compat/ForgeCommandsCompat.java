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
 * Fires Forge's {@code RegisterCommandsEvent} right after the vanilla {@code Commands} object is
 * built — the same place Forge patches ({@code CommandsConstructed}).
 *
 * <p>Puzzle's Fabric command callback only runs when a player joins, which is far too late (and
 * would skip the event entirely on a server nobody joins). The {@code Commands} constructor still
 * holds the {@code CommandSelection} and {@code CommandBuildContext} arguments in locals 1 and 2,
 * so the whole event payload is available without any extra plumbing.</p>
 */
public final class ForgeCommandsCompat {

    private static final String TARGET = "net.minecraft.commands.Commands";
    private static final String FORGE = "net/minecraftforge/impl/ForgeEvents";
    private static final String CTOR_DESC =
            "(Lnet/minecraft/commands/Commands$CommandSelection;Lnet/minecraft/commands/CommandBuildContext;)V";
    private static final String HOOK_DESC =
            "(Lnet/minecraft/commands/Commands;Lnet/minecraft/commands/Commands$CommandSelection;"
                    + "Lnet/minecraft/commands/CommandBuildContext;)V";

    private ForgeCommandsCompat() {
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
            if (!"<init>".equals(method.name) || !CTOR_DESC.equals(method.desc)) {
                continue;
            }
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new VarInsnNode(Opcodes.ALOAD, 2));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, "commandsConstructed",
                    HOOK_DESC, false));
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
            method.maxStack = Math.max(method.maxStack, 3);
            changed = true;
        }
        if (!changed) {
            return bytes;
        }
        FrameSafeWriter writer = new FrameSafeWriter(bytes, loader);
        node.accept(writer);
        System.out.println("[Puzzle] compat: forge RegisterCommandsEvent wired into "
                + TARGET.replace('/', '.'));
        return writer.toByteArray();
    }
}
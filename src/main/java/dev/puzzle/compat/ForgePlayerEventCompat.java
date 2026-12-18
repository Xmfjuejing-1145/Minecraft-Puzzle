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
 * Fires Forge's {@code PlayerEvent.PlayerLoggedInEvent} / {@code PlayerLoggedOutEvent}.
 *
 * <p>Puzzle's Fabric shim has no {@code ServerPlayConnectionEvents}, and a mixin on
 * {@code PlayerList} would have to be registered globally, so the two vanilla join/leave entry
 * points are patched directly instead — same approach as {@link GameEventCompat}.</p>
 */
public final class ForgePlayerEventCompat {

    private static final String TARGET = "net.minecraft.server.players.PlayerList";
    private static final String FORGE = "net/minecraftforge/impl/ForgeEvents";
    private static final String PLAYER = "net/minecraft/server/level/ServerPlayer";

    private ForgePlayerEventCompat() {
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
            if ("placeNewPlayer".equals(method.name)
                    && ("(Lnet/minecraft/network/Connection;" + "L" + PLAYER
                    + ";Lnet/minecraft/server/network/CommonListenerCookie;)V").equals(method.desc)) {
                changed |= injectBeforeReturns(method, new VarInsnNode(Opcodes.ALOAD, 2),
                        "playerLoggedIn");
            } else if ("remove".equals(method.name) && ("(L" + PLAYER + ";)V").equals(method.desc)) {
                InsnList head = new InsnList();
                head.add(new VarInsnNode(Opcodes.ALOAD, 1));
                head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, "playerLoggedOut",
                        "(L" + PLAYER + ";)V", false));
                method.instructions.insert(head);
                changed = true;
            }
        }
        if (!changed) {
            return bytes;
        }
        FrameSafeWriter writer = new FrameSafeWriter(bytes, loader);
        node.accept(writer);
        System.out.println("[Puzzle] compat: forge player login/logout events wired into "
                + TARGET.replace('/', '.'));
        return writer.toByteArray();
    }

    private static boolean injectBeforeReturns(MethodNode method, VarInsnNode playerLoad, String hook) {
        InsnList call = new InsnList();
        call.add(playerLoad);
        call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, hook, "(L" + PLAYER + ";)V", false));
        int returns = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                method.instructions.insertBefore(insn, clone(call));
                returns++;
            }
        }
        if (returns == 0) {
            method.instructions.add(call);
        }
        method.maxStack = Math.max(method.maxStack, 3);
        return returns > 0;
    }

    private static InsnList clone(InsnList src) {
        InsnList out = new InsnList();
        for (AbstractInsnNode insn : src.toArray()) {
            out.add(insn.clone(null));
        }
        return out;
    }
}
/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.compat;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Adds NeoForge's and Forge's key-conflict-context KeyMapping constructors. */
public final class KeyMappingCompat {

    private static final String DESC = "(Ljava/lang/String;"
            + "Lnet/neoforged/neoforge/client/settings/IKeyConflictContext;"
            + "Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V";

    private static final String MODIFIER_DESC = "(Ljava/lang/String;"
            + "Lnet/neoforged/neoforge/client/settings/IKeyConflictContext;"
            + "Lnet/neoforged/neoforge/client/settings/KeyModifier;"
            + "Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V";

    private static final String KEY_DESC = "(Ljava/lang/String;"
            + "Lnet/neoforged/neoforge/client/settings/IKeyConflictContext;"
            + "Lnet/neoforged/neoforge/client/settings/KeyModifier;"
            + "Lcom/mojang/blaze3d/platform/InputConstants$Key;"
            + "Ljava/lang/String;)V";

    private static final String KEY_NO_MODIFIER_DESC = "(Ljava/lang/String;"
            + "Lnet/neoforged/neoforge/client/settings/IKeyConflictContext;"
            + "Lcom/mojang/blaze3d/platform/InputConstants$Key;"
            + "Ljava/lang/String;)V";

    private static final String FORGE_DESC = "(Ljava/lang/String;"
            + "Lnet/minecraftforge/client/settings/IKeyConflictContext;"
            + "Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V";

    private static final String FORGE_MODIFIER_DESC = "(Ljava/lang/String;"
            + "Lnet/minecraftforge/client/settings/IKeyConflictContext;"
            + "Lnet/minecraftforge/client/settings/KeyModifier;"
            + "Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V";

    private static final String FORGE_KEY_DESC = "(Ljava/lang/String;"
            + "Lnet/minecraftforge/client/settings/IKeyConflictContext;"
            + "Lnet/minecraftforge/client/settings/KeyModifier;"
            + "Lcom/mojang/blaze3d/platform/InputConstants$Key;"
            + "Ljava/lang/String;)V";

    private static final String FORGE_KEY_NO_MODIFIER_DESC = "(Ljava/lang/String;"
            + "Lnet/minecraftforge/client/settings/IKeyConflictContext;"
            + "Lcom/mojang/blaze3d/platform/InputConstants$Key;"
            + "Ljava/lang/String;)V";

    private KeyMappingCompat() {
    }

    private static void addKeyConstructor(ClassNode node, String desc) {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", desc, null, null);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 4));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                "com/mojang/blaze3d/platform/InputConstants$Key", "getType",
                "()Lcom/mojang/blaze3d/platform/InputConstants$Type;", false));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 4));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                "com/mojang/blaze3d/platform/InputConstants$Key", "getValue", "()I", false));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 5));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,
                "net/minecraft/client/KeyMapping", "<init>",
                "(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V",
                false));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        method.maxStack = 6;
        method.maxLocals = 6;
        node.methods.add(method);
    }

    private static void addConstructor(ClassNode node, String desc, int typeSlot, int codeSlot,
                                       int categorySlot) {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", desc, null, null);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, typeSlot));
        method.instructions.add(new VarInsnNode(Opcodes.ILOAD, codeSlot));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, categorySlot));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,
                "net/minecraft/client/KeyMapping", "<init>",
                "(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V",
                false));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        method.maxStack = 5;
        method.maxLocals = 7;
        node.methods.add(method);
    }

    private static void addKeyNoModifierConstructor(ClassNode node, String desc) {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", desc, null, null);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 3));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                "com/mojang/blaze3d/platform/InputConstants$Key", "getType",
                "()Lcom/mojang/blaze3d/platform/InputConstants$Type;", false));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 3));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                "com/mojang/blaze3d/platform/InputConstants$Key", "getValue", "()I", false));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 4));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,
                "net/minecraft/client/KeyMapping", "<init>",
                "(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V",
                false));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        method.maxStack = 6;
        method.maxLocals = 5;
        node.methods.add(method);
    }

    public static boolean appliesTo(String name) {
        return "net.minecraft.client.KeyMapping".equals(name.replace('/', '.'));
    }

    public static byte[] patch(String name, byte[] bytes) {
        if (!"net.minecraft.client.KeyMapping".equals(name.replace('/', '.'))) {
            return bytes;
        }
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean hasDesc = false;
        for (MethodNode method : node.methods) {
            if ("<init>".equals(method.name) && DESC.equals(method.desc)) {
                hasDesc = true;
                break;
            }
        }
        boolean hasForge = false;
        for (MethodNode method : node.methods) {
            if ("<init>".equals(method.name) && FORGE_DESC.equals(method.desc)) {
                hasForge = true;
                break;
            }
        }
        if (hasDesc && hasForge) {
            return bytes;
        }
        if (!hasDesc) {
            addConstructor(node, DESC, 3, 4, 5);
            addConstructor(node, MODIFIER_DESC, 4, 5, 6);
            addKeyConstructor(node, KEY_DESC);
            addKeyNoModifierConstructor(node, KEY_NO_MODIFIER_DESC);
        }
        if (!hasForge) {
            addConstructor(node, FORGE_DESC, 3, 4, 5);
            addConstructor(node, FORGE_MODIFIER_DESC, 4, 5, 6);
            addKeyConstructor(node, FORGE_KEY_DESC);
            addKeyNoModifierConstructor(node, FORGE_KEY_NO_MODIFIER_DESC);
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        System.out.println("[Puzzle] compat: KeyMapping context constructor provided (NeoForge + Forge)");
        return writer.toByteArray();
    }
}

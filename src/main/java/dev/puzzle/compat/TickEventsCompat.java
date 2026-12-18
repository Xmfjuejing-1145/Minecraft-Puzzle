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
 * Fires NeoForge's tick events from the vanilla game loop. Mods' entire "active" layer (machines,
 * abilities, schedules, backpacks, ...) hangs off {@code TickEvent.*}; without these the mods load
 * but never do anything.
 */
public final class TickEventsCompat {

    private static final String BRIDGE = "net/neoforged/neoforge/event/tick/TickEventBridge";
    /** Forge's own tick events are fired from the same three vanilla call sites. */
    private static final String FORGE = "net/minecraftforge/impl/ForgeEvents";

    private TickEventsCompat() {
    }

    public static boolean appliesTo(String name) {
        String d = name.replace('/', '.');
        return "net.minecraft.server.MinecraftServer".equals(d)
                || "net.minecraft.server.level.ServerLevel".equals(d)
                || "net.minecraft.world.entity.player.Player".equals(d)
                || "net.minecraft.world.entity.Entity".equals(d)
                || "net.minecraft.client.Minecraft".equals(d);
    }

    public static byte[] patch(String name, byte[] bytes, ClassLoader loader) {
        String dotted = name.replace('/', '.');
        String headMethod;
        String headDesc;
        String headBridge;
        String headBridgeDesc;
        String postBridge;
        String postBridgeDesc;
        String bridgeOwner = BRIDGE;
        switch (dotted) {
            case "net.minecraft.server.MinecraftServer" -> {
                headMethod = "tickServer";
                headDesc = "(Ljava/util/function/BooleanSupplier;)V";
                headBridge = "preServerTick";
                headBridgeDesc = "(Ljava/lang/Object;)V";
                postBridge = "postServerTick";
                postBridgeDesc = "(Ljava/lang/Object;)V";
            }
            case "net.minecraft.server.level.ServerLevel" -> {
                headMethod = "tick";
                headDesc = "(Ljava/util/function/BooleanSupplier;)V";
                headBridge = "preLevelTick";
                headBridgeDesc = "(Lnet/minecraft/world/level/Level;)V";
                postBridge = "postLevelTick";
                postBridgeDesc = "(Lnet/minecraft/world/level/Level;)V";
            }
            case "net.minecraft.world.entity.player.Player" -> {
                headMethod = "tick";
                headDesc = "()V";
                headBridge = "prePlayerTick";
                headBridgeDesc = "(Lnet/minecraft/world/entity/player/Player;)V";
                postBridge = "postPlayerTick";
                postBridgeDesc = "(Lnet/minecraft/world/entity/player/Player;)V";
            }
            case "net.minecraft.world.entity.Entity" -> {
                headMethod = "tick";
                headDesc = "()V";
                headBridge = "preEntityTick";
                headBridgeDesc = "(Lnet/minecraft/world/entity/Entity;)V";
                postBridge = "postEntityTick";
                postBridgeDesc = "(Lnet/minecraft/world/entity/Entity;)V";
            }
            case "net.minecraft.client.Minecraft" -> {
                headMethod = "tick";
                headDesc = "()V";
                headBridge = "preClientTick";
                headBridgeDesc = "()V";
                postBridge = "postClientTick";
                postBridgeDesc = "()V";
                bridgeOwner = "net/fabricmc/fabric/impl/lifecycle/ClientTickBridge";
            }
            default -> {
                return bytes;
            }
        }

        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        // Forge side of the same hook (empty for classes Forge has no tick event for).
        String forgeHead = null;
        String forgePost = null;
        String forgeDesc = null;
        switch (dotted) {
            case "net.minecraft.server.MinecraftServer" -> {
                forgeHead = "preServerTick";
                forgePost = "postServerTick";
                forgeDesc = "(Ljava/lang/Object;)V";
            }
            case "net.minecraft.server.level.ServerLevel" -> {
                forgeHead = "preLevelTick";
                forgePost = "postLevelTick";
                forgeDesc = "(Lnet/minecraft/world/level/Level;)V";
            }
            case "net.minecraft.world.entity.player.Player" -> {
                forgeHead = "prePlayerTick";
                forgePost = "postPlayerTick";
                forgeDesc = "(Lnet/minecraft/world/entity/player/Player;)V";
            }
            default -> {
            }
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (headMethod.equals(method.name) && headDesc.equals(method.desc)) {
                InsnList head = new InsnList();
                if (headBridgeDesc.startsWith("()")) {
                    head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, bridgeOwner, headBridge, headBridgeDesc, false));
                } else {
                    head.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, bridgeOwner, headBridge, headBridgeDesc, false));
                }
                method.instructions.insert(head);
                if (forgeHead != null) {
                    InsnList forgeHeadInsns = new InsnList();
                    forgeHeadInsns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    forgeHeadInsns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, forgeHead,
                            forgeDesc, false));
                    method.instructions.insert(forgeHeadInsns);
                }

                InsnList post = new InsnList();
                if (postBridgeDesc.startsWith("()")) {
                    post.add(new MethodInsnNode(Opcodes.INVOKESTATIC, bridgeOwner, postBridge, postBridgeDesc, false));
                } else {
                    post.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    post.add(new MethodInsnNode(Opcodes.INVOKESTATIC, bridgeOwner, postBridge, postBridgeDesc, false));
                }
                if (forgePost != null) {
                    post.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    post.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, forgePost, forgeDesc, false));
                }
                int returns = 0;
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn.getOpcode() == Opcodes.RETURN) {
                        method.instructions.insertBefore(insn, cloneInsns(post));
                        returns++;
                    }
                }
                if (returns == 0) {
                    method.instructions.add(post);
                }
                changed = true;
            }
        }
        if (!changed) {
            return bytes;
        }
        FrameSafeWriter writer = new FrameSafeWriter(bytes, loader);
        node.accept(writer);
        System.out.println("[Puzzle] compat: tick events wired into " + dotted);
        return writer.toByteArray();
    }

    private static InsnList cloneInsns(InsnList src) {
        InsnList out = new InsnList();
        for (AbstractInsnNode insn : src.toArray()) {
            out.add(insn.clone(null));
        }
        return out;
    }
}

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
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Fires the NeoForge game events that vanilla bytecode never emits, so mods listening for them
 * (block break, entity hurt/death) actually run. Mirrors NeoForge's {@code CommonHooks}/EventHooks
 * injection points without requiring the mixin engine.
 */
public final class GameEventCompat {

    private static final String GAME_MODE = "net/minecraft/server/level/ServerPlayerGameMode";
    private static final String LIVING = "net/minecraft/world/entity/LivingEntity";
    private static final String HOOKS = "net/neoforged/neoforge/event/EventHooks";
    /** Forge fires its own hurt/death/break events from the same injection points. */
    private static final String FORGE = "net/minecraftforge/impl/ForgeEvents";

    private GameEventCompat() {
    }

    public static boolean appliesTo(String name) {
        String d = name.replace('/', '.');
        return GAME_MODE.replace('/', '.').equals(d) || LIVING.replace('/', '.').equals(d);
    }

    public static byte[] patch(String name, byte[] bytes, ClassLoader loader) {
        String d = name.replace('/', '.');
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        if (GAME_MODE.replace('/', '.').equals(d)) {
            changed |= patchDestroyBlock(node);
        } else if (LIVING.replace('/', '.').equals(d)) {
            changed |= patchHurt(node);
            changed |= patchDie(node);
        }
        if (!changed) {
            return bytes;
        }
        FrameSafeWriter writer = new FrameSafeWriter(bytes, loader);
        node.accept(writer);
        System.out.println("[Puzzle] compat: injected game events into " + d);
        return writer.toByteArray();
    }

    private static boolean patchDestroyBlock(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!"destroyBlock".equals(method.name)
                    || !"(Lnet/minecraft/core/BlockPos;)Z".equals(method.desc)) {
                continue;
            }
            InsnList call = new InsnList();
            LabelNode cont = new LabelNode();
            LabelNode forgeGate = new LabelNode();
            // level
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new FieldInsnNode(Opcodes.GETFIELD, GAME_MODE, "level",
                    "Lnet/minecraft/server/level/ServerLevel;"));
            // player
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new FieldInsnNode(Opcodes.GETFIELD, GAME_MODE, "player",
                    "Lnet/minecraft/server/level/ServerPlayer;"));
            // pos
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            // state = level.getBlockState(pos)
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new FieldInsnNode(Opcodes.GETFIELD, GAME_MODE, "level",
                    "Lnet/minecraft/server/level/ServerLevel;"));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/level/Level",
                    "getBlockState",
                    "(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", false));
            // onBlockBreak -> boolean canceled
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "onBlockBreak",
                    "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;"
                            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
                    false));
            call.add(new JumpInsnNode(Opcodes.IFEQ, forgeGate));
            call.add(new InsnNode(Opcodes.ICONST_0));
            call.add(new InsnNode(Opcodes.IRETURN));
            // Forge BlockEvent.BreakEvent (cancelled -> break refused)
            call.add(forgeGate);
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new FieldInsnNode(Opcodes.GETFIELD, GAME_MODE, "level",
                    "Lnet/minecraft/server/level/ServerLevel;"));
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new FieldInsnNode(Opcodes.GETFIELD, GAME_MODE, "player",
                    "Lnet/minecraft/server/level/ServerPlayer;"));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new FieldInsnNode(Opcodes.GETFIELD, GAME_MODE, "level",
                    "Lnet/minecraft/server/level/ServerLevel;"));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/level/Level",
                    "getBlockState",
                    "(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", false));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, "onBlockBreak",
                    "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;"
                            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
                    false));
            call.add(new JumpInsnNode(Opcodes.IFEQ, cont));
            call.add(new InsnNode(Opcodes.ICONST_0));
            call.add(new InsnNode(Opcodes.IRETURN));
            call.add(cont);
            method.instructions.insert(call);
            method.maxStack = Math.max(method.maxStack + 4, 6);
            changed = true;
        }
        return changed;
    }

    private static boolean patchHurt(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!"hurt".equals(method.name)
                    || !"(Lnet/minecraft/world/damagesource/DamageSource;F)Z".equals(method.desc)) {
                continue;
            }
            InsnList call = new InsnList();
            LabelNode cont = new LabelNode();
            // Forge LivingHurtEvent first: its float result replaces the damage local (cancelled -> 0).
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new VarInsnNode(Opcodes.FLOAD, 2));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, "onLivingHurt",
                    "(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;F)F",
                    false));
            call.add(new VarInsnNode(Opcodes.FSTORE, 2));
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new VarInsnNode(Opcodes.FLOAD, 2));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "onLivingDamagePre",
                    "(Lnet/minecraft/world/entity/LivingEntity;"
                            + "Lnet/minecraft/world/damagesource/DamageSource;F)Z", false));
            call.add(new JumpInsnNode(Opcodes.IFEQ, cont));
            call.add(new InsnNode(Opcodes.ICONST_0));
            call.add(new InsnNode(Opcodes.IRETURN));
            call.add(cont);
            method.instructions.insert(call);
            method.maxStack = Math.max(method.maxStack + 2, 4);
            changed = true;
        }
        return changed;
    }

    private static boolean patchDie(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!"die".equals(method.name)
                    || !"(Lnet/minecraft/world/damagesource/DamageSource;)V".equals(method.desc)) {
                continue;
            }
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "onLivingDeath",
                    "(Lnet/minecraft/world/entity/LivingEntity;"
                            + "Lnet/minecraft/world/damagesource/DamageSource;)V", false));
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, "onLivingDeath",
                    "(Lnet/minecraft/world/entity/LivingEntity;"
                            + "Lnet/minecraft/world/damagesource/DamageSource;)V", false));
            method.instructions.insert(call);
            method.maxStack = Math.max(method.maxStack + 2, 3);
            changed = true;
        }
        return changed;
    }
}

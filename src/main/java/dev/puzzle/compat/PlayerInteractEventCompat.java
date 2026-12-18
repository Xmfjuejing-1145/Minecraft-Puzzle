/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.compat;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Vanilla 1.21.1 never fires NeoForge's interaction events; modded items therefore appear inert
 * (right click does nothing). Fire RightClickItem / RightClickBlock before the vanilla body and
 * honour {@code setCanceled}.
 *
 * <p>Forge's {@code PlayerInteractEvent.RightClickItem} is fired from the same {@code use} site, so
 * an item-use veto becomes {@code InteractionResultHolder.fail}. Forge's
 * {@code PlayerInteractEvent.RightClickBlock} (and the left-click variants) are still shapes only:
 * Forge's {@code useBlock}/{@code useItem} split cannot be reproduced by the single boolean this
 * hook exposes without duplicating the whole fail-return sequence per branch.</p>
 */
public final class PlayerInteractEventCompat {

    private static final String TARGET = "net.minecraft.world.item.ItemStack";
    private static final String BRIDGE = "net/neoforged/neoforge/event/PlayerInteractEventBridge";
    /** Forge's RightClickItem is fired from the same call site (item use veto only). */
    private static final String FORGE = "net/minecraftforge/impl/ForgeEvents";
    private static final String RESULT_HOLDER = "net/minecraft/world/InteractionResultHolder";
    private static final String RESULT = "net/minecraft/world/InteractionResult";

    private PlayerInteractEventCompat() {
    }

    public static boolean appliesTo(String name) {
        return TARGET.equals(name.replace('/', '.'));
    }

    public static byte[] patch(String name, byte[] bytes) {
        if (!appliesTo(name)) {
            return bytes;
        }
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if ("use".equals(method.name)
                    && "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;"
                    .equals(method.desc)) {
                LabelNode skip = new LabelNode();
                InsnList list = new InsnList();
                // Forge PlayerInteractEvent.RightClickItem runs first: item-use veto -> FAIL.
                // (Forge's finer useBlock/useItem split belongs to RightClickBlock, which is not
                // wired yet — see the class-level note.)
                LabelNode forgeSkip = new LabelNode();
                list.add(new VarInsnNode(Opcodes.ALOAD, 0));
                list.add(new VarInsnNode(Opcodes.ALOAD, 2));
                list.add(new VarInsnNode(Opcodes.ALOAD, 3));
                list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE, "rightClickItem",
                        "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Z", false));
                list.add(new JumpInsnNode(Opcodes.IFEQ, forgeSkip));
                list.add(new VarInsnNode(Opcodes.ALOAD, 0));
                list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RESULT_HOLDER, "fail",
                        "(Ljava/lang/Object;)Lnet/minecraft/world/InteractionResultHolder;", false));
                list.add(new InsnNode(Opcodes.ARETURN));
                list.add(forgeSkip);
                list.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                list.add(new VarInsnNode(Opcodes.ALOAD, 0));
                list.add(new VarInsnNode(Opcodes.ALOAD, 2));
                list.add(new VarInsnNode(Opcodes.ALOAD, 3));
                list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BRIDGE, "cancelUse",
                        "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Z", false));
                list.add(new JumpInsnNode(Opcodes.IFEQ, skip));
                list.add(new VarInsnNode(Opcodes.ALOAD, 0));
                list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RESULT_HOLDER, "fail",
                        "(Ljava/lang/Object;)Lnet/minecraft/world/InteractionResultHolder;", false));
                list.add(new InsnNode(Opcodes.ARETURN));
                list.add(skip);
                list.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                method.instructions.insert(list);
            } else if ("useOn".equals(method.name)
                    && "(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"
                    .equals(method.desc)) {
                LabelNode skip = new LabelNode();
                InsnList list = new InsnList();
                list.add(new VarInsnNode(Opcodes.ALOAD, 0));
                list.add(new VarInsnNode(Opcodes.ALOAD, 1));
                list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                        "net/minecraft/world/item/context/UseOnContext", "getPlayer",
                        "()Lnet/minecraft/world/entity/player/Player;", false));
                list.add(new VarInsnNode(Opcodes.ALOAD, 1));
                list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BRIDGE, "cancelUseOnContext",
                        "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Ljava/lang/Object;)Z", false));
                list.add(new JumpInsnNode(Opcodes.IFEQ, skip));
                list.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETSTATIC, RESULT, "FAIL",
                        "Lnet/minecraft/world/InteractionResult;"));
                list.add(new InsnNode(Opcodes.ARETURN));
                list.add(skip);
                list.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                method.instructions.insert(list);
            }
        }
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}

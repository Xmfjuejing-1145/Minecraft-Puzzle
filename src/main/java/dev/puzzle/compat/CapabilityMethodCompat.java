/*
 * Minecraft Puzzle
 * Copyright (C) 2026 OMS Work!
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 *
 * Commercial license: see COMMERCIAL.md.
 * WIP / experimental: this project is incomplete; do not use for daily play.
 */
package dev.puzzle.compat;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Grafts the Forge-style {@code getCapability(Capability, Direction)} method onto the vanilla
 * capability roots (Entity / BlockEntity / ItemStack / Level).
 *
 * <p>Real Forge resolves capabilities through the object's capability dispatcher; in this lane the
 * injected method delegates straight to {@code CapabilityAttachBridge.resolve(owner, capability,
 * side)}, which reads the providers attached to the owner in the family {@code AttachmentService}
 * (both auto-attached through the creation hook and explicitly attached through the event). The
 * first present {@code LazyOptional} wins; empty when no attached provider supplies the token.</p>
 *
 * <p>Idempotent: a root that already carries the Forge method (by name + descriptor) is left bare.
 * Frames are computed through {@link FrameSafeWriter} against the game class loader.</p>
 */
public final class CapabilityMethodCompat {

    private static final String BRIDGE = "net/minecraftforge/impl/CapabilityAttachBridge";
    private static final String BRIDGE_RESOLVE_DESC =
            "(Ljava/lang/Object;Lnet/minecraftforge/common/capabilities/Capability;Lnet/minecraft/core/Direction;)"
                    + "Lnet/minecraftforge/common/util/LazyOptional;";
    private static final String BRIDGE_RESOLVE_AT_DESC =
            "(Ljava/lang/Object;Ljava/lang/Object;Lnet/minecraftforge/common/capabilities/Capability;"
                    + "Lnet/minecraft/core/Direction;)Lnet/minecraftforge/common/util/LazyOptional;";

    /** Forge method descriptor installed on every root. */
    public static final String GET_CAPABILITY_DESC =
            "(Lnet/minecraftforge/common/capabilities/Capability;Lnet/minecraft/core/Direction;)"
                    + "Lnet/minecraftforge/common/util/LazyOptional;";

    /**
     * Forge world-level query descriptor installed on {@code Level} only:
     * {@code getCapability(Capability, BlockPos, Direction)} (inherited in Forge from the
     * {@code IForgeLevel} / block-getter extension; {@code FluidUtil.getFluidHandler(Level, BlockPos,
     * Direction)} and mods call it as {@code level.getCapability(cap, pos, side)}).
     */
    public static final String GET_CAPABILITY_AT_DESC =
            "(Lnet/minecraftforge/common/capabilities/Capability;Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/core/Direction;)Lnet/minecraftforge/common/util/LazyOptional;";

    private static final String ENTITY = "net/minecraft/world/entity/Entity";
    private static final String BLOCK_ENTITY = "net/minecraft/world/level/block/entity/BlockEntity";
    private static final String ITEM_STACK = "net/minecraft/world/item/ItemStack";
    private static final String LEVEL = "net/minecraft/world/level/Level";

    private static final Map<String, Boolean> TARGETS = new LinkedHashMap<>();

    static {
        TARGETS.put(ENTITY, Boolean.TRUE);
        TARGETS.put(BLOCK_ENTITY, Boolean.TRUE);
        TARGETS.put(ITEM_STACK, Boolean.TRUE);
        TARGETS.put(LEVEL, Boolean.TRUE);
    }

    private CapabilityMethodCompat() {
    }

    public static boolean appliesTo(String name) {
        return TARGETS.containsKey(name.replace('.', '/'));
    }

    public static byte[] patch(String name, byte[] bytes, ClassLoader loader) {
        String internal = name.replace('.', '/');
        if (!TARGETS.containsKey(internal)) {
            return bytes;
        }
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean grafted = false;
        if (!hasMethod(node, "getCapability", GET_CAPABILITY_DESC)) {
            node.methods.add(buildResolveMethod());
            System.out.println("[Puzzle] compat: Forge getCapability grafted onto " + internal);
            grafted = true;
        }
        if (LEVEL.equals(internal) && !hasMethod(node, "getCapability", GET_CAPABILITY_AT_DESC)) {
            node.methods.add(buildResolveAtMethod());
            System.out.println("[Puzzle] compat: Forge world-level getCapability(Capability, BlockPos, Direction) grafted onto "
                    + internal);
            grafted = true;
        }
        if (!grafted) {
            return bytes;
        }
        ClassWriter writer = new FrameSafeWriter(bytes, loader);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean hasMethod(ClassNode node, String name, String desc) {
        for (MethodNode method : node.methods) {
            if (name.equals(method.name) && desc.equals(method.desc)) {
                return true;
            }
        }
        return false;
    }

    private static MethodNode buildResolveMethod() {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "getCapability",
                GET_CAPABILITY_DESC, null, null);
        InsnList instructions = new InsnList();
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BRIDGE, "resolve",
                BRIDGE_RESOLVE_DESC, false));
        instructions.add(new InsnNode(Opcodes.ARETURN));
        method.instructions.add(instructions);
        return method;
    }

    /**
     * {@code getCapability(cap, pos, side)}: delegates to
     * {@code CapabilityAttachBridge.resolveAt(this, pos, cap, side)}, i.e. look up the block
     * entity at {@code pos} and resolve the capability on it.
     */
    private static MethodNode buildResolveAtMethod() {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "getCapability",
                GET_CAPABILITY_AT_DESC, null, null);
        InsnList instructions = new InsnList();
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 3));
        instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BRIDGE, "resolveAt",
                BRIDGE_RESOLVE_AT_DESC, false));
        instructions.add(new InsnNode(Opcodes.ARETURN));
        method.instructions.add(instructions);
        return method;
    }
}

/*
 * Minecraft Puzzle
 * Copyright (C) 2026 OMS Work!
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * WIP / experimental: this project is incomplete; do not use for daily play.
 */
package net.minecraftforge.eventbus;

import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventListener;

import java.lang.ClassLoader;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

/**
 * ASM-backed {@link IEventListenerFactory}, mirrored after
 * {@code net.minecraftforge.eventbus.ClassLoaderFactory} in {@code eventbus-6.2.33.jar}
 * (wrapper generation verified with {@code javap -c}).
 *
 * <p>For each {@code @SubscribeEvent} method this factory builds a small wrapper class on the
 * ASM {@link ClassNode}: the class implements {@link IEventListener}, keeps the subscriber
 * instance in a private {@code instance} field (instance methods only) and its
 * {@code invoke(Event)} method casts the event and forwards the call to the subscriber method.
 * The wrapper is serialised with a {@link ClassWriter} (flags {@code 0}, as the reference) and
 * defined through the {@link ASMClassLoader}; the newly defined class is then instantiated and
 * returned as an {@link IEventListener}.</p>
 *
 * <p>Difference from the reference: real Forge hands the generated node to ModLauncher and loads
 * the wrapper through the game class loader. The Puzzle runtime has no ModLauncher transform
 * pipeline, so the wrapper is defined locally in the dedicated {@link ASMClassLoader} instead;
 * the generated class is nevertheless real bytecode that loads, instantiates and dispatches.</p>
 */
public final class AsmListenerFactory implements IEventListenerFactory {

    /** {@code IEventListener} internal name, the sole interface implemented by wrappers. */
    private static final String HANDLER_DESC = Type.getInternalName(IEventListener.class);

    /** {@code invoke(Event)} method descriptor, matching the reference {@code HANDLER_FUNC_DESC}. */
    private static final String HANDLER_FUNC_DESC =
            Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(Event.class));

    /** Reflective fallback for package-private owners that the wrapper cannot access cross-loader. */
    private static final ReflectionListenerFactory REFLECTIVE = new ReflectionListenerFactory();

    /** Reference method → generated wrapper class, mirroring the reference {@code Method → Class} cache. */
    private static final Map<Method, Class<?>> WRAPPERS = new ConcurrentHashMap<>();

    @Override
    public IEventListener create(Method method, Object target) throws InstantiationException,
            IllegalAccessException, IllegalArgumentException, InvocationTargetException,
            NoSuchMethodException, SecurityException, ClassNotFoundException {
        Class<?> wrapper = createWrapper(method);
        Class<?> owner = method.getDeclaringClass();
        if (!Modifier.isPublic(owner.getModifiers())) {
            // The generated wrapper lives in its own loader; a package-private subscriber would be
            // a different runtime package and fail the cross-loader access check. Hand such owners
            // to the reflective listener; the ASM wrapper is still generated and cached above.
            return REFLECTIVE.create(method, target);
        }
        Object instance;
        if (Modifier.isStatic(method.getModifiers())) {
            Constructor<?> constructor = wrapper.getDeclaredConstructor();
            instance = constructor.newInstance();
        } else {
            Constructor<?> constructor = wrapper.getConstructor(Object.class);
            instance = constructor.newInstance(target);
        }
        return (IEventListener) instance;
    }

    /** Generates (or returns the cached) wrapper class for the given subscriber method. */
    protected Class<?> createWrapper(Method method) throws ClassNotFoundException {
        return WRAPPERS.computeIfAbsent(method, m -> {
            String unique = getUniqueName(m);
            ClassNode node = new ClassNode();
            transformNode(unique, m, node);
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            byte[] bytes = writer.toByteArray();
            ClassLoader parent = m.getDeclaringClass().getClassLoader();
            ASMClassLoader loader = new ASMClassLoader(parent);
            return loader.define(sanitizeBinaryName(unique), bytes);
        });
    }

    /**
     * Builds the wrapper {@link ClassNode} for {@code method}, following the reference
     * {@code ClassLoaderFactory.transformNode} bytecode:
     * <ul>
     *   <li>class name {@code uniqueName} (dots to slashes), super {@code java/lang/Object},
     *       interface {@code IEventListener};</li>
     *   <li>non-static methods keep a private {@code instance} field bound by the constructor;</li>
     *   <li>{@code invoke(Event)} loads the instance (if any), casts the event to the subscriber
     *       event type and invokes the subscriber method via {@code invokestatic} /
     *       {@code invokevirtual} / {@code invokeinterface}.</li>
     * </ul>
     */
    static void transformNode(String uniqueName, Method method, ClassNode node) {
        boolean stat = Modifier.isStatic(method.getModifiers());
        boolean itf = method.getDeclaringClass().isInterface();
        // The reference unique name starts with the (possibly empty) package name; a default-package
        // subscriber yields a leading dot/slash that is not a legal binary or internal class name,
        // so strip leading separators before deriving the internal name.
        String internal = sanitizeBinaryName(uniqueName).replace('.', '/');
        String owner = Type.getInternalName(method.getDeclaringClass());
        String eventType = Type.getInternalName(method.getParameterTypes()[0]);

        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, internal, null,
                "java/lang/Object", new String[]{HANDLER_DESC});
        node.visitSource(uniqueName + ".dynamic", null);

        if (!stat) {
            node.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "instance",
                    "Ljava/lang/Object;", null, null).visitEnd();
        }

        String constructorDesc = stat ? "()V" : "(Ljava/lang/Object;)V";
        MethodVisitor constructor = node.visitMethod(Opcodes.ACC_PUBLIC, "<init>",
                constructorDesc, null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        if (!stat) {
            constructor.visitVarInsn(Opcodes.ALOAD, 0);
            constructor.visitVarInsn(Opcodes.ALOAD, 1);
            constructor.visitFieldInsn(Opcodes.PUTFIELD, internal, "instance", "Ljava/lang/Object;");
        }
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(2, 2);
        constructor.visitEnd();

        MethodVisitor invoke = node.visitMethod(Opcodes.ACC_PUBLIC, "invoke",
                HANDLER_FUNC_DESC, null, null);
        invoke.visitCode();
        if (!stat) {
            invoke.visitVarInsn(Opcodes.ALOAD, 0);
            invoke.visitFieldInsn(Opcodes.GETFIELD, internal, "instance", "Ljava/lang/Object;");
            invoke.visitTypeInsn(Opcodes.CHECKCAST, owner);
        }
        invoke.visitVarInsn(Opcodes.ALOAD, 1);
        invoke.visitTypeInsn(Opcodes.CHECKCAST, eventType);
        int opcode = stat ? Opcodes.INVOKESTATIC
                : (itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL);
        invoke.visitMethodInsn(opcode, owner, method.getName(),
                Type.getMethodDescriptor(method), itf);
        invoke.visitInsn(Opcodes.RETURN);
        invoke.visitMaxs(2, 2);
        invoke.visitEnd();

        node.visitEnd();
    }

    /** Whether a generated wrapper class exists for the given declared subscriber class. */
    static boolean hasWrapperFor(Class<?> declaredClass) {
        for (Method method : WRAPPERS.keySet()) {
            if (method.getDeclaringClass() == declaredClass) {
                return true;
            }
        }
        return false;
    }

    /** Whether a generated wrapper class exists for the declared subscriber class of the given name. */
    static boolean hasWrapperForClassName(String className) {
        for (Method method : WRAPPERS.keySet()) {
            if (method.getDeclaringClass().getName().equals(className)) {
                return true;
            }
        }
        return false;
    }

    /** All generated wrapper classes defined so far (for diagnostics / self-test assertions). */
    public static List<Class<?>> generatedWrapperClasses() {
        return new ArrayList<>(WRAPPERS.values());
    }

    /** Strips leading separators so the reference-style unique name is a legal binary class name. */
    private static String sanitizeBinaryName(String uniqueName) {
        String cleaned = uniqueName.replace('/', '.');
        while (cleaned.startsWith(".")) {
            cleaned = cleaned.substring(1);
        }
        return cleaned;
    }
}

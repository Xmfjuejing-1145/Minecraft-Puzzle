/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.utility;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 形状桩 (shape stub) for Forge's {@code ObfuscationReflectionHelper}.
 *
 * <p>Real Forge resolves obfuscated/SRG member names through the ModLauncher name mapping service.
 * Puzzle runs against mojmap names, so this helper walks the class hierarchy bottom-up and looks
 * the field up by the given name; if that fails it tries a couple of {@code f_} / trailing
 * {@code _} SRG-style spellings as a best effort. Members that still cannot be found raise a
 * {@link ReflectiveOperationException} wrapped in a {@link RuntimeException}.</p>
 *
 * <p>Signatures follow the Forge 1.21.1 fmlcore surface, with the classic typed-class overloads
 * kept for older source trees. This is a compatibility shim only: it does not remap names.</p>
 */
public final class ObfuscationReflectionHelper {

    private ObfuscationReflectionHelper() {
    }

    /** Finds a field by name, walking superclasses bottom-up. */
    public static <T> Field findField(Class<? super T> clazz, String name) {
        return findField(clazz, name, null);
    }

    /** Finds a field by name whose assignable type matches {@code fieldType} (null = any type). */
    public static <T> Field findField(Class<? super T> clazz, String name, Class<?> fieldType) {
        NoSuchFieldException last = null;
        for (Class<?> current = clazz; current != null; current = current.getSuperclass()) {
            for (String candidate : nameVariants(name)) {
                try {
                    Field field = current.getDeclaredField(candidate);
                    if (fieldType == null || fieldType.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        return field;
                    }
                } catch (NoSuchFieldException failure) {
                    last = failure;
                }
            }
        }
        throw new RuntimeException("Could not find field " + name + " on " + clazz, last);
    }

    /** Reads a private/protected field value reflectively. */
    public static <T, E> T getPrivateValue(Class<? super E> clazz, E instance, String name) {
        return getPrivateValue(clazz, instance, name, null);
    }

    /** Reads a field value reflectively, checking the declared type against {@code fieldType}. */
    @SuppressWarnings("unchecked")
    public static <T, E> T getPrivateValue(Class<? super E> clazz, E instance, String name,
                                            Class<?> fieldType) {
        try {
            Field field = findField(clazz, name, fieldType);
            return (T) field.get(instance);
        } catch (ReflectiveOperationException failure) {
            throw new RuntimeException("Could not read field " + name + " on " + clazz, failure);
        }
    }

    /** Writes a private/protected field value reflectively. */
    public static <T, E> void setPrivateValue(Class<? super T> clazz, T instance, E value,
                                              String name) {
        setPrivateValue(clazz, instance, value, name, null);
    }

    /** Writes a field value reflectively, checking the declared type against {@code fieldType}. */
    public static <T, E> void setPrivateValue(Class<? super T> clazz, T instance, E value,
                                              String name, Class<?> fieldType) {
        try {
            Field field = findField(clazz, name, fieldType);
            field.set(instance, value);
        } catch (ReflectiveOperationException failure) {
            throw new RuntimeException("Could not set field " + name + " on " + clazz, failure);
        }
    }

    /** Finds a method by name and parameter types, walking superclasses bottom-up. */
    public static Method findMethod(Class<?> clazz, String name, Class<?>... parameterTypes) {
        NoSuchMethodException last = null;
        for (Class<?> current = clazz; current != null; current = current.getSuperclass()) {
            try {
                return current.getDeclaredMethod(name, parameterTypes);
            } catch (NoSuchMethodException failure) {
                last = failure;
            }
        }
        throw new RuntimeException("Could not find method " + name + " on " + clazz, last);
    }

    /** Finds a constructor by parameter types. */
    public static <T> Constructor<T> findConstructor(Class<T> clazz, Class<?>... parameterTypes) {
        try {
            return clazz.getDeclaredConstructor(parameterTypes);
        } catch (NoSuchMethodException failure) {
            throw new RuntimeException("Could not find constructor on " + clazz, failure);
        }
    }

    /** Best-effort SRG-style spellings: exact name, stripped {@code f_} prefix / trailing
     *  {@code _}, and appended trailing {@code _}. */
    private static List<String> nameVariants(String name) {
        Set<String> variants = new LinkedHashSet<>();
        variants.add(name);
        if (name.startsWith("f_") && name.endsWith("_") && name.length() > 3) {
            variants.add(name.substring(2, name.length() - 1));
        }
        variants.add(name + "_");
        return new ArrayList<>(variants);
    }
}

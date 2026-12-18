/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.common;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.ConfigFormat;
import com.electronwill.nightconfig.core.ConfigSpec;
import com.electronwill.nightconfig.core.EnumGetMethod;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.FileConfig;
import net.minecraftforge.fml.config.IConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Forge 1.21.1 config spec backed by NightConfig. Mirrors the real
 * {@code net.minecraftforge.common.ForgeConfigSpec} surface: a {@link Builder} defines values
 * (with comments / translations / ranges / validators) into a spec tree; the loaded
 * {@link CommentedConfig} is attached with {@link #acceptConfig(CommentedConfig)} and the
 * {@link ConfigValue} handles then read/write through it.
 *
 * <p>When no config file is attached yet (or a value is missing/invalid) {@code get()} returns the
 * declared default, so mods can always read their config safely.</p>
 */
public class ForgeConfigSpec implements IConfigSpec<ForgeConfigSpec> {

    private final Map<List<String>, String> levelComments;
    private final Map<List<String>, String> levelTranslationKeys;
    /** Tree whose leaves are {@link ConfigValue} handles (getValues()). */
    private final UnmodifiableConfig values;
    /** Tree whose leaves are {@link ValueSpec} definitions (getSpec()). */
    private final UnmodifiableConfig specTree;
    /** All defined values in declaration order. */
    private final List<ConfigValue<?>> allValues;
    private volatile Config childConfig;
    private volatile boolean isCorrecting;

    private ForgeConfigSpec(Builder builder) {
        this.levelComments = builder.levelComments;
        this.levelTranslationKeys = builder.levelTranslationKeys;
        this.values = builder.valuesTree;
        this.specTree = builder.storage;
        this.allValues = Collections.unmodifiableList(new ArrayList<>(builder.values));
        for (ConfigValue<?> value : this.allValues) {
            value.spec = this;
        }
    }

    public String getLevelComment(List<String> path) {
        return levelComments.get(List.copyOf(path));
    }

    public String getLevelTranslationKey(List<String> path) {
        return levelTranslationKeys.get(List.copyOf(path));
    }

    /** Attaches the live config data. */
    public void setConfig(CommentedConfig config) {
        this.childConfig = config;
        if (config != null && !isCorrect(config)) {
            String name = config instanceof FileConfig file ? file.getNioPath().toString() : "unknown";
            System.err.println("[Puzzle] ForgeConfigSpec: config " + name + " is not correct");
        }
    }

    @Override
    public void acceptConfig(CommentedConfig config) {
        setConfig(config);
    }

    @Override
    public boolean isCorrecting() {
        return isCorrecting;
    }

    public boolean isLoaded() {
        return childConfig != null;
    }

    /** The spec tree (leaves are {@link ValueSpec}). */
    public UnmodifiableConfig getSpec() {
        return specTree;
    }

    /** The values tree (leaves are {@link ConfigValue}). */
    public UnmodifiableConfig getValues() {
        return values;
    }

    public List<ConfigValue<?>> values() {
        return allValues;
    }

    @Override
    public void afterReload() {
        for (ConfigValue<?> value : allValues) {
            value.clearCache();
        }
    }

    public void save() {
        Config config = childConfig;
        Objects.requireNonNull(config, "Cannot save config value without assigned Config object present");
        if (config instanceof FileConfig file) {
            file.save();
        }
    }

    @Override
    public synchronized boolean isCorrect(CommentedConfig config) {
        if (config == null) {
            return false;
        }
        return isTreeCorrect(specTree, config);
    }

    private boolean isTreeCorrect(UnmodifiableConfig spec, UnmodifiableConfig config) {
        for (UnmodifiableConfig.Entry entry : spec.entrySet()) {
            String key = entry.getKey();
            Object specVal = entry.getValue();
            if (specVal instanceof ValueSpec valueSpec) {
                if (!config.contains(List.of(key)) && !config.contains(key)) {
                    return false;
                }
                Object raw = config.getRaw(List.of(key));
                if (raw == null || !valueSpec.test(raw)) {
                    return false;
                }
            } else if (specVal instanceof UnmodifiableConfig sub) {
                Object raw = config.getRaw(List.of(key));
                if (!(raw instanceof UnmodifiableConfig child)) {
                    return false;
                }
                if (!isTreeCorrect(sub, child)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public int correct(CommentedConfig config) {
        return correct(config, null, null);
    }

    public synchronized int correct(CommentedConfig config, ConfigSpec.CorrectionListener listener) {
        return correct(config, listener, null);
    }

    public synchronized int correct(CommentedConfig config, ConfigSpec.CorrectionListener listener,
                                    ConfigSpec.CorrectionListener commentListener) {
        if (config == null) {
            return 0;
        }
        isCorrecting = true;
        try {
            return correctTree(specTree, config, new ArrayList<>(), new ArrayList<>(), listener, commentListener);
        } finally {
            isCorrecting = false;
        }
    }

    private int correctTree(UnmodifiableConfig spec, CommentedConfig config, List<String> path,
                            List<String> relativePath, ConfigSpec.CorrectionListener listener,
                            ConfigSpec.CorrectionListener commentListener) {
        int corrections = 0;
        for (UnmodifiableConfig.Entry entry : spec.entrySet()) {
            String key = entry.getKey();
            Object specVal = entry.getValue();
            List<String> childPath = new ArrayList<>(path);
            childPath.add(key);
            List<String> childRelative = new ArrayList<>(relativePath);
            childRelative.add(key);
            if (specVal instanceof ValueSpec valueSpec) {
                boolean present = config.contains(childRelative);
                Object current = present ? config.getRaw(childRelative) : null;
                if (!present || !valueSpec.test(current)) {
                    Object corrected = copyDefault(valueSpec.getDefault());
                    config.set(childRelative, corrected);
                    corrections++;
                    if (listener != null) {
                        listener.onCorrect(present ? ConfigSpec.CorrectionAction.REPLACE
                                : ConfigSpec.CorrectionAction.ADD, childPath, current, corrected);
                    }
                }
                String comment = valueSpec.getComment();
                if (comment != null && config.getComment(childRelative) == null) {
                    config.setComment(childRelative, comment);
                    if (commentListener != null) {
                        commentListener.onCorrect(ConfigSpec.CorrectionAction.ADD, childPath, null, comment);
                    }
                }
            } else if (specVal instanceof UnmodifiableConfig sub) {
                Object raw = config.getRaw(childRelative);
                CommentedConfig child;
                if (raw instanceof CommentedConfig commented) {
                    child = commented;
                } else if (raw instanceof Config plain) {
                    child = config.createSubConfig();
                    child.addAll(plain);
                    config.set(childRelative, child);
                } else {
                    child = config.createSubConfig();
                    config.set(childRelative, child);
                    corrections++;
                    if (listener != null) {
                        listener.onCorrect(raw == null ? ConfigSpec.CorrectionAction.ADD
                                : ConfigSpec.CorrectionAction.REPLACE, childPath, raw, child);
                    }
                }
                String levelComment = levelComments.get(List.copyOf(childPath));
                if (levelComment != null && config.getComment(childRelative) == null) {
                    config.setComment(childRelative, levelComment);
                }
                corrections += correctTree(sub, child, childPath, new ArrayList<>(), listener, commentListener);
            }
        }
        return corrections;
    }

    private static Object copyDefault(Object value) {
        if (value instanceof List<?> list) {
            return new ArrayList<>(list);
        }
        return value;
    }

    // ---- UnmodifiableConfig delegation (values tree) ----

    @Override
    public <T> T getRaw(List<String> path) {
        return values.getRaw(path);
    }

    @Override
    public boolean contains(List<String> path) {
        return values.contains(path);
    }

    @Override
    public int size() {
        return values.size();
    }

    @Override
    public Map<String, Object> valueMap() {
        return values.valueMap();
    }

    @Override
    public java.util.Set<? extends UnmodifiableConfig.Entry> entrySet() {
        return values.entrySet();
    }

    @Override
    public ConfigFormat<?> configFormat() {
        return values.configFormat();
    }

    // ------------------------------------------------------------------------------------------

    /** Restart requirement of a config value. */
    public enum RestartType {
        NONE, WORLD, GAME
    }

    /** Numeric range with Forge's Range shape (also a validator/corrector). */
    public static class Range<V extends Comparable<? super V>> implements Predicate<Object> {
        private final Class<? extends V> clazz;
        private final V min;
        private final V max;

        public Range(Class<? extends V> clazz, V min, V max) {
            this.clazz = clazz;
            this.min = min;
            this.max = max;
        }

        public Class<? extends V> getClazz() {
            return clazz;
        }

        public V getMin() {
            return min;
        }

        public V getMax() {
            return max;
        }

        private V cast(Object value) {
            if (value == null) {
                return null;
            }
            if (clazz == Integer.class && value instanceof Number n) {
                return clazz.cast(n.intValue());
            }
            if (clazz == Long.class && value instanceof Number n) {
                return clazz.cast(n.longValue());
            }
            if (clazz == Double.class && value instanceof Number n) {
                return clazz.cast(n.doubleValue());
            }
            if (clazz == Float.class && value instanceof Number n) {
                return clazz.cast(n.floatValue());
            }
            if (clazz == Short.class && value instanceof Number n) {
                return clazz.cast(n.shortValue());
            }
            if (clazz == Byte.class && value instanceof Number n) {
                return clazz.cast(n.byteValue());
            }
            return clazz.isInstance(value) ? clazz.cast(value) : null;
        }

        @Override
        public boolean test(Object value) {
            V v = cast(value);
            if (v == null) {
                return false;
            }
            if (v instanceof Double d && (d.isNaN() || d.isInfinite())) {
                return false;
            }
            if (v instanceof Float f && (f.isNaN() || f.isInfinite())) {
                return false;
            }
            return v.compareTo(min) >= 0 && v.compareTo(max) <= 0;
        }

        public Object correct(Object value, Object defaultValue) {
            return test(value) ? value : defaultValue;
        }

        @Override
        public String toString() {
            return "Range [min=" + min + ", max=" + max + "]";
        }
    }

    /** Definition of a single config value (validator / default / comment / range). */
    public static class ValueSpec {
        private final Supplier<?> supplier;
        private final Predicate<Object> validator;
        private final String comment;
        private final String langKey;
        private final Range<?> range;
        private final boolean worldRestart;
        private final Class<?> clazz;

        public ValueSpec(Supplier<?> supplier, Predicate<Object> validator, String comment,
                         String langKey, boolean worldRestart, Range<?> range, Class<?> clazz) {
            this.supplier = supplier;
            this.validator = validator;
            this.comment = comment;
            this.langKey = langKey;
            this.range = range;
            this.worldRestart = worldRestart;
            this.clazz = clazz;
        }

        public ValueSpec(String comment, String langKey, boolean worldRestart, Range<?> range,
                         Class<?> clazz, Supplier<?> supplier, Predicate<Object> validator) {
            this(supplier, validator, comment, langKey, worldRestart, range, clazz);
        }

        public String getComment() {
            return comment;
        }

        public String getTranslationKey() {
            return langKey;
        }

        @SuppressWarnings("unchecked")
        public <V extends Comparable<? super V>> Range<V> getRange() {
            return (Range<V>) range;
        }

        public boolean needsWorldRestart() {
            return worldRestart;
        }

        public Class<?> getClazz() {
            return clazz;
        }

        public boolean test(Object value) {
            return validator == null || validator.test(value);
        }

        public Object correct(Object value) {
            return test(value) ? value : getDefault();
        }

        public Object getDefault() {
            return supplier.get();
        }
    }

    public static class Builder {

        private final Config storage = Config.inMemory();
        private final Config valuesTree = Config.inMemory();
        private final Map<List<String>, String> levelComments = new LinkedHashMap<>();
        private final Map<List<String>, String> levelTranslationKeys = new LinkedHashMap<>();
        private final List<String> currentPath = new ArrayList<>();
        private final List<ConfigValue<?>> values = new ArrayList<>();
        private String pendingComment;
        private String pendingTranslation;
        private boolean pendingWorldRestart;

        public Builder() {
        }

        public Builder comment(String comment) {
            if (comment == null) {
                return this;
            }
            if (pendingComment == null) {
                pendingComment = comment;
            } else {
                pendingComment = pendingComment + "\n" + comment;
            }
            return this;
        }

        public Builder comment(String... comment) {
            if (comment != null) {
                for (String line : comment) {
                    comment(line);
                }
            }
            return this;
        }

        public Builder translation(String translation) {
            this.pendingTranslation = translation;
            return this;
        }

        public Builder worldRestart() {
            this.pendingWorldRestart = true;
            return this;
        }

        public Builder gameRestart() {
            this.pendingWorldRestart = true;
            return this;
        }

        public Builder push(String node) {
            return push(List.of(node));
        }

        public Builder push(List<String> path) {
            if (path != null) {
                currentPath.addAll(path);
            }
            List<String> nodePath = List.copyOf(currentPath);
            if (pendingComment != null && !currentPath.isEmpty()) {
                levelComments.put(nodePath, pendingComment);
                pendingComment = null;
            }
            if (pendingTranslation != null && !currentPath.isEmpty()) {
                levelTranslationKeys.put(nodePath, pendingTranslation);
                pendingTranslation = null;
            }
            return this;
        }

        public Builder pop() {
            if (!currentPath.isEmpty()) {
                currentPath.remove(currentPath.size() - 1);
            }
            return this;
        }

        public Builder pop(int count) {
            for (int i = 0; i < count; i++) {
                pop();
            }
            return this;
        }

        private List<String> pathOf(String key) {
            List<String> full = new ArrayList<>(currentPath);
            if (key != null && !key.isEmpty()) {
                for (String part : key.split("\\.")) {
                    if (!part.isEmpty()) {
                        full.add(part);
                    }
                }
            }
            return full;
        }

        private List<String> pathOf(List<String> key) {
            List<String> full = new ArrayList<>(currentPath);
            if (key != null) {
                full.addAll(key);
            }
            return full;
        }

        private String takeComment() {
            String c = pendingComment;
            pendingComment = null;
            return c;
        }

        private String takeTranslation() {
            String t = pendingTranslation;
            pendingTranslation = null;
            return t;
        }

        private boolean takeWorldRestart() {
            boolean w = pendingWorldRestart;
            pendingWorldRestart = false;
            return w;
        }

        private ValueSpec makeValueSpec(Supplier<?> supplier, Predicate<Object> validator,
                                        Range<?> range, Class<?> clazz) {
            return new ValueSpec(supplier, validator, takeComment(), takeTranslation(),
                    takeWorldRestart(), range, clazz);
        }

        private void put(List<String> full, ConfigValue<?> value, ValueSpec valueSpec) {
            List<String> path = List.copyOf(full);
            storage.set(path, valueSpec);
            valuesTree.set(path, value);
            values.add(value);
        }

        private static Predicate<Object> typeValidator(Class<?> clazz) {
            return o -> {
                if (o == null) {
                    return false;
                }
                if (clazz != null && clazz.isInstance(o)) {
                    return true;
                }
                return (clazz == Integer.class || clazz == Long.class || clazz == Double.class
                        || clazz == Float.class || clazz == Short.class || clazz == Byte.class)
                        && o instanceof Number;
            };
        }

        // ---- boolean ----

        public BooleanValue define(String key, boolean defaultValue) {
            return defineBoolean(pathOf(key), () -> defaultValue);
        }

        public BooleanValue define(List<String> key, boolean defaultValue) {
            return defineBoolean(pathOf(key), () -> defaultValue);
        }

        public BooleanValue define(String key, Supplier<Boolean> defaultValue) {
            return defineBoolean(pathOf(key), defaultValue);
        }

        public BooleanValue define(List<String> key, Supplier<Boolean> defaultValue) {
            return defineBoolean(pathOf(key), defaultValue);
        }

        private BooleanValue defineBoolean(List<String> full, Supplier<Boolean> defaultValue) {
            BooleanValue value = new BooleanValue(this, full, defaultValue);
            put(full, value, makeValueSpec(defaultValue, typeValidator(Boolean.class), null, Boolean.class));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        // ---- generic ----

        public <T> ConfigValue<T> define(String key, T defaultValue) {
            return defineInternal(pathOf(key), defaultValue);
        }

        public <T> ConfigValue<T> define(List<String> key, T defaultValue) {
            return defineInternal(pathOf(key), defaultValue);
        }

        public <T> ConfigValue<T> define(String key, T defaultValue, Predicate<Object> validator) {
            return defineInternal(pathOf(key), defaultValue, validator);
        }

        public <T> ConfigValue<T> define(List<String> key, T defaultValue, Predicate<Object> validator) {
            return defineInternal(pathOf(key), defaultValue, validator);
        }

        public <T> ConfigValue<T> define(String key, Supplier<T> defaultSupplier, Predicate<Object> validator) {
            return define(pathOf(key), defaultSupplier, validator);
        }

        public <T> ConfigValue<T> define(List<String> key, Supplier<T> defaultSupplier, Predicate<Object> validator) {
            T sample = defaultSupplier.get();
            return defineInternal(pathOf(key), sample == null ? null : sample.getClass(),
                    defaultSupplier, validator, null, null);
        }

        public <T> ConfigValue<T> define(List<String> key, Supplier<T> defaultSupplier,
                                         Predicate<Object> validator, Class<?> clazz) {
            return defineInternal(pathOf(key), clazz, defaultSupplier, validator, null, clazz);
        }

        public <T> ConfigValue<T> define(List<String> key, ValueSpec valueSpec, Supplier<T> defaultSupplier) {
            List<String> full = pathOf(key);
            ConfigValue<T> value = new ConfigValue<>(this, full, defaultSupplier);
            put(full, value, valueSpec);
            value.valueSpec = valueSpec;
            return value;
        }

        private <T> ConfigValue<T> defineInternal(List<String> full, T defaultValue) {
            Class<?> clazz = defaultValue == null ? null : defaultValue.getClass();
            return defineInternal(full, clazz, () -> defaultValue, typeValidator(clazz), null, clazz);
        }

        private <T> ConfigValue<T> defineInternal(List<String> full, T defaultValue, Predicate<Object> validator) {
            Class<?> clazz = defaultValue == null ? null : defaultValue.getClass();
            return defineInternal(full, clazz, () -> defaultValue, validator, null, clazz);
        }

        private <T> ConfigValue<T> defineInternal(List<String> full, Class<?> clazz, Supplier<T> defaultSupplier,
                                                  Predicate<Object> validator, Range<?> range, Class<?> specClazz) {
            Predicate<Object> effective = validator != null ? validator : typeValidator(clazz);
            ConfigValue<T> value = new ConfigValue<>(this, full, defaultSupplier);
            put(full, value, makeValueSpec(defaultSupplier, effective, range, specClazz));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        // ---- enum ----

        private <V extends Enum<V>> EnumValue<V> defineEnumAt(List<String> full, Supplier<V> defaultSupplier,
                                                              EnumGetMethod converter,
                                                              Predicate<Object> validator, Class<V> clazz) {
            EnumGetMethod effectiveConverter = converter == null ? EnumGetMethod.NAME_IGNORECASE : converter;
            Predicate<Object> effective = validator != null ? validator
                    : enumValidator(effectiveConverter, null, clazz);
            EnumValue<V> value = new EnumValue<>(this, full, defaultSupplier, effectiveConverter, clazz);
            put(full, value, makeValueSpec(defaultSupplier, effective, null, clazz));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue) {
            return defineEnum(key, defaultValue, EnumGetMethod.NAME_IGNORECASE);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, EnumGetMethod converter) {
            return defineEnumAt(pathOf(key), () -> defaultValue, converter, null, defaultValue.getDeclaringClass());
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue) {
            return defineEnum(key, defaultValue, EnumGetMethod.NAME_IGNORECASE);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue, EnumGetMethod converter) {
            return defineEnumAt(pathOf(key), () -> defaultValue, converter, null, defaultValue.getDeclaringClass());
        }

        @SafeVarargs
        public final <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, V... acceptableValues) {
            return defineEnum(key, defaultValue, EnumGetMethod.NAME_IGNORECASE,
                    java.util.Arrays.asList(acceptableValues));
        }

        @SafeVarargs
        public final <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue,
                                                                 EnumGetMethod converter, V... acceptableValues) {
            return defineEnum(key, defaultValue, converter, java.util.Arrays.asList(acceptableValues));
        }

        @SafeVarargs
        public final <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue, V... acceptableValues) {
            return defineEnum(key, defaultValue, EnumGetMethod.NAME_IGNORECASE,
                    java.util.Arrays.asList(acceptableValues));
        }

        @SafeVarargs
        public final <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue,
                                                                 EnumGetMethod converter, V... acceptableValues) {
            return defineEnum(key, defaultValue, converter, java.util.Arrays.asList(acceptableValues));
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, Collection<V> acceptableValues) {
            return defineEnum(key, defaultValue, EnumGetMethod.NAME_IGNORECASE, acceptableValues);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, EnumGetMethod converter,
                                                           Collection<V> acceptableValues) {
            EnumGetMethod effectiveConverter = converter == null ? EnumGetMethod.NAME_IGNORECASE : converter;
            Class<V> clazz = defaultValue.getDeclaringClass();
            return defineEnumAt(pathOf(key), () -> defaultValue, effectiveConverter,
                    enumValidator(effectiveConverter, acceptableValues, clazz), clazz);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue,
                                                           Collection<V> acceptableValues) {
            return defineEnum(key, defaultValue, EnumGetMethod.NAME_IGNORECASE, acceptableValues);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue, EnumGetMethod converter,
                                                           Collection<V> acceptableValues) {
            EnumGetMethod effectiveConverter = converter == null ? EnumGetMethod.NAME_IGNORECASE : converter;
            Class<V> clazz = defaultValue.getDeclaringClass();
            return defineEnumAt(pathOf(key), () -> defaultValue, effectiveConverter,
                    enumValidator(effectiveConverter, acceptableValues, clazz), clazz);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, Predicate<Object> validator) {
            return defineEnumAt(pathOf(key), () -> defaultValue, EnumGetMethod.NAME_IGNORECASE, validator,
                    defaultValue.getDeclaringClass());
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, EnumGetMethod converter,
                                                           Predicate<Object> validator) {
            return defineEnumAt(pathOf(key), () -> defaultValue, converter, validator,
                    defaultValue.getDeclaringClass());
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue, Predicate<Object> validator) {
            return defineEnumAt(pathOf(key), () -> defaultValue, EnumGetMethod.NAME_IGNORECASE, validator,
                    defaultValue.getDeclaringClass());
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue, EnumGetMethod converter,
                                                           Predicate<Object> validator) {
            return defineEnumAt(pathOf(key), () -> defaultValue, converter, validator,
                    defaultValue.getDeclaringClass());
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, Supplier<V> defaultSupplier,
                                                           Predicate<Object> validator, Class<V> clazz) {
            return defineEnumAt(pathOf(key), defaultSupplier, EnumGetMethod.NAME_IGNORECASE, validator, clazz);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, Supplier<V> defaultSupplier,
                                                           EnumGetMethod converter, Predicate<Object> validator,
                                                           Class<V> clazz) {
            return defineEnumAt(pathOf(key), defaultSupplier, converter, validator, clazz);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, Supplier<V> defaultSupplier,
                                                           Predicate<Object> validator, Class<V> clazz) {
            return defineEnumAt(pathOf(key), defaultSupplier, EnumGetMethod.NAME_IGNORECASE, validator, clazz);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, Supplier<V> defaultSupplier,
                                                           EnumGetMethod converter, Predicate<Object> validator,
                                                           Class<V> clazz) {
            return defineEnumAt(pathOf(key), defaultSupplier, converter, validator, clazz);
        }

        private static <V extends Enum<V>> Predicate<Object> enumValidator(EnumGetMethod converter,
                                                                             Collection<V> allowed, Class<V> clazz) {
            return o -> {
                try {
                    V v = converter.get(o, clazz);
                    return v != null && (allowed == null || allowed.contains(v));
                } catch (Throwable ignored) {
                    return false;
                }
            };
        }

        // ---- defineInRange primitives ----

        private Predicate<Object> rangeValidator(Number min, Number max) {
            return o -> {
                if (!(o instanceof Number n)) {
                    return false;
                }
                if (o instanceof Double d && (d.isNaN() || d.isInfinite())) {
                    return false;
                }
                if (o instanceof Float f && (f.isNaN() || f.isInfinite())) {
                    return false;
                }
                if (min instanceof Integer && max instanceof Integer) {
                    return n instanceof Byte || n instanceof Short || n instanceof Integer || n instanceof Long
                            ? n.longValue() >= min.longValue() && n.longValue() <= max.longValue()
                            : false;
                }
                double v = n.doubleValue();
                return v >= min.doubleValue() && v <= max.doubleValue();
            };
        }

        private IntValue defineIntInRange(List<String> full, Supplier<Integer> defaultValue, int min, int max) {
            IntValue value = new IntValue(this, full, defaultValue);
            put(full, value, makeValueSpec(defaultValue, rangeValidator(min, max), new Range<>(Integer.class, min, max), Integer.class));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        public IntValue defineInRange(String key, int defaultValue, int min, int max) {
            return defineIntInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public IntValue defineInRange(List<String> key, int defaultValue, int min, int max) {
            return defineIntInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public IntValue defineInRange(String key, Supplier<Integer> defaultValue, int min, int max) {
            return defineIntInRange(pathOf(key), defaultValue, min, max);
        }

        public IntValue defineInRange(List<String> key, Supplier<Integer> defaultValue, int min, int max) {
            return defineIntInRange(pathOf(key), defaultValue, min, max);
        }

        private LongValue defineLongInRange(List<String> full, Supplier<Long> defaultValue, long min, long max) {
            LongValue value = new LongValue(this, full, defaultValue);
            put(full, value, makeValueSpec(defaultValue, rangeValidator(min, max), new Range<>(Long.class, min, max), Long.class));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        public LongValue defineInRange(String key, long defaultValue, long min, long max) {
            return defineLongInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public LongValue defineInRange(List<String> key, long defaultValue, long min, long max) {
            return defineLongInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public LongValue defineInRange(String key, Supplier<Long> defaultValue, long min, long max) {
            return defineLongInRange(pathOf(key), defaultValue, min, max);
        }

        public LongValue defineInRange(List<String> key, Supplier<Long> defaultValue, long min, long max) {
            return defineLongInRange(pathOf(key), defaultValue, min, max);
        }

        private DoubleValue defineDoubleInRange(List<String> full, Supplier<Double> defaultValue, double min, double max) {
            DoubleValue value = new DoubleValue(this, full, defaultValue);
            put(full, value, makeValueSpec(defaultValue, rangeValidator(min, max), new Range<>(Double.class, min, max), Double.class));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        public DoubleValue defineInRange(String key, double defaultValue, double min, double max) {
            return defineDoubleInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public DoubleValue defineInRange(List<String> key, double defaultValue, double min, double max) {
            return defineDoubleInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public DoubleValue defineInRange(String key, Supplier<Double> defaultValue, double min, double max) {
            return defineDoubleInRange(pathOf(key), defaultValue, min, max);
        }

        public DoubleValue defineInRange(List<String> key, Supplier<Double> defaultValue, double min, double max) {
            return defineDoubleInRange(pathOf(key), defaultValue, min, max);
        }

        private FloatValue defineFloatInRange(List<String> full, Supplier<Float> defaultValue, float min, float max) {
            FloatValue value = new FloatValue(this, full, defaultValue);
            put(full, value, makeValueSpec(defaultValue, rangeValidator(min, max), new Range<>(Float.class, min, max), Float.class));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        public FloatValue defineInRange(String key, float defaultValue, float min, float max) {
            return defineFloatInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public FloatValue defineInRange(List<String> key, float defaultValue, float min, float max) {
            return defineFloatInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public FloatValue defineInRange(String key, Supplier<Float> defaultValue, float min, float max) {
            return defineFloatInRange(pathOf(key), defaultValue, min, max);
        }

        public FloatValue defineInRange(List<String> key, Supplier<Float> defaultValue, float min, float max) {
            return defineFloatInRange(pathOf(key), defaultValue, min, max);
        }

        private ByteValue defineByteInRange(List<String> full, Supplier<Byte> defaultValue, byte min, byte max) {
            ByteValue value = new ByteValue(this, full, defaultValue);
            put(full, value, makeValueSpec(defaultValue, rangeValidator(min, max), new Range<>(Byte.class, min, max), Byte.class));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        public ByteValue defineInRange(String key, byte defaultValue, byte min, byte max) {
            return defineByteInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public ByteValue defineInRange(List<String> key, byte defaultValue, byte min, byte max) {
            return defineByteInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public ByteValue defineInRange(String key, Supplier<Byte> defaultValue, byte min, byte max) {
            return defineByteInRange(pathOf(key), defaultValue, min, max);
        }

        public ByteValue defineInRange(List<String> key, Supplier<Byte> defaultValue, byte min, byte max) {
            return defineByteInRange(pathOf(key), defaultValue, min, max);
        }

        private ShortValue defineShortInRange(List<String> full, Supplier<Short> defaultValue, short min, short max) {
            ShortValue value = new ShortValue(this, full, defaultValue);
            put(full, value, makeValueSpec(defaultValue, rangeValidator(min, max), new Range<>(Short.class, min, max), Short.class));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        public ShortValue defineInRange(String key, short defaultValue, short min, short max) {
            return defineShortInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public ShortValue defineInRange(List<String> key, short defaultValue, short min, short max) {
            return defineShortInRange(pathOf(key), () -> defaultValue, min, max);
        }

        public ShortValue defineInRange(String key, Supplier<Short> defaultValue, short min, short max) {
            return defineShortInRange(pathOf(key), defaultValue, min, max);
        }

        public ShortValue defineInRange(List<String> key, Supplier<Short> defaultValue, short min, short max) {
            return defineShortInRange(pathOf(key), defaultValue, min, max);
        }

        // ---- generic defineInRange ----

        private <V extends Comparable<? super V>> ConfigValue<V> defineRangeAt(List<String> full,
                                                                               Supplier<V> defaultValue,
                                                                               V min, V max, Class<V> clazz) {
            Range<V> range = new Range<>(clazz, min, max);
            Predicate<Object> validator = o -> range.test(o);
            ConfigValue<V> value = new ConfigValue<>(this, full, defaultValue);
            put(full, value, makeValueSpec(defaultValue, validator, range, clazz));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(String key, V defaultValue,
                                                                              V min, V max, Class<V> clazz) {
            Supplier<V> supplier = () -> defaultValue;
            return defineRangeAt(pathOf(key), supplier, min, max, clazz);
        }

        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(List<String> key, V defaultValue,
                                                                              V min, V max, Class<V> clazz) {
            Supplier<V> supplier = () -> defaultValue;
            return defineRangeAt(pathOf(key), supplier, min, max, clazz);
        }

        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(String key, Supplier<V> defaultValue,
                                                                              V min, V max, Class<V> clazz) {
            return defineRangeAt(pathOf(key), defaultValue, min, max, clazz);
        }

        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(List<String> key, Supplier<V> defaultValue,
                                                                              V min, V max, Class<V> clazz) {
            return defineRangeAt(pathOf(key), defaultValue, min, max, clazz);
        }

        // ---- defineInList ----

        public <T> ConfigValue<T> defineInList(String key, T defaultValue, Collection<? extends T> acceptableValues) {
            return defineInList(pathOf(key), () -> defaultValue, acceptableValues, defaultValue == null ? null : defaultValue.getClass());
        }

        public <T> ConfigValue<T> defineInList(String key, Supplier<T> defaultValue, Collection<? extends T> acceptableValues) {
            T sample = defaultValue.get();
            return defineInList(pathOf(key), defaultValue, acceptableValues, sample == null ? null : sample.getClass());
        }

        public <T> ConfigValue<T> defineInList(List<String> key, T defaultValue, Collection<? extends T> acceptableValues) {
            return defineInList(pathOf(key), () -> defaultValue, acceptableValues, defaultValue == null ? null : defaultValue.getClass());
        }

        public <T> ConfigValue<T> defineInList(List<String> key, Supplier<T> defaultValue, Collection<? extends T> acceptableValues) {
            T sample = defaultValue.get();
            return defineInList(pathOf(key), defaultValue, acceptableValues, sample == null ? null : sample.getClass());
        }

        private <T> ConfigValue<T> defineInList(List<String> full, Supplier<T> defaultSupplier,
                                                Collection<? extends T> acceptableValues, Class<?> clazz) {
            Predicate<Object> validator = o -> o != null && acceptableValues != null && acceptableValues.contains(o);
            ConfigValue<T> value = new ConfigValue<>(this, full, defaultSupplier);
            put(full, value, makeValueSpec(defaultSupplier, validator, null, clazz));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        // ---- defineList / defineListAllowEmpty ----

        @SuppressWarnings("unchecked")
        private <T> Predicate<Object> listValidator(Predicate<Object> elementValidator, boolean allowEmpty) {
            return o -> {
                if (!(o instanceof List<?> list)) {
                    return false;
                }
                if (!allowEmpty && list.isEmpty()) {
                    return false;
                }
                if (elementValidator != null) {
                    for (Object element : list) {
                        if (!elementValidator.test(element)) {
                            return false;
                        }
                    }
                }
                return true;
            };
        }

        private <T> ConfigValue<List<? extends T>> defineListValue(List<String> full,
                                                                   Supplier<List<? extends T>> defaultSupplier,
                                                                   Predicate<Object> elementValidator,
                                                                   boolean allowEmpty) {
            Predicate<Object> validator = listValidator(elementValidator, allowEmpty);
            ConfigValue<List<? extends T>> value = new ConfigValue<>(this, full, () -> {
                List<? extends T> def = defaultSupplier.get();
                return def == null ? Collections.emptyList() : def;
            });
            put(full, value, makeValueSpec(defaultSupplier, validator, null, List.class));
            value.valueSpec = (ValueSpec) storage.getRaw(full);
            return value;
        }

        public <T> ConfigValue<List<? extends T>> defineList(String key, List<? extends T> defaultValue,
                                                             Predicate<Object> elementValidator) {
            return defineListValue(pathOf(key), () -> defaultValue, elementValidator, false);
        }

        public <T> ConfigValue<List<? extends T>> defineList(String key, Supplier<List<? extends T>> defaultValue,
                                                             Predicate<Object> elementValidator) {
            return defineListValue(pathOf(key), defaultValue, elementValidator, false);
        }

        public <T> ConfigValue<List<? extends T>> defineList(List<String> key, List<? extends T> defaultValue,
                                                             Predicate<Object> elementValidator) {
            return defineListValue(pathOf(key), () -> defaultValue, elementValidator, false);
        }

        public <T> ConfigValue<List<? extends T>> defineList(List<String> key, Supplier<List<? extends T>> defaultValue,
                                                             Predicate<Object> elementValidator) {
            return defineListValue(pathOf(key), defaultValue, elementValidator, false);
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String key, List<? extends T> defaultValue,
                                                                       Predicate<Object> elementValidator) {
            return defineListValue(pathOf(key), () -> defaultValue, elementValidator, true);
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String key, Supplier<List<? extends T>> defaultValue,
                                                                       Predicate<Object> elementValidator) {
            return defineListValue(pathOf(key), defaultValue, elementValidator, true);
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> key, List<? extends T> defaultValue,
                                                                       Predicate<Object> elementValidator) {
            return defineListValue(pathOf(key), () -> defaultValue, elementValidator, true);
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> key, Supplier<List<? extends T>> defaultValue,
                                                                       Predicate<Object> elementValidator) {
            return defineListValue(pathOf(key), defaultValue, elementValidator, true);
        }

        // Legacy (1.18-1.20) overloads that also carried an element supplier.

        public <T> ConfigValue<List<? extends T>> defineList(String key, List<? extends T> defaultValue,
                                                             Supplier<T> elementSupplier, Predicate<Object> elementValidator) {
            return defineList(key, defaultValue, elementValidator);
        }

        public <T> ConfigValue<List<? extends T>> defineList(String key, Supplier<List<? extends T>> defaultValue,
                                                             Supplier<T> elementSupplier, Predicate<Object> elementValidator) {
            return defineList(key, defaultValue, elementValidator);
        }

        public <T> ConfigValue<List<? extends T>> defineList(List<String> key, List<? extends T> defaultValue,
                                                             Supplier<T> elementSupplier, Predicate<Object> elementValidator) {
            return defineList(key, defaultValue, elementValidator);
        }

        public <T> ConfigValue<List<? extends T>> defineList(List<String> key, Supplier<List<? extends T>> defaultValue,
                                                             Supplier<T> elementSupplier, Predicate<Object> elementValidator) {
            return defineList(key, defaultValue, elementValidator);
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String key, List<? extends T> defaultValue,
                                                                       Supplier<T> elementSupplier, Predicate<Object> elementValidator) {
            return defineListAllowEmpty(key, defaultValue, elementValidator);
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String key, Supplier<List<? extends T>> defaultValue,
                                                                       Supplier<T> elementSupplier, Predicate<Object> elementValidator) {
            return defineListAllowEmpty(key, defaultValue, elementValidator);
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> key, List<? extends T> defaultValue,
                                                                       Supplier<T> elementSupplier, Predicate<Object> elementValidator) {
            return defineListAllowEmpty(key, defaultValue, elementValidator);
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> key, Supplier<List<? extends T>> defaultValue,
                                                                       Supplier<T> elementSupplier, Predicate<Object> elementValidator) {
            return defineListAllowEmpty(key, defaultValue, elementValidator);
        }

        // ---- build ----

        public <T> Pair<T, ForgeConfigSpec> configure(Function<Builder, T> consumer) {
            T value = consumer.apply(this);
            return Pair.of(value, build());
        }

        public ForgeConfigSpec build() {
            return new ForgeConfigSpec(this);
        }
    }

    // ------------------------------------------------------------------------------------------

    public static class ConfigValue<T> implements Supplier<T> {

        private final Builder parent;
        private final List<String> path;
        private final Supplier<T> defaultSupplier;
        private volatile T cachedValue;
        volatile ForgeConfigSpec spec;
        ValueSpec valueSpec;

        ConfigValue(Builder parent, List<String> path, Supplier<T> defaultSupplier) {
            this.parent = parent;
            this.path = List.copyOf(path);
            this.defaultSupplier = defaultSupplier;
            this.valueSpec = new ValueSpec(defaultSupplier, null, null, null, false, null, null);
        }

        public List<String> getPath() {
            return path;
        }

        @Override
        public T get() {
            T cached = cachedValue;
            if (cached != null) {
                return cached;
            }
            ForgeConfigSpec owning = spec;
            Config config = owning == null ? null : owning.childConfig;
            if (config == null) {
                return defaultSupplier.get();
            }
            T value = getRaw(config, path, defaultSupplier);
            if (value != null) {
                cachedValue = value;
            }
            return value;
        }

        @SuppressWarnings("unchecked")
        protected T getRaw(Config config, List<String> path, Supplier<T> defaultSupplier) {
            T def = defaultSupplier.get();
            Object raw = config.getRaw(path);
            if (raw == null) {
                return def;
            }
            if (def instanceof Boolean) {
                return raw instanceof Boolean ? (T) raw : def;
            }
            if (def instanceof Integer) {
                return raw instanceof Number n ? (T) Integer.valueOf(n.intValue()) : def;
            }
            if (def instanceof Long) {
                return raw instanceof Number n ? (T) Long.valueOf(n.longValue()) : def;
            }
            if (def instanceof Double) {
                return raw instanceof Number n ? (T) Double.valueOf(n.doubleValue()) : def;
            }
            if (def instanceof Float) {
                return raw instanceof Number n ? (T) Float.valueOf(n.floatValue()) : def;
            }
            if (def instanceof Short) {
                return raw instanceof Number n ? (T) Short.valueOf(n.shortValue()) : def;
            }
            if (def instanceof Byte) {
                return raw instanceof Number n ? (T) Byte.valueOf(n.byteValue()) : def;
            }
            if (def instanceof List) {
                return raw instanceof List ? (T) new ArrayList<>((List<?>) raw) : def;
            }
            if (def == null || def.getClass().isInstance(raw)) {
                return (T) raw;
            }
            return def;
        }

        public T getDefault() {
            return defaultSupplier.get();
        }

        public Builder next() {
            return parent;
        }

        public void save() {
            ForgeConfigSpec owning = spec;
            if (owning != null) {
                owning.save();
            }
        }

        public void set(T value) {
            ForgeConfigSpec owning = spec;
            if (owning == null || owning.childConfig == null) {
                throw new IllegalStateException("Cannot set values outside ForgeConfigSpec with a loaded config");
            }
            ValueSpec definition = valueSpec;
            Object toStore = value;
            if (toStore instanceof Enum<?> e) {
                toStore = e.name();
            } else if (toStore instanceof List<?> list) {
                toStore = new ArrayList<>(list);
            }
            if (definition != null && !definition.test(toStore)) {
                throw new IllegalArgumentException("Invalid value for config " + path + ": " + value);
            }
            owning.childConfig.set(path, toStore);
            cachedValue = value;
        }

        public void clearCache() {
            cachedValue = null;
        }
    }

    public static class BooleanValue extends ConfigValue<Boolean> {
        BooleanValue(Builder parent, List<String> path, Supplier<Boolean> defaultValue) {
            super(parent, path, defaultValue);
        }

        public boolean getAsBoolean() {
            return Boolean.TRUE.equals(get());
        }
    }

    public static class IntValue extends ConfigValue<Integer> {
        IntValue(Builder parent, List<String> path, Supplier<Integer> defaultValue) {
            super(parent, path, defaultValue);
        }

        @Override
        protected Integer getRaw(Config config, List<String> path, Supplier<Integer> defaultSupplier) {
            Object raw = config.getRaw(path);
            return raw instanceof Number n ? n.intValue() : defaultSupplier.get();
        }

        public int getAsInt() {
            Integer v = get();
            return v == null ? 0 : v;
        }
    }

    public static class LongValue extends ConfigValue<Long> {
        LongValue(Builder parent, List<String> path, Supplier<Long> defaultValue) {
            super(parent, path, defaultValue);
        }

        @Override
        protected Long getRaw(Config config, List<String> path, Supplier<Long> defaultSupplier) {
            Object raw = config.getRaw(path);
            return raw instanceof Number n ? n.longValue() : defaultSupplier.get();
        }

        public long getAsLong() {
            Long v = get();
            return v == null ? 0L : v;
        }
    }

    public static class DoubleValue extends ConfigValue<Double> {
        DoubleValue(Builder parent, List<String> path, Supplier<Double> defaultValue) {
            super(parent, path, defaultValue);
        }

        @Override
        protected Double getRaw(Config config, List<String> path, Supplier<Double> defaultSupplier) {
            Object raw = config.getRaw(path);
            return raw instanceof Number n ? n.doubleValue() : defaultSupplier.get();
        }

        public double getAsDouble() {
            Double v = get();
            return v == null ? 0.0D : v;
        }
    }

    public static class FloatValue extends ConfigValue<Float> {
        FloatValue(Builder parent, List<String> path, Supplier<Float> defaultValue) {
            super(parent, path, defaultValue);
        }

        @Override
        protected Float getRaw(Config config, List<String> path, Supplier<Float> defaultSupplier) {
            Object raw = config.getRaw(path);
            return raw instanceof Number n ? n.floatValue() : defaultSupplier.get();
        }

        public float getAsFloat() {
            Float v = get();
            return v == null ? 0.0F : v;
        }
    }

    public static class ShortValue extends ConfigValue<Short> {
        ShortValue(Builder parent, List<String> path, Supplier<Short> defaultValue) {
            super(parent, path, defaultValue);
        }

        @Override
        protected Short getRaw(Config config, List<String> path, Supplier<Short> defaultSupplier) {
            Object raw = config.getRaw(path);
            return raw instanceof Number n ? n.shortValue() : defaultSupplier.get();
        }

        public short getAsShort() {
            Short v = get();
            return v == null ? 0 : v;
        }
    }

    public static class ByteValue extends ConfigValue<Byte> {
        ByteValue(Builder parent, List<String> path, Supplier<Byte> defaultValue) {
            super(parent, path, defaultValue);
        }

        @Override
        protected Byte getRaw(Config config, List<String> path, Supplier<Byte> defaultSupplier) {
            Object raw = config.getRaw(path);
            return raw instanceof Number n ? n.byteValue() : defaultSupplier.get();
        }

        public byte getAsByte() {
            Byte v = get();
            return v == null ? 0 : v;
        }
    }

    public static class EnumValue<T extends Enum<T>> extends ConfigValue<T> {
        private final EnumGetMethod converter;
        private final Class<T> clazz;

        EnumValue(Builder parent, List<String> path, Supplier<T> defaultValue,
                  EnumGetMethod converter, Class<T> clazz) {
            super(parent, path, defaultValue);
            this.converter = converter == null ? EnumGetMethod.NAME_IGNORECASE : converter;
            this.clazz = clazz;
        }

        @Override
        protected T getRaw(Config config, List<String> path, Supplier<T> defaultSupplier) {
            Object raw = config.getRaw(path);
            if (raw == null) {
                return defaultSupplier.get();
            }
            try {
                T value = converter.get(raw, clazz);
                return value != null ? value : defaultSupplier.get();
            } catch (Throwable ignored) {
                return defaultSupplier.get();
            }
        }
    }
}
/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter;

import java.lang.reflect.InvocationTargetException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds one instance of every converter class set with {@link SaduConverter}.
 */
public final class ConverterInstances {
    private static final Map<Class<?>, ValueConverter<?, ?>> INSTANCES = new ConcurrentHashMap<>();

    private ConverterInstances() {
        throw new UnsupportedOperationException("This is a utility class.");
    }

    /**
     * Returns the instance of a converter class, creating it with its constructor without arguments on first use.
     *
     * @param type the converter class
     * @return the instance
     * @throws IllegalArgumentException when the class or its constructor without arguments is not accessible, or the
     *                                  constructor fails
     */
    public static ValueConverter<?, ?> of(Class<? extends ValueConverter<?, ?>> type) {
        return INSTANCES.computeIfAbsent(type, ConverterInstances::create);
    }

    /**
     * Returns the instance of the converter an annotation defines.
     *
     * @param annotation the annotation
     * @return the instance
     * @throws IllegalArgumentException when the class or its constructor without arguments is not accessible, or the
     *                                  constructor fails
     */
    public static ValueConverter<?, ?> of(SaduConverter annotation) {
        return of(annotation.value());
    }

    private static ValueConverter<?, ?> create(Class<?> type) {
        try {
            return (ValueConverter<?, ?>) type.getConstructor().newInstance();
        } catch (NoSuchMethodException | InstantiationException e) {
            throw new IllegalArgumentException(
                    "The converter %s needs a public constructor without arguments.".formatted(type.getName()), e);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(
                    "The converter %s must be a public class in a package sadu can access.".formatted(type.getName()),
                    e);
        } catch (InvocationTargetException e) {
            throw new IllegalArgumentException(
                    "The converter %s could not be created.".formatted(type.getName()), e.getCause());
        }
    }
}

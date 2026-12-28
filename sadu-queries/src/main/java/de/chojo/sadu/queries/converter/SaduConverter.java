/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Sets the converter a property is written and read with.
 * <p>
 * The class must implement {@link ValueConverter} and have a public constructor without arguments; one instance per
 * class is created and kept, see {@link ConverterInstances}. A mapper that honours the annotation, such as the Jackson
 * mapping of {@code sadu-jackson}, reads the column with the converter and writes the property with it when the object
 * supplies parameters. The annotation wins over adapters configured for the type of the property.
 * <p>
 * On a record component it reaches the field, the accessor and the constructor parameter, so it applies in both
 * directions. The converters of {@link StandardValueConverter} are available as classes in
 * {@link de.chojo.sadu.queries.converter.standard}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
public @interface SaduConverter {
    /**
     * The converter class.
     *
     * @return the class
     */
    Class<? extends ValueConverter<?, ?>> value();
}

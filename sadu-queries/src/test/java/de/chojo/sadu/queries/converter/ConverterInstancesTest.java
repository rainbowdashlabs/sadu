/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter;

import de.chojo.sadu.queries.converter.standard.DelegatingConverter;
import de.chojo.sadu.queries.converter.standard.UuidAsBytes;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConverterInstancesTest {
    @Test
    void keepsOneInstancePerClass() {
        assertSame(ConverterInstances.of(UuidAsBytes.class), ConverterInstances.of(UuidAsBytes.class));
    }

    @Test
    void refusesAClassWithoutConstructorWithoutArguments() {
        assertThrows(IllegalArgumentException.class, () -> ConverterInstances.of(NeedsArgument.class));
    }

    /** A converter that cannot be created by the annotation. */
    public static final class NeedsArgument extends DelegatingConverter<UUID, String> {
        /**
         * Creates the converter.
         *
         * @param ignored an argument the annotation cannot supply
         */
        public NeedsArgument(String ignored) {
            super(StandardValueConverter.UUID_STRING);
        }
    }
}

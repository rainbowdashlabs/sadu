/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.core.types;

/**
 * Represents a named data type in a database.
 */
public interface SqlType {
    /**
     * Creates a new sql type with a name
     *
     * @param name name
     * @return new type
     */
    static SqlType ofName(String name, String... alias) {
        return new SqlType() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public String[] alias() {
                return alias;
            }
        };
    }

    /**
     * Name of type
     *
     * @return type
     */
    String name();

    /**
     * Alias for a type.
     * <p>
     * E.g. INTEGER for INT
     *
     * @return array of aliases for this type
     */
    String[] alias();

    /**
     * Whether a column type name, as the driver reports it, is this type or one of its aliases. Case is ignored.
     *
     * @param typeName the type name
     * @return true if the name matches
     */
    default boolean match(String typeName) {
        if (typeName.equalsIgnoreCase(name())) return true;
        for (String alias : alias()) {
            if (typeName.equalsIgnoreCase(alias)) return true;
        }
        return false;
    }

    default String descr() {
        if (alias().length == 0) {
            return name();
        }
        return "%s (%s)".formatted(name(), String.join(", ", alias()));
    }
}

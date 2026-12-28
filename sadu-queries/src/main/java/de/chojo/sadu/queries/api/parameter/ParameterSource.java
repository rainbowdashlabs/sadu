/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.api.parameter;

import java.util.Optional;

/**
 * Supplies values for named parameters of a query.
 * <p>
 * A source added to a call with {@link de.chojo.sadu.queries.api.call.Call#bind(ParameterSource)} is asked when the
 * call is applied, for every {@code :name} of the query that no explicit bind of the same call covers. Names the query
 * does not use are never asked for, and a name that neither a bind nor a source supplies fails the query as before.
 * When a call has several sources, the first one that supplies a value wins.
 */
@FunctionalInterface
public interface ParameterSource {
    /**
     * Supplies the value of a parameter.
     *
     * @param name the parameter name without its colon
     * @return the value, or empty when this source has none for the name
     */
    Optional<ParameterValue> value(String name);
}

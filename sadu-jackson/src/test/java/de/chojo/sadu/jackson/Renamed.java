/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A record whose property name differs from the column.
 *
 * @param name the user name, filled from the user_name column
 */
public record Renamed(@JsonProperty("user_name") String name) {}

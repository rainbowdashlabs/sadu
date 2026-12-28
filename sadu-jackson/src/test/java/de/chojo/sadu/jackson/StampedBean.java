/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.queries.converter.SaduConverter;
import de.chojo.sadu.queries.converter.standard.InstantAsSeconds;

import java.time.Instant;

/**
 * A bean whose instant field is stored as epoch seconds through its converter.
 */
public class StampedBean {
    private int id;

    @SaduConverter(InstantAsSeconds.class)
    private Instant at;

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public Instant getAt() {
        return at;
    }

    public void setAt(Instant at) {
        this.at = at;
    }
}

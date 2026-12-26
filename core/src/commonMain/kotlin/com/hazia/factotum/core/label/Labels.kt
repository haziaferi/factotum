package com.hazia.factotum.core.label

/*
 * Labels (ADR 08): one global vocabulary, any label on any element (owner, 2026-10-10). Names are unique
 * ignoring case, and two labels a sync finds with one name merge into the one made first (owner,
 * 2026-10-02).
 */

/** The form two names are compared in: Unicode lower case, so "Health" and "HEALTH" are one name, and "Ärger" and "ärger" too. */
fun nameKey(name: String): String = name.trim().lowercase()

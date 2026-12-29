/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.server.lineage.health;

/**
 * Local system service interface for Lineage Health features.
 */
public abstract class HealthInterfaceInternal {
    /** Sentinel indicating that no charging limit below 100% is currently active. */
    public static final int CHARGING_LIMIT_NONE = -1;

    /**
     * Returns the active charging limit percentage (1-99) when charging control is supported,
     * enabled, in limit mode, and not temporarily cancelled; otherwise returns
     * {@link #CHARGING_LIMIT_NONE}.
     *
     * <p>Implementations must be non-blocking and lock-free so callers may invoke this while
     * holding power/battery service locks.
     */
    public abstract int getActiveChargingLimit();
}

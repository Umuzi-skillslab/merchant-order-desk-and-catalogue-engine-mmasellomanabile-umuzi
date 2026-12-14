package com.paynestsystem.util;

import java.util.Locale;

/**
 * Single place where bank identifiers are normalised, so routing, risk history
 * and the audit log always agree on what "the same bank" means.
 * Rule: trim, collapse inner whitespace to one space, upper-case (locale independent).
 */
public final class BankNames {

    private BankNames() {
    }

    public static String normalise(String bank) {
        if (bank == null) {
            return "";
        }
        return bank.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }
}

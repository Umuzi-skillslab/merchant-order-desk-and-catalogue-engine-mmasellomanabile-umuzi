package com.paynestsystem.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Configuration safety: bad values fail loudly and bank names are normalised. */
class RoutingConfigTest {

    private RoutingConfig config;

    @BeforeEach
    void setUp() {
        config = new RoutingConfig();
    }

    @Test
    void defaultsAreValid() {
        assertDoesNotThrow(config::validate);
    }

    @Test
    void nullThresholdsAreRejectedByTheSetter() {
        assertThrows(NullPointerException.class, () -> config.setSmallAmountMax(null));
        assertThrows(NullPointerException.class, () -> config.setMediumRiskAmount(null));
        assertThrows(NullPointerException.class, () -> config.setHighRiskAmount(null));
        assertThrows(NullPointerException.class, () -> config.setVelocityWindow(null));
    }

    @Test
    void blankProviderIdsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> config.setSmallAmountProviderId(" "));
        assertThrows(IllegalArgumentException.class, () -> config.setLargeAmountProviderId(""));
        assertThrows(IllegalArgumentException.class, () -> config.setFallbackProviderId(" "));
    }

    @Test
    void mediumAboveHighIsRejected() {
        config.setMediumRiskAmount(new BigDecimal("30000.00"));
        assertThrows(IllegalStateException.class, config::validate);
    }

    @Test
    void nonPositiveAmountsAreRejected() {
        config.setSmallAmountMax(BigDecimal.ZERO);
        assertThrows(IllegalStateException.class, config::validate);
    }

    @Test
    void zeroOrNegativeWindowIsRejected() {
        config.setVelocityWindow(Duration.ZERO);
        assertThrows(IllegalStateException.class, config::validate);
        config.setVelocityWindow(Duration.ofMinutes(-1));
        assertThrows(IllegalStateException.class, config::validate);
    }

    @Test
    void velocityCountsMustBeOrdered() {
        config.setVelocityMediumCount(6);
        assertThrows(IllegalStateException.class, config::validate);
        config.setVelocityMediumCount(0);
        assertThrows(IllegalStateException.class, config::validate);
    }

    @Test
    void supportedBanksAreNormalisedWhenConfigured() {
        config.setSupportedBanks(Map.of("PROVIDER_A", Set.of(" Fnb ", "standard  bank")));
        assertTrue(config.providerSupportsBank("PROVIDER_A", "FNB"));
        assertTrue(config.providerSupportsBank("PROVIDER_A", "STANDARD BANK"));
        assertTrue(config.isBankSupported(" fnb"));
        assertFalse(config.isBankSupported("ABSA"));
    }

    @Test
    void unknownProviderSupportsNothing() {
        assertFalse(config.providerSupportsBank("PROVIDER_Z", "FNB"));
    }
}

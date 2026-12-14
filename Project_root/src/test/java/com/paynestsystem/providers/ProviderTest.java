package com.paynestsystem.providers;

import com.paynestsystem.domain.Transaction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Provider simulation tests: success path, typed failure, and recovery.
 */
class ProviderTest {

    private final Transaction transaction =
            new Transaction(new BigDecimal("100.00"), "FNB", Instant.parse("2026-11-30T10:00:00Z"));

    @Test
    void providersExposeTheIdsUsedInConfig() {
        assertEquals("PROVIDER_A", new ProviderA().getId());
        assertEquals("PROVIDER_B", new ProviderB().getId());
    }

    @Test
    void availableProviderProcessesSuccessfully() {
        ProviderA provider = new ProviderA();
        assertTrue(provider.isAvailable());
        assertTrue(provider.process(transaction));
    }

    @Test
    void unavailableProviderThrowsTypedFailure() {
        ProviderB provider = new ProviderB();
        provider.setAvailable(false);

        ProviderUnavailableException ex =
                assertThrows(ProviderUnavailableException.class, () -> provider.process(transaction));

        assertEquals("PROVIDER_B", ex.getProviderId());
    }

    @Test
    void providerRecoversWhenToggledBackOn() {
        ProviderA provider = new ProviderA();
        provider.setAvailable(false);
        provider.setAvailable(true);
        assertTrue(provider.process(transaction));
    }
}
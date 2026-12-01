package com.paynestsystem.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * All routing and risk policy lives here, so no magic numbers are scattered
 * across other classes. Change a value here (or in a test) and behaviour changes.
 *
 * Rule ordering policy: a LOWER priority() number runs FIRST.
 */
public class RoutingConfig {

    // ---------- Routing policy ----------

    /** Tie-break order when more than one provider qualifies: earlier = preferred. */
    private List<String> providerPriority = List.of("PROVIDER_A", "PROVIDER_B");

    /** Amounts up to and including this value count as "small". */
    private BigDecimal smallAmountMax = new BigDecimal("500.00");

    /** Provider preferred for small amounts (assumed cheaper rail). */
    private String smallAmountProviderId = "PROVIDER_A";

    /** Provider preferred for amounts above smallAmountMax. */
    private String largeAmountProviderId = "PROVIDER_B";

    /** Provider used when the bank is supported but no primary provider qualifies. */
    private String fallbackProviderId = "PROVIDER_B";

    /** Supported banks per provider (stored upper-case). */
    private Map<String, Set<String>> supportedBanks = Map.of(
            "PROVIDER_A", Set.of("FNB", "ABSA", "NEDBANK"),
            "PROVIDER_B", Set.of("FNB", "STANDARD BANK", "CAPITEC"));

    // ---------- Risk policy ----------

    /** Amount at or above this is at least MEDIUM risk. */
    private BigDecimal mediumRiskAmount = new BigDecimal("5000.00");

    /** Amount at or above this is HIGH risk. */
    private BigDecimal highRiskAmount = new BigDecimal("20000.00");

    /** Time window used to count recent attempts (velocity check). */
    private Duration velocityWindow = Duration.ofMinutes(10);

    /** Attempts inside the window that make the risk at least MEDIUM. */
    private int velocityMediumCount = 3;

    /** Attempts inside the window that make the risk HIGH. */
    private int velocityHighCount = 5;

    // ---------- Helpers ----------

    /** A bank is supported if at least one provider supports it. */
    public boolean isBankSupported(String bank) {
        String key = normalise(bank);
        return supportedBanks.values().stream().anyMatch(banks -> banks.contains(key));
    }

    /** True if the given provider supports the given bank. */
    public boolean providerSupportsBank(String providerId, String bank) {
        return supportedBanks.getOrDefault(providerId, Set.of()).contains(normalise(bank));
    }

    private static String normalise(String bank) {
        return bank == null ? "" : bank.trim().toUpperCase();
    }

    // ---------- Getters and setters ----------

    public List<String> getProviderPriority() {
        return providerPriority;
    }

    public void setProviderPriority(List<String> providerPriority) {
        this.providerPriority = providerPriority != null ? List.copyOf(providerPriority) : List.of();
    }

    public BigDecimal getSmallAmountMax() {
        return smallAmountMax;
    }

    public void setSmallAmountMax(BigDecimal smallAmountMax) {
        this.smallAmountMax = smallAmountMax;
    }

    public String getSmallAmountProviderId() {
        return smallAmountProviderId;
    }

    public void setSmallAmountProviderId(String smallAmountProviderId) {
        this.smallAmountProviderId = smallAmountProviderId;
    }

    public String getLargeAmountProviderId() {
        return largeAmountProviderId;
    }

    public void setLargeAmountProviderId(String largeAmountProviderId) {
        this.largeAmountProviderId = largeAmountProviderId;
    }

    public String getFallbackProviderId() {
        return fallbackProviderId;
    }

    public void setFallbackProviderId(String fallbackProviderId) {
        this.fallbackProviderId = fallbackProviderId;
    }

    public Map<String, Set<String>> getSupportedBanks() {
        return supportedBanks;
    }

    public void setSupportedBanks(Map<String, Set<String>> supportedBanks) {
        this.supportedBanks = supportedBanks != null ? Map.copyOf(supportedBanks) : Map.of();
    }

    public BigDecimal getMediumRiskAmount() {
        return mediumRiskAmount;
    }

    public void setMediumRiskAmount(BigDecimal mediumRiskAmount) {
        this.mediumRiskAmount = mediumRiskAmount;
    }

    public BigDecimal getHighRiskAmount() {
        return highRiskAmount;
    }

    public void setHighRiskAmount(BigDecimal highRiskAmount) {
        this.highRiskAmount = highRiskAmount;
    }

    public Duration getVelocityWindow() {
        return velocityWindow;
    }

    public void setVelocityWindow(Duration velocityWindow) {
        this.velocityWindow = velocityWindow;
    }

    public int getVelocityMediumCount() {
        return velocityMediumCount;
    }

    public void setVelocityMediumCount(int velocityMediumCount) {
        this.velocityMediumCount = velocityMediumCount;
    }

    public int getVelocityHighCount() {
        return velocityHighCount;
    }

    public void setVelocityHighCount(int velocityHighCount) {
        this.velocityHighCount = velocityHighCount;
    }
}
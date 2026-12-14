package com.paynestsystem.config;

import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.util.BankNames;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * All routing and risk policy lives here, so no magic numbers are scattered
 * across other classes. Change a value here (or in a test) and behaviour changes.
 *
 * Rule ordering policy: a LOWER priority() number runs FIRST.
 *
 * Setters reject null/blank values straight away, and validate() checks the
 * values make sense together (it is called when an engine or risk evaluator is built).
 */
public class RoutingConfig {

    private List<String> providerPriority = List.of(ProviderA.ID, ProviderB.ID);

    private BigDecimal smallAmountMax = new BigDecimal("500.00");

    private String smallAmountProviderId = ProviderA.ID;

    private String largeAmountProviderId = ProviderB.ID;

    private String fallbackProviderId = ProviderB.ID;

    // amounts ABOVE this go to the top-tier provider, if the top-tier rule is added
    private BigDecimal topTierAmountMin = new BigDecimal("10000.00");

    //the provider that handles the top tier
    private String topTierProviderId = "PROVIDER_C";

    private Map<String, Set<String>> supportedBanks = normaliseBanks(Map.of(
            ProviderA.ID, Set.of("FNB", "ABSA", "NEDBANK"),
            ProviderB.ID, Set.of("FNB", "STANDARD BANK", "CAPITEC")));

    private BigDecimal mediumRiskAmount = new BigDecimal("5000.00");

    private BigDecimal highRiskAmount = new BigDecimal("20000.00");

    private Duration velocityWindow = Duration.ofMinutes(10);

    private int velocityMediumCount = 3;

    private int velocityHighCount = 5;

    public boolean isBankSupported(String bank) {
        String key = BankNames.normalise(bank);
        return supportedBanks.values().stream().anyMatch(banks -> banks.contains(key));
    }

    public boolean providerSupportsBank(String providerId, String bank) {
        return supportedBanks.getOrDefault(providerId, Set.of()).contains(BankNames.normalise(bank));
    }

    /**
     * Checks the values make sense together. Throws IllegalStateException naming the first problem,
     * so a bad configuration fails loudly at start-up instead of misrouting later.
     */
    public void validate() {
        check(smallAmountMax.signum() > 0, "smallAmountMax must be greater than zero");
        
        check(topTierAmountMin.compareTo(smallAmountMax) > 0,
                "topTierAmountMin must be above smallAmountMax");
        check(mediumRiskAmount.signum() > 0, "mediumRiskAmount must be greater than zero");
        check(mediumRiskAmount.compareTo(highRiskAmount) <= 0,
                "mediumRiskAmount must not be above highRiskAmount");
        check(!velocityWindow.isZero() && !velocityWindow.isNegative(),
                "velocityWindow must be a positive duration");
        check(velocityMediumCount >= 1, "velocityMediumCount must be at least 1");
        check(velocityMediumCount <= velocityHighCount,
                "velocityMediumCount must not be above velocityHighCount");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new IllegalStateException("Invalid RoutingConfig: " + message);
        }
    }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field + " is required");
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }

    private static Map<String, Set<String>> normaliseBanks(Map<String, Set<String>> banks) {
        Map<String, Set<String>> copy = new HashMap<>();
        banks.forEach((provider, set) -> {
            Set<String> normalised = new java.util.HashSet<>();
            set.forEach(bank -> normalised.add(BankNames.normalise(bank)));
            copy.put(provider, Set.copyOf(normalised));
        });
        return Map.copyOf(copy);
    }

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
        this.smallAmountMax = Objects.requireNonNull(smallAmountMax, "smallAmountMax is required");
    }

    public String getSmallAmountProviderId() {
        return smallAmountProviderId;
    }

    public void setSmallAmountProviderId(String smallAmountProviderId) {
        this.smallAmountProviderId = requireText(smallAmountProviderId, "smallAmountProviderId");
    }

    public String getLargeAmountProviderId() {
        return largeAmountProviderId;
    }

    public void setLargeAmountProviderId(String largeAmountProviderId) {
        this.largeAmountProviderId = requireText(largeAmountProviderId, "largeAmountProviderId");
    }

    public String getFallbackProviderId() {
        return fallbackProviderId;
    }

    public void setFallbackProviderId(String fallbackProviderId) {
        this.fallbackProviderId = requireText(fallbackProviderId, "fallbackProviderId");
    }

    
    public BigDecimal getTopTierAmountMin() {
        return topTierAmountMin;
    }

    
    public void setTopTierAmountMin(BigDecimal topTierAmountMin) {
        this.topTierAmountMin = Objects.requireNonNull(topTierAmountMin, "topTierAmountMin is required");
    }

    
    public String getTopTierProviderId() {
        return topTierProviderId;
    }

    
    public void setTopTierProviderId(String topTierProviderId) {
        this.topTierProviderId = requireText(topTierProviderId, "topTierProviderId");
    }

    public Map<String, Set<String>> getSupportedBanks() {
        return supportedBanks;
    }

    /** Bank names are normalised here, so "Fnb " in config still matches "FNB". */
    public void setSupportedBanks(Map<String, Set<String>> supportedBanks) {
        this.supportedBanks = supportedBanks != null ? normaliseBanks(supportedBanks) : Map.of();
    }

    public BigDecimal getMediumRiskAmount() {
        return mediumRiskAmount;
    }

    public void setMediumRiskAmount(BigDecimal mediumRiskAmount) {
        this.mediumRiskAmount = Objects.requireNonNull(mediumRiskAmount, "mediumRiskAmount is required");
    }

    public BigDecimal getHighRiskAmount() {
        return highRiskAmount;
    }

    public void setHighRiskAmount(BigDecimal highRiskAmount) {
        this.highRiskAmount = Objects.requireNonNull(highRiskAmount, "highRiskAmount is required");
    }

    public Duration getVelocityWindow() {
        return velocityWindow;
    }

    public void setVelocityWindow(Duration velocityWindow) {
        this.velocityWindow = Objects.requireNonNull(velocityWindow, "velocityWindow is required");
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
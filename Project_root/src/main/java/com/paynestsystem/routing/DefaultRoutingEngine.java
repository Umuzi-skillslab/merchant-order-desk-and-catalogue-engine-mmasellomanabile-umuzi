package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RuleType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Orchestrates routing. It contains no business thresholds and no bank wording:
 * the rules and RoutingConfig hold the policy; the engine only runs them in order.
 *
 * Flow (lower priority number runs first; equal priorities keep the order they were supplied in):
 *  1. GATE rules - if one fails, stop: no provider, fallbackUsed=false, reason from the gate itself.
 *  2. PRIMARY rules - each match nominates a provider.
 *  3. Nominated providers must exist, be available and support the bank.
 *     If several qualify, the tie-break is RoutingConfig.providerPriority order.
 *  4. If none qualify, FALLBACK rules are consulted and fallbackUsed=true.
 *     A fallback never re-tries a provider that was already tried as a primary choice.
 *
 * Construction fails fast if there is no GATE rule, so "unsupported bank never reaches
 * fallback" cannot be lost by forgetting to register the gate.
 */
public class DefaultRoutingEngine implements RoutingEngine {

    static final String MATCH = ":MATCH";
    static final String NO_MATCH = ":NO_MATCH";
    /** Fallback rule matched but its provider could not serve the transaction. */
    static final String MATCH_NOT_SERVED = ":MATCH_NOT_SERVED";

    private final List<RoutingRule> rules;
    private final List<PaymentProvider> providers;
    private final RoutingConfig config;

    public DefaultRoutingEngine(List<RoutingRule> rules,
                                List<PaymentProvider> providers,
                                RoutingConfig config) {
        Objects.requireNonNull(rules, "rules are required");
        Objects.requireNonNull(providers, "providers are required");
        this.config = Objects.requireNonNull(config, "config is required");
        config.validate();

        boolean hasGate = rules.stream().anyMatch(r -> r.type() == RuleType.GATE);
        if (!hasGate) {
            throw new IllegalArgumentException(
                    "At least one GATE rule (e.g. BankSupportRule) is required, "
                            + "otherwise unsupported banks could reach the fallback");
        }
        Set<String> seen = new HashSet<>();
        for (PaymentProvider p : providers) {
            if (!seen.add(p.getId())) {
                throw new IllegalArgumentException("Duplicate provider id: " + p.getId());
            }
        }

        List<RoutingRule> sorted = new ArrayList<>(rules);
        sorted.sort(Comparator.comparingInt(RoutingRule::priority)); // stable sort
        this.rules = sorted;
        this.providers = new ArrayList<>(providers);
    }

    @Override
    public RouteDecision route(Transaction transaction) {
        List<String> trace = new ArrayList<>();
        Set<String> nominated = new LinkedHashSet<>();
        List<String> matchedPrimary = new ArrayList<>();
        List<String> primaryNotes = new ArrayList<>();

        // Steps 1-2: gates and primary rules, in priority order
        for (RoutingRule rule : rules) {
            if (rule.type() == RuleType.FALLBACK) {
                continue;
            }
            boolean matched = rule.matches(transaction);
            trace.add(rule.name() + (matched ? MATCH : NO_MATCH));

            if (rule.type() == RuleType.GATE && !matched) {
                return new RouteDecision(null,
                        "No provider chosen: " + rule.failureReason(transaction)
                                + " (failed " + rule.name() + ")",
                        trace, false);
            }
            if (matched && rule.type() == RuleType.PRIMARY) {
                Optional<String> id = rule.providerId();
                if (id.isPresent()) {
                    nominated.add(id.get());
                    matchedPrimary.add(rule.name());
                } else {
                    primaryNotes.add(rule.name() + " matched but names no provider");
                }
            }
        }

        // Step 3: qualify nominated providers, then tie-break by config order
        List<PaymentProvider> qualifying = new ArrayList<>();
        for (String id : nominated) {
            qualify(id, transaction, primaryNotes).ifPresent(qualifying::add);
        }
        qualifying.sort(Comparator
                .comparingInt((PaymentProvider p) -> priorityIndex(p.getId()))
                .thenComparing(PaymentProvider::getId)); // deterministic if ids tie

        if (!qualifying.isEmpty()) {
            PaymentProvider chosen = qualifying.get(0);
            String reason = "Routed to " + chosen.getId() + ": matched " + matchedPrimary;
            if (qualifying.size() > 1) {
                List<String> others = qualifying.subList(1, qualifying.size()).stream()
                        .map(PaymentProvider::getId).toList();
                reason += "; " + qualifying.size() + " providers qualified, tie-break by providerPriority chose "
                        + chosen.getId() + " over " + others;
            }
            return new RouteDecision(chosen, reason, trace, false);
        }

        // Step 4: fallback (bank is supported, but no primary provider qualified)
        String why = primaryNotes.isEmpty()
                ? "no primary rule matched"
                : String.join("; ", new LinkedHashSet<>(primaryNotes));

        List<String> fallbackNotes = new ArrayList<>();
        boolean fallbackRuleSeen = false;
        for (RoutingRule rule : rules) {
            if (rule.type() != RuleType.FALLBACK) {
                continue;
            }
            fallbackRuleSeen = true;
            if (!rule.matches(transaction)) {
                trace.add(rule.name() + NO_MATCH);
                fallbackNotes.add(rule.name() + " did not match");
                continue;
            }
            Optional<String> id = rule.providerId();
            if (id.isEmpty()) {
                trace.add(rule.name() + MATCH_NOT_SERVED);
                fallbackNotes.add(rule.name() + " names no provider");
                continue;
            }
            if (nominated.contains(id.get())) {
                trace.add(rule.name() + MATCH_NOT_SERVED);
                fallbackNotes.add(id.get() + " was already tried as a primary choice");
                continue;
            }
            Optional<PaymentProvider> p = qualify(id.get(), transaction, fallbackNotes);
            if (p.isPresent()) {
                trace.add(rule.name() + MATCH);
                return new RouteDecision(p.get(),
                        "Fallback engaged because " + why + "; routed to " + p.get().getId(),
                        trace, true);
            }
            trace.add(rule.name() + MATCH_NOT_SERVED);
        }

        String detail = fallbackRuleSeen
                ? "fallback could not serve it (" + String.join("; ", new LinkedHashSet<>(fallbackNotes)) + ")"
                : "no fallback rule configured";
        return new RouteDecision(null, "Fallback engaged because " + why + "; " + detail, trace, true);
    }

    /** A provider qualifies if it exists, is available and supports the bank. */
    private Optional<PaymentProvider> qualify(String providerId, Transaction transaction, List<String> notes) {
        Optional<PaymentProvider> found = providers.stream()
                .filter(p -> p.getId().equals(providerId))
                .findFirst();
        if (found.isEmpty()) {
            notes.add(providerId + " is not registered");
            return Optional.empty();
        }
        PaymentProvider provider = found.get();
        if (!provider.isAvailable()) {
            notes.add(providerId + " is unavailable");
            return Optional.empty();
        }
        if (!config.providerSupportsBank(providerId, transaction.getBank())) {
            notes.add(providerId + " does not support bank '" + transaction.getBank() + "'");
            return Optional.empty();
        }
        return Optional.of(provider);
    }

    private int priorityIndex(String providerId) {
        int idx = config.getProviderPriority().indexOf(providerId);
        return idx >= 0 ? idx : Integer.MAX_VALUE;
    }
}

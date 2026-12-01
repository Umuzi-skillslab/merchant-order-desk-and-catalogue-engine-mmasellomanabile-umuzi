package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RuleType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Orchestrates routing. It contains no business thresholds: the rules and
 * RoutingConfig hold the policy; the engine only runs them in order.
 *
 * Flow (lower priority number runs first):
 *  1. GATE rules - if one fails, stop: no provider, fallbackUsed=false.
 *  2. PRIMARY rules - each match nominates a provider.
 *  3. Nominated providers must exist, be available and support the bank.
 *     If several qualify, the tie-break is RoutingConfig.providerPriority order.
 *  4. If none qualify, FALLBACK rules are consulted and fallbackUsed=true.
 */
public class DefaultRoutingEngine implements RoutingEngine {

    private final List<RoutingRule> rules;
    private final List<PaymentProvider> providers;
    private final RoutingConfig config;

    public DefaultRoutingEngine(List<RoutingRule> rules,
                                List<PaymentProvider> providers,
                                RoutingConfig config) {
        List<RoutingRule> sorted = new ArrayList<>(rules);
        sorted.sort(Comparator.comparingInt(RoutingRule::priority)); // stable sort
        this.rules = sorted;
        this.providers = new ArrayList<>(providers);
        this.config = config;
    }

    @Override
    public RouteDecision route(Transaction transaction) {
        List<String> trace = new ArrayList<>();
        Set<String> nominated = new LinkedHashSet<>();
        List<String> matchedPrimary = new ArrayList<>();

        // Steps 1-2: gates and primary rules, in priority order
        for (RoutingRule rule : rules) {
            if (rule.type() == RuleType.FALLBACK) {
                continue;
            }
            boolean matched = rule.matches(transaction);
            trace.add(rule.name() + (matched ? ":MATCH" : ":NO_MATCH"));

            if (rule.type() == RuleType.GATE && !matched) {
                return new RouteDecision(null,
                        "No provider chosen: bank '" + transaction.getBank()
                                + "' is not supported by any provider (failed " + rule.name() + ")",
                        trace, false);
            }
            if (matched && rule.type() == RuleType.PRIMARY) {
                rule.providerId().ifPresent(nominated::add);
                matchedPrimary.add(rule.name());
            }
        }

        // Step 3: qualify nominated providers, then tie-break by config order
        List<String> notes = new ArrayList<>();
        List<PaymentProvider> qualifying = new ArrayList<>();
        for (String id : nominated) {
            qualify(id, transaction, notes).ifPresent(qualifying::add);
        }
        qualifying.sort(Comparator
                .comparingInt((PaymentProvider p) -> priorityIndex(p.getId()))
                .thenComparing(PaymentProvider::getId)); // deterministic if ids tie

        if (!qualifying.isEmpty()) {
            PaymentProvider chosen = qualifying.get(0);
            String reason = "Routed to " + chosen.getId() + ": matched " + matchedPrimary;
            if (qualifying.size() > 1) {
                reason += "; " + qualifying.size() + " providers qualified, tie-break by providerPriority";
            }
            return new RouteDecision(chosen, reason, trace, false);
        }

        // Step 4: fallback (bank is supported, but no primary provider qualified)
        String why = matchedPrimary.isEmpty()
                ? "no primary rule matched"
                : String.join("; ", notes);

        boolean fallbackRuleSeen = false;
        for (RoutingRule rule : rules) {
            if (rule.type() != RuleType.FALLBACK) {
                continue;
            }
            fallbackRuleSeen = true;
            boolean matched = rule.matches(transaction);
            trace.add(rule.name() + (matched ? ":MATCH" : ":NO_MATCH"));
            if (!matched) {
                notes.add(rule.name() + " did not match");
                continue;
            }
            Optional<String> id = rule.providerId();
            if (id.isPresent()) {
                Optional<PaymentProvider> p = qualify(id.get(), transaction, notes);
                if (p.isPresent()) {
                    return new RouteDecision(p.get(),
                            "Fallback engaged because " + why + "; routed to " + p.get().getId(),
                            trace, true);
                }
            }
        }

        String detail = fallbackRuleSeen ? "fallback could not serve it" : "no fallback rule configured";
        return new RouteDecision(null,
                "Fallback engaged because " + why + "; " + detail + " (" + String.join("; ", notes) + ")",
                trace, true);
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
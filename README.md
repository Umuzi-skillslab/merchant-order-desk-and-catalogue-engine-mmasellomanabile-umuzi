# PayNest: Merchant Order Desk, Unified Checkout, Smart Rails Routing and Durable Payment Attempts

## 1. Overview

PayNest is a lightweight commerce kernel built using plain Java 21, without frameworks.

This repository contains:

- **Capstone 1: Merchant Order Desk and Catalogue Engine**
- **Capstone 3: Unified Checkout Across Payment Rails**
- **Capstone 4: Smart Rails Selection and Transaction Risk**
- **Capstone 5: Durable Payment Attempts and Operations-Grade Reliability**

The application manages customers, products and orders. It also allows customers to pay for an order using one of three supported payment methods: card, Electronic Funds Transfer (EFT), or digital wallet.

All payment methods use a single checkout flow through the `PaymentMethod` interface.

Capstone 4 adds a policy-driven routing layer. For every payment attempt (amount, bank, timestamp) it decides which upstream processor ("Provider A" or "Provider B") should handle it, assigns a risk level, and records why the decision was made in an audit-friendly form.

Capstone 5 makes every payment attempt durable and safe to retry. Each attempt is saved in a file-backed H2 database under a client-supplied idempotency key. Sending the same key again replays the saved outcome instead of posting the payment a second time, and a restart does not forget anything. A report summarises what was saved.

The design separates responsibilities:

- **Domain package:** Manages business entities, validation and order calculations, including the `Transaction` that is routed and risk-scored.
- **Service package:** Generates formatted order summaries.
- **Payment package:** Handles payment processing through an interface and its concrete implementations.
- **Util package:** Holds `MoneyFormat`, the shared currency formatting helper used by the payment classes.
- **Config package:** Holds `RoutingConfig`, where all routing and risk policy values live. It rejects null/blank values and `validate()` checks the values make sense together.
- **Rules package:** Holds the routing rules, which decide whether a policy applies, and `StandardRules`, the one place rule priorities are defined.
- **Routing package:** Holds the routing engine, the `RouteDecision` result, the audit logger and `RoutingService`, which routes, risk-scores and logs each attempt in a fixed order.
- **Providers package:** Holds the simulated upstream processors (Provider A and Provider B).
- **Risk package:** Holds the risk evaluator and the small transaction history it uses.
- **Reliability package:** Holds the saved payment attempt (`TransactionRecord`), its status rules (`TransactionStatus`), and `ReliableTransactionPipeline`, which handles one attempt from start to finish and saves every step.
- **Persistence package:** Holds the `TransactionRecordStore` interface, an in-memory store, and the H2 store and schema (`persistence.jdbc`).
- **Reporting package:** Holds `ReportGenerator` and `TransactionReport`, which summarise the saved attempts.
- **Application package:** Demonstrates the order and checkout workflow, the routing layer and the reliability pipeline.

## 2. Project Structure

```text
merchant-order-desk-and-catalogue-engine-mmasellomanabile-umuzi/
├── README.md
├── .gitignore
├── Diagram/
│   └── ClassDiagram.pdf
└── Project_root/
    ├── pom.xml
    ├── data/                         (created on first run of the demo, ignored by Git)
    │   └── paynest.mv.db
    └── src/
        ├── main/java/com/paynestsystem/
        │   ├── app/
        │   │   ├── PaynestApplication.java
        │   │   ├── ReliabilityDemo.java
        │   │   └── RoutingDemo.java
        │   ├── config/
        │   │   └── RoutingConfig.java
        │   ├── domain/
        │   │   ├── Customer.java
        │   │   ├── Product.java
        │   │   ├── Order.java
        │   │   ├── OrderItem.java
        │   │   └── Transaction.java
        │   ├── payment/
        │   │   ├── PaymentMethod.java
        │   │   ├── CardPayment.java
        │   │   ├── EftPayment.java
        │   │   ├── WalletPayment.java
        │   │   └── PaymentProcessor.java
        │   ├── persistence/
        │   │   ├── TransactionRecordStore.java
        │   │   ├── InMemoryTransactionRecordStore.java
        │   │   ├── DuplicateIdempotencyKeyException.java
        │   │   ├── PersistenceException.java
        │   │   └── jdbc/
        │   │       ├── H2Schema.java
        │   │       └── H2TransactionRecordStore.java
        │   ├── providers/
        │   │   ├── PaymentProvider.java
        │   │   ├── BasePaymentProvider.java
        │   │   ├── ProviderA.java
        │   │   ├── ProviderB.java
        │   │   └── ProviderUnavailableException.java
        │   ├── reliability/
        │   │   ├── IdempotencyConflictException.java
        │   │   ├── PipelinePolicy.java
        │   │   ├── PipelineResult.java
        │   │   ├── ReliableTransactionPipeline.java
        │   │   ├── TransactionRecord.java
        │   │   └── TransactionStatus.java
        │   ├── reporting/
        │   │   ├── ReportGenerator.java
        │   │   └── TransactionReport.java
        │   ├── risk/
        │   │   ├── RiskEvaluator.java
        │   │   ├── RiskLevel.java
        │   │   ├── BasicRiskEvaluator.java
        │   │   ├── RiskAssessment.java
        │   │   ├── TransactionHistory.java
        │   │   └── InMemoryTransactionHistory.java
        │   ├── routing/
        │   │   ├── RoutingEngine.java
        │   │   ├── DefaultRoutingEngine.java
        │   │   ├── RouteDecision.java
        │   │   ├── DecisionLogger.java
        │   │   └── RoutingService.java
        │   ├── rules/
        │   │   ├── RoutingRule.java
        │   │   ├── RuleType.java
        │   │   ├── AbstractRoutingRule.java
        │   │   ├── AmountRoutingRule.java
        │   │   ├── BankSupportRule.java
        │   │   ├── FallbackRule.java
        │   │   └── StandardRules.java
        │   ├── service/
        │   │   └── OrderService.java
        │   └── util/
        │       ├── BankNames.java
        │       └── MoneyFormat.java
        └── test/java/com/paynestsystem/
            ├── domain/
            │   ├── CustomerTest.java
            │   ├── OrderCheckoutTest.java
            │   ├── OrderItemTest.java
            │   ├── OrderTest.java
            │   ├── ProductTest.java
            │   └── TransactionTest.java
            ├── config/
            │   └── RoutingConfigTest.java
            ├── payment/
            │   └── PaymentMethodTest.java
            ├── persistence/
            │   ├── H2TransactionRecordStoreTest.java
            │   ├── InMemoryTransactionRecordStoreTest.java
            │   └── TransactionRecordStoreContract.java
            ├── providers/
            │   └── ProviderTest.java
            ├── reliability/
            │   ├── FlakyStore.java
            │   ├── ReliablePipelineWithH2Test.java
            │   ├── ReliableTransactionPipelineTest.java
            │   ├── TransactionRecordTest.java
            │   └── TransactionStatusTest.java
            ├── reporting/
            │   ├── ReportGeneratorTest.java
            │   └── ReportWithH2Test.java
            ├── risk/
            │   ├── BasicRiskEvaluatorTest.java
            │   └── RiskMatrixTest.java
            ├── routing/
            │   ├── DecisionLoggerTest.java
            │   ├── RoutingEngineEdgeCaseTest.java
            │   ├── RoutingEngineTest.java
            │   ├── RoutingMatrixTest.java
            │   ├── RoutingScenariosTest.java
            │   └── RoutingTestSupport.java
            ├── rules/
            │   └── RoutingRulesTest.java
            ├── service/
            │   └── OrderServiceTest.java
            └── util/
                └── MoneyFormatTest.java
```

The `payment` package holds the customer-facing payment methods (card, EFT, wallet). The `providers` package holds the upstream processors that the routing engine chooses between. They are separate concerns.

The `data/` folder holds the H2 database file. It is created the first time the Capstone 5 demo runs and is listed in `.gitignore`, so it is never committed.

## 3. Features

### Customer and Product Management
- Create customers with validated names and email addresses.
- Create products with unique application-supplied IDs, names and prices.
- Reject invalid customer information and negative product prices.
- Store product prices to two decimal places.

### Order Management
- Create orders associated with customers.
- Add products to orders with validated quantities.
- Calculate individual order item subtotals.
- Calculate the grand total from order line items.
- Protect the internal order item collection using an unmodifiable list.
- Generate readable order summaries.

### Unified Payment Processing
- Process payments through a common `PaymentMethod` interface.
- Support card, EFT and wallet payment methods.
- Simulate successful and declined transactions.
- Validate payment methods and amounts through `PaymentProcessor`.
- Display payment success or failure messages.
- Prevent checkout of empty orders and zero-total orders.

### Smart Rails Selection and Transaction Risk
- Route each transaction to a provider using prioritised, configuration-driven rules.
- Produce a `RouteDecision` with the chosen provider, a readable reason, the rules that ran in order, and a fallback flag.
- Report unsupported banks, unavailable providers and fallback as separate, clearly distinguished outcomes.
- Resolve conflicts with a deterministic tie-break.
- Assign a `LOW`, `MEDIUM` or `HIGH` risk level from the amount and recent attempt frequency, together with a sentence stating the inputs behind it.
- Normalise bank names in one place, so `" fnb "` and `"FNB"` are the same bank for routing, risk and the log.
- Refuse an engine with no gate rule and refuse an invalid configuration, so mistakes fail at start-up.
- Write one structured, injection-safe audit line per decision.

### Durable Payment Attempts and Reliability
- Save every payment attempt in a file-backed H2 database, so nothing is lost on restart.
- Accept a client idempotency key. The first arrival is processed once. Every later arrival replays the saved outcome and posts nothing new.
- Refuse the same key reused for a different amount or bank.
- Move each attempt through a fixed status flow (`PENDING`, `ROUTED`, `COMPLETED`, `FAILED`) that cannot go backwards.
- Save the attempt as `ROUTED` before the provider is called, so a crash leaves an honest record.
- End every problem as `FAILED` with a readable reason, and never report `COMPLETED` unless that status was saved.
- Choose how strict to be (`standard`, `strict`, `routeOnly`) through `PipelinePolicy`.
- Write one structured, injection-safe support log line per step.
- Produce a report of attempts by status, failures, money paid out, money still in flight and payments completed per provider.

## 4. Technologies Used

- Java 21
- Maven
- JUnit 5
- H2 Database (file-backed, accessed through JDBC)
- VS Code
- Git and GitHub

## 5. Prerequisites

Before running the application, ensure that you have:

- Java Development Kit (JDK) 21 or later.
- Apache Maven 3.9 or later.
- Git.

## 6. Getting Started

### Clone the repository

Open a terminal and run:

```bash
git clone https://github.com/Umuzi-skillslab/merchant-order-desk-and-catalogue-engine-mmasellomanabile-umuzi.git
```

Navigate to the project directory:

```bash
cd merchant-order-desk-and-catalogue-engine-mmasellomanabile-umuzi/Project_root
```

## 7. Running the Application

### Step 1: Compile the project

```bash
mvn clean compile
```

### Step 2: Run the application

```bash
mvn exec:java
```

### Expected Output

The demonstration creates an order containing two products and processes payment using the wallet payment method.

```text
Order Summary:
*********************************
Order: #1
Customer: Maxine Ramokgopa
Headsets x2 = R2,000.00
Keyboard x4 = R1,200.00
*********************************
Grand Total: R3,200.00
*********************************
Thank you for choosing us, Maxine Ramokgopa
*********************************
Processing wallet payment for R3200.00
Payment successful via WALLET
Amount: R3200.00
Order completed successfully.
```

The order summary uses a thousands separator, while payment messages display the amount to two decimal places.

### Running the Capstone 4 routing demonstration

`RoutingDemo` wires the config, rules, providers, risk evaluator and logger through `RoutingService`, runs the three required scenarios (low amount, unsupported bank, fallback) and prints one audit line for each.

```bash
mvn compile exec:java@routing-demo
```

Expected output:

```text
Scenario 1: low amount, both providers up
ROUTE_DECISION bank="FNB" amount=300.00 time=2026-11-30T10:00:00Z provider=PROVIDER_A fallback=false risk=LOW rules=[BankSupportRule:MATCH, AmountRule-SMALL:MATCH, AmountRule-LARGE:NO_MATCH] reason="Routed to PROVIDER_A: matched [AmountRule-SMALL]" riskReason="amount 300.00 -> LOW (medium >= 5000.00, high >= 20000.00); 1 attempt(s) from FNB in PT10M -> LOW (medium >= 3, high >= 5); higher signal wins: LOW"
Scenario 2: unsupported bank
ROUTE_DECISION bank="TYME" amount=300.00 time=2026-11-30T10:01:00Z provider=NONE fallback=false risk=LOW rules=[BankSupportRule:NO_MATCH] reason="No provider chosen: bank 'TYME' is not supported by any provider (failed BankSupportRule)" riskReason="amount 300.00 -> LOW (medium >= 5000.00, high >= 20000.00); 1 attempt(s) from TYME in PT10M -> LOW (medium >= 3, high >= 5); higher signal wins: LOW"
Scenario 3: Provider A down, fallback engages
ROUTE_DECISION bank="FNB" amount=300.00 time=2026-11-30T10:02:00Z provider=PROVIDER_B fallback=true risk=LOW rules=[BankSupportRule:MATCH, AmountRule-SMALL:MATCH, AmountRule-LARGE:NO_MATCH, FallbackRule:MATCH] reason="Fallback engaged because PROVIDER_A is unavailable; routed to PROVIDER_B" riskReason="amount 300.00 -> LOW (medium >= 5000.00, high >= 20000.00); 2 attempt(s) from FNB in PT10M -> LOW (medium >= 3, high >= 5); higher signal wins: LOW"
```

Each line is one decision. In scenario 3 the FNB attempt is the second FNB attempt in the window, so the risk reason shows 2 attempts. The same scenarios are also asserted, line for line, in `RoutingScenariosTest`:

```bash
mvn test -Dtest=RoutingScenariosTest
```

### Running the Capstone 5 reliability demonstration

`ReliabilityDemo` sends five payments (`demo-001` to `demo-005`) through `ReliableTransactionPipeline` into the H2 file `data/paynest.mv.db`, then prints the report.

```bash
mvn compile exec:java@reliability-demo
```

**Run it twice without deleting `data/`.**

- **First run (empty database):** each payment is processed for the first time. The support log shows `RECEIVED`, then `ROUTED`, then `COMPLETED` for each payment that can be paid. `demo-004` (bank TYME, which no provider supports) goes straight from `RECEIVED` to `FAILED`. Each result line ends with `(new)`.
- **Second run:** the same five keys are replayed from the database. Nothing is posted again and the report does not change.

Output of the second run (the ids are random, so yours will differ):

```text
--- Sending payments ---
PIPELINE event=DUPLICATE key="demo-001" id=58b080ce-ed61-4063-bde4-e1a780174e21 status=COMPLETED provider=PROVIDER_A risk=LOW
demo-001 -> COMPLETED  (duplicate: replayed from the database)
PIPELINE event=DUPLICATE key="demo-002" id=dec7d0a0-21d1-4213-a7ae-90cbbc7f6768 status=COMPLETED provider=PROVIDER_A risk=LOW
demo-002 -> COMPLETED  (duplicate: replayed from the database)
PIPELINE event=DUPLICATE key="demo-003" id=15f6e779-1013-4a12-8607-f518a8060144 status=COMPLETED provider=PROVIDER_B risk=HIGH
demo-003 -> COMPLETED  (duplicate: replayed from the database)
PIPELINE event=DUPLICATE key="demo-004" id=f2b5d003-6601-4308-ab66-cf8beb4f0ae5 status=FAILED provider=NONE risk=LOW
demo-004 -> FAILED  (duplicate: replayed from the database)
PIPELINE event=DUPLICATE key="demo-005" id=eebf1a83-b3b0-48f2-8e0f-1bcfae23cad2 status=COMPLETED provider=PROVIDER_B risk=MEDIUM
demo-005 -> COMPLETED  (duplicate: replayed from the database)

PayNest payment report (all saved attempts)
Attempts received: 5 (one per idempotency key; replays are not counted)
By status: PENDING 0, ROUTED 0, COMPLETED 4, FAILED 1
Finished: 5 | Failed: 1 (20.0%)
Paid out (COMPLETED only): R33750.50
Failed volume: R120.00
In flight (PENDING + ROUTED): R0.00
Requested in total: R33870.50
Completed by provider:
  PROVIDER_A: 2 payment(s), R750.50
  PROVIDER_B: 2 payment(s), R33000.00
```

To start again from an empty database, follow the wipe steps in Section 13.

## 8. Payment Architecture

### PaymentMethod Interface

The `PaymentMethod` interface defines the common contract for all supported payment methods.

It contains two methods:

```java
boolean processPayment(BigDecimal amount);

String getPaymentType();
```

Each payment implementation provides its own processing behaviour and payment type label.

### Payment Implementations

| Payment class | Payment type | Description |
|---|---|---|
| CardPayment | CARD | Simulates card payment processing. |
| EftPayment | EFT | Simulates an electronic funds transfer. |
| WalletPayment | WALLET | Simulates digital wallet payment processing. |

Each payment class supports simulated success and failure through its constructor.

For example:

```java
PaymentMethod paymentMethod = new CardPayment();
```

To simulate a declined card transaction:

```java
PaymentMethod paymentMethod = new CardPayment(true);
```

The same approach applies to EFT and wallet payments.

### PaymentProcessor

`PaymentProcessor` provides a single processing method:

```java
processPayment(PaymentMethod method, BigDecimal amount)
```

It is responsible for:

- Rejecting null payment methods.
- Rejecting null, zero and negative payment amounts.
- Delegating payment processing to the selected implementation.
- Displaying payment success or failure messages.
- Returning the payment result.

The processor works with the `PaymentMethod` interface rather than depending on individual payment classes.

### MoneyFormat

`MoneyFormat` is a public utility class in the `com.paynestsystem.util` package. It centralises currency formatting so the payment classes do not each repeat it.

It ensures that payment amounts are displayed consistently in South African Rand (R) to two decimal places.

It sits in `util` rather than `payment` because currency formatting is a general helper, not a payment rule. Keeping it separate means other packages can reuse it without depending on the payment package.

## 9. How Checkout Works

The checkout process follows these steps:

1. The application creates a customer, products and an order.
2. Products are added to the order with their respective quantities.
3. `OrderService` generates the formatted order summary.
4. The application selects a payment method through the `PaymentMethod` interface.
5. `Order.checkout()` calculates the order total.
6. Empty orders are rejected, and zero-total orders are prevented from proceeding to payment.
7. The calculated total is passed to `PaymentProcessor`.
8. `PaymentProcessor` validates the payment method and amount.
9. The selected payment implementation processes the transaction.
10. The processor reports whether payment succeeded or failed.
11. The order displays the appropriate checkout result.

### Payment Failure Handling

The application supports simulated payment failures.

For example, a declined card transaction produces output similar to:

```text
Card payment declined.
Payment failed via CARD
Please try again or select another payment method.
Order checkout failed.
```

A failed transaction does not produce a successful order completion message.

### Zero-Total Order

An order with a total of zero cannot proceed to checkout.

Example output:

```text
Order checkout failed: order total must be greater than zero.
```

## 10. Validation and Business Rules

Validation is implemented across the domain and payment layers.

### Domain Validation

- Customer names and emails cannot be null or blank.
- Product names cannot be null or blank.
- Product prices cannot be null or negative.
- Order customers cannot be null.
- Order products cannot be null.
- Order quantities must be greater than zero.
- Empty orders cannot be checked out.

### Payment Validation

`PaymentProcessor` validates the payment method and amount before invoking a payment implementation.

It rejects:

- Null payment methods.
- Null payment amounts.
- Zero payment amounts.
- Negative payment amounts.

Invalid payment requests result in an `IllegalArgumentException`.

## 11. Smart Rails Selection and Transaction Risk (Capstone 4)

### Business problem

PayNest connects to two upstream processors with different pricing, geography and uptime. Operations cannot choose a processor for every payment by hand, and wrong routing causes declines (the processor does not support the bank) or unnecessary fees. For every payment attempt the system answers three questions:

1. Which processor rail is appropriate for this amount, bank and operational posture?
2. What risk posture applies, so downstream teams can prioritise reviews?
3. Why was the decision taken, in traceable terms (rules matched, fallback used)?

### Architecture: one job per part

| Part | Package | Job |
|---|---|---|
| Rules | `rules` | Decide whether a policy applies and explain their own failure. No orchestration. |
| Engine | `routing` | Runs rules in priority order, picks the provider, builds the `RouteDecision`. Contains **no thresholds and no bank wording**. |
| Providers | `providers` | Simulated processors (`ProviderA`, `ProviderB`) with an availability switch. |
| Risk | `risk` | Maps amount and recent attempt count to `LOW`, `MEDIUM` or `HIGH` and returns a `RiskAssessment` with the inputs. |
| Config | `config` | `RoutingConfig` holds every threshold, bank list and provider preference. |
| Audit | `routing` | `DecisionLogger` writes one structured line per decision. `RoutingService` routes, scores and logs each attempt once, in that order. |

### Rule priority (lower number runs first)

Priorities are defined once, as named constants in `StandardRules`. Gaps of 10 leave room to slot new rules in without renumbering. Two rules with the same priority keep the order they were supplied in.

| Priority | Rule | Type | Purpose |
|---|---|---|---|
| 10 | `BankSupportRule` | GATE | Bank must be supported by at least one provider. If not, routing stops. |
| 20 | `AmountRule-SMALL` | PRIMARY | Amount at or below the small-amount maximum points to the small-amount provider. |
| 30 | `AmountRule-LARGE` | PRIMARY | Amount above the small-amount maximum points to the large-amount provider. |
| 90 | `FallbackRule` | FALLBACK | Only consulted if no primary provider qualifies. |

### Decision flow

1. **Gate:** if any gate rule fails, return no provider, `fallbackUsed=false`, and the gate's own reason (for the bank gate: the bank is not supported by any provider). Fallback rules are never consulted. The engine refuses to be built without at least one gate rule, so this guarantee cannot be lost by forgetting to register it.
2. **Primary rules** run in priority order. Each match nominates a provider.
3. **Qualify:** a nominated provider must be registered, available, and support the bank.
4. **Tie-break:** if more than one provider qualifies, the order of `providerPriority` in the config decides, and the reason states that a tie-break was used. A provider that is not listed in `providerPriority` ranks after every listed provider. If two or more qualifying providers are both unlisted (or tie in any other way), the final tie-break is the provider ID in alphabetical order, so `PROVIDER_A` is chosen over `PROVIDER_B`. The result is always deterministic, but it means a newly added provider should be added to `providerPriority`, so that its position is a decision rather than an accident of its name.
5. **Fallback:** if the bank is supported but no primary provider qualifies, `fallbackUsed=true` and the reason states why. A fallback never re-tries a provider that was already tried as a primary choice. If the fallback cannot serve the transaction, there is still no provider, the trace shows `FallbackRule:MATCH_NOT_SERVED` (or `NO_MATCH`), and the reason says why.

Bank names are normalised once (`BankNames`: trim, collapse spaces, upper-case) when a `Transaction` is created, so routing, the risk history and the log always agree.

There is no "first in the list" default. A provider is only chosen because a rule nominated it and it qualified.

### Configuration used for the examples (`RoutingConfig` defaults)

| Setting | Value |
|---|---|
| Small-amount maximum | R500.00 (exactly R500.00 counts as small) |
| Small / large / fallback provider | `PROVIDER_A` / `PROVIDER_B` / `PROVIDER_B` |
| Provider A banks | FNB, ABSA, NEDBANK |
| Provider B banks | FNB, STANDARD BANK, CAPITEC |
| Provider tie-break order | Provider A, then Provider B |
| Risk amount tiers | MEDIUM from R5,000.00, HIGH from R20,000.00 |
| Velocity | window 10 minutes, MEDIUM at 3 attempts, HIGH at 5 |

### Risk mapping

The final level is the **higher** of the two signals.

| Signal | LOW | MEDIUM | HIGH |
|---|---|---|---|
| Amount | under R5,000 | R5,000 to R19,999.99 | R20,000 and up |
| Attempts from the same bank in 10 minutes (including this one) | 1 to 2 | 3 to 4 | 5 or more |

The window is (now minus 10 minutes, now], so an attempt exactly 10 minutes earlier is not counted. Every value comes from `RoutingConfig`.

Scoring the same `Transaction` object again does not count as a new attempt. `assess()` returns a `RiskAssessment` (final level, amount tier, velocity tier, attempt count and a reason sentence), and the audit line carries that sentence as `riskReason`, so any level can be re-derived from the line alone.

### Example decision traces

**Trace 1: low amount**

- Input: R300.00, bank FNB, Provider A and Provider B both available.
- Rules checked, in order: `BankSupportRule` MATCH, `AmountRule-SMALL` MATCH, `AmountRule-LARGE` NO_MATCH.
- Decision: `PROVIDER_A`, `fallbackUsed=false`, reason "Routed to PROVIDER_A: matched [AmountRule-SMALL]".
- Risk: first FNB attempt, R300.00, so amount tier LOW and velocity tier LOW, final LOW.

**Trace 2: provider down, fallback**

- Input: R300.00, bank FNB, Provider A switched off.
- Rules checked, in order: `BankSupportRule` MATCH, `AmountRule-SMALL` MATCH (nominates Provider A), `AmountRule-LARGE` NO_MATCH, `FallbackRule` MATCH.
- Provider A is nominated but unavailable, so no primary provider qualifies and the fallback engages.
- Decision: `PROVIDER_B`, `fallbackUsed=true`, reason "Fallback engaged because PROVIDER_A is unavailable; routed to PROVIDER_B".
- Risk: R300.00 is below R5,000 and this is the first FNB attempt in 10 minutes, so LOW.

**Trace 3: unsupported bank (no fallback)**

- Input: R300.00, bank TYME, any provider state.
- Rules checked: `BankSupportRule` NO_MATCH. Routing stops there.
- Decision: no provider, `fallbackUsed=false`, reason "No provider chosen: bank 'TYME' is not supported by any provider (failed BankSupportRule)".

### Adding Provider C next month

| Changes | Stays the same |
|---|---|
| New provider class with id `PROVIDER_C` | `DefaultRoutingEngine` |
| Its banks and its position in `providerPriority` in `RoutingConfig` | `RouteDecision`, `DecisionLogger`, `RoutingService` |
| A new `AmountRoutingRule` instance (its own predicate and provider id) added to the rule list, for example at priority 25 | Existing rules, their priorities and their tests |

A new amount tier is a new instance of `AmountRoutingRule`, not an edit to it. `RoutingEngineEdgeCaseTest.providerCTopTierWinsOverTheLargeBandByConfiguredPreference` shows a Provider C tier winning a conflict with the large band through `providerPriority`, while the small and large routes are unchanged.

### Tradeoffs and assumptions

- **Rule types instead of one large if/else.** GATE, PRIMARY and FALLBACK types let the engine stay generic. The cost is a little more structure than a single method would need.
- **Rules read config at call time.** A changed threshold takes effect immediately, which lets tests change a value and fail loudly. The cost is that the config is mutable.
- **Provider cost assumption.** The brief does not say which provider is cheaper. This project assumes Provider A suits small payments and Provider B suits larger ones. Reversing it is a one-value change in the config.
- **Velocity is counted per bank**, because `Transaction` has no customer identifier. The history is held in memory and is not persisted.
- **Fallback flag when the fallback cannot serve.** The brief says `fallbackUsed` must be true when no primary provider qualifies, so it is true whenever the fallback stage engages for a supported bank, even if the fallback also cannot serve it. In that case no provider is chosen, the trace says `MATCH_NOT_SERVED` or `NO_MATCH`, and the reason says why. An unsupported bank never reaches this stage.
- **One fallback provider.** With the defaults the fallback (Provider B) is also the large-amount provider, so a large payment cannot be rescued when B is down. The engine says so in the reason instead of retrying B. A second fallback provider is a config and rule change, not an engine change.
- **Wiring is checked at start-up.** The engine will not be built without a gate rule, with duplicate provider ids or with an invalid `RoutingConfig`. The cost is that a test engine must include a gate rule.
- **Bank names are normalised on the `Transaction`.** The log shows the normalised name, not exactly what was typed.
- **Provider simulation is deliberately simple:** success while available, and a typed `ProviderUnavailableException` when switched off. There are no random declines or latency, so demonstrations are repeatable.

## 12. Durable Payment Attempts and Reliability (Capstone 5)

### Business problem

Payments get retried. Browsers resend, webhooks arrive twice and servers restart. Without a durable record, a retry can charge a customer twice and a crash can leave nobody knowing what happened. PayNest therefore saves every payment attempt before and after each step, so that a retry replays the saved outcome and a restart forgets nothing.

### Architecture: one job per part

| Part | Package | Job |
|---|---|---|
| Record and status | `reliability` | `TransactionRecord` is one saved attempt. `TransactionStatus` defines the only allowed status moves. |
| Pipeline | `reliability` | `ReliableTransactionPipeline` handles one attempt: idempotency check, routing, risk, provider call, and saving every step. `PipelinePolicy` and `PipelineResult` are its settings and its answer. |
| Store | `persistence` | `TransactionRecordStore` is the interface. `InMemoryTransactionRecordStore` and `H2TransactionRecordStore` implement it, and `TransactionRecordStoreContract` holds both to the same rules. |
| Schema | `persistence.jdbc` | `H2Schema` builds the table and indexes. |
| Reporting | `reporting` | `ReportGenerator` reads the saved rows and builds a `TransactionReport`. |

The pipeline reuses the Capstone 4 routing engine and risk evaluator unchanged.

### Status flow

```text
PENDING -> ROUTED -> COMPLETED
   \          \
    +----------+--> FAILED
```

- `PENDING`: saved, nothing decided yet.
- `ROUTED`: routing and risk are done and a provider has been chosen.
- `COMPLETED` and `FAILED` are final. A final row can never change again, so reporting can never turn a `FAILED` row into a success. Both stores refuse to update a final row, even from a stale copy.
- A row cannot skip from `PENDING` to `COMPLETED`, and it cannot go back to an earlier status.

### How one attempt is processed

1. A blank idempotency key is rejected before anything happens.
2. If the key has been seen, the saved row is replayed and the work stops. Nothing is routed, scored or sent to a provider.
3. Otherwise a `PENDING` row is saved. If another request saved the same key a moment earlier, the store refuses and the winner's row is replayed instead.
4. The transaction is routed and risk-scored. A routing or risk error, no provider, or a rejection by risk policy ends the attempt as `FAILED`.
5. The row is saved as `ROUTED` **before** the provider is called.
6. The provider is called (unless the policy is `routeOnly`) and the row is saved as `COMPLETED`, or as `FAILED` with the reason.

Every step writes one support log line.

### Idempotency and failure policy

- The idempotency key is the client's reference. The first arrival creates the row. Every later arrival with that key replays the saved row.
- The same key with a different amount or bank is refused with `IdempotencyConflictException`. Other differences, such as a different timestamp on a retry, are still treated as the same payment.
- Any problem ends as `FAILED` with a readable reason: routing error, risk error, no provider, provider declined or down, provider crash, or rejected by risk policy.
- `FAILED` is final. Replaying the same key returns the same `FAILED` row. A real retry needs a new key.
- The row is saved as `ROUTED` before the provider is called, so a crash during the call leaves an honest "outcome unknown" row and never a missing one.
- If the database itself breaks, the caller gets a `PersistenceException`. Nothing is ever reported as `COMPLETED` unless that status was saved.
- A duplicate that arrives while the first request is still running gets the saved row as it is (`PENDING` or `ROUTED`) with `duplicate=true`. `succeeded()` is false for it, so the client should treat it as "in progress, check again", not as a failure.

### Schema notes (version 1)

One table, `transaction_record`, one row per payment attempt, created by `H2Schema`.

| Group | Columns |
|---|---|
| Identity | `id` (primary key), `idempotency_key` (unique) |
| Payment | `amount` `DECIMAL(19,2)`, `bank`, `transaction_time` |
| Decision | `provider_id`, `routing_summary`, `risk_level`, `risk_summary` |
| Outcome | `status`, `failure_reason` |
| Audit | `created_at`, `updated_at` (both `TIMESTAMP(9) WITH TIME ZONE`) |

- **`UNIQUE (idempotency_key)`**: the database itself refuses a second row for the same client reference, even when two requests arrive at the same instant. This is the final guard behind the pipeline's own check.
- **`CHECK (status IN ('PENDING','ROUTED','COMPLETED','FAILED'))`**: a bug or typo cannot store a status outside the allowed set.
- **`DECIMAL(19,2)`**: exact Rand and cents, never floating point, matching the `BigDecimal` used everywhere else.
- **Indexes**: `status` (used to find stuck rows) and `created_at` (records are listed oldest first). The unique key has its own index.
- **Migrations**: every statement is `IF NOT EXISTS`, so applying the schema twice changes nothing. A future change is added as a new numbered statement list in `H2Schema`, never by editing the existing `CREATE TABLE`.

### Policy notes

**Pipeline policy** (`PipelinePolicy`):

| Preset | Calls the provider? | HIGH risk |
|---|---|---|
| `standard()` | Yes | Recorded, not blocked |
| `strict()` | Yes | Rejected before any provider is called (`FAILED`, "Rejected by risk policy") |
| `routeOnly()` | No: stops at `ROUTED`, no money moves | Recorded, not blocked |

### Reporting

`ReportGenerator` reads the saved rows and produces a stand-up report: attempts by status, the failure rate, money paid out (`COMPLETED` rows only), failed volume, money still in flight (`PENDING` plus `ROUTED`), the total requested, and completed payments per provider.

- The failure rate is failed attempts over finished attempts (`COMPLETED` plus `FAILED`), not over everything.
- Replays are never counted, because only rows the pipeline saved are in the database.
- A report can be limited to a time window. The start is included and the end is excluded.

### Tradeoffs and assumptions

- **`FAILED` is final.** It keeps replays predictable, and a retry needs a new key. The cost is that the client must generate a new key to try again.
- **`ROUTED` is saved before the provider is called.** A crash leaves an honest row, but the pipeline cannot know whether the provider was charged. Replaying the key returns that row and does not call the provider again, so a stuck `ROUTED` row has to be reconciled by hand (see Section 13).
- **Same payment means same amount and bank.** The replay check compares those two fields only.
- **Two stores behind one interface.** The in-memory store keeps most tests fast, and the H2 store provides durability. Both pass the same contract tests.
- **One process at a time.** The H2 database is a local file, which suits a single application instance.
- **Velocity history is still in memory.** Saved payment attempts survive a restart, but the Capstone 4 attempt-frequency history used for risk does not.
- **Provider simulation is unchanged:** availability only, with no random declines or latency.

## 13. Operations Notes (Capstone 5)

### Runbook: wiping the local H2 database

H2 runs in file mode, so every payment attempt survives a restart. That is the point of Capstone 5, but it also means old data sticks around. The database is the file `data/paynest.mv.db` (inside `Project_root`), and `data/` is listed in `.gitignore`, so it is never committed.

**Use this for local demos and tests only.** The rows are the idempotency memory. If you wipe a database that real traffic depends on, a client retry with an old key is treated as brand new and the payment is posted again.

1. **Stop everything that has the database open** (the demo, the application, a test run, an IDE run configuration). H2 file mode allows one process at a time, and Windows refuses to delete a file that is still open.
2. **Delete the contents of `data/`** from `Project_root`:

   ```powershell
   Remove-Item .\data\* -Recurse -Force
   ```

   ```bash
   rm -rf data/*
   ```

3. **Start again.** Nothing else to do: `H2Schema` uses `CREATE ... IF NOT EXISTS`, so an empty file gets its table and indexes on first connect.
4. **Check that it is clean.** Run the demo:

   ```bash
   mvn compile exec:java@reliability-demo
   ```

   - First-time sends log `event=RECEIVED`, then `ROUTED`, then `COMPLETED`. `demo-004` goes from `RECEIVED` straight to `FAILED` because no provider supports its bank.
   - Every result line ends with `(new)`.
   - The report shows `By status: PENDING 0, ROUTED 0, COMPLETED 4, FAILED 1` and `In flight (PENDING + ROUTED): R0.00`.
5. **Optional: prove the data survives a restart.** Run the demo again without wiping. Every key now logs `event=DUPLICATE`, the line says `replayed from the database`, and the report totals do not change.

### Runbook: reading the support log

One line per step: `PIPELINE event=<EVENT> key="<key>" id=<uuid> status=<STATUS> provider=<ID or NONE> risk=<LEVEL or N/A>`

| Event | Meaning |
|---|---|
| `RECEIVED` | First time this key was seen; row saved as `PENDING`. |
| `ROUTED` | Provider and risk level chosen and saved; provider not yet called. |
| `COMPLETED` / `FAILED` | Final outcome saved. `FAILED` lines also carry `reason="..."`. |
| `DUPLICATE` | Key seen before; the saved row was replayed and nothing new was posted. |
| `CONFLICT` | Key seen before but with a different amount or bank; the request was refused. |

**Stuck rows.** If `In flight (PENDING + ROUTED)` in the report is not `R0.00` when nothing is running, the application stopped mid-attempt. A `ROUTED` row means the provider may or may not have been charged, so check it against the provider's records. Replaying the same key returns that row as it is and does not call the provider again. To list the rows:

```sql
SELECT id, idempotency_key, provider_id, status, updated_at
FROM transaction_record
WHERE status IN ('PENDING', 'ROUTED')
ORDER BY updated_at;
```

### Incident narrative: the duplicate POST storm

*Scenario written for this project. It is reproduced by the automated tests named below.*

**What happened.** A merchant's checkout page lost its connection to PayNest partway through a busy sale. The page and the merchant's webhook sender both retried automatically. The same payments arrived over and over, some of them at the same instant, each time with the same idempotency key.

**Why nobody was charged twice.** The first arrival for each key saved a `PENDING` row and went through routing, risk scoring and the provider. Every later arrival found the saved row and returned it, with no second provider call. Where retries landed at the same instant, the `UNIQUE` constraint on `idempotency_key` refused the extra inserts, and the pipeline replayed the winner's row instead. `aStormOfIdenticalRequestsPostsExactlyOnce` releases 8 identical requests at once and checks that exactly one is processed, the provider is called once and one row is stored. `manyRequestsAtOnceWithTheSameKeyStoreExactlyOneRecord` checks the same at the database level.

**How we saw it.** The support log filled with `event=DUPLICATE` lines. The report still counted each payment once, because replays are not counted, and paid-out totals matched the real payments. A request that reused a key with a different amount was refused as `CONFLICT` and logged and refused, because it points to a bug on their side.

**What was less clean.** Retries that arrived while the first request was still running received a `ROUTED` row and had to be told "in progress" rather than "done". If the process stops during a provider call, the row stays `ROUTED` with an unknown provider outcome, and it has to be reconciled by hand using the stuck-rows query above.

**Follow-ups.** Rate-limit repeated requests per key. Add automatic reconciliation for rows stuck in `ROUTED`. Document for merchants that a retry of a `FAILED` payment needs a new key.

## 14. Automated Testing

The project uses JUnit 5 for automated testing.

Run the tests from the `Project_root` directory:

```bash
mvn clean test
```

### Test Coverage

The automated tests cover:

- Customer validation.
- Product validation and price rounding.
- Order item calculations and invalid quantities.
- Order total calculations.
- Empty order checkout.
- Successful payments using card, EFT and wallet.
- Failed payment transactions.
- Payment processing through the `PaymentMethod` interface.
- Verification that checkout charges the calculated order total.
- Invalid payment methods and payment amounts.
- Zero-total orders.
- Protection of the internal order item collection.
- Order summary generation.
- Currency formatting through `MoneyFormat`, including the R prefix and rounding to two decimal places.
- **Routing thresholds:** exactly R500.00 routes as small, R500.01 routes as large, and changing the threshold in config changes the route.
- **Rule priority:** rules run in priority order even when supplied in reverse.
- **Tie-break:** the provider preference order decides, and flipping it in config flips the result.
- **Unsupported bank:** no provider and no fallback, even when every provider is down.
- **Fallback and failure paths:** a provider down, both providers down, and a supported bank that no provider can serve.
- **Fallback honesty:** a failed primary provider is not re-tried, the same failure is not repeated in the reason, and unserved fallbacks are marked in the trace.
- **Engine wiring:** no gate rule, duplicate providers and an invalid config are refused; a second gate explains itself without bank wording; equal priorities keep supplied order; an unregistered provider is reported.
- **Rules on their own:** each rule's predicate, boundary, type and provider link, plus a new amount tier added as a new instance.
- **Routing regression matrix:** one table of amount, bank and provider availability with the expected provider and fallback flag, plus the brief's invariants checked across the whole table.
- **Provider C:** a new provider and tier plug in without any engine change.
- **Transaction and config:** amount validation, bank normalisation, the double boundary, null/blank/inconsistent config values.
- **Audit logging:** one structured line per decision, fixed field order, quote and newline injection, risk inputs on the line, and the three README log lines asserted exactly.
- **Risk:** amount tier boundaries (R4,999.99, R5,000.00, R19,999.99, R20,000.00), the velocity window and its boundary, per-bank counting, and the higher signal winning.
- **Risk regression matrix:** every amount tier against 1, 3 and 5 attempts, and each risk setting (high amount, both velocity counts, window) changed in turn.
- **Risk history:** re-scoring the same transaction is not a new attempt, differently written bank names are counted together, and the assessment states its inputs.
- **Providers:** the success path, the typed failure, and recovery after the provider is switched back on.
- **Status flow and record (Capstone 5):** `PENDING` can be routed or failed, `ROUTED` can be completed or failed, nothing can skip ahead or go back, final rows never change, and a failure needs a reason.
- **Store contract (Capstone 5):** one shared contract test is run against both the in-memory store and the H2 store, covering find by id and by key, a duplicate key being refused, updates, snapshots, a stale copy being unable to overwrite a final status, and listing oldest first.
- **H2 store (Capstone 5):** saved records survive a restart, the database itself refuses a duplicate key and an unknown status, amounts finer than a cent are rejected instead of rounded, and 8 simultaneous saves of one key store exactly one record.
- **Pipeline idempotency (Capstone 5):** a replay posts nothing new, a replayed `FAILED` attempt stays failed, a retry with a different timestamp is the same payment, the same key for a different payment is refused, a blank key is rejected, losing a race replays the winner, and 8 simultaneous identical requests post exactly once.
- **Pipeline failure handling (Capstone 5):** a declined provider, a provider that is down, a provider crash, a routing crash, a risk crash and no provider chosen all end as `FAILED` with a reason.
- **Pipeline policies (Capstone 5):** `standard` records HIGH risk but still pays, `strict` rejects it before the provider, and `routeOnly` stops at `ROUTED` and never calls the provider.
- **Pipeline store failures (Capstone 5):** using the failure-injecting `FlakyStore`, the row is already `ROUTED` when the provider is called, a failed final save leaves the row `ROUTED` and never reports `COMPLETED`, a failed `ROUTED` save means the provider is never called, and a store that is down at the start stops everything.
- **Pipeline support log (Capstone 5):** one line per step, and the log cannot be forged through the key.
- **Pipeline with H2 end to end (Capstone 5):** a small payment is routed, paid and saved, a large payment keeps its HIGH risk, an unsupported bank and an all-providers-down case are saved as `FAILED`, the same key after a restart replays the saved outcome, and a fresh database starts empty.
- **Reporting (Capstone 5):** counts by status, paid-out volume that excludes failed and unfinished rows, failed and in-flight volume kept separate, requested volume equal to the three parts added, failure rate over finished attempts, completed payments grouped by provider, time windows (start included, end excluded), an immutable report, and the stand-up text. The same report is checked against a real H2 database after a restart.

### Latest Test Results

```text
Tests run: 230, Failures: 0, Errors: 0, Skipped: 0

BUILD SUCCESS
```

All 230 tests passed across twenty-seven test classes.

## 15. Core Design Decisions

### Why Use an Interface Instead of One Mega-Method?

Using one large payment method with multiple `if` or `switch` statements would make the checkout process increasingly difficult to maintain as new payment methods are introduced.

The `PaymentMethod` interface provides a common contract that allows different payment implementations to be processed through the same checkout flow.

Each concrete payment class is responsible for its own payment-specific behaviour, message and label.

`Order` and `PaymentProcessor` work with the interface rather than depending on specific payment implementations.

This makes the system easier to extend. For example, adding a `BuyNowPayLaterPayment` implementation would require a new payment class and application wiring, without changing the existing order total calculation or payment processor.

The same principle applies to routing: rules, the engine and providers are separate types, so a new provider needs new rules and configuration rather than changes to the engine.

The same principle applies to storage: the pipeline depends on the `TransactionRecordStore` interface, so the in-memory store and the H2 store can be swapped without changing the pipeline.

### Encapsulation

Each `OrderItem` calculates its own subtotal using its product price and quantity.

The `Order` calculates the grand total by adding the subtotals of its order items.

This keeps calculation responsibilities close to the relevant domain objects.

### Separation of Concerns

The project separates responsibilities into packages:

- **Domain:** Holds business entities and their validation rules.
- **Service:** Generates formatted order summaries.
- **Payment:** Handles payment processing and payment-specific behaviour.
- **Util:** Holds shared helpers that are not tied to one layer, currently `MoneyFormat`.
- **Config, Rules, Routing, Providers, Risk:** Hold the Capstone 4 policy, decision, simulation and risk logic, each with a single job.
- **Reliability, Persistence, Reporting:** Hold the Capstone 5 saved attempts and pipeline, the stores and schema, and the report.
- **Application:** Demonstrates the application workflow.

### Money Handling

The starter implementation used `double` for payment amounts.

This project uses `BigDecimal` because binary floating-point arithmetic cannot represent some decimal values exactly.

Product prices are stored to two decimal places using `RoundingMode.HALF_UP`.

The routing layer follows the same rule: `Transaction` amounts, routing thresholds and risk thresholds are all `BigDecimal`, and comparisons use `compareTo`.

The database follows it too: amounts are stored as `DECIMAL(19,2)`, and amounts finer than a cent are rejected instead of silently rounded.

This provides more appropriate monetary precision for order calculations, payment processing and routing decisions.

## 16. Known Limitations

- Payments are simulated. No real payment gateway, bank account, card details or wallet balances are connected.
- Product prices of zero are permitted, but orders with a zero total cannot be checked out.
- `Order.checkout()` does not maintain an order payment status, so calling it more than once can process the same order again. The Capstone 5 pipeline protects payment attempts by idempotency key, but it is not yet connected to `Order.checkout()`.
- The application does not capture or validate actual card numbers, bank account details or wallet credentials.
- The current application demonstrates one selected payment method at a time.
- The routing layer and the reliability pipeline are demonstrated through `RoutingDemo`, `ReliabilityDemo` and the tests, and are not yet wired into the order checkout flow in `PaynestApplication`.
- Provider simulation only models availability. It does not model declines, latency or pricing.
- There is one fallback provider (see the tradeoffs in Section 11).
- Risk history is in memory only, is counted per bank, and is not persisted between runs, even though saved payment attempts are.
- Routing policy is set through `RoutingConfig` in code. It is not loaded from an external file or environment.
- The H2 database is a local file used by one process at a time. It is not set up for several application instances.
- A row left in `ROUTED` after a crash is not resolved automatically. It has to be reconciled by hand against the provider.
- `FAILED` is final, so retrying a failed payment needs a new idempotency key.
- A provider error such as a timeout is recorded as `FAILED`, although a real provider may already have moved the money.
- Saved attempts are never archived or deleted by the application, apart from wiping the local database by hand.

## 17. Future Improvements

Possible future extensions include:

- Introducing additional payment methods, such as Buy Now Pay Later.
- Adding order payment status tracking.
- Preventing repeated payment processing for completed orders.
- Introducing discounts, taxes and shipping costs.
- Adding stock management.
- Integrating real payment gateways when required.
- Connecting the routing engine and the reliability pipeline to checkout so each order's payment is routed, saved and made safe to retry.
- Loading routing policy from an external configuration file.
- Adding a customer identifier to `Transaction` so velocity can be measured per customer.
- Modelling provider fees so cost can influence routing.
- Reconciling `ROUTED` rows automatically against the provider.
- Rate-limiting repeated requests per idempotency key.
- Persisting the risk history alongside the saved attempts.
- Adding numbered schema migrations as the table changes.

## 18. System Design

The project includes a three-page class diagram in the `Diagram` folder.

[View ClassDiagram.pdf](Diagram/ClassDiagram.pdf)

**Page 1: Capstone 1 and 3 (order desk and unified checkout)**

- Customer
- Product
- Order
- OrderItem
- OrderService
- PaymentMethod
- CardPayment
- EftPayment
- WalletPayment
- PaymentProcessor
- MoneyFormat

It shows the implementation relationships between the payment interface and its concrete payment classes, and shows `MoneyFormat` in the separate `util` package as a dependency of the payment classes.

**Page 2: Capstone 4 (smart rails selection and transaction risk)**

- Transaction
- RoutingEngine and DefaultRoutingEngine
- RouteDecision, DecisionLogger and RoutingService
- RoutingConfig
- RoutingRule, AbstractRoutingRule, RuleType, BankSupportRule, AmountRoutingRule and FallbackRule
- PaymentProvider, BasePaymentProvider, ProviderA, ProviderB and ProviderUnavailableException
- RiskEvaluator, BasicRiskEvaluator, RiskLevel, TransactionHistory and InMemoryTransactionHistory

It shows the interfaces and their implementations, the rule hierarchy, which classes read `RoutingConfig`, and how the engine builds a `RouteDecision` from the rules and providers.

**Page 3: Capstone 5 (durable payment attempts and reliability)**

It shows the pipeline, the saved record and its statuses, the two stores behind `TransactionRecordStore`, and the report classes.

The routing design, including the rule priority table, decision flow and example traces, is documented in Section 11. The Capstone 5 design, including the status flow and schema, is documented in Section 12.

## 19. Author

**Mmasello Manabile**

PayNest – Merchant Order Desk, Unified Checkout, Smart Rails Routing and Durable Payment Attempts

Java 21 | Maven | JUnit 5 | H2
# PayNest: Merchant Order Desk, Unified Checkout and Smart Rails Routing

## 1. Overview

PayNest is a lightweight commerce kernel built using plain Java 21, without frameworks.

This repository contains:

- **Capstone 1: Merchant Order Desk and Catalogue Engine**
- **Capstone 3: Unified Checkout Across Payment Rails**
- **Capstone 4: Smart Rails Selection and Transaction Risk**

The application manages customers, products and orders. It also allows customers to pay for an order using one of three supported payment methods: card, Electronic Funds Transfer (EFT), or digital wallet.

All payment methods use a single checkout flow through the `PaymentMethod` interface.

Capstone 4 adds a policy-driven routing layer. For every payment attempt (amount, bank, timestamp) it decides which upstream processor ("Provider A" or "Provider B") should handle it, assigns a risk level, and records why the decision was made in an audit-friendly form.

The design separates responsibilities:

- **Domain package:** Manages business entities, validation and order calculations, including the `Transaction` that is routed and risk-scored.
- **Service package:** Generates formatted order summaries.
- **Payment package:** Handles payment processing through an interface and its concrete implementations.
- **Util package:** Holds `MoneyFormat`, the shared currency formatting helper used by the payment classes.
- **Config package:** Holds `RoutingConfig`, where all routing and risk policy values live.
- **Rules package:** Holds the routing rules, which decide whether a policy applies.
- **Routing package:** Holds the routing engine, the `RouteDecision` result and the audit logger.
- **Providers package:** Holds the simulated upstream processors (Provider A and Provider B).
- **Risk package:** Holds the risk evaluator and the small transaction history it uses.
- **Application package:** Demonstrates the complete order and checkout workflow.

## 2. Project Structure

```text
merchant-order-desk-and-catalogue-engine-mmasellomanabile-umuzi/
├── README.md
├── .gitignore
├── Diagram/
│   └── ClassDiagram.pdf
└── Project_root/
    ├── pom.xml
    └── src/
        ├── main/java/com/paynestsystem/
        │   ├── app/
        │   │   └── PaynestApplication.java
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
        │   ├── providers/
        │   │   ├── PaymentProvider.java
        │   │   ├── BasePaymentProvider.java
        │   │   ├── ProviderA.java
        │   │   ├── ProviderB.java
        │   │   └── ProviderUnavailableException.java
        │   ├── risk/
        │   │   ├── RiskEvaluator.java
        │   │   ├── RiskLevel.java
        │   │   ├── BasicRiskEvaluator.java
        │   │   ├── TransactionHistory.java
        │   │   └── InMemoryTransactionHistory.java
        │   ├── routing/
        │   │   ├── RoutingEngine.java
        │   │   ├── DefaultRoutingEngine.java
        │   │   ├── RouteDecision.java
        │   │   └── DecisionLogger.java
        │   ├── rules/
        │   │   ├── RoutingRule.java
        │   │   ├── RuleType.java
        │   │   ├── AbstractRoutingRule.java
        │   │   ├── AmountRoutingRule.java
        │   │   ├── BankSupportRule.java
        │   │   └── FallbackRule.java
        │   ├── service/
        │   │   └── OrderService.java
        │   └── util/
        │       └── MoneyFormat.java
        └── test/java/com/paynestsystem/
            ├── domain/
            │   ├── CustomerTest.java
            │   ├── OrderCheckoutTest.java
            │   ├── OrderItemTest.java
            │   ├── OrderTest.java
            │   └── ProductTest.java
            ├── payment/
            │   └── PaymentMethodTest.java
            ├── providers/
            │   └── ProviderTest.java
            ├── risk/
            │   └── BasicRiskEvaluatorTest.java
            ├── routing/
            │   ├── RoutingEngineTest.java
            │   ├── RoutingScenariosTest.java
            │   └── RoutingTestSupport.java
            ├── service/
            │   └── OrderServiceTest.java
            └── util/
                └── MoneyFormatTest.java
```

The `payment` package holds the customer-facing payment methods (card, EFT, wallet). The `providers` package holds the upstream processors that the routing engine chooses between. They are separate concerns.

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
- Assign a `LOW`, `MEDIUM` or `HIGH` risk level from the amount and recent attempt frequency.
- Write one structured audit line per decision.

## 4. Technologies Used

- Java 21
- Maven
- JUnit 5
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

The routing demonstration is a JUnit test that wires the rules, providers, risk evaluator and logger together, runs three scenarios (low amount, unsupported bank, fallback), prints the audit line for each, and asserts the outcome.

```bash
mvn test -Dtest=RoutingScenariosTest
```

Expected audit output:

```text
ROUTE_DECISION bank=TYME amount=300.00 time=2026-11-30T10:00:00Z provider=NONE fallback=false risk=LOW rules=[BankSupportRule:NO_MATCH] reason="No provider chosen: bank 'TYME' is not supported by any provider (failed BankSupportRule)"
ROUTE_DECISION bank=FNB amount=300.00 time=2026-11-30T10:00:00Z provider=PROVIDER_A fallback=false risk=LOW rules=[BankSupportRule:MATCH, AmountRule-SMALL:MATCH, AmountRule-LARGE:NO_MATCH] reason="Routed to PROVIDER_A: matched [AmountRule-SMALL]"
ROUTE_DECISION bank=FNB amount=300.00 time=2026-11-30T10:00:00Z provider=PROVIDER_B fallback=true risk=LOW rules=[BankSupportRule:MATCH, AmountRule-SMALL:MATCH, AmountRule-LARGE:NO_MATCH, FallbackRule:MATCH] reason="Fallback engaged because PROVIDER_A is unavailable; routed to PROVIDER_B"
```

The scenarios run in the order the test runner chooses, so the three lines may appear in a different order.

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
| Rules | `rules` | Decide whether a policy applies. No orchestration. |
| Engine | `routing` | Runs rules in priority order, picks the provider, builds the `RouteDecision`. Contains **no thresholds**. |
| Providers | `providers` | Simulated processors (`ProviderA`, `ProviderB`) with an availability switch. |
| Risk | `risk` | Maps amount and recent attempt count to `LOW`, `MEDIUM` or `HIGH`. |
| Config | `config` | `RoutingConfig` holds every threshold, bank list and provider preference. |
| Audit | `routing` | `DecisionLogger` writes one structured line per decision. |

### Rule priority (lower number runs first)

| Priority | Rule | Type | Purpose |
|---|---|---|---|
| 10 | `BankSupportRule` | GATE | Bank must be supported by at least one provider. If not, routing stops. |
| 20 | `AmountRule-SMALL` | PRIMARY | Amount at or below the small-amount maximum points to the small-amount provider. |
| 30 | `AmountRule-LARGE` | PRIMARY | Amount above the small-amount maximum points to the large-amount provider. |
| 90 | `FallbackRule` | FALLBACK | Only consulted if no primary provider qualifies. |

### Decision flow

1. **Gate:** if the bank is unsupported, return no provider, `fallbackUsed=false`, and a reason naming the missing support. Fallback rules are never consulted.
2. **Primary rules** run in priority order. Each match nominates a provider.
3. **Qualify:** a nominated provider must be registered, available, and support the bank.
4. **Tie-break:** if more than one provider qualifies, the order of `providerPriority` in the config decides, and the reason states that a tie-break was used. The order is deterministic.
5. **Fallback:** if the bank is supported but no primary provider qualifies, `fallbackUsed=true` and the reason states why. If the fallback provider cannot serve the transaction either, there is still no provider, and the reason says so.

There is no "first in the list" default. A provider is only chosen because a rule nominated it and it qualified.

### Configuration used for the examples (`RoutingConfig` defaults)

| Setting | Value |
|---|---|
| Small-amount maximum | R500.00 (exactly R500.00 counts as small) |
| Small / large / fallback provider | `PROVIDER_A` / `PROVIDER_B` / `PROVIDER_B` |
| Provider A banks | FNB, ABSA, NEDBANK |
| Provider B banks | FNB, STANDARD BANK, CAPITEC |
| Provider tie-break order | Provider A, then Provider B |

### Risk mapping

The final level is the **higher** of the two signals.

| Signal | LOW | MEDIUM | HIGH |
|---|---|---|---|
| Amount | under R5,000 | R5,000 to R19,999.99 | R20,000 and up |
| Attempts from the same bank in 10 minutes (including this one) | 1 to 2 | 3 to 4 | 5 or more |

The window is (now minus 10 minutes, now], so an attempt exactly 10 minutes earlier is not counted. Every value comes from `RoutingConfig`.

### Example decision traces

**Trace 1: low amount**

- Input: R300.00, bank FNB, Provider A and Provider B both available.
- Rules checked, in order: `BankSupportRule` MATCH, `AmountRule-SMALL` MATCH, `AmountRule-LARGE` NO_MATCH.
- Decision: `PROVIDER_A`, `fallbackUsed=false`, reason "Routed to PROVIDER_A: matched [AmountRule-SMALL]".

**Trace 2: provider down, fallback**

- Input: R300.00, bank FNB, Provider A switched off.
- Rules checked, in order: `BankSupportRule` MATCH, `AmountRule-SMALL` MATCH (nominates Provider A), `AmountRule-LARGE` NO_MATCH, `FallbackRule` MATCH.
- Provider A is nominated but unavailable, so no primary provider qualifies and the fallback engages.
- Decision: `PROVIDER_B`, `fallbackUsed=true`, reason "Fallback engaged because PROVIDER_A is unavailable; routed to PROVIDER_B".

### Adding Provider C next month

| Changes | Stays the same |
|---|---|
| New provider class with id `PROVIDER_C` | `DefaultRoutingEngine` |
| Its banks and its position in `providerPriority` in `RoutingConfig` | `RouteDecision` and `DecisionLogger` |
| New rule or rules that nominate `PROVIDER_C` | Existing rules and their tests |

`RoutingEngineTest.providerCPlugsInWithoutChangingTheEngine` demonstrates this.

### Tradeoffs and assumptions

- **Rule types instead of one large if/else.** GATE, PRIMARY and FALLBACK types let the engine stay generic. The cost is a little more structure than a single method would need.
- **Rules read config at call time.** A changed threshold takes effect immediately, which lets tests change a value and fail loudly. The cost is that the config is mutable.
- **Provider cost assumption.** The brief does not say which provider is cheaper. This project assumes Provider A suits small payments and Provider B suits larger ones. Reversing it is a one-value change in the config.
- **Velocity is counted per bank**, because `Transaction` has no customer identifier. The history is held in memory and is not persisted.
- **Fallback flag when the fallback cannot serve.** `fallbackUsed` is true whenever the fallback stage engages for a supported bank, even if the fallback provider is also unavailable or does not support the bank. The reason explains which.
- **Provider simulation is deliberately simple:** success while available, and a typed `ProviderUnavailableException` when switched off. There are no random declines or latency, so demonstrations are repeatable.

## 12. Automated Testing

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
- **Provider C:** a new provider plugs in without any engine change.
- **Audit logging:** one structured line per decision.
- **Risk:** amount tier boundaries (R4,999.99, R5,000.00, R19,999.99, R20,000.00), the velocity window and its boundary, per-bank counting, and the higher signal winning.
- **Providers:** the success path, the typed failure, and recovery after the provider is switched back on.

### Latest Test Results

```text
Tests run: 64, Failures: 0, Errors: 0, Skipped: 0

BUILD SUCCESS
```

All 64 tests passed across twelve test classes.

## 13. Core Design Decisions

### Why Use an Interface Instead of One Mega-Method?

Using one large payment method with multiple `if` or `switch` statements would make the checkout process increasingly difficult to maintain as new payment methods are introduced.

The `PaymentMethod` interface provides a common contract that allows different payment implementations to be processed through the same checkout flow.

Each concrete payment class is responsible for its own payment-specific behaviour, message and label.

`Order` and `PaymentProcessor` work with the interface rather than depending on specific payment implementations.

This makes the system easier to extend. For example, adding a `BuyNowPayLaterPayment` implementation would require a new payment class and application wiring, without changing the existing order total calculation or payment processor.

The same principle applies to routing: rules, the engine and providers are separate types, so a new provider needs new rules and configuration rather than changes to the engine.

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
- **Application:** Demonstrates the application workflow.

### Money Handling

The starter implementation used `double` for payment amounts.

This project uses `BigDecimal` because binary floating-point arithmetic cannot represent some decimal values exactly.

Product prices are stored to two decimal places using `RoundingMode.HALF_UP`.

The routing layer follows the same rule: `Transaction` amounts, routing thresholds and risk thresholds are all `BigDecimal`, and comparisons use `compareTo`.

This provides more appropriate monetary precision for order calculations, payment processing and routing decisions.

## 14. Known Limitations

- Payments are simulated. No real payment gateway, bank account, card details or wallet balances are connected.
- Product prices of zero are permitted, but orders with a zero total cannot be checked out.
- Checkout does not maintain an order payment status. Calling checkout more than once can process the same order again.
- The application does not capture or validate actual card numbers, bank account details or wallet credentials.
- The current application demonstrates one selected payment method at a time.
- The routing layer is demonstrated through tests and is not yet wired into the order checkout flow in `PaynestApplication`.
- Provider simulation only models availability. It does not model declines, latency or pricing.
- Risk history is in memory only, is counted per bank, and is not persisted between runs.
- Routing policy is set through `RoutingConfig` in code. It is not loaded from an external file or environment.

## 15. Future Improvements

Possible future extensions include:

- Introducing additional payment methods, such as Buy Now Pay Later.
- Adding order payment status tracking.
- Preventing repeated payment processing for completed orders.
- Introducing discounts, taxes and shipping costs.
- Adding stock management.
- Integrating real payment gateways when required.
- Connecting the routing engine to checkout so each order's payment is routed to a provider.
- Loading routing policy from an external configuration file.
- Adding a customer identifier to `Transaction` so velocity can be measured per customer.
- Modelling provider fees so cost can influence routing.

## 16. System Design

The project includes a two-page class diagram in the `Diagram` folder.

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
- RouteDecision and DecisionLogger
- RoutingConfig
- RoutingRule, AbstractRoutingRule, RuleType, BankSupportRule, AmountRoutingRule and FallbackRule
- PaymentProvider, BasePaymentProvider, ProviderA, ProviderB and ProviderUnavailableException
- RiskEvaluator, BasicRiskEvaluator, RiskLevel, TransactionHistory and InMemoryTransactionHistory

It shows the interfaces and their implementations, the rule hierarchy, which classes read `RoutingConfig`, and how the engine builds a `RouteDecision` from the rules and providers.

The routing design, including the rule priority table, decision flow and example traces, is documented in Section 11.

## 17. Author

**Mmasello Manabile**

PayNest – Merchant Order Desk, Unified Checkout and Smart Rails Routing

Java 21 | Maven | JUnit 5
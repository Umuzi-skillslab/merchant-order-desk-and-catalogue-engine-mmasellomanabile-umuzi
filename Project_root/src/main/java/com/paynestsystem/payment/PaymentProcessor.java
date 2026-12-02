package com.paynestsystem.payment;

import java.math.BigDecimal;
import com.paynestsystem.util.MoneyFormat;


public class PaymentProcessor {

    /**
     * Processes a payment using the selected payment method.
     *
     * @param method the payment method to use
     * @param amount the amount to charge
     * @return true if payment succeeds, false otherwise
     */
    public boolean processPayment(
            PaymentMethod method,
            BigDecimal amount) {

        if (method == null) {
            throw new IllegalArgumentException(
                "Payment method cannot be null"
            );
        }

        if (amount == null ||
                amount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalArgumentException(
                "Amount must be greater than zero"
            );
        }

        boolean success = method.processPayment(amount);

       
        if (success) {

            System.out.println(
                "Payment successful via " + method.getPaymentType()
            );

            System.out.println(
                "Amount: " + MoneyFormat.rands(amount)
            );

        } else {

            System.out.println(
                "Payment failed via " + method.getPaymentType()
            );

            System.out.println(
                "Please try again or select another payment method."
            );
        }

        return success;
    }
}
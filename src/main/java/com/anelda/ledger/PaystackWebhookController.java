package com.anelda.ledger;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/webhooks/paystack")
public class PaystackWebhookController {

    public record PaystackData(String reference, long amount) {}
    public record PaystackEvent(String event, PaystackData data) {}

    private final PaymentService paymentService;

    public PaystackWebhookController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<Void> receive(@RequestBody PaystackEvent event) {
        if ("charge.success".equals(event.event())) {
            paymentService.handleSuccess(event.data().reference(), event.data().amount());
        }
        return ResponseEntity.ok().build();
    }

    @ExceptionHandler(AmountMismatchException.class)
    public ResponseEntity<Void> amountMismatch() {
        return ResponseEntity.unprocessableEntity().build();
    }
}

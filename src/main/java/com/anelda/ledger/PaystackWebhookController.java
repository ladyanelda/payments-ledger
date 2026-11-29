package com.anelda.ledger;

import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/webhooks/paystack")
public class PaystackWebhookController {

    private final PaymentService paymentService;
    private final PaystackSignatureVerifier verifier;

    public PaystackWebhookController(PaymentService paymentService, PaystackSignatureVerifier verifier) {
        this.paymentService = paymentService;
        this.verifier = verifier;
    }

    @PostMapping
    @SuppressWarnings("unchecked")
    public ResponseEntity<Void> receive(
            @RequestBody String rawBody,
            @RequestHeader(value = "x-paystack-signature", required = false) String signature) {

        if (!verifier.isValid(rawBody, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Map<String, Object> root = JsonParserFactory.getJsonParser().parseMap(rawBody);
        if ("charge.success".equals(root.get("event"))) {
            Map<String, Object> data = (Map<String, Object>) root.get("data");
            String reference = (String) data.get("reference");
            long amount = ((Number) data.get("amount")).longValue();
            paymentService.handleSuccess(reference, amount);
        }
        return ResponseEntity.ok().build();
    }

    @ExceptionHandler(AmountMismatchException.class)
    public ResponseEntity<Void> amountMismatch() {
        return ResponseEntity.unprocessableEntity().build();
    }
}

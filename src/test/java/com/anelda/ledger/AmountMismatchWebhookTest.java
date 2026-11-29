package com.anelda.ledger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
                properties = "paystack.secret-key=test_secret")
class AmountMismatchWebhookTest {

    @Value("${local.server.port}") int port;
    @Autowired PaymentRepository payments;
    @Autowired JdbcTemplate jdbc;

    @Test
    void wrongAmountIsRefusedAndNothingIsPosted() throws Exception {
        String ref = "ref_" + System.nanoTime();
        Payment p = new Payment(ref, 2000);
        p.moveTo(PaymentStatus.PENDING);
        payments.save(p);

        String json = """
            {"event": "charge.success", "data": {"reference": "%s", "amount": 100}}
            """.formatted(ref);
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/webhooks/paystack"))
            .header("Content-Type", "application/json")
            .header("x-paystack-signature", PaystackSignatureVerifier.sign(json, "test_secret"))
            .POST(HttpRequest.BodyPublishers.ofString(json))
            .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(payments.findByPaystackReference(ref).get().getStatus())
            .isEqualTo(PaymentStatus.PENDING);
        Integer count = jdbc.queryForObject(
            "select count(*) from transactions where source_reference = ?",
            Integer.class, "payment:" + ref + ":success");
        assertThat(count).isZero();
    }
}

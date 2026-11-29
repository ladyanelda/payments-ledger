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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PaystackWebhookTest {

    @Value("${local.server.port}") int port;
    @Autowired PaymentRepository payments;
    @Autowired JdbcTemplate jdbc;

    private String pendingPayment(long amount) {
        String ref = "ref_" + System.nanoTime();
        Payment p = new Payment(ref, amount);
        p.moveTo(PaymentStatus.PENDING);
        payments.save(p);
        return ref;
    }

    private HttpResponse<String> sendWebhook(String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/webhooks/paystack"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json))
            .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void chargeSuccessSentTwiceRecordsOneLedgerTransaction() throws Exception {
        String ref = pendingPayment(2000);
        String json = """
            {"event": "charge.success", "data": {"reference": "%s", "amount": 2000}}
            """.formatted(ref);

        assertThat(sendWebhook(json).statusCode()).isEqualTo(200);
        assertThat(sendWebhook(json).statusCode()).isEqualTo(200);

        Integer count = jdbc.queryForObject(
            "select count(*) from transactions where source_reference = ?",
            Integer.class, "payment:" + ref + ":success");
        assertThat(count).isEqualTo(1);
        assertThat(payments.findByPaystackReference(ref).get().getStatus())
            .isEqualTo(PaymentStatus.SUCCESSFUL);
    }

    @Test
    void otherEventsAreIgnored() throws Exception {
        String ref = pendingPayment(2000);
        String json = """
            {"event": "transfer.success", "data": {"reference": "%s", "amount": 2000}}
            """.formatted(ref);

        assertThat(sendWebhook(json).statusCode()).isEqualTo(200);
        assertThat(payments.findByPaystackReference(ref).get().getStatus())
            .isEqualTo(PaymentStatus.PENDING);
    }
}

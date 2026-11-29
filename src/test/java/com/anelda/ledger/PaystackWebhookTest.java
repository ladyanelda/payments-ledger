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
class PaystackWebhookTest {

    static final String KEY = "test_secret";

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

    private HttpResponse<String> send(String json, String signature) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/webhooks/paystack"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json));
        if (signature != null) {
            builder.header("x-paystack-signature", signature);
        }
        return HttpClient.newHttpClient().send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String successJson(String ref, long amount) {
        return """
            {"event": "charge.success", "data": {"reference": "%s", "amount": %d}}
            """.formatted(ref, amount);
    }

    @Test
    void signedSuccessSentTwiceRecordsOneLedgerTransaction() throws Exception {
        String ref = pendingPayment(2000);
        String json = successJson(ref, 2000);
        String sig = PaystackSignatureVerifier.sign(json, KEY);

        assertThat(send(json, sig).statusCode()).isEqualTo(200);
        assertThat(send(json, sig).statusCode()).isEqualTo(200);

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

        assertThat(send(json, PaystackSignatureVerifier.sign(json, KEY)).statusCode()).isEqualTo(200);
        assertThat(payments.findByPaystackReference(ref).get().getStatus())
            .isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void unsignedMessageIsRejected() throws Exception {
        String ref = pendingPayment(2000);

        assertThat(send(successJson(ref, 2000), null).statusCode()).isEqualTo(401);
        assertThat(payments.findByPaystackReference(ref).get().getStatus())
            .isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void tamperedMessageIsRejected() throws Exception {
        String ref = pendingPayment(2000);
        String original = successJson(ref, 100);
        String sig = PaystackSignatureVerifier.sign(original, KEY);
        String tampered = successJson(ref, 2000);

        assertThat(send(tampered, sig).statusCode()).isEqualTo(401);
        assertThat(payments.findByPaystackReference(ref).get().getStatus())
            .isEqualTo(PaymentStatus.PENDING);
    }
}

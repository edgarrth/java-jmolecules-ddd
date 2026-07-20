package pe.axiz.paymentprocessing.payment.adapter.in.rest;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentApiIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void shouldAuthorizeReplayCaptureReplayAndQueryPayment() throws Exception {
        String authorizationRequest = authorizationRequest("150.00");

        MvcResult authorization = mockMvc.perform(post("/api/v1/payments/authorizations")
                        .header("Idempotency-Key", "integration-order-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authorizationRequest))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.status", is("AUTHORIZED")))
                .andReturn();

        JsonNode body = objectMapper.readTree(authorization.getResponse().getContentAsString());
        String paymentId = body.get("paymentId").stringValue();

        mockMvc.perform(post("/api/v1/payments/authorizations")
                        .header("Idempotency-Key", "integration-order-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authorizationRequest))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.paymentId", is(paymentId)));

        mockMvc.perform(post("/api/v1/payments/{paymentId}/captures", paymentId)
                        .header("Idempotency-Key", "integration-capture-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 50.00}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.status", is("PARTIALLY_CAPTURED")))
                .andExpect(jsonPath("$.capturedAmount", is(50.0)));

        mockMvc.perform(post("/api/v1/payments/{paymentId}/captures", paymentId)
                        .header("Idempotency-Key", "integration-capture-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 50.00}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.capturedAmount", is(50.0)));

        mockMvc.perform(post("/api/v1/payments/{paymentId}/captures", paymentId)
                        .header("Idempotency-Key", "integration-capture-0002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 100.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CAPTURED")))
                .andExpect(jsonPath("$.capturedAmount", is(150.0)));

        mockMvc.perform(get("/api/v1/payments/{paymentId}", paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId", is(paymentId)))
                .andExpect(jsonPath("$.maskedPaymentMethod", is("****4242")));
    }

    @Test
    void shouldRejectAuthorizationIdempotencyKeyReusedWithDifferentPayload() throws Exception {
        mockMvc.perform(post("/api/v1/payments/authorizations")
                        .header("Idempotency-Key", "integration-conflict-authorization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authorizationRequest("10.00")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/payments/authorizations")
                        .header("Idempotency-Key", "integration-conflict-authorization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authorizationRequest("11.00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code", is("IDEMPOTENCY_CONFLICT")));
    }

    @Test
    void shouldReturnProblemDetailWhenCaptureExceedsAuthorization() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/payments/authorizations")
                        .header("Idempotency-Key", "integration-order-overcapture")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authorizationRequest("10.00")))
                .andExpect(status().isCreated())
                .andReturn();
        String paymentId = objectMapper.readTree(result.getResponse().getContentAsString()).get("paymentId").stringValue();

        mockMvc.perform(post("/api/v1/payments/{paymentId}/captures", paymentId)
                        .header("Idempotency-Key", "integration-capture-overcapture")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 10.01}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code", is("CAPTURE_EXCEEDS_AUTHORIZATION")));
    }

    private static String authorizationRequest(String amount) {
        return """
                {
                  "merchantId": "11111111-1111-1111-1111-111111111111",
                  "amount": %s,
                  "currency": "PEN",
                  "paymentMethod": {
                    "type": "CARD_TOKEN",
                    "token": "tok_approved_visa",
                    "last4": "4242"
                  }
                }
                """.formatted(amount);
    }
}

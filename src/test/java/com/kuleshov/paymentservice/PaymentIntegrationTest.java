package com.kuleshov.paymentservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.kuleshov.paymentservice.entity.PaymentStatus;
import com.kuleshov.paymentservice.repository.PaymentRepository;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@DisplayName("Payment API integration: MongoDB + Kafka + WireMock")
class PaymentIntegrationTest {

    private static final String JWT_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String AUTH_HEADER = HttpHeaders.AUTHORIZATION;
    private static final String PAYMENT_TOPIC = "payment-events";

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

    @Container
    static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    static final WireMockServer WIRE = new WireMockServer(options().dynamicPort());

    static {
        WIRE.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
        registry.add("spring.data.mongodb.database", () -> "payment_db");
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("security.jwt.secret", () -> JWT_SECRET);
        registry.add("security.jwt.jwk-set-uri", () -> "");
        registry.add("app.external.random-api.url", () -> WIRE.baseUrl() + "/api/v1.0/random");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentRepository paymentRepository;

    @BeforeEach
    void setUp() {
        paymentRepository.deleteAll();
        WIRE.resetAll();
    }

    @AfterAll
    static void stopWire() {
        WIRE.stop();
    }

    @Test
    @DisplayName("POST -> 202 PENDING -> SUCCESS -> Kafka CREATE_PAYMENT; ownership, filters and summary work")
    void successfulPaymentFlow() throws Exception {
        stubRandom(2);

        String ownerToken = accessToken(7L, "USER");
        String otherToken = accessToken(8L, "USER");
        String adminToken = accessToken(1L, "ADMIN");

        MvcResult created = mockMvc.perform(post("/api/payments")
                        .header(AUTH_HEADER, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"order_id\":105,\"payment_amount\":150.50}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.order_id").value(105))
                .andExpect(jsonPath("$.user_id").value(7))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.payment_amount").value(150.5))
                .andReturn();

        String paymentId = json(created).get("id").asText();

        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(200))
                .until(() -> paymentRepository.findById(paymentId)
                        .map(payment -> payment.getStatus() == PaymentStatus.SUCCESS)
                        .orElse(false));

        JsonNode event = awaitKafkaEvent(paymentId);
        assertThat(event.get("eventType").asText()).isEqualTo("CREATE_PAYMENT");
        assertThat(event.get("paymentId").asText()).isEqualTo(paymentId);
        assertThat(event.get("orderId").asLong()).isEqualTo(105L);
        assertThat(event.get("userId").asLong()).isEqualTo(7L);
        assertThat(event.get("status").asText()).isEqualTo("SUCCESS");
        assertThat(event.get("paymentAmount").decimalValue()).isEqualByComparingTo("150.50");

        mockMvc.perform(get("/api/payments/" + paymentId)
                        .header(AUTH_HEADER, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        mockMvc.perform(get("/api/payments/" + paymentId)
                        .header(AUTH_HEADER, "Bearer " + otherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/payments/" + paymentId)
                        .header(AUTH_HEADER, "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/payments")
                        .param("orderId", "105")
                        .param("status", "SUCCESS")
                        .param("userId", "999")
                        .header(AUTH_HEADER, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].user_id").value(7));

        mockMvc.perform(get("/api/payments")
                        .param("userId", "999")
                        .header(AUTH_HEADER, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        mockMvc.perform(get("/api/payments")
                        .param("userId", "7")
                        .header(AUTH_HEADER, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(get("/api/payments/users/7/summary")
                        .param("from", "2020-01-01T00:00:00Z")
                        .param("to", "2030-01-01T00:00:00Z")
                        .header(AUTH_HEADER, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user_id").value(7))
                .andExpect(jsonPath("$.total_amount").value(150.5));

        mockMvc.perform(get("/api/payments/users/8/summary")
                        .header(AUTH_HEADER, "Bearer " + ownerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/payments/summary")
                        .header(AUTH_HEADER, "Bearer " + ownerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/payments/summary")
                        .param("from", "2020-01-01T00:00:00Z")
                        .param("to", "2030-01-01T00:00:00Z")
                        .header(AUTH_HEADER, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_amount").value(150.5));
    }

    @Test
    @DisplayName("odd random number -> FAILED payment, FAILED Kafka event, excluded from summary")
    void failedPaymentFlow() throws Exception {
        stubRandom(3);

        String ownerToken = accessToken(7L, "USER");
        MvcResult created = mockMvc.perform(post("/api/payments")
                        .header(AUTH_HEADER, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"order_id\":106,\"payment_amount\":90.00}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        String paymentId = json(created).get("id").asText();

        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(200))
                .until(() -> paymentRepository.findById(paymentId)
                        .map(payment -> payment.getStatus() == PaymentStatus.FAILED)
                        .orElse(false));

        JsonNode event = awaitKafkaEvent(paymentId);
        assertThat(event.get("status").asText()).isEqualTo("FAILED");

        mockMvc.perform(get("/api/payments/users/7/summary")
                        .param("from", "2020-01-01T00:00:00Z")
                        .param("to", "2030-01-01T00:00:00Z")
                        .header(AUTH_HEADER, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_amount").value(0));
    }

    @Test
    @DisplayName("security and validation: 401 without token, 401 for refresh token, 400 for invalid payload")
    void securityAndValidation() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"order_id\":105,\"payment_amount\":10.00}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/payments")
                        .header(AUTH_HEADER, "Bearer " + accessToken(7L, "USER", "REFRESH"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"order_id\":105,\"payment_amount\":10.00}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/payments")
                        .header(AUTH_HEADER, "Bearer " + accessToken(7L, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"order_id\":105}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/payments")
                        .header(AUTH_HEADER, "Bearer " + accessToken(7L, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"order_id\":-1,\"payment_amount\":0}"))
                .andExpect(status().isBadRequest());
    }

    private void stubRandom(int number) {
        WIRE.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(
                        com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo("/api/v1.0/random"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("[" + number + "]")));
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String accessToken(long userId, String role) throws Exception {
        return accessToken(userId, role, "ACCESS");
    }

    private String accessToken(long userId, String role, String type) throws Exception {
        byte[] secret = Base64.getDecoder().decode(JWT_SECRET);
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(userId))
                .claim("role", role)
                .claim("type", type)
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                .build();

        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(secret));
        return jwt.serialize();
    }

    private JsonNode awaitKafkaEvent(String paymentId) throws Exception {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "payment-test-" + UUID.randomUUID());
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        try (Consumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(PAYMENT_TOPIC));
            long deadline = System.currentTimeMillis() + 20_000;
            while (System.currentTimeMillis() < deadline) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
                for (ConsumerRecord<String, String> record : records) {
                    JsonNode node = objectMapper.readTree(record.value());
                    if (paymentId.equals(node.path("paymentId").asText())) {
                        return node;
                    }
                }
            }
        }
        throw new AssertionError("Kafka event for payment " + paymentId + " was not received");
    }
}

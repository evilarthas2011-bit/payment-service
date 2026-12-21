package com.kuleshov.paymentservice.external;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.kuleshov.paymentservice.config.RandomApiProperties;
import com.kuleshov.paymentservice.exception.ExternalServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RandomNumberClient unit tests")
class RandomNumberClientTest {

    private WireMockServer wireMock;
    private RandomNumberClient client;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();

        RandomApiProperties properties = new RandomApiProperties(
                wireMock.baseUrl() + "/api/v1.0/random",
                Duration.ofSeconds(2),
                Duration.ofSeconds(2)
        );
        client = new RandomNumberClient(RestClient.builder().build(), properties);
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    @Test
    @DisplayName("parses a single random number from the external API")
    void generate_shouldReturnNumber() {
        wireMock.stubFor(get(urlPathEqualTo("/api/v1.0/random"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("[42]")));

        assertThat(client.generate()).isEqualTo(42);
    }

    @Test
    @DisplayName("empty array -> ExternalServiceException")
    void generate_emptyResponse_shouldThrow() {
        wireMock.stubFor(get(urlPathEqualTo("/api/v1.0/random"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("[]")));

        assertThatThrownBy(() -> client.generate())
                .isInstanceOf(ExternalServiceException.class);
    }

    @Test
    @DisplayName("HTTP 500 -> ExternalServiceException")
    void generate_serverError_shouldThrow() {
        wireMock.stubFor(get(urlPathEqualTo("/api/v1.0/random"))
                .willReturn(aResponse().withStatus(500)));

        assertThatThrownBy(() -> client.generate())
                .isInstanceOf(ExternalServiceException.class);
    }
}

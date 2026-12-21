package com.kuleshov.paymentservice.external;

import com.kuleshov.paymentservice.config.RandomApiProperties;
import com.kuleshov.paymentservice.exception.ExternalServiceException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

@Component
public class RandomNumberClient {

    private final RestClient restClient;
    private final RandomApiProperties properties;

    public RandomNumberClient(RestClient restClient, RandomApiProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    public int generate() {
        try {
            List<Integer> response = restClient.get()
                    .uri(properties.url())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<Integer>>() {
                    });

            if (response == null || response.isEmpty() || response.get(0) == null) {
                throw new ExternalServiceException("Random number API returned an empty response");
            }
            return response.get(0);
        } catch (RestClientException ex) {
            throw new ExternalServiceException("Random number API is unavailable: " + ex.getMessage(), ex);
        }
    }
}

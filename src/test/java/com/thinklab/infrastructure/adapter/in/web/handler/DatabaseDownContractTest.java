package com.thinklab.infrastructure.adapter.in.web.handler;

import com.mongodb.MongoTimeoutException;
import com.thinklab.domain.repository.OrganisationRepository;
import com.thinklab.infrastructure.adapter.out.persistence.repository.OrganisationMongoRepositoryAdapter;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * HTTP-level contract test: a database that does not answer is the platform's 503, to try again, on every way of reading the organisation.
 * The list answered 500, because it was sent as a stream. Found by the platform's rehearsal with the database stopped.
 */
@MicronautTest
class DatabaseDownContractTest {

    private static final String TENANT = "3f1c1a52-6a55-4a55-9a55-3c1f0d5f0a01";

    @Inject
    @Client("/")
    HttpClient client;

    @Inject
    OrganisationRepository repository;

    @MockBean(OrganisationMongoRepositoryAdapter.class)
    OrganisationRepository downRepository() {
        return Mockito.mock(OrganisationRepository.class);
    }

    private Map<?, ?> refusal(String path, String tenant, int status) {
        HttpClientResponseException refused = assertThrows(HttpClientResponseException.class, () -> client.toBlocking()
                .exchange(HttpRequest.GET("/party-reference-data-directory/v1" + path).header("X-Tenant-Id", tenant)));
        assertEquals(status, refused.getStatus().getCode(), path);
        return refused.getResponse().getBody(Map.class).orElseThrow();
    }

    @Test
    @DisplayName("with the database down the answer is a 503 with ERR-DEPENDENCY-00503")
    void databaseDown() {
        when(repository.findById(any())).thenReturn(Mono.error(new MongoTimeoutException("Timed out while waiting for a server")));

        for (String path : List.of("/" + TENANT + "/retrieve", "/" + TENANT + "/contact/retrieve", "/retrieve")) {
            assertEquals("ERR-DEPENDENCY-00503", refusal(path, TENANT, 503).get("error_code"), path);
        }
    }

    @Test
    @DisplayName("a tenant that is not an id is a 400 on the list too")
    void unreadableTenant() {
        assertEquals("ERR-VALIDATION-00400", refusal("/retrieve", "not-an-id", 400).get("error_code"));
    }
}

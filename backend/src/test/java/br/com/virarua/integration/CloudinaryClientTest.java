package br.com.virarua.integration;

import br.com.virarua.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CloudinaryClientTest {
    private static final String ENDPOINT = "https://api.cloudinary.com/v1_1/test-cloud/image/upload";
    private static final String DATA_URI = "data:image/png;base64,iVBORw0KGgo=";
    private static final String SECURE_URL = "https://res.cloudinary.com/test-cloud/image/upload/v123/produto.png";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final CloudinaryClient client = new CloudinaryClient(builder.build(), "test-cloud", "key", "secret");

    @Test
    void uploadsTheOriginalDataUriAndReadsTheSecureUrl() {
        server.expect(requestTo(ENDPOINT))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Basic " + HttpHeaders.encodeBasicAuth("key", "secret", null)))
            .andExpect(header(HttpHeaders.CONTENT_TYPE, startsWith("multipart/form-data;")))
            .andExpect(content().string(containsString("name=\"file\"")))
            .andExpect(content().string(containsString(DATA_URI)))
            .andExpect(content().string(containsString("jpg,png,webp")))
            .andRespond(withSuccess("""
                {"secure_url":"%s","public_id":"produto","format":"png"}
                """.formatted(SECURE_URL), MediaType.APPLICATION_JSON));

        assertThat(client.uploadImage(DATA_URI)).isEqualTo(SECURE_URL);
        server.verify();
    }

    @Test
    void treatsAnInsecureDeliveryUrlAsAFailedUpload() {
        server.expect(requestTo(ENDPOINT))
            .andRespond(withSuccess("""
                {"secure_url":"http://res.cloudinary.com/test-cloud/produto.png"}
                """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.uploadImage(DATA_URI))
            .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.statusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
        server.verify();
    }

    @Test
    void hidesProviderErrorDetails() {
        server.expect(requestTo(ENDPOINT))
            .andRespond(withBadRequest().body("{\"error\":{\"message\":\"detalhe interno do provedor\"}}"));

        assertThatThrownBy(() -> client.uploadImage(DATA_URI))
            .isInstanceOfSatisfying(ApiException.class, error -> {
                assertThat(error.statusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                assertThat(error.getMessage()).doesNotContain("detalhe interno");
            });
        server.verify();
    }

    @Test
    void rejectsUploadsWhenCredentialsAreMissing() {
        var unconfigured = new CloudinaryClient(builder.build(), "", "", "");

        assertThatThrownBy(() -> unconfigured.uploadImage(DATA_URI))
            .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.statusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        server.verify();
    }
}

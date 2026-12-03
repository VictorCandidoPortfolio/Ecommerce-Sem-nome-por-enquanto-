package br.com.virarua.integration;

import br.com.virarua.exception.ApiException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

@Component
public class CloudinaryClient {
    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final RestClient http;

    @Autowired
    CloudinaryClient(RestClient.Builder builder,
        @Value("${app.cloudinary.cloud-name}") String cloudName,
        @Value("${app.cloudinary.api-key}") String apiKey,
        @Value("${app.cloudinary.api-secret}") String apiSecret) {
        this(builder.requestFactory(uploadRequestFactory()).build(), cloudName, apiKey, apiSecret);
    }

    CloudinaryClient(RestClient http, String cloudName, String apiKey, String apiSecret) {
        this.http = http;
        this.cloudName = cloudName;
        this.apiKey = apiKey;
        this.apiSecret = apiSecret;
    }

    public String uploadImage(String dataUri) {
        if (!cloudName.matches("[a-zA-Z0-9_-]+") || apiKey.isBlank() || apiSecret.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "O upload de imagens ainda não foi configurado.");
        }
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("file", dataUri);
        form.add("allowed_formats", "jpg,png,webp");

        UploadResponse response;
        try {
            response = http.post().uri("https://api.cloudinary.com/v1_1/{cloudName}/image/upload", cloudName)
                .headers(headers -> headers.setBasicAuth(apiKey, apiSecret))
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(UploadResponse.class);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 400) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "O Cloudinary recusou a imagem. Confira o arquivo e tente novamente.");
            }
            throw uploadFailed();
        } catch (RestClientException exception) {
            throw uploadFailed();
        }

        if (response == null || !isCatalogUrl(response.secureUrl())) throw uploadFailed();
        return response.secureUrl();
    }

    private static boolean isCatalogUrl(String value) {
        if (value == null || value.length() > 255) return false;
        try {
            URI url = URI.create(value);
            return "https".equals(url.getScheme()) && url.getHost() != null && url.getUserInfo() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static ApiException uploadFailed() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "O Cloudinary não concluiu o upload. Tente novamente.");
    }

    private static JdkClientHttpRequestFactory uploadRequestFactory() {
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(45));
        return factory;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record UploadResponse(@JsonProperty("secure_url") String secureUrl) {}
}

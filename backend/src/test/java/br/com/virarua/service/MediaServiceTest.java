package br.com.virarua.service;

import br.com.virarua.dto.MediaDto.Upload;
import br.com.virarua.exception.ApiException;
import br.com.virarua.integration.CloudinaryClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class MediaServiceTest {
    private static final String PNG = "data:image/png;base64,iVBORw0KGgo=";

    private final CloudinaryClient cloudinary = mock(CloudinaryClient.class);
    private final MediaService service = new MediaService(cloudinary);

    @Test
    void forwardsARecognizedImageToCloudinary() {
        String url = "https://res.cloudinary.com/test-cloud/image/upload/produto.png";
        when(cloudinary.uploadImage(PNG)).thenReturn(url);

        assertThat(service.upload(new Upload(PNG)).url()).isEqualTo(url);
        verify(cloudinary).uploadImage(PNG);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://example.test/foto.png",
        "data:image/svg+xml;base64,PHN2Zz4=",
        "data:image/png;base64,???",
        "data:image/jpeg;base64,iVBORw0KGgo=",
        "data:image/png;base64,"
    })
    void rejectsUnsupportedAndMalformedInputsBeforeContactingCloudinary(String dataUri) {
        assertThatThrownBy(() -> service.upload(new Upload(dataUri)))
            .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.statusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(cloudinary);
    }

    @Test
    void rejectsDecodedPayloadsOverFiveMegabytes() {
        byte[] oversized = new byte[5 * 1024 * 1024 + 1];
        String dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(oversized);

        assertThatThrownBy(() -> service.upload(new Upload(dataUri)))
            .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.statusCode().value()).isEqualTo(413));
        verifyNoInteractions(cloudinary);
    }
}

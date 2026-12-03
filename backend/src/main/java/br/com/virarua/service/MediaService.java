package br.com.virarua.service;

import br.com.virarua.dto.MediaDto;
import br.com.virarua.exception.ApiException;
import br.com.virarua.integration.CloudinaryClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Base64;

import static br.com.virarua.exception.ApiException.bad;

@Service
public class MediaService {
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final int MAX_BASE64_LENGTH = ((MAX_IMAGE_BYTES + 2) / 3) * 4;
    private static final String FORMAT_ERROR = "Envie uma imagem válida em JPEG, PNG ou WebP.";

    private final CloudinaryClient cloudinary;

    MediaService(CloudinaryClient cloudinary) {
        this.cloudinary = cloudinary;
    }

    public MediaDto.Uploaded upload(MediaDto.Upload request) {
        String dataUri = request.imagemBase64();
        int separator = dataUri.indexOf(',');
        if (separator < 0 || separator > "data:image/webp;base64".length()) throw bad(FORMAT_ERROR);

        String prefix = dataUri.substring(0, separator);
        if (!prefix.equals("data:image/jpeg;base64") && !prefix.equals("data:image/png;base64")
            && !prefix.equals("data:image/webp;base64")) {
            throw bad(FORMAT_ERROR);
        }
        if (dataUri.length() - separator - 1 > MAX_BASE64_LENGTH) throw tooLarge();

        byte[] image;
        try {
            image = Base64.getDecoder().decode(dataUri.substring(separator + 1));
        } catch (IllegalArgumentException exception) {
            throw bad(FORMAT_ERROR);
        }
        if (image.length > MAX_IMAGE_BYTES) throw tooLarge();
        if (!expectedHeader(image, prefix)) throw bad(FORMAT_ERROR);

        return new MediaDto.Uploaded(cloudinary.uploadImage(dataUri));
    }

    private static boolean expectedHeader(byte[] image, String prefix) {
        return switch (prefix) {
            case "data:image/jpeg;base64" -> startsAt(image, 0, 0xff, 0xd8, 0xff);
            case "data:image/png;base64" -> startsAt(image, 0, 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n');
            case "data:image/webp;base64" -> startsAt(image, 0, 'R', 'I', 'F', 'F') && startsAt(image, 8, 'W', 'E', 'B', 'P');
            default -> false;
        };
    }

    private static boolean startsAt(byte[] image, int offset, int... signature) {
        if (image.length < offset + signature.length) return false;
        for (int index = 0; index < signature.length; index++) {
            if (Byte.toUnsignedInt(image[offset + index]) != signature[index]) return false;
        }
        return true;
    }

    private static ApiException tooLarge() {
        return new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Cada imagem pode ter até 5 MB.");
    }
}

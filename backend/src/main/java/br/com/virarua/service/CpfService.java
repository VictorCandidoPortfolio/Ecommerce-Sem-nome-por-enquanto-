package br.com.virarua.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

import static br.com.virarua.exception.ApiException.bad;

@Service
public class CpfService {
    private final byte[] secret;

    public CpfService(@Value("${demo.cpf-secret}") String secret) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String index(String raw) {
        String digits = raw.replaceAll("[.\\- ]", "");
        if (!digits.matches("[0-9]{11}") || digits.chars().distinct().count() == 1
            || !cpfDigit(digits, 9) || !cpfDigit(digits, 10)) throw bad("Informe um CPF válido.");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(digits.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private boolean cpfDigit(String digits, int position) {
        int sum = 0;
        for (int index = 0; index < position; index++) sum += (digits.charAt(index) - '0') * (position + 1 - index);
        return ((sum * 10) % 11) % 10 == digits.charAt(position) - '0';
    }

}

package br.com.virarua;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Component
public class Api {
    static final BigDecimal ZERO = new BigDecimal("0.00");
    final JdbcTemplate db;
    private final ObjectMapper json;

    Api(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    List<Map<String, Object>> rows(String sql, Object... args) {
        return db.queryForList(sql, args);
    }

    Map<String, Object> one(String sql, Object... args) {
        return rows(sql, args).stream().findFirst().orElseThrow(() -> missing("Registro não encontrado."));
    }

    long insert(String sql, Object... args) {
        var key = new GeneratedKeyHolder();
        db.update(connection -> {
            var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int index = 0; index < args.length; index++) {
                statement.setObject(index + 1, args[index]);
            }
            return statement;
        }, key);
        return Objects.requireNonNull(key.getKey()).longValue();
    }

    String json(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    void audit(Long user, String action, String entity, long id, Object before, Object after, String reason) {
        db.update("""
            INSERT INTO auditoria (usuario_id,acao,entidade,entidade_id,anterior,posterior,motivo)
            VALUES (?,?,?,?,?,?,?)
            """, user, action, entity, id, before == null ? null : json(before), after == null ? null : json(after), reason);
    }

    static long id(Map<String, Object> row, String name) { return ((Number) row.get(name)).longValue(); }
    static int count(Map<String, Object> row, String name) { return ((Number) row.get(name)).intValue(); }
    static String str(Map<String, Object> row, String name) { return Objects.toString(row.get(name), ""); }
    static BigDecimal cash(Map<String, Object> row, String name) { return (BigDecimal) row.get(name); }
    static boolean flag(Map<String, Object> row, String name) {
        return row.get(name) instanceof Boolean value ? value : row.get(name) instanceof Number number && number.intValue() != 0;
    }
    static BigDecimal money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
    static String key() { return UUID.randomUUID().toString(); }
    static Failure bad(String message) { return new Failure(HttpStatus.BAD_REQUEST, message); }
    static Failure conflict(String message) { return new Failure(HttpStatus.CONFLICT, message); }
    static Failure missing(String message) { return new Failure(HttpStatus.NOT_FOUND, message); }
    static Failure forbidden(String message) { return new Failure(HttpStatus.FORBIDDEN, message); }

    static class Failure extends RuntimeException {
        final HttpStatus statusCode;

        Failure(HttpStatus status, String message) {
            super(message);
            this.statusCode = status;
        }
    }
}

@RestControllerAdvice
class ApiErrors {
    @ExceptionHandler(Api.Failure.class)
    ResponseEntity<Map<String, String>> business(Api.Failure exception) {
        return ResponseEntity.status(exception.statusCode).body(Map.of("mensagem", exception.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException exception) {
        var field = exception.getBindingResult().getFieldError();
        var message = field == null ? "Revise os dados informados." : "Revise o campo " + field.getField() + ".";
        return ResponseEntity.badRequest().body(Map.of("mensagem", message));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, HandlerMethodValidationException.class})
    ResponseEntity<Map<String, String>> invalidRequest() {
        return ResponseEntity.badRequest().body(Map.of("mensagem", "Revise os dados informados."));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ResponseEntity<Map<String, String>> duplicate() {
        return ResponseEntity.status(409).body(Map.of("mensagem", "Já existe um registro com esses dados."));
    }
}

package br.com.virarua.exception;

import br.com.virarua.dto.CommonDto;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.sql.SQLException;

@RestControllerAdvice
class ApiErrors {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<CommonDto.Error> business(ApiException exception) {
        return ResponseEntity.status(exception.statusCode()).body(new CommonDto.Error(exception.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<CommonDto.Error> invalid(MethodArgumentNotValidException exception) {
        var field = exception.getBindingResult().getFieldError();
        var message = field == null ? "Revise os dados informados." : "Revise o campo " + field.getField() + ".";
        return ResponseEntity.badRequest().body(new CommonDto.Error(message));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, HandlerMethodValidationException.class})
    ResponseEntity<CommonDto.Error> invalidRequest() {
        return ResponseEntity.badRequest().body(new CommonDto.Error("Revise os dados informados."));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<CommonDto.Error> integrityViolation(DataIntegrityViolationException exception) {
        if (exception.getMostSpecificCause() instanceof SQLException sqlException && sqlException.getErrorCode() == 1062) {
            return ResponseEntity.status(409).body(new CommonDto.Error("Já existe um registro com esses dados."));
        }
        throw exception;
    }
}

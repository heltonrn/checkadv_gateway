package volvet.checkadv_gateway.resolvedor.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Qualquer caminho ou método fora das duas rotas de link responde 404 sem corpo: nada de
 * página de erro padrão dizendo o que existe ou qual método seria aceito.
 */
@RestControllerAdvice
public class TratadorNaoEncontrado {

    @ExceptionHandler({NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class})
    public ResponseEntity<Void> naoEncontrado() {
        return ResponseEntity.notFound().build();
    }
}

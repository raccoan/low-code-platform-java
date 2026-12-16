package lowcode.com;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.util.Map;

//接收发给controller的请求 在Spring转换为JAVA对象前检查大小
@RestControllerAdvice(assignableTypes = PageController.class)
public class PageRequestBodyAdvice extends RequestBodyAdviceAdapter {
    private static final int MAX_BODY_BYTES = 1024 * 1024 *2;
    @Override
    public boolean supports(
            MethodParameter parameter, Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType
    ){
        return true;
    }

    @Override
    public HttpInputMessage beforeBodyRead(
            HttpInputMessage input,MethodParameter parameter,Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType
    ) throws IOException {
        byte[] body = input.getBody().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            throw new RequestBodyTooLargeException();
        }
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(body);
            }

            @Override
            public HttpHeaders getHeaders() {
                return input.getHeaders();
            }
        };


    }

    @ExceptionHandler(RequestBodyTooLargeException.class)
    public ResponseEntity<Map<String, Object>> handleBodyTooLarge () {
        return ResponseEntity.status(413).body(Map.of("success", false, "message", "请求体超过大小限制"));

    }

    private static class RequestBodyTooLargeException extends RuntimeException{

    }


}

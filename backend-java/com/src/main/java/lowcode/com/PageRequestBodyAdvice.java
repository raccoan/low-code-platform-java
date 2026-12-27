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

// 页面请求体拦截：在 Spring 将 JSON 转成 Java 请求对象之前检查字节大小，避免超大画布请求。
@RestControllerAdvice(assignableTypes = PageController.class)
public class PageRequestBodyAdvice extends RequestBodyAdviceAdapter {
    private static final int MAX_BODY_BYTES = 1024 * 1024 *2;
    // 对 PageController 的请求体转换启用这组检查。
    @Override
    public boolean supports(
            MethodParameter parameter, Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType
    ){
        return true;
    }

    // 最多读上限加一字节，超限抛异常；合格正文重新包装供 Jackson 反序列化。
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
            // 将已读取的正文重新提供给后续 JSON 转换器。
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(body);
            }

            // 保留原请求的内容类型、编码等请求头信息。
            @Override
            public HttpHeaders getHeaders() {
                return input.getHeaders();
            }
        };


    }

    // 统一把请求体超限异常转换成 413 JSON 响应。
    @ExceptionHandler(RequestBodyTooLargeException.class)
    public ResponseEntity<Map<String, Object>> handleBodyTooLarge () {
        return ResponseEntity.status(413).body(Map.of("success", false, "message", "请求体超过大小限制"));

    }

    // 仅标识请求体超过限制，用于选择上方的专用异常处理。
    private static class RequestBodyTooLargeException extends RuntimeException{

    }


}

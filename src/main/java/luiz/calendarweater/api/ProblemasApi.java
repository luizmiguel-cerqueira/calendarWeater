package luiz.calendarweater.api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponse;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.URI;
import java.util.List;

@Configuration(proxyBeanMethods = false)
public class ProblemasApi implements WebMvcConfigurer {
    private final HttpServletRequest requisicao;

    public ProblemasApi(HttpServletRequest requisicao) {
        this.requisicao = requisicao;
    }

    @Override
    public void addErrorResponseInterceptors(List<ErrorResponse.Interceptor> interceptores) {
        interceptores.add((problema, erro) -> padronizar(problema, requisicao));
    }

    public static void padronizar(ProblemDetail problema, HttpServletRequest requisicao) {
        problema.setInstance(URI.create(requisicao.getRequestURI()));
        if (problema.getType() == null || "about:blank".equals(problema.getType().toString())) {
            problema.setType(URI.create("urn:calendarweather:http:" + problema.getStatus()));
        }
    }
}

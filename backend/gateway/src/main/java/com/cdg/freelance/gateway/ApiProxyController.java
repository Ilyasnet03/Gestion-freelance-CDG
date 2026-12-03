package com.cdg.freelance.gateway;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;

/** Proxy HTTP minimal : route /api/** vers le service propriétaire et relaie la réponse telle quelle. */
@RestController
public class ApiProxyController {

    private static final List<String> FORWARDED_REQUEST_HEADERS =
            List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, HttpHeaders.ACCEPT);
    private static final List<String> FORWARDED_RESPONSE_HEADERS =
            List.of(HttpHeaders.CONTENT_TYPE, HttpHeaders.CONTENT_DISPOSITION);

    private final RestClient client;
    private final String identityUrl;
    private final String coreUrl;
    private final String analyseUrl;

    public ApiProxyController(@Value("${services.identity.url}") String identityUrl,
                              @Value("${services.core.url}") String coreUrl,
                              @Value("${services.analyse.url}") String analyseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.client = RestClient.builder().requestFactory(factory).build();
        this.identityUrl = identityUrl;
        this.coreUrl = coreUrl;
        this.analyseUrl = analyseUrl;
    }

    @RequestMapping("/api/**")
    public ResponseEntity<byte[]> proxy(HttpServletRequest request) throws IOException {
        String path = request.getRequestURI();
        String query = request.getQueryString();
        URI target = URI.create(targetBase(path) + path + (query == null ? "" : "?" + query));

        RestClient.RequestBodySpec spec = client.method(HttpMethod.valueOf(request.getMethod())).uri(target)
                .headers(headers -> FORWARDED_REQUEST_HEADERS.forEach(name -> {
                    String value = request.getHeader(name);
                    if (value != null) {
                        headers.set(name, value);
                    }
                }));
        byte[] body = request.getInputStream().readAllBytes();
        if (body.length > 0) {
            spec.body(body);
        }

        try {
            return spec.exchange((req, res) -> {
                HttpHeaders out = new HttpHeaders();
                FORWARDED_RESPONSE_HEADERS.forEach(name -> {
                    String value = res.getHeaders().getFirst(name);
                    if (value != null) {
                        out.set(name, value);
                    }
                });
                return new ResponseEntity<>(res.getBody().readAllBytes(), out, res.getStatusCode());
            });
        } catch (RestClientException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"message\":\"Service indisponible\"}".getBytes());
        }
    }

    private String targetBase(String path) {
        if (path.startsWith("/api/auth/") || path.startsWith("/api/admin/")) {
            return identityUrl;
        }
        if (path.startsWith("/api/alertes") || path.startsWith("/api/dashboard") || path.startsWith("/api/analyses")) {
            return analyseUrl;
        }
        return coreUrl;
    }
}

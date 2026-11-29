package com.linlituan.saas.wechat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "app.sms.provider", havingValue = "http")
public class ConfiguredSmsGateway implements SmsGateway {
    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public ConfiguredSmsGateway(Environment environment, ObjectMapper objectMapper) {
        this.environment = environment;
        this.objectMapper = objectMapper;
    }

    @Override
    public String send(String phone, String content) {
        String endpoint = environment.getProperty("app.sms.http.endpoint", "");
        String token = environment.getProperty("app.sms.http.token", "");
        if (endpoint.isBlank()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SMS_CONFIG", "短信网关未配置");
        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "to", phone, "content", content,
                    "signName", environment.getProperty("app.sms.http.sign-name", "邻里团")));
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            if (!token.isBlank()) builder.header("Authorization", "Bearer " + token);
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("SMS HTTP " + response.statusCode());
            }
            JsonNode result = objectMapper.readTree(response.body());
            return result.path("messageId").asText(result.path("id").asText("sent"));
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "SMS_SEND", "短信发送失败");
        }
    }
}

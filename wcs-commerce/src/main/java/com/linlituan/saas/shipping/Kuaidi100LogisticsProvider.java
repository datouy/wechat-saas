package com.linlituan.saas.shipping;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "app.logistics.provider", havingValue = "kuaidi100")
public class Kuaidi100LogisticsProvider implements LogisticsProviderPort {
    private static final String QUERY_URL = "https://poll.kuaidi100.com/poll/query.do";
    private static final String WAYBILL_URL = "https://api.kuaidi100.com/label/order";
    private final ObjectMapper objectMapper;
    private final String customer;
    private final String key;
    private final String waybillEndpoint;
    private final String waybillPartnerId;
    private final String waybillPartnerKey;
    private final String waybillTemplateId;
    private final String senderName;
    private final String senderPhone;
    private final String senderAddress;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public Kuaidi100LogisticsProvider(Environment environment, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.customer = required(environment, "app.logistics.kuaidi100.customer");
        this.key = required(environment, "app.logistics.kuaidi100.key");
        this.waybillEndpoint = environment.getProperty("app.logistics.waybill.endpoint", WAYBILL_URL);
        this.waybillPartnerId = environment.getProperty("app.logistics.waybill.partner-id", "");
        this.waybillPartnerKey = environment.getProperty("app.logistics.waybill.partner-key", "");
        this.waybillTemplateId = environment.getProperty("app.logistics.waybill.template-id", "");
        this.senderName = environment.getProperty("app.logistics.waybill.sender-name", "邻里团仓配");
        this.senderPhone = environment.getProperty("app.logistics.waybill.sender-phone", "13800000000");
        this.senderAddress = environment.getProperty("app.logistics.waybill.sender-address", "邻里团仓库");
    }

    @Override
    public String provider() {
        return "kuaidi100";
    }

    @Override
    public List<ProviderTrack> query(String company, String trackingNo, String phone) {
        try {
            Map<String, Object> param = new LinkedHashMap<>();
            param.put("com", company);
            param.put("num", trackingNo);
            if (phone != null && !phone.isBlank()) param.put("phone", phone);
            String paramJson = objectMapper.writeValueAsString(param);
            String sign = md5(paramJson + key + customer).toUpperCase();
            String form = "customer=" + encode(customer) + "&sign=" + encode(sign)
                    + "&param=" + encode(paramJson);
            JsonNode response = postForm(QUERY_URL, form);
            if ("false".equalsIgnoreCase(response.path("result").asText("true"))
                    && response.hasNonNull("message")) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "LOGISTICS_QUERY",
                        response.path("message").asText("物流查询失败"));
            }
            List<ProviderTrack> tracks = new ArrayList<>();
            for (JsonNode node : response.path("data")) {
                tracks.add(new ProviderTrack(parseTime(node.path("ftime").asText(node.path("time").asText(""))),
                        node.path("context").asText(""), node.path("status").asText("UPDATE")));
            }
            return tracks;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "LOGISTICS_QUERY", "物流服务商请求失败");
        }
    }

    @Override
    public WaybillResult createWaybill(WaybillRequest request) {
        if (waybillPartnerId.isBlank() || waybillPartnerKey.isBlank() || waybillTemplateId.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "WAYBILL_CONFIG", "电子面单账号或模板未配置");
        }
        try {
            Map<String, Object> param = new LinkedHashMap<>();
            param.put("kuaidicom", request.company());
            param.put("partnerId", waybillPartnerId);
            param.put("partnerKey", waybillPartnerKey);
            param.put("tempId", waybillTemplateId);
            if (request.trackingNo() != null && !request.trackingNo().isBlank()) param.put("kuaidinum", request.trackingNo());
            param.put("sendMan", Map.of("name", senderName, "mobile", senderPhone, "addr", senderAddress));
            param.put("recMan", Map.of("name", value(request.receiverName(), "收件人"),
                    "mobile", value(request.receiverPhone(), ""), "addr", value(request.receiverAddress(), "")));
            param.put("cargo", request.goodsName() == null ? "社区商品" : request.goodsName());
            String paramJson = objectMapper.writeValueAsString(param);
            String form = "customer=" + encode(customer) + "&key=" + encode(key)
                    + "&sign=" + encode(md5(paramJson + key + customer).toUpperCase())
                    + "&param=" + encode(paramJson);
            JsonNode response = postForm(waybillEndpoint, form);
            JsonNode data = response.path("data");
            String no = data.path("kuaidinum").asText(data.path("waybillNo").asText(""));
            if (no.isBlank()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "WAYBILL_FAILED",
                        response.path("message").asText("电子面单创建失败"));
            }
            return new WaybillResult(request.company(), no, provider(), objectMapper.writeValueAsString(response));
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "WAYBILL_FAILED", "电子面单服务请求失败");
        }
    }

    private JsonNode postForm(String url, String form) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("HTTP " + response.statusCode());
        }
        return objectMapper.readTree(response.body());
    }

    private Instant parseTime(String value) {
        for (String pattern : List.of("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm")) {
            try {
                return LocalDateTime.parse(value, DateTimeFormatter.ofPattern(pattern))
                        .atZone(ZoneId.of("Asia/Shanghai")).toInstant();
            } catch (Exception ignored) {
            }
        }
        return Instant.now();
    }

    private String required(Environment environment, String name) {
        String value = environment.getProperty(name, "");
        if (value.isBlank()) throw new IllegalStateException("缺少物流配置: " + name);
        return value;
    }

    private String value(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String md5(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder output = new StringBuilder();
            for (byte item : hash) output.append(String.format("%02x", item));
            return output.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("MD5 unavailable", ex);
        }
    }
}

package com.linlituan.saas.wechat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;

@Service
public class WechatPaymentApi {
    private static final Logger log = LoggerFactory.getLogger(WechatPaymentApi.class);
    private static final String API_BASE = "https://api.mch.weixin.qq.com";

    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final TenantWechatConfigService configs;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    public WechatPaymentApi(Environment environment, ObjectMapper objectMapper,
                            TenantWechatConfigService configs) {
        this.environment = environment;
        this.objectMapper = objectMapper;
        this.configs = configs;
    }

    public Map<String, Object> createJsapi(Long tenantId, Order order, String openid) {
        TenantWechatConfigService.RuntimeConfig config = configs.runtime(tenantId);
        String path = "/v3/pay/transactions/jsapi";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appid", required(config.appId(), "AppID"));
        body.put("mchid", required(config.mchId(), "商户号"));
        body.put("description", "邻里团订单-" + order.getOrderNo());
        body.put("out_trade_no", order.getOrderNo());
        body.put("notify_url", required(config.notifyUrl(), "支付回调地址"));
        body.put("amount", Map.of("total", order.getPayAmountCent(), "currency", "CNY"));
        body.put("payer", Map.of("openid", required(openid, "会员 openid")));
        JsonNode response = send(config, "POST", path, body);
        String prepayId = response.path("prepay_id").asText();
        if (prepayId.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_PAY", "微信支付未返回 prepay_id");
        }
        Map<String, Object> result = signJsapi(config, prepayId);
        result.put("mock", false);
        result.put("orderId", order.getId());
        return result;
    }

    public QueryResponse query(Long tenantId, String orderNo) {
        TenantWechatConfigService.RuntimeConfig config = configs.runtime(tenantId);
        String path = "/v3/pay/transactions/out-trade-no/" + encodePath(orderNo)
                + "?mchid=" + encodePath(required(config.mchId(), "商户号"));
        JsonNode response = send(config, "GET", path, null);
        return new QueryResponse(response.path("trade_state").asText(),
                response.path("amount").path("total").asLong(-1));
    }

    public void close(Long tenantId, String orderNo) {
        TenantWechatConfigService.RuntimeConfig config = configs.runtime(tenantId);
        String path = "/v3/pay/transactions/out-trade-no/" + encodePath(orderNo) + "/close";
        send(config, "POST", path, Map.of("mchid", required(config.mchId(), "商户号")));
    }

    public RefundResponse refund(Long tenantId, Order order, String refundNo, long amountCent, String reason) {
        TenantWechatConfigService.RuntimeConfig config = configs.runtime(tenantId);
        String path = "/v3/refund/domestic/refunds";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("out_trade_no", order.getOrderNo());
        body.put("out_refund_no", refundNo);
        body.put("reason", reason == null || reason.isBlank() ? "订单退款" : reason);
        String refundNotify = refundNotifyUrl(config.notifyUrl());
        if (!refundNotify.isBlank()) body.put("notify_url", refundNotify);
        body.put("amount", Map.of("refund", amountCent, "total", order.getPayAmountCent(), "currency", "CNY"));
        JsonNode response = send(config, "POST", path, body);
        return new RefundResponse(response.path("status").asText("PROCESSING"),
                response.path("refund_id").asText());
    }

    public RefundResponse queryRefund(Long tenantId, String refundNo) {
        TenantWechatConfigService.RuntimeConfig config = configs.runtime(tenantId);
        String path = "/v3/refund/domestic/refunds/" + encodePath(refundNo);
        JsonNode response = send(config, "GET", path, null, true);
        return new RefundResponse(response.path("status").asText("PROCESSING"),
                response.path("refund_id").asText());
    }

    public String downloadTradeBill(Long tenantId, LocalDate date) {
        TenantWechatConfigService.RuntimeConfig config = configs.runtime(tenantId);
        String path = "/v3/bill/tradebill?bill_date=" + date + "&bill_type=ALL";
        JsonNode envelope = send(config, "GET", path, null);
        String downloadUrl = envelope.path("download_url").asText("");
        if (downloadUrl.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_BILL", "微信支付未返回账单下载地址");
        }
        try {
            URI downloadUri = URI.create(downloadUrl);
        if (!"https".equalsIgnoreCase(downloadUri.getScheme())
                || !"api.mch.weixin.qq.com".equalsIgnoreCase(downloadUri.getHost())) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_BILL", "微信支付账单下载地址不合法");
        }
            String pathWithQuery = downloadUri.getRawPath()
                    + (downloadUri.getRawQuery() == null ? "" : "?" + downloadUri.getRawQuery());
            HttpResponse<byte[]> response = httpClient.send(
                    HttpRequest.newBuilder(downloadUri).GET()
                            .header("Accept", "application/json")
                            .header("Authorization", authorization(config, "GET", pathWithQuery, ""))
                            .timeout(Duration.ofSeconds(30)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_BILL", "微信支付账单下载失败");
            }
            byte[] bytes = response.body();
            boolean gzip = bytes.length > 2 && (bytes[0] & 0xff) == 0x1f && (bytes[1] & 0xff) == 0x8b;
            if (gzip) {
                try (GZIPInputStream gzipInput = new GZIPInputStream(new ByteArrayInputStream(bytes));
                     ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    gzipInput.transferTo(output);
                    bytes = output.toByteArray();
                }
            }
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_BILL", "微信支付账单下载失败");
        }
    }

    public VerifiedNotification verifyNotify(HttpHeaders headers, String rawBody) {
        String timestamp = header(headers, "wechatpay-timestamp");
        String nonce = header(headers, "wechatpay-nonce");
        String signature = header(headers, "wechatpay-signature");
        String serial = header(headers, "wechatpay-serial");
        if (timestamp.isBlank() || nonce.isBlank() || signature.isBlank() || serial.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAY_SIGNATURE", "微信支付签名头不完整");
        }
        long now = Instant.now().getEpochSecond();
        try {
            if (Math.abs(now - Long.parseLong(timestamp)) > 300) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PAY_SIGNATURE", "微信支付签名已过期");
            }
        } catch (NumberFormatException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAY_SIGNATURE", "微信支付时间戳无效");
        }
        List<TenantWechatConfigService.RuntimeConfig> candidates =
                configs.runtimeCandidatesByPublicKeyId(serial);
        if (candidates.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAY_CERT", "未找到匹配的微信支付公钥配置");
        }
        for (TenantWechatConfigService.RuntimeConfig config : candidates) {
            try {
                // A tenant with incomplete or malformed payment config must never abort the loop for
                // every other tenant sharing the same WeChat platform public key ID.
                if (blank(config.mchId()) || blank(config.appId()) || blank(config.publicKey())
                        || blank(config.apiV3Key())
                        || config.apiV3Key().trim().getBytes(StandardCharsets.UTF_8).length != 32) {
                    continue;
                }
                verifySignature(config.publicKey(), timestamp, nonce, rawBody, signature);
                JsonNode envelope = objectMapper.readTree(rawBody);
                JsonNode payload = objectMapper.readTree(decrypt(config.apiV3Key(), envelope.path("resource")));
                if (!config.mchId().trim().equals(payload.path("mchid").asText())) {
                    continue;
                }
                String appId = payload.path("appid").asText("");
                if (!appId.isBlank() && !config.appId().trim().equals(appId)) {
                    continue;
                }
                return new VerifiedNotification(config.tenantId(), config.mchId(), payload);
            } catch (Exception ignored) {
                // Try the next tenant that uses the same WeChat platform public key id.
            }
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "PAY_SIGNATURE", "微信支付签名校验失败");
    }

    private JsonNode send(TenantWechatConfigService.RuntimeConfig config, String method,
                          String path, Object body) {
        return send(config, method, path, body, false);
    }

    private JsonNode send(TenantWechatConfigService.RuntimeConfig config, String method,
                          String path, Object body, boolean allowNotFound) {
        try {
            String bodyJson = body == null ? "" : objectMapper.writeValueAsString(body);
            String authorization = authorization(config, method, path, bodyJson);
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(API_BASE + path))
                    .header("Authorization", authorization)
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(15));
            if ("POST".equals(method)) {
                builder.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(bodyJson));
            } else {
                builder.GET();
            }
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                if (allowNotFound && response.statusCode() == 404) {
                    return objectMapper.createObjectNode().put("status", "NOT_FOUND");
                }
                String detail = explainWechatError(response.body());
                log.warn("WeChat payment API {} {} returned HTTP {}: {}", method, path,
                        response.statusCode(), abbreviate(response.body()));
                throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_PAY_" + response.statusCode(),
                        "微信支付未受理：" + detail);
            }
            return objectMapper.readTree(response.body());
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_PAY", "微信支付接口请求失败");
        }
    }

    private Map<String, Object> signJsapi(TenantWechatConfigService.RuntimeConfig config,
                                          String prepayId) {
        try {
            String timestamp = String.valueOf(Instant.now().getEpochSecond());
            String nonce = UUID.randomUUID().toString().replace("-", "");
            String pkg = "prepay_id=" + prepayId;
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(privateKey(config.privateKey()));
            signer.update((required(config.appId(), "AppID") + "\n" + timestamp + "\n"
                    + nonce + "\n" + pkg + "\n").getBytes(StandardCharsets.UTF_8));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("timeStamp", timestamp);
            result.put("nonceStr", nonce);
            result.put("package", pkg);
            result.put("signType", "RSA");
            result.put("paySign", Base64.getEncoder().encodeToString(signer.sign()));
            return result;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "WECHAT_PAY_CONFIG",
                    "微信支付私钥配置无效");
        }
    }

    private String authorization(TenantWechatConfigService.RuntimeConfig config, String method,
                                 String path, String body) throws Exception {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String nonce = UUID.randomUUID().toString().replace("-", "");
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(privateKey(required(config.privateKey(), "商户私钥")));
        signer.update((method + "\n" + path + "\n" + timestamp + "\n" + nonce + "\n" + body + "\n")
                .getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getEncoder().encodeToString(signer.sign());
        return "WECHATPAY2-SHA256-RSA2048 mchid=\"" + required(config.mchId(), "商户号")
                + "\",nonce_str=\"" + nonce + "\",signature=\"" + signature
                + "\",timestamp=\"" + timestamp + "\",serial_no=\""
                + required(config.serialNo(), "商户证书序列号") + "\"";
    }

    private void verifySignature(String publicPem, String timestamp, String nonce,
                                 String body, String signature) throws Exception {
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(publicKey(required(publicPem, "微信支付公钥")));
        verifier.update((timestamp + "\n" + nonce + "\n" + body + "\n").getBytes(StandardCharsets.UTF_8));
        if (!verifier.verify(Base64.getDecoder().decode(signature))) {
            throw new IllegalArgumentException("invalid signature");
        }
    }

    private PrivateKey privateKey(String pem) throws Exception {
        byte[] der = Base64.getMimeDecoder().decode(normalizePem(pem, "PRIVATE KEY"));
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private PublicKey publicKey(String pem) throws Exception {
        String trimmed = pem == null ? "" : pem.trim();
        if (trimmed.contains("BEGIN CERTIFICATE")) {
            try (var input = new ByteArrayInputStream(trimmed.getBytes(StandardCharsets.UTF_8))) {
                return java.security.cert.CertificateFactory.getInstance("X.509")
                        .generateCertificate(input).getPublicKey();
            }
        }
        byte[] der = Base64.getMimeDecoder().decode(normalizePem(trimmed, "PUBLIC KEY"));
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    private String normalizePem(String pem, String label) {
        return pem.replace("-----BEGIN " + label + "-----", "")
                .replace("-----END " + label + "-----", "")
                .replace("\\n", "\n").replaceAll("\\s", "");
    }

    private String decrypt(String apiV3Key, JsonNode resource) throws Exception {
        String key = required(apiV3Key, "APIv3 密钥");
        if (key.getBytes(StandardCharsets.UTF_8).length != 32) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAY_CONFIG", "APIv3 密钥必须为 32 字节");
        }
        byte[] ciphertext = Base64.getDecoder().decode(resource.path("ciphertext").asText());
        byte[] tag = java.util.Arrays.copyOfRange(ciphertext, ciphertext.length - 16, ciphertext.length);
        byte[] data = java.util.Arrays.copyOfRange(ciphertext, 0, ciphertext.length - 16);
        byte[] combined = new byte[data.length + tag.length];
        System.arraycopy(data, 0, combined, 0, data.length);
        System.arraycopy(tag, 0, combined, data.length, tag.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "AES"),
                new GCMParameterSpec(128, resource.path("nonce").asText().getBytes(StandardCharsets.UTF_8)));
        cipher.updateAAD(resource.path("associated_data").asText("").getBytes(StandardCharsets.UTF_8));
        return new String(cipher.doFinal(combined), StandardCharsets.UTF_8);
    }

    private String refundNotifyUrl(String payNotifyUrl) {
        String override = environment.getProperty("app.wechat.refund-notify-url", "");
        if (override != null && !override.isBlank()) return override.trim();
        if (payNotifyUrl == null || payNotifyUrl.isBlank()) return "";
        return payNotifyUrl.replace("/pay/notify", "/refund/notify");
    }

    private String required(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "WECHAT_PAY_CONFIG",
                    "缺少微信支付配置: " + label);
        }
        return value.trim();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private String header(HttpHeaders headers, String name) {
        String value = headers.getFirst(name);
        return value == null ? "" : value;
    }

    private String encodePath(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String abbreviate(String value) {
        if (value == null) return "";
        return value.length() <= 500 ? value : value.substring(0, 500);
    }

    private String explainWechatError(String rawBody) {
        try {
            JsonNode node = objectMapper.readTree(rawBody);
            String code = node.path("code").asText("");
            String message = node.path("message").asText("");
            if (message.isBlank()) return abbreviate(rawBody);
            String friendly = switch (code) {
                case "PARAM_ERROR" -> "参数错误";
                case "INVALID_REQUEST" -> "请求参数或商户权限有误";
                case "APPID_MCHID_NOT_MATCH", "MCH_NOT_EXISTS" -> "AppID 与商户号未绑定或商户号不存在";
                case "SIGN_ERROR" -> "商户私钥或证书序列号不正确，签名验证失败";
                case "CERT_ERROR" -> "商户证书信息有误";
                case "NOAUTH" -> "商户号未开通 JSAPI 支付权限";
                case "NOTENOUGH" -> "商户号可用余额不足，请先在微信商户平台充值";
                case "ORDERPAID" -> "订单已支付，请勿重复收款";
                case "ORDERCLOSED" -> "订单已关闭，无法继续支付或退款";
                case "ORDERNOTEXIST" -> "微信侧未找到该订单";
                case "USERPAYING" -> "用户支付中，请稍后查询结果";
                case "FREQUENCY_LIMITED", "RATELIMIT_EXCEEDED" -> "请求过于频繁，请稍后重试";
                case "TRADE_OVERDUE", "BILL_NOT_EXIST" -> "账单尚未生成或所选日期无交易";
                default -> message;
            };
            return friendly + (friendly.equals(message) ? "" : "（" + message + "）");
        } catch (Exception ex) {
            return abbreviate(rawBody);
        }
    }

    public record QueryResponse(String tradeState, long totalCent) {
    }

    public record RefundResponse(String status, String refundId) {
    }

    public record VerifiedNotification(Long tenantId, String merchantId, JsonNode payload) {
    }
}

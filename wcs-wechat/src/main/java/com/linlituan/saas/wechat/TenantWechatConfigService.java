package com.linlituan.saas.wechat;

import com.linlituan.saas.security.SecretCipherService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.tenant.TenantWechatConfig;
import com.linlituan.saas.tenant.TenantWechatConfigRepository;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

@Service
public class TenantWechatConfigService {
    private final TenantWechatConfigRepository configs;
    private final SecretCipherService cipher;
    private final Environment environment;
    private final TransactionTemplate newTransaction;

    public TenantWechatConfigService(TenantWechatConfigRepository configs, SecretCipherService cipher,
                                     Environment environment, PlatformTransactionManager transactionManager) {
        this.configs = configs;
        this.cipher = cipher;
        this.environment = environment;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public TenantWechatConfig getOrCreate(Long tenantId) {
        return configs.findByTenantId(tenantId).orElseGet(() -> createConcurrentSafe(tenantId));
    }

    private TenantWechatConfig createConcurrentSafe(Long tenantId) {
        try {
            return newTransaction.execute(status -> configs.findByTenantId(tenantId).orElseGet(() -> {
                TenantWechatConfig config = new TenantWechatConfig();
                config.setTenantId(tenantId);
                config.setMock(environment.getProperty("app.wechat.mock", Boolean.class, true));
                config.setPaymentEnabled(false);
                config.setSubscribeTemplatesJson(environment.getProperty("app.wechat.subscribe-templates", "{}"));
                return configs.saveAndFlush(config);
            }));
        } catch (DataIntegrityViolationException race) {
            TenantWechatConfig existing = newTransaction.execute(status ->
                    configs.findByTenantId(tenantId).orElse(null));
            if (existing != null) return existing;
            throw race;
        }
    }

    public RuntimeConfig runtime(Long tenantId) {
        TenantWechatConfig config = getOrCreate(tenantId);
        return runtime(config);
    }

    public List<RuntimeConfig> runtimeCandidatesByPublicKeyId(String publicKeyId) {
        if (publicKeyId == null || publicKeyId.isBlank()) return List.of();
        return configs.findByPublicKeyId(publicKeyId.trim()).stream().map(this::runtime).toList();
    }

    private RuntimeConfig runtime(TenantWechatConfig config) {
        return new RuntimeConfig(config.getTenantId(), config.getAppId(), cipher.decrypt(config.getAppSecretCipher()),
                config.getMchId(), cipher.decrypt(config.getApiV3KeyCipher()),
                cipher.decrypt(config.getPrivateKeyCipher()), config.getSerialNo(),
                cipher.decrypt(config.getPublicKeyCipher()), config.getPublicKeyId(), config.getNotifyUrl(),
                config.getSubscribeTemplatesJson() == null ? "{}" : config.getSubscribeTemplatesJson(),
                Boolean.TRUE.equals(config.getMock()), Boolean.TRUE.equals(config.getPaymentEnabled()));
    }

    @Transactional
    public AdminView update(Long tenantId, UpdateRequest request) {
        return updateInternal(tenantId, request, false);
    }

    @Transactional
    public AdminView updateForAdmin(Long tenantId, UpdateRequest request) {
        return updateInternal(tenantId, request, true);
    }

    private AdminView updateInternal(Long tenantId, UpdateRequest request, boolean strictEnablement) {
        TenantWechatConfig config = getOrCreate(tenantId);
        if (request.appId() != null) {
            String appId = optionalTrim(request.appId(), 64);
            if (appId != null) {
                if (configs.countOtherByAppId(appId, config.getId()) > 0) {
                    throw new ApiException(HttpStatus.CONFLICT, "WECHAT_APP_ID_EXISTS",
                            "该微信 AppID 已绑定其他租户");
                }
            }
            config.setAppId(appId);
        }
        if (request.appSecret() != null) {
            String value = trim(request.appSecret(), 1024);
            config.setAppSecretCipher(blank(value) ? null : cipher.encrypt(value));
        }
        if (request.mchId() != null) {
            String mchId = optionalTrim(request.mchId(), 64);
            if (mchId != null) {
                if (configs.countOtherByMchId(mchId, config.getId()) > 0) {
                    throw new ApiException(HttpStatus.CONFLICT, "WECHAT_MCH_EXISTS",
                            "该微信支付商户号已绑定其他租户");
                }
            }
            config.setMchId(mchId);
        }
        if (request.apiV3Key() != null) {
            String value = trim(request.apiV3Key(), 1024);
            config.setApiV3KeyCipher(blank(value) ? null : cipher.encrypt(value));
        }
        if (request.privateKey() != null) {
            String value = request.privateKey().trim();
            config.setPrivateKeyCipher(value.isEmpty() ? null : cipher.encrypt(request.privateKey()));
        }
        if (request.serialNo() != null) config.setSerialNo(trim(request.serialNo(), 128));
        if (request.publicKey() != null) {
            String value = request.publicKey().trim();
            config.setPublicKeyCipher(value.isEmpty() ? null : cipher.encrypt(request.publicKey()));
        }
        if (request.publicKeyId() != null) config.setPublicKeyId(trim(request.publicKeyId(), 128));
        if (request.notifyUrl() != null) config.setNotifyUrl(trim(request.notifyUrl(), 300));
        if (request.subscribeTemplatesJson() != null) config.setSubscribeTemplatesJson(request.subscribeTemplatesJson());
        if (request.mock() != null) config.setMock(request.mock());
        if (request.paymentEnabled() != null) config.setPaymentEnabled(request.paymentEnabled());
        boolean effectiveMock = Boolean.TRUE.equals(config.getMock());
        boolean effectivePay = Boolean.TRUE.equals(config.getPaymentEnabled());
        if (strictEnablement && !effectiveMock && effectivePay) {
            List<CheckItem> failures = localChecks(config).stream().filter(item -> !item.passed()).toList();
            if (!failures.isEmpty()) {
                String detail = failures.stream().map(item -> item.label() + "：" + item.message())
                        .reduce((a, b) -> a + "；" + b).orElse("配置不完整");
                throw new ApiException(HttpStatus.BAD_REQUEST, "WECHAT_PAY_NOT_READY",
                        "暂时无法开启真实支付，请先修正以下配置——" + detail);
            }
        }
        if (strictEnablement && !effectiveMock) {
            if (blank(config.getAppId()) || !hasUsableSecret(config.getAppSecretCipher())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "WECHAT_LOGIN_NOT_READY",
                        "关闭模拟模式前，请先填写 AppID 和 AppSecret，否则顾客将无法登录小程序");
            }
        }
        config.setSubscribeTemplatesJson(validateTemplatesJson(config.getSubscribeTemplatesJson()));
        return viewWithChecks(configs.save(config));
    }

    public AdminView view(Long tenantId) {
        return viewWithChecks(getOrCreate(tenantId));
    }

    public AdminView viewWithChecks(TenantWechatConfig config) {
        List<CheckItem> checks = localChecks(config);
        boolean hasAppSecret = hasUsableSecret(config.getAppSecretCipher());
        boolean hasApiV3Key = hasUsableSecret(config.getApiV3KeyCipher());
        boolean hasPrivateKey = hasUsableSecret(config.getPrivateKeyCipher());
        boolean hasPublicKey = hasUsableSecret(config.getPublicKeyCipher());
        boolean loginReady = config.getAppId() != null && !config.getAppId().isBlank()
                && hasAppSecret && !Boolean.TRUE.equals(config.getMock());
        boolean paymentReady = checks.stream().allMatch(CheckItem::passed)
                && Boolean.TRUE.equals(config.getPaymentEnabled()) && !Boolean.TRUE.equals(config.getMock());
        return AdminView.from(config, loginReady, paymentReady, checks,
                hasAppSecret, hasApiV3Key, hasPrivateKey, hasPublicKey);
    }

    public WechatConnectivityProbe probe(Long tenantId) {
        TenantWechatConfig config = getOrCreate(tenantId);
        List<CheckItem> local = localChecks(config);
        boolean localOk = local.stream().allMatch(CheckItem::passed);
        if (blank(config.getAppId()) || !hasUsableSecret(config.getAppSecretCipher())) {
            return new WechatConnectivityProbe(localOk, false, null, "尚未填写 AppID 或 AppSecret", null);
        }
        try {
            java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(8)).build();
            String url = "https://api.weixin.qq.com/cgi-bin/token?grant_type=client_credential&appid="
                    + java.net.URLEncoder.encode(config.getAppId().trim(), java.nio.charset.StandardCharsets.UTF_8)
                    + "&secret=" + java.net.URLEncoder.encode(cipher.decrypt(config.getAppSecretCipher()).trim(),
                    java.nio.charset.StandardCharsets.UTF_8);
            java.net.http.HttpResponse<String> response = client.send(
                    java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                            .timeout(java.time.Duration.ofSeconds(10)).GET().build(),
                    java.net.http.HttpResponse.BodyHandlers.ofString());
            com.fasterxml.jackson.databind.JsonNode json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(response.body());
            if (json.hasNonNull("access_token") && !json.path("access_token").asText().isBlank()) {
                return new WechatConnectivityProbe(localOk, true, "微信登录凭证验证通过，服务器 IP 已在白名单内", null, null);
            }
            String errmsg = json.path("errmsg").asText("未知错误");
            Integer errcode = json.path("errcode").isInt() ? json.path("errcode").asInt() : null;
            String friendly = switch (errcode == null ? 0 : errcode) {
                case 40013 -> "AppID 不正确，请核对小程序后台的 AppID";
                case 40125 -> "AppSecret 不正确（或已被重置），请重新填写小程序后台的 AppSecret";
                default -> errmsg.contains("ip") || errmsg.contains("whitelist")
                        ? "服务器公网 IP 未加入小程序 IP 白名单，请在微信公众平台添加：" + extractIp(errmsg)
                        : "微信返回错误：" + errmsg;
            };
            return new WechatConnectivityProbe(localOk, false, null, friendly, extractIp(errmsg));
        } catch (Exception ex) {
            return new WechatConnectivityProbe(localOk, false, null, "无法连接微信服务器，请检查服务器网络：" + ex.getMessage(), null);
        }
    }

    private String extractIp(String message) {
        if (message == null) return null;
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(\\d{1,3}\\.){3}\\d{1,3}").matcher(message);
        return matcher.find() ? matcher.group() : null;
    }

    private List<CheckItem> localChecks(TenantWechatConfig config) {
        List<CheckItem> items = new java.util.ArrayList<>();
        items.add(new CheckItem("appId", "小程序 AppID", notBlank(config.getAppId()),
                notBlank(config.getAppId()) ? "已填写" : "请在微信公众平台 → 开发管理 → 开发设置中复制 AppID"));
        boolean hasAppSecret = hasUsableSecret(config.getAppSecretCipher());
        items.add(new CheckItem("appSecret", "小程序 AppSecret", hasAppSecret,
                hasAppSecret ? "已加密保存" : "未填写 AppSecret，顾客将无法登录微信小程序"));
        items.add(new CheckItem("mchId", "微信支付商户号", notBlank(config.getMchId()),
                notBlank(config.getMchId()) ? "已填写" : "请在 pay.weixin.qq.com → 账户中心 → 商户信息中复制商户号"));
        boolean key32 = notBlank(config.getApiV3KeyCipher())
                && cipher.decrypt(config.getApiV3KeyCipher()).getBytes(java.nio.charset.StandardCharsets.UTF_8).length == 32;
        items.add(new CheckItem("apiV3Key", "APIv3 密钥（32 位）", key32,
                key32 ? "格式正确（32 位）" : "请在微信商户平台 → 账户中心 → API安全 中设置 32 个字符的 APIv3 密钥"));
        String pkError = validatePrivateKey(config.getPrivateKeyCipher());
        items.add(new CheckItem("privateKey", "商户 API 私钥（apiclient_key.pem）", pkError == null,
                pkError == null ? "私钥格式校验通过，可正常签名" : pkError));
        items.add(new CheckItem("serialNo", "商户证书序列号", notBlank(config.getSerialNo()),
                notBlank(config.getSerialNo()) ? "已填写" : "在商户平台 API 证书处查看证书序列号"));
        String pubError = validatePublicKey(config.getPublicKeyCipher());
        items.add(new CheckItem("publicKey", "微信支付公钥 / 平台证书（用于回调验签）", pubError == null,
                pubError == null ? "公钥格式校验通过，可正常验签" : pubError));
        boolean pubKeyId = notBlank(config.getPublicKeyId());
        boolean looksSerial = pubKeyId && config.getPublicKeyId().trim().matches("(?i)[0-9A-F]{32,64}");
        boolean pubIdLooksWrong = pubKeyId && !looksSerial && !config.getPublicKeyId().trim().startsWith("PUB_KEY_ID_");
        items.add(new CheckItem("publicKeyId", "公钥 ID（或平台证书序列号）", pubKeyId && !pubIdLooksWrong,
                !pubKeyId ? "微信公钥模式填 PUB_KEY_ID_ 开头的公钥 ID；平台证书模式填证书序列号"
                        : pubIdLooksWrong ? "格式不正确：请填写 PUB_KEY_ID_ 开头的公钥 ID，或平台证书序列号"
                        : "已填写（与回调签名头 Wechatpay-Serial 对应）"));
        boolean notifyOk = isHttpsNotify(config.getNotifyUrl());
        items.add(new CheckItem("notifyUrl", "支付回调地址（公网 HTTPS）", notifyOk,
                notifyOk ? "回调地址格式正确" : "需要以 https:// 开头且以 /api/wx/pay/notify 结尾的公网可访问地址"));
        return List.copyOf(items);
    }

    private String validatePrivateKey(String cipherText) {
        if (!notBlank(cipherText)) return "未填写商户私钥（商户平台下载的证书压缩包中的 apiclient_key.pem）";
        try {
            String pem = cipher.decrypt(cipherText).replace("\r", "").trim();
            String body = pem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "")
                    .replace("-----BEGIN RSA PRIVATE KEY-----", "").replace("-----END RSA PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] der = java.util.Base64.getMimeDecoder().decode(body);
            java.security.KeyFactory.getInstance("RSA").generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(der));
            return null;
        } catch (Exception pkcs8Failure) {
            return "商户私钥不是有效的 PKCS#8 PEM 格式（请粘贴 apiclient_key.pem 原文，或转换为 PKCS#8）";
        }
    }

    private String validatePublicKey(String cipherText) {
        if (!notBlank(cipherText)) return "未填写微信支付公钥（或平台证书）：微信发来的付款/退款通知将无法验签确认";
        try {
            String pem = cipher.decrypt(cipherText).trim();
            if (pem.contains("PRIVATE KEY")) return "这里误填了「私钥」！此处应粘贴微信支付公钥（PUB_KEY 开头）或平台证书，私钥请填在上方「商户私钥」栏";
            if (pem.contains("BEGIN CERTIFICATE")) {
                try (var input = new java.io.ByteArrayInputStream(pem.getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
                    java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(input);
                    return null;
                }
            }
            String body = pem.replace("-----BEGIN PUBLIC KEY-----", "").replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] der = java.util.Base64.getMimeDecoder().decode(body);
            java.security.KeyFactory.getInstance("RSA").generatePublic(new java.security.spec.X509EncodedKeySpec(der));
            return null;
        } catch (Exception ex) {
            return "微信支付公钥格式不正确，请粘贴完整的公钥内容（含 BEGIN PUBLIC KEY）或平台证书（含 BEGIN CERTIFICATE）";
        }
    }

    private String validateTemplatesJson(String json) {
        if (json == null || json.isBlank()) return "{}";
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            com.fasterxml.jackson.databind.JsonNode node = mapper.readTree(json.trim());
            if (!node.isObject()) throw new IllegalArgumentException("not object");
            return mapper.writeValueAsString(node);
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TEMPLATE_JSON_INVALID",
                    "订阅消息模板格式不正确，请使用下方可视化模板配置，或填写合法 JSON 对象");
        }
    }

    private boolean isHttpsNotify(String url) {
        if (url == null || url.isBlank()) return false;
        String value = url.trim();
        return value.startsWith("https://") && !value.startsWith("https://127.0.0.1")
                && !value.startsWith("https://localhost") && value.endsWith("/api/wx/pay/notify");
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private boolean hasUsableSecret(String cipherText) {
        if (!notBlank(cipherText)) return false;
        try {
            return notBlank(cipher.decrypt(cipherText));
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private String trim(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }

    private String optionalTrim(String value, int max) {
        String trimmed = trim(value, max);
        return trimmed == null || trimmed.isBlank() ? null : trimmed;
    }

    public record RuntimeConfig(Long tenantId, String appId, String appSecret, String mchId, String apiV3Key,
                                String privateKey, String serialNo, String publicKey, String publicKeyId,
                                String notifyUrl, String subscribeTemplatesJson, boolean mock, boolean paymentEnabled) {
    }

    public record UpdateRequest(String appId, String appSecret, String mchId, String apiV3Key,
                                String privateKey, String serialNo, String publicKey, String publicKeyId,
                                String notifyUrl, String subscribeTemplatesJson, Boolean mock,
                                Boolean paymentEnabled) {
    }

    public record CheckItem(String key, String label, boolean passed, String message) { }

    public record WechatConnectivityProbe(boolean localPassed, boolean wechatReachable,
                                          String successMessage, String errorMessage, String serverPublicIp) { }

    public record AdminView(String appId, boolean hasAppSecret, String mchId, boolean hasApiV3Key,
                            String serialNo, boolean hasPrivateKey, String publicKeyId, boolean hasPublicKey,
                            String notifyUrl, String subscribeTemplatesJson, boolean mock, boolean paymentEnabled,
                            boolean loginReady, boolean paymentReady, List<CheckItem> checks) {
        public static AdminView from(TenantWechatConfig config) {
            return from(config, false, false, List.of());
        }

        public static AdminView from(TenantWechatConfig config, boolean loginReady,
                                     boolean paymentReady, List<CheckItem> checks) {
            return from(config, loginReady, paymentReady, checks,
                    notBlank(config.getAppSecretCipher()), notBlank(config.getApiV3KeyCipher()),
                    notBlank(config.getPrivateKeyCipher()), notBlank(config.getPublicKeyCipher()));
        }

        static AdminView from(TenantWechatConfig config, boolean loginReady, boolean paymentReady,
                              List<CheckItem> checks, boolean hasAppSecret, boolean hasApiV3Key,
                              boolean hasPrivateKey, boolean hasPublicKey) {
            return new AdminView(config.getAppId(), hasAppSecret, config.getMchId(),
                    hasApiV3Key, config.getSerialNo(), hasPrivateKey,
                    config.getPublicKeyId(), hasPublicKey, config.getNotifyUrl(),
                    config.getSubscribeTemplatesJson(), Boolean.TRUE.equals(config.getMock()),
                    Boolean.TRUE.equals(config.getPaymentEnabled()), loginReady, paymentReady, checks);
        }

        private static boolean notBlank(String value) {
            return value != null && !value.isBlank();
        }
    }
}

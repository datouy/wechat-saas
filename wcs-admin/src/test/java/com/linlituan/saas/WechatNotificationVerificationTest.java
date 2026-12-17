package com.linlituan.saas;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.wechat.TenantWechatConfigService;
import com.linlituan.saas.wechat.WechatPaymentApi;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.env.MockEnvironment;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WechatNotificationVerificationTest {
    @Test
    void verifiedNotificationReturnsTheTenantBoundToTheMerchantAndSignature() throws Exception {
        KeyPair keys = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        String publicKey = pem("PUBLIC KEY", keys.getPublic().getEncoded());
        String apiV3Key = "0123456789abcdef0123456789abcdef";
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String nonce = "nonce-123";
        String body = signedBody(keys, timestamp, nonce, apiV3Key,
                Map.of("mchid", "merchant-a", "appid", "wx-app-a", "out_trade_no", "NT-A"));

        TenantWechatConfigService configs = mock(TenantWechatConfigService.class);
        when(configs.runtimeCandidatesByPublicKeyId("public-key-1")).thenReturn(List.of(
                runtime(tenantId("merchant-b", "wx-app-b"), publicKey, apiV3Key),
                runtime(tenantId("merchant-a", "wx-app-a"), publicKey, apiV3Key)));
        WechatPaymentApi api = new WechatPaymentApi(new MockEnvironment(), new ObjectMapper(), configs);

        var verified = api.verifyNotify(headers(timestamp, nonce, body, keys), body);

        assertEquals(tenantId("merchant-a", "wx-app-a"), verified.tenantId());
        assertEquals("merchant-a", verified.merchantId());
        assertEquals("NT-A", verified.payload().path("out_trade_no").asText());
    }

    @Test
    void merchantMismatchIsRejectedEvenWhenTheSignatureIsValid() throws Exception {
        KeyPair keys = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        String publicKey = pem("PUBLIC KEY", keys.getPublic().getEncoded());
        String apiV3Key = "0123456789abcdef0123456789abcdef";
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String nonce = "nonce-456";
        String body = signedBody(keys, timestamp, nonce, apiV3Key,
                Map.of("mchid", "merchant-a", "appid", "wx-app-a", "out_trade_no", "NT-A"));

        TenantWechatConfigService configs = mock(TenantWechatConfigService.class);
        when(configs.runtimeCandidatesByPublicKeyId("public-key-1")).thenReturn(List.of(
                runtime(tenantId("merchant-b", "wx-app-b"), publicKey, apiV3Key)));
        WechatPaymentApi api = new WechatPaymentApi(new MockEnvironment(), new ObjectMapper(), configs);

        ApiException error = assertThrows(ApiException.class,
                () -> api.verifyNotify(headers(timestamp, nonce, body, keys), body));
        assertEquals("PAY_SIGNATURE", error.getCode());
    }

    private TenantWechatConfigService.RuntimeConfig runtime(Long tenantId, String publicKey, String apiV3Key) {
        return new TenantWechatConfigService.RuntimeConfig(tenantId,
                tenantId == 1L ? "wx-app-a" : "wx-app-b", "app-secret",
                tenantId == 1L ? "merchant-a" : "merchant-b", apiV3Key, "", "serial",
                publicKey, "public-key-1", "", "{}", false, true);
    }

    private Long tenantId(String merchant, String appId) {
        return "merchant-a".equals(merchant) && "wx-app-a".equals(appId) ? 1L : 2L;
    }

    private String signedBody(KeyPair keys, String timestamp, String nonce, String apiV3Key,
                              Map<String, Object> payload) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        String plain = mapper.writeValueAsString(payload);
        byte[] iv = "0123456789ab".getBytes(StandardCharsets.UTF_8);
        String associatedData = "transaction";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,
                new SecretKeySpec(apiV3Key.getBytes(StandardCharsets.UTF_8), "AES"),
                new GCMParameterSpec(128, iv));
        cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
        String encrypted = Base64.getEncoder().encodeToString(cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8)));
        return mapper.writeValueAsString(Map.of("resource", Map.of(
                "algorithm", "AEAD_AES_256_GCM",
                "ciphertext", encrypted,
                "nonce", new String(iv, StandardCharsets.UTF_8),
                "associated_data", associatedData)));
    }

    private HttpHeaders headers(String timestamp, String nonce, String body, KeyPair keys) throws Exception {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(keys.getPrivate());
        signer.update((timestamp + "\n" + nonce + "\n" + body + "\n").getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getEncoder().encodeToString(signer.sign());
        HttpHeaders headers = new HttpHeaders();
        headers.set("Wechatpay-Timestamp", timestamp);
        headers.set("Wechatpay-Nonce", nonce);
        headers.set("Wechatpay-Signature", signature);
        headers.set("Wechatpay-Serial", "public-key-1");
        return headers;
    }

    private String pem(String label, byte[] value) {
        return "-----BEGIN " + label + "-----\n"
                + Base64.getMimeEncoder().encodeToString(value)
                + "\n-----END " + label + "-----";
    }
}

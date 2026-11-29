package com.linlituan.saas.content;

import com.linlituan.saas.common.ApiException;
import io.minio.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "minio")
public class MinioAssetStorage implements AssetStoragePort {
    private final MinioClient client;
    private final String bucket;
    private final String publicBaseUrl;

    public MinioAssetStorage(Environment environment) throws Exception {
        this.client = MinioClient.builder()
                .endpoint(required(environment, "app.storage.minio.endpoint"))
                .credentials(required(environment, "app.storage.minio.access-key"),
                        required(environment, "app.storage.minio.secret-key"))
                .build();
        this.bucket = environment.getProperty("app.storage.minio.bucket", "wechat-saas-assets");
        this.publicBaseUrl = environment.getProperty("app.storage.public-base-url", "")
                .replaceAll("/+$", "");
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
    }

    @Override
    public String provider() {
        return "minio";
    }

    @Override
    public StoredAsset write(Long tenantId, String key, String contentType, long size, InputStream input) {
        try {
            client.putObject(PutObjectArgs.builder().bucket(bucket).object(objectKey(tenantId, key))
                    .stream(input, size, -1).contentType(contentType).build());
            return new StoredAsset(publicBaseUrl + "/api/public/assets/" + tenantId + "/" + key);
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ASSET_WRITE", "对象存储写入失败");
        }
    }

    @Override
    public byte[] read(Long tenantId, String key) {
        try (InputStream input = client.getObject(GetObjectArgs.builder().bucket(bucket)
                .object(objectKey(tenantId, key)).build()); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            input.transferTo(output);
            return output.toByteArray();
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "素材不存在");
        }
    }

    @Override
    public void delete(Long tenantId, String key) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket)
                    .object(objectKey(tenantId, key)).build());
        } catch (Exception ignored) {
        }
    }

    private String objectKey(Long tenantId, String key) {
        return tenantId + "/" + key;
    }

    private String required(Environment environment, String name) {
        String value = environment.getProperty(name, "");
        if (value.isBlank()) throw new IllegalStateException("Missing storage configuration: " + name);
        return value;
    }
}

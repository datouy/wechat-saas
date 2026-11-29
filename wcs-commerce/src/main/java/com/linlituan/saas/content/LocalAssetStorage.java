package com.linlituan.saas.content;

import com.linlituan.saas.common.ApiException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalAssetStorage implements AssetStoragePort {
    private final Path root;
    private final String publicBaseUrl;

    public LocalAssetStorage(Environment environment) {
        this.root = Path.of(environment.getProperty("app.storage.local-dir", "./data/assets"))
                .toAbsolutePath().normalize();
        this.publicBaseUrl = trimEnd(environment.getProperty("app.storage.public-base-url", ""));
    }

    @Override
    public String provider() {
        return "local";
    }

    @Override
    public StoredAsset write(Long tenantId, String key, String contentType, long size, InputStream input) {
        try {
            Path directory = root.resolve(String.valueOf(tenantId)).normalize();
            if (!directory.startsWith(root)) throw new IllegalStateException("invalid asset path");
            Files.createDirectories(directory);
            Files.copy(input, directory.resolve(key), StandardCopyOption.REPLACE_EXISTING);
            return new StoredAsset(publicBaseUrl + "/api/public/assets/" + tenantId + "/" + key);
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ASSET_WRITE", "素材保存失败");
        }
    }

    @Override
    public byte[] read(Long tenantId, String key) {
        try {
            Path target = root.resolve(String.valueOf(tenantId)).resolve(key).normalize();
            if (!target.startsWith(root) || !Files.isRegularFile(target)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "素材不存在");
            }
            return Files.readAllBytes(target);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "素材不存在");
        }
    }

    @Override
    public void delete(Long tenantId, String key) {
        try {
            Path target = root.resolve(String.valueOf(tenantId)).resolve(key).normalize();
            if (target.startsWith(root)) Files.deleteIfExists(target);
        } catch (Exception ignored) {
        }
    }

    private String trimEnd(String value) {
        return value == null ? "" : value.replaceAll("/+$", "");
    }
}

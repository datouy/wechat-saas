package com.linlituan.saas.content;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.inventory.TenantQuotaService;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AssetService {
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    private static final Set<String> DOCUMENT_TYPES = Set.of("application/pdf");
    private final AssetRepository assets;
    private final AssetStoragePort storage;
    private final long maxBytes;
    private final TenantQuotaService quotas;

    public AssetService(AssetRepository assets, AssetStoragePort storage, Environment environment,
                        TenantQuotaService quotas) {
        this.assets = assets;
        this.storage = storage;
        this.maxBytes = environment.getProperty("app.storage.max-file-size-mb", Long.class, 8L) * 1024 * 1024;
        this.quotas = quotas;
    }

    public List<AssetView> list(Long tenantId) {
        return assets.findTop200ByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(AssetView::from).toList();
    }

    @Transactional
    public AssetView upload(Long tenantId, Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSET_EMPTY", "请选择素材文件");
        }
        if (file.getSize() > maxBytes) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSET_TOO_LARGE", "素材大小超过限制");
        }
        quotas.assertStorage(tenantId, file.getSize());
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType().toLowerCase();
        if (!IMAGE_TYPES.contains(contentType) && !DOCUMENT_TYPES.contains(contentType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSET_TYPE", "仅支持 JPG、PNG、WEBP、GIF 和 PDF");
        }
        String extension = extension(file.getOriginalFilename(), contentType);
        String key = UUID.randomUUID().toString().replace("-", "") + extension;
        try (InputStream input = file.getInputStream()) {
            AssetStoragePort.StoredAsset stored = storage.write(tenantId, key, contentType, file.getSize(), input);
            Asset asset = new Asset();
            asset.setTenantId(tenantId);
            asset.setAssetKey(key);
            asset.setOriginalName(safeName(file.getOriginalFilename()));
            asset.setMimeType(contentType);
            asset.setSizeBytes(file.getSize());
            asset.setProvider(storage.provider());
            asset.setUrl(stored.url());
            asset.setCreatedBy(userId);
            return AssetView.from(assets.save(asset));
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ASSET_UPLOAD", "素材上传失败");
        }
    }

    public AssetBinary read(Long tenantId, String key) {
        Asset asset = assets.findByTenantIdAndAssetKey(tenantId, key)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "素材不存在"));
        return new AssetBinary(storage.read(tenantId, key), asset.getMimeType(),
                asset.getOriginalName(), asset.getCreatedAt());
    }

    @Transactional
    public void delete(Long tenantId, Long id) {
        Asset asset = assets.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "素材不存在"));
        storage.delete(tenantId, asset.getAssetKey());
        assets.delete(asset);
    }

    private String extension(String name, String contentType) {
        if (name != null) {
            int index = name.lastIndexOf('.');
            if (index >= 0 && name.length() - index <= 8) {
                return name.substring(index).toLowerCase().replaceAll("[^a-z0-9.]", "");
            }
        }
        return switch (contentType) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            case "application/pdf" -> ".pdf";
            default -> ".jpg";
        };
    }

    private String safeName(String name) {
        return name == null || name.isBlank() ? "asset" : name.replaceAll("[\\r\\n]", "").substring(0, Math.min(255, name.length()));
    }

    public record AssetView(Long id, String key, String originalName, String mimeType,
                            Long sizeBytes, String provider, String url, Instant createdAt) {
        static AssetView from(Asset asset) {
            return new AssetView(asset.getId(), asset.getAssetKey(), asset.getOriginalName(),
                    asset.getMimeType(), asset.getSizeBytes(), asset.getProvider(), asset.getUrl(),
                    asset.getCreatedAt());
        }
    }

    public record AssetBinary(byte[] data, String mimeType, String name, Instant createdAt) {
    }
}

package com.linlituan.saas.content;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.inventory.TenantQuotaService;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AssetService {
    public static final String PUBLIC = "PUBLIC";
    public static final String PRIVATE = "PRIVATE";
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
        // Member proof images are private records, not merchant material-library entries. Keeping
        // them out of this list also prevents their original filenames from leaking to staff who
        // only have product/storefront permission.
        return assets.findTop200ByTenantIdAndMemberIdIsNullOrderByCreatedAtDesc(tenantId).stream()
                .map(AssetView::from).toList();
    }

    @Transactional
    public AssetView upload(Long tenantId, Long userId, MultipartFile file) {
        return upload(tenantId, userId, file, PUBLIC);
    }

    @Transactional
    public AssetView upload(Long tenantId, Long userId, MultipartFile file, String visibility) {
        return uploadInternal(tenantId, userId, null, file, visibility);
    }

    @Transactional
    public AssetView uploadPrivateForMember(Long tenantId, Long memberId, MultipartFile file) {
        return uploadInternal(tenantId, memberId, memberId, file, PRIVATE);
    }

    private AssetView uploadInternal(Long tenantId, Long userId, Long memberId, MultipartFile file, String visibility) {
        String normalizedVisibility = PRIVATE.equalsIgnoreCase(visibility) ? PRIVATE : PUBLIC;
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSET_EMPTY", "请选择素材文件");
        }
        if (file.getSize() > maxBytes) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSET_TOO_LARGE", "素材大小超过限制");
        }
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType().toLowerCase();
        if ("image/jpg".equals(contentType)) contentType = "image/jpeg";
        if (!IMAGE_TYPES.contains(contentType) && !DOCUMENT_TYPES.contains(contentType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSET_TYPE", "仅支持 JPG、PNG、WEBP、GIF 和 PDF");
        }
        byte[] header;
        try (InputStream input = file.getInputStream()) {
            header = input.readNBytes(16);
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSET_READ", "无法读取素材文件");
        }
        String detectedType = FileSignatureValidator.detect(header);
        if (!contentType.equals(detectedType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSET_SIGNATURE", "文件内容与声明类型不一致");
        }
        quotas.assertStorage(tenantId, file.getSize());
        String extension = extension(file.getOriginalFilename(), detectedType);
        String key = UUID.randomUUID().toString().replace("-", "") + extension;
        boolean rollbackCleanupRegistered = false;
        try (InputStream input = file.getInputStream()) {
            AssetStoragePort.StoredAsset stored = storage.write(tenantId, key, detectedType, file.getSize(), input);
            rollbackCleanupRegistered = registerRollbackCleanup(tenantId, key);
            Asset asset = new Asset();
            asset.setTenantId(tenantId);
            asset.setAssetKey(key);
            asset.setOriginalName(safeName(file.getOriginalFilename()));
            asset.setMimeType(detectedType);
            asset.setSizeBytes(file.getSize());
            asset.setProvider(storage.provider());
            asset.setUrl(PRIVATE.equals(normalizedVisibility) ? "private://" + key : stored.url());
            asset.setVisibility(normalizedVisibility);
            asset.setMemberId(memberId);
            asset.setCreatedBy(userId);
            asset = assets.saveAndFlush(asset);
            if (PRIVATE.equals(normalizedVisibility)) {
                asset.setUrl(memberId == null ? "/api/admin/assets/" + asset.getId() + "/content"
                        : "/api/member/assets/" + asset.getId() + "/content");
                asset = assets.saveAndFlush(asset);
            }
            return AssetView.from(asset);
        } catch (ApiException ex) {
            if (!rollbackCleanupRegistered) storage.delete(tenantId, key);
            throw ex;
        } catch (Exception ex) {
            if (!rollbackCleanupRegistered) storage.delete(tenantId, key);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ASSET_UPLOAD", "素材上传失败");
        }
    }

    public AssetBinary read(Long tenantId, String key) {
        Asset asset = assets.findByTenantIdAndAssetKey(tenantId, key)
                .filter(item -> PUBLIC.equals(item.getVisibility()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "素材不存在"));
        return binary(tenantId, asset);
    }

    public AssetBinary readForAdmin(Long tenantId, Long id) {
        Asset asset = assets.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "素材不存在"));
        return binary(tenantId, asset);
    }

    public AssetBinary readForMember(Long tenantId, Long memberId, Long id) {
        Asset asset = assets.findByIdAndTenantId(id, tenantId)
                .filter(item -> PRIVATE.equals(item.getVisibility()) && memberId.equals(item.getMemberId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "附件不存在"));
        return binary(tenantId, asset);
    }

    public List<Long> validatePrivateMemberAssets(Long tenantId, Long memberId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        List<Long> cleaned = ids.stream().filter(java.util.Objects::nonNull).distinct().limit(6).toList();
        for (Long id : cleaned) {
            boolean owned = assets.findByIdAndTenantId(id, tenantId)
                    .filter(item -> PRIVATE.equals(item.getVisibility()) && memberId.equals(item.getMemberId()))
                    .isPresent();
            if (!owned) throw new ApiException(HttpStatus.BAD_REQUEST, "ASSET_OWNER", "售后凭证不存在或不属于当前账号");
        }
        return cleaned;
    }

    private AssetBinary binary(Long tenantId, Asset asset) {
        return new AssetBinary(storage.read(tenantId, asset.getAssetKey()), asset.getMimeType(),
                asset.getOriginalName(), asset.getCreatedAt());
    }

    @Transactional
    public void delete(Long tenantId, Long id) {
        Asset asset = assets.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "素材不存在"));
        assets.delete(asset);
        assets.flush();
        registerDeleteAfterCommit(tenantId, asset.getAssetKey());
    }

    private boolean registerRollbackCleanup(Long tenantId, String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return false;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) storage.delete(tenantId, key);
            }
        });
        return true;
    }

    private void registerDeleteAfterCommit(Long tenantId, String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storage.delete(tenantId, key);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.delete(tenantId, key);
            }
        });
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
                            Long sizeBytes, String provider, String url, String visibility, Instant createdAt) {
        static AssetView from(Asset asset) {
            return new AssetView(asset.getId(), asset.getAssetKey(), asset.getOriginalName(),
                    asset.getMimeType(), asset.getSizeBytes(), asset.getProvider(), asset.getUrl(), asset.getVisibility(),
                    asset.getCreatedAt());
        }
    }

    public record AssetBinary(byte[] data, String mimeType, String name, Instant createdAt) {
    }
}

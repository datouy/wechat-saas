package com.linlituan.saas.content;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

@RestController
public class AssetController {
    private final AssetService service;

    public AssetController(AssetService service) {
        this.service = service;
    }

    @GetMapping("/api/admin/assets")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<AssetService.AssetView>> list() {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId()));
    }

    @PostMapping(value = "/api/admin/assets", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<AssetService.AssetView> upload(@RequestPart("file") MultipartFile file) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.upload(context.tenantId(), context.userId(), file));
    }

    @DeleteMapping("/api/admin/assets/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(TenantContext.require().tenantId(), id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/api/public/assets/{tenantId}/{key}")
    public ResponseEntity<byte[]> read(@PathVariable Long tenantId, @PathVariable String key) {
        AssetService.AssetBinary asset = service.read(tenantId, key);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(asset.mimeType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"asset\"")
                .body(asset.data());
    }
}

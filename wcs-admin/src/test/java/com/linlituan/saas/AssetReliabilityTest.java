package com.linlituan.saas;

import com.linlituan.saas.content.Asset;
import com.linlituan.saas.content.AssetRepository;
import com.linlituan.saas.content.AssetService;
import com.linlituan.saas.content.AssetStoragePort;
import com.linlituan.saas.inventory.TenantQuotaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AssetReliabilityTest {
    private final AssetRepository assets = mock(AssetRepository.class);
    private final AssetStoragePort storage = mock(AssetStoragePort.class);
    private final TenantQuotaService quotas = mock(TenantQuotaService.class);
    private final Environment environment = mock(Environment.class);
    private final AssetService service;

    AssetReliabilityTest() {
        when(environment.getProperty("app.storage.max-file-size-mb", Long.class, 8L)).thenReturn(8L);
        service = new AssetService(assets, storage, environment, quotas);
    }

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void databaseFailureRemovesUploadedObjectAfterRollback() {
        when(storage.write(anyLong(), anyString(), anyString(), anyLong(), any(InputStream.class)))
                .thenReturn(new AssetStoragePort.StoredAsset("https://example.test/asset.png"));
        when(assets.saveAndFlush(any(Asset.class))).thenThrow(new IllegalStateException("database unavailable"));
        TransactionSynchronizationManager.initSynchronization();

        assertThrows(com.linlituan.saas.common.ApiException.class, () -> service.upload(1L, 2L, image()));
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(storage).delete(eq(1L), anyString());
    }

    @Test
    void databaseDeleteRemovesObjectOnlyAfterCommit() {
        Asset asset = new Asset();
        asset.setTenantId(1L);
        asset.setAssetKey("asset.png");
        when(assets.findByIdAndTenantId(9L, 1L)).thenReturn(Optional.of(asset));
        TransactionSynchronizationManager.initSynchronization();

        service.delete(1L, 9L);
        verify(storage, never()).delete(anyLong(), anyString());
        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        synchronizations.forEach(item -> item.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        synchronizations.forEach(TransactionSynchronization::afterCommit);

        verify(storage).delete(1L, "asset.png");
    }

    @Test
    void rolledBackDeleteLeavesObjectInStorage() {
        Asset asset = new Asset();
        asset.setTenantId(1L);
        asset.setAssetKey("asset.png");
        when(assets.findByIdAndTenantId(9L, 1L)).thenReturn(Optional.of(asset));
        TransactionSynchronizationManager.initSynchronization();

        service.delete(1L, 9L);
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(storage, never()).delete(anyLong(), anyString());
    }

    private MockMultipartFile image() {
        return new MockMultipartFile("file", "image.png", "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a});
    }

    private void complete(int status) {
        TransactionSynchronizationManager.getSynchronizations().forEach(item -> item.afterCompletion(status));
    }
}

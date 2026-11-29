package com.linlituan.saas.content;

import java.io.InputStream;

public interface AssetStoragePort {
    String provider();
    StoredAsset write(Long tenantId, String key, String contentType, long size, InputStream input);
    byte[] read(Long tenantId, String key);
    void delete(Long tenantId, String key);

    record StoredAsset(String url) {
    }
}

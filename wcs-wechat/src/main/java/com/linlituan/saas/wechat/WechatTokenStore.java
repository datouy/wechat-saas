package com.linlituan.saas.wechat;

import java.time.Duration;

public interface WechatTokenStore {
    String get(Long tenantId);
    void put(Long tenantId, String token, Duration ttl);
    boolean tryLock(Long tenantId, String owner, Duration ttl);
    void unlock(Long tenantId, String owner);
}

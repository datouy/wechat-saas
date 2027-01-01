package com.linlituan.saas.common;

import java.util.List;

public record NotificationRequested(Long tenantId, Long memberId, String eventCode,
                                    String title, String content, String pagePath,
                                    List<String> channels, boolean marketing) {
    public NotificationRequested(Long tenantId, Long memberId, String eventCode,
                                 String title, String content, String pagePath,
                                 List<String> channels) {
        this(tenantId, memberId, eventCode, title, content, pagePath, channels,
                eventCode != null && eventCode.toLowerCase(java.util.Locale.ROOT).startsWith("marketing"));
    }
}

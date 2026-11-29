package com.linlituan.saas.common;

import java.util.List;

public record NotificationRequested(Long tenantId, Long memberId, String eventCode,
                                    String title, String content, String pagePath,
                                    List<String> channels) {
}

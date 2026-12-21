package com.linlituan.saas.auth;

import java.util.Locale;

/**
 * A small, dependency-free summary of the client that created a refresh session.
 * The raw user agent is retained for future auditing, while the label is what the
 * account security page shows to a merchant operator.
 */
public record ClientDeviceDescriptor(String label, String ipAddress, String userAgent) {
    public static ClientDeviceDescriptor of(String clientAddress, String rawUserAgent) {
        String ip = clean(clientAddress, 64);
        String ua = clean(rawUserAgent, 512);
        return new ClientDeviceDescriptor(deviceLabel(ua), ip, ua);
    }

    public static ClientDeviceDescriptor unknown() {
        return new ClientDeviceDescriptor("未知设备", null, null);
    }

    private static String deviceLabel(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) return "未知设备";
        String normalized = userAgent.toLowerCase(Locale.ROOT);
        String system;
        if (normalized.contains("harmonyos") || normalized.contains("openharmony")) {
            system = "鸿蒙";
        } else if (normalized.contains("iphone")) {
            system = "iPhone";
        } else if (normalized.contains("ipad")) {
            system = "iPad";
        } else if (normalized.contains("android")) {
            system = "Android";
        } else if (normalized.contains("windows")) {
            system = "Windows";
        } else if (normalized.contains("mac os") || normalized.contains("macintosh")) {
            system = "macOS";
        } else if (normalized.contains("linux")) {
            system = "Linux";
        } else {
            system = "其他设备";
        }

        String browser;
        if (normalized.contains("micromessenger")) {
            browser = "微信";
        } else if (normalized.contains("edg/")) {
            browser = "Edge";
        } else if (normalized.contains("firefox/")) {
            browser = "Firefox";
        } else if (normalized.contains("chrome/") || normalized.contains("crios/")) {
            browser = "Chrome";
        } else if (normalized.contains("safari/")) {
            browser = "Safari";
        } else {
            browser = "浏览器";
        }
        return system + " · " + browser;
    }

    private static String clean(String value, int max) {
        if (value == null) return null;
        String normalized = value.replaceAll("[\\p{Cntrl}]+", " ").trim();
        if (normalized.isEmpty()) return null;
        return normalized.substring(0, Math.min(max, normalized.length()));
    }
}

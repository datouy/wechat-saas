package com.linlituan.saas.wechat;

public interface SmsGateway {
    String send(String phone, String content);
}

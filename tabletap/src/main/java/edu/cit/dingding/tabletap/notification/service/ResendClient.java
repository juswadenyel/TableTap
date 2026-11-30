package edu.cit.dingding.tabletap.notification.service;

public interface ResendClient {
    void send(String to, String subject, String html);
}

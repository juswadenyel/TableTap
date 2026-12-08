package edu.cit.dingding.tabletap.payment.service;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
public class XenditPaymentConfiguration {
    @Bean
    RestClient.Builder xenditRestClientBuilder() {
        return RestClient.builder();
    }
}

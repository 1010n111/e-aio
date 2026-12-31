package com.eaio.portal.notify;

import com.eaio.portal.support.PortalProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotifyChannelConfig {

    @Bean("portalNotifySenderEMAIL")
    public NotifyChannelSender emailSender(PortalProperties properties) {
        return new HttpGatewaySender("EMAIL", properties.getNotify());
    }

    @Bean("portalNotifySenderSMS")
    public NotifyChannelSender smsSender(PortalProperties properties) {
        return new HttpGatewaySender("SMS", properties.getNotify());
    }

    @Bean("portalNotifySenderWECOM")
    public NotifyChannelSender wecomSender(PortalProperties properties) {
        return new HttpGatewaySender("WECOM", properties.getNotify());
    }

    @Bean("portalNotifySenderDINGTALK")
    public NotifyChannelSender dingtalkSender(PortalProperties properties) {
        return new HttpGatewaySender("DINGTALK", properties.getNotify());
    }
}

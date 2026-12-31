package com.eaio.portal.handover;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "eaio.portal.handover")
public class HandoverProperties {

    private int dueDays = 7;
}

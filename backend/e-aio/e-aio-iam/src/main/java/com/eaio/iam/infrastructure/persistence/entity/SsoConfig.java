package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.sso_config")
public class SsoConfig {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String code;
    private String name;
    private String protocol;
    private String issuerUri;
    private String clientId;
    private String clientSecretCipher;
    private String metadataXml;
    private String entityId;
    private String acsUrl;
    private String scopes;
    private String attributeMapping;
    private String domain;
    private Long orgId;
    private Boolean autoCreateUser;
    private Boolean enabled;
    private String kid;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

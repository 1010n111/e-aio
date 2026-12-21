package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.ldap_config")
public class LdapConfig {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String code;
    private String name;
    private String url;
    private String baseDn;
    private String bindDn;
    private String bindPasswordCipher;
    private String kid;
    private String userFilter;
    private String attributeMapping;
    private String syncMode;
    private String syncCron;
    private Boolean autoCreateUser;
    private Boolean enabled;
    private Instant lastSyncAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

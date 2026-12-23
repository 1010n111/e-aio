package com.eaio.mdm.domain.instance;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("eaio_mdm.md_instance_key")
public class MdInstanceKey {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long typeId;
    private Long instanceId;
    private String attrCode;
    private String valueNorm;
    private Instant createdAt;
}

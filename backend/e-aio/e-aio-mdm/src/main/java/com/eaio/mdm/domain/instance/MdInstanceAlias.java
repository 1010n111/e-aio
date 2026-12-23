package com.eaio.mdm.domain.instance;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("eaio_mdm.md_instance_alias")
public class MdInstanceAlias {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long oldInstanceId;
    private Long newInstanceId;
    private Instant mergedAt;
    private Long mergedBy;
    private String reason;
}

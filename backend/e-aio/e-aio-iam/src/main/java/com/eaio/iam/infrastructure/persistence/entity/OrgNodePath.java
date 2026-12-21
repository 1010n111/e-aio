package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("eaio_iam.org_node_path")
public class OrgNodePath {

    @TableId(value = "ancestor_id", type = IdType.INPUT)
    private Long ancestorId;
    private Long descendantId;
    private Integer depth;
}

package com.eaio.mdm.domain.event;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("eaio_mdm.md_distribution_cursor")
public class MdDistributionCursor {

    @TableId(type = IdType.INPUT)
    private Long id;

    private String targetCode;
    private Long lastFeedId;
    private Instant updatedAt;
}

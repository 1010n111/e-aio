package com.eaio.iam.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.iam.infrastructure.persistence.entity.PermissionSnapshot;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PermissionSnapshotMapper extends BaseMapper<PermissionSnapshot> {
}

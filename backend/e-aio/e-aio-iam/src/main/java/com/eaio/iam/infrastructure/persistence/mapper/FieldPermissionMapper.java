package com.eaio.iam.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.iam.infrastructure.persistence.entity.FieldPermission;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface FieldPermissionMapper extends BaseMapper<FieldPermission> {
}

package com.eaio.mdm.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
@InterceptorIgnore(dataPermission = "true")
public interface MdCodeSequenceMapper {

    @Select("INSERT INTO eaio_mdm.md_code_sequence (id, rule_id, period_key, current_value, created_at, updated_at) "
            + "VALUES (#{id}, #{ruleId}, #{periodKey}, #{seqStart}, now(), now()) "
            + "ON CONFLICT (rule_id, period_key) DO UPDATE SET "
            + "current_value = eaio_mdm.md_code_sequence.current_value + #{seqStep}, "
            + "version = eaio_mdm.md_code_sequence.version + 1, updated_at = now() "
            + "RETURNING current_value")
    Long nextValue(@Param("id") long id, @Param("ruleId") long ruleId, @Param("periodKey") String periodKey,
            @Param("seqStart") long seqStart, @Param("seqStep") int seqStep);
}

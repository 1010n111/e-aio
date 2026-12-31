package com.eaio.portal.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.portal.infrastructure.persistence.entity.PreferenceEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.stereotype.Repository;

@Mapper
@Repository("portalPreferenceMapper")
public interface PreferenceMapper extends BaseMapper<PreferenceEntity> {

    @Insert("INSERT INTO eaio_portal.preference "
            + "(id, user_id, pref_key, pref_value, created_at, created_by, updated_at, updated_by, version, deleted) "
            + "VALUES (#{id}, #{userId}, #{prefKey}, CAST(#{prefValue} AS jsonb), #{createdAt}, #{createdBy}, "
            + "#{updatedAt}, #{updatedBy}, #{version}, #{deleted}) "
            + "ON CONFLICT (user_id, pref_key) WHERE deleted = FALSE "
            + "DO UPDATE SET pref_value = EXCLUDED.pref_value, updated_at = EXCLUDED.updated_at, "
            + "updated_by = EXCLUDED.updated_by, version = eaio_portal.preference.version + 1")
    int upsert(PreferenceEntity entity);
}

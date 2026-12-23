package com.eaio.mdm.infrastructure.persistence.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MdQualityMapper {

    @Select("""
            <script>
            SELECT status, count(*) AS cnt
            FROM eaio_mdm.md_instance
            WHERE deleted = false AND type_id = #{typeId}
            <if test="orgId != null">
              AND (visibility = 'GLOBAL'
              <if test="subtreeIds != null and subtreeIds.size() > 0">
                OR (visibility = 'ORG' AND org_id IN
                <foreach collection="subtreeIds" item="v" open="(" separator="," close=")">#{v}</foreach>)
              </if>
              )
            </if>
            GROUP BY status
            </script>
            """)
    List<Map<String, Object>> statusCounts(@Param("typeId") long typeId, @Param("orgId") Long orgId,
            @Param("subtreeIds") List<Long> subtreeIds);

    @Select("""
            <script>
            SELECT count(*)
            FROM eaio_mdm.md_instance
            WHERE deleted = false AND type_id = #{typeId}
              AND status NOT IN ('ARCHIVED', 'MERGED')
              AND NOT jsonb_exists_all(attrs, ARRAY[
              <foreach collection="requiredKeys" item="v" separator=",">CAST(#{v} AS text)</foreach>
              ])
            <if test="orgId != null">
              AND (visibility = 'GLOBAL'
              <if test="subtreeIds != null and subtreeIds.size() > 0">
                OR (visibility = 'ORG' AND org_id IN
                <foreach collection="subtreeIds" item="v" open="(" separator="," close=")">#{v}</foreach>)
              </if>
              )
            </if>
            </script>
            """)
    long missingRequired(@Param("typeId") long typeId, @Param("orgId") Long orgId,
            @Param("subtreeIds") List<Long> subtreeIds, @Param("requiredKeys") List<String> requiredKeys);

    @Select("""
            <script>
            SELECT count(*) FROM (
              SELECT name_norm
              FROM eaio_mdm.md_instance
              WHERE deleted = false AND type_id = #{typeId}
                AND name_norm IS NOT NULL
                AND name_norm &lt;&gt; ''
                AND status IN ('DRAFT', 'PENDING', 'ACTIVE', 'DISABLED')
              <if test="orgId != null">
                AND (visibility = 'GLOBAL'
                <if test="subtreeIds != null and subtreeIds.size() > 0">
                  OR (visibility = 'ORG' AND org_id IN
                  <foreach collection="subtreeIds" item="v" open="(" separator="," close=")">#{v}</foreach>)
                </if>
                )
              </if>
              GROUP BY name_norm
              HAVING count(*) &gt; 1
            ) d
            </script>
            """)
    long duplicateGroups(@Param("typeId") long typeId, @Param("orgId") Long orgId,
            @Param("subtreeIds") List<Long> subtreeIds);
}

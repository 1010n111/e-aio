package com.eaio.audit.infrastructure.persistence.mapper;

import com.eaio.audit.infrastructure.persistence.entity.FinTrailEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface FinTrailMapper {
    @Insert("""
            INSERT INTO eaio_audit.audit_fin_trail
            (id, event_uid, chain_key, chain_seq, occurred_at, biz_type, biz_id, period, action,
             amount, currency, org_id, operator_id, operator_name, summary, detail, result,
             error_code, trace_id, source, prev_hash, row_hash, hash_algo, created_at, created_by)
            VALUES (#{id}, CAST(#{eventUid} AS uuid), #{chainKey}, #{chainSeq}, #{occurredAt}, #{bizType},
             #{bizId}, #{period}, #{action}, #{amount}, #{currency}, #{orgId}, #{operatorId},
             #{operatorName}, #{summary}, CAST(#{detail} AS jsonb), #{result}, #{errorCode}, #{traceId},
             #{source}, #{prevHash}, #{rowHash}, #{hashAlgo}, #{createdAt}, #{createdBy})
            """)
    int insert(FinTrailEntity entity);

    @Select("SELECT nextval('eaio_audit.audit_fin_seq')")
    long nextSequence();

    @Select("SELECT * FROM eaio_audit.audit_fin_trail WHERE chain_key = #{chainKey} ORDER BY chain_seq DESC LIMIT 1")
    FinTrailEntity findTail(@Param("chainKey") String chainKey);

    @Select("SELECT * FROM eaio_audit.audit_fin_trail WHERE event_uid = CAST(#{eventUid} AS uuid) LIMIT 1")
    FinTrailEntity findByEventUid(@Param("eventUid") UUID eventUid);

    @Select("SELECT * FROM eaio_audit.audit_fin_trail WHERE chain_key = #{chainKey} AND chain_seq = #{chainSeq}")
    FinTrailEntity findBySeq(@Param("chainKey") String chainKey, @Param("chainSeq") long chainSeq);

    @Select("""
            SELECT * FROM eaio_audit.audit_fin_trail
            WHERE chain_key = #{chainKey} AND chain_seq >= #{fromSeq} AND chain_seq <= #{toSeq}
            ORDER BY chain_seq ASC
            """)
    List<FinTrailEntity> findRange(@Param("chainKey") String chainKey, @Param("fromSeq") long fromSeq,
                                   @Param("toSeq") long toSeq);

    @Select("""
            <script>
            SELECT * FROM eaio_audit.audit_fin_trail
            WHERE occurred_at &gt;= #{from} AND occurred_at &lt; #{to}
            <if test="orgIds != null and orgIds.size() > 0">
              AND org_id IN <foreach collection="orgIds" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="operatorIds != null and operatorIds.size() > 0">
              AND operator_id IN <foreach collection="operatorIds" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="result != null and result != ''">AND result = #{result}</if>
            <if test="keyword != null and keyword != ''">
              AND (biz_id ILIKE CONCAT('%', #{keyword}, '%') OR summary ILIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY occurred_at DESC LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<FinTrailEntity> selectPage(@Param("from") Instant from, @Param("to") Instant to,
            @Param("orgIds") List<Long> orgIds, @Param("operatorIds") List<Long> operatorIds,
            @Param("result") String result, @Param("keyword") String keyword,
            @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(*) FROM eaio_audit.audit_fin_trail
            WHERE occurred_at &gt;= #{from} AND occurred_at &lt; #{to}
            <if test="orgIds != null and orgIds.size() > 0">
              AND org_id IN <foreach collection="orgIds" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="operatorIds != null and operatorIds.size() > 0">
              AND operator_id IN <foreach collection="operatorIds" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="result != null and result != ''">AND result = #{result}</if>
            <if test="keyword != null and keyword != ''">
              AND (biz_id ILIKE CONCAT('%', #{keyword}, '%') OR summary ILIKE CONCAT('%', #{keyword}, '%'))
            </if>
            </script>
            """)
    long countPage(@Param("from") Instant from, @Param("to") Instant to,
            @Param("orgIds") List<Long> orgIds, @Param("operatorIds") List<Long> operatorIds,
            @Param("result") String result, @Param("keyword") String keyword);
}

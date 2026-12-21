package com.eaio.audit.infrastructure.persistence.mapper;

import com.eaio.audit.infrastructure.persistence.entity.AuditEventEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AuditEventMapper {

    @Insert("""
            INSERT INTO eaio_audit.audit_event
            (id, event_uid, chain_key, chain_seq, occurred_at, operator_id, operator_name, org_id,
             module, action, object_type, object_id, summary, before_value, after_value, result,
             error_code, ip, user_agent, trace_id, request_path, duration_ms, idempotency_key,
             source, prev_hash, row_hash, hash_algo, created_at, created_by)
            VALUES (#{id}, CAST(#{eventUid} AS uuid), #{chainKey}, #{chainSeq}, #{occurredAt},
             #{operatorId}, #{operatorName}, #{orgId}, #{module}, #{action}, #{objectType}, #{objectId},
             #{summary}, CAST(#{beforeValue} AS jsonb), CAST(#{afterValue} AS jsonb), #{result},
             #{errorCode}, #{ip}, #{userAgent}, #{traceId}, #{requestPath}, #{durationMs},
             #{idempotencyKey}, #{source}, #{prevHash}, #{rowHash}, #{hashAlgo}, #{createdAt}, #{createdBy})
            """)
    int insert(AuditEventEntity entity);

    @Select("SELECT nextval('eaio_audit.audit_chain_seq')")
    long nextSequence();

    @Select("SELECT * FROM eaio_audit.audit_event WHERE chain_key = #{chainKey} ORDER BY chain_seq DESC LIMIT 1")
    AuditEventEntity findTail(@Param("chainKey") String chainKey);

    @Select("SELECT * FROM eaio_audit.audit_event WHERE event_uid = CAST(#{eventUid} AS uuid) LIMIT 1")
    AuditEventEntity findByEventUid(@Param("eventUid") UUID eventUid);

    @Select("SELECT * FROM eaio_audit.audit_event WHERE id = #{id} AND occurred_at = #{occurredAt}")
    AuditEventEntity findById(@Param("id") long id, @Param("occurredAt") Instant occurredAt);

    @Select("SELECT * FROM eaio_audit.audit_event WHERE chain_key = #{chainKey} AND chain_seq = #{chainSeq}")
    AuditEventEntity findBySeq(@Param("chainKey") String chainKey, @Param("chainSeq") long chainSeq);

    @Select("""
            SELECT * FROM eaio_audit.audit_event
            WHERE chain_key = #{chainKey} AND chain_seq >= #{fromSeq} AND chain_seq <= #{toSeq}
            ORDER BY chain_seq ASC
            """)
    List<AuditEventEntity> findRange(@Param("chainKey") String chainKey, @Param("fromSeq") long fromSeq,
                                     @Param("toSeq") long toSeq);

    @Select("""
            SELECT count(*) FROM eaio_audit.audit_event
            WHERE chain_key = #{chainKey} AND chain_seq >= #{fromSeq} AND chain_seq <= #{toSeq}
            """)
    long countRange(@Param("chainKey") String chainKey, @Param("fromSeq") long fromSeq,
                    @Param("toSeq") long toSeq);

    @Select("SELECT * FROM eaio_audit.audit_event WHERE chain_key = #{chainKey} ORDER BY chain_seq DESC LIMIT 1")
    AuditEventEntity findTailUnlocked(@Param("chainKey") String chainKey);

    @Select("""
            <script>
            SELECT * FROM eaio_audit.audit_event
            WHERE occurred_at &gt;= #{from} AND occurred_at &lt; #{to}
            <if test="operatorIds != null and operatorIds.size() > 0">
              AND operator_id IN <foreach collection="operatorIds" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="orgIds != null and orgIds.size() > 0">
              AND org_id IN <foreach collection="orgIds" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="modules != null and modules.size() > 0">
              AND module IN <foreach collection="modules" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="actions != null and actions.size() > 0">
              AND action IN <foreach collection="actions" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="objectType != null and objectType != ''">AND object_type = #{objectType}</if>
            <if test="objectId != null and objectId != ''">AND object_id = #{objectId}</if>
            <if test="result != null and result != ''">AND result = #{result}</if>
            <if test="traceId != null and traceId != ''">AND trace_id = #{traceId}</if>
            <if test="idempotencyKey != null and idempotencyKey != ''">AND idempotency_key = #{idempotencyKey}</if>
            <if test="keyword != null and keyword != ''">
              AND (summary ILIKE CONCAT('%', #{keyword}, '%') OR object_id ILIKE CONCAT('%', #{keyword}, '%')
                   OR operator_name ILIKE CONCAT('%', #{keyword}, '%') OR trace_id = #{keyword})
            </if>
            <if test="chainKey != null and chainKey != ''">AND chain_key = #{chainKey}</if>
            <if test="chainFromSeq != null">AND chain_seq &gt;= #{chainFromSeq}</if>
            <if test="chainToSeq != null">AND chain_seq &lt;= #{chainToSeq}</if>
            ORDER BY
            <choose>
              <when test="sortBy == 'operator_id'">operator_id</when>
              <when test="sortBy == 'chain_seq'">chain_seq</when>
              <otherwise>occurred_at</otherwise>
            </choose>
            <choose><when test="sortOrder == 'ASC'">ASC</when><otherwise>DESC</otherwise></choose>
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<AuditEventEntity> selectPage(@Param("from") Instant from, @Param("to") Instant to,
            @Param("operatorIds") List<Long> operatorIds, @Param("orgIds") List<Long> orgIds,
            @Param("modules") List<String> modules, @Param("actions") List<String> actions,
            @Param("objectType") String objectType, @Param("objectId") String objectId,
            @Param("result") String result, @Param("traceId") String traceId,
            @Param("idempotencyKey") String idempotencyKey, @Param("keyword") String keyword,
            @Param("chainKey") String chainKey, @Param("chainFromSeq") Long chainFromSeq,
            @Param("chainToSeq") Long chainToSeq, @Param("sortBy") String sortBy,
            @Param("sortOrder") String sortOrder, @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(*) FROM eaio_audit.audit_event
            WHERE occurred_at &gt;= #{from} AND occurred_at &lt; #{to}
            <if test="operatorIds != null and operatorIds.size() > 0">
              AND operator_id IN <foreach collection="operatorIds" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="orgIds != null and orgIds.size() > 0">
              AND org_id IN <foreach collection="orgIds" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="modules != null and modules.size() > 0">
              AND module IN <foreach collection="modules" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="actions != null and actions.size() > 0">
              AND action IN <foreach collection="actions" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="objectType != null and objectType != ''">AND object_type = #{objectType}</if>
            <if test="objectId != null and objectId != ''">AND object_id = #{objectId}</if>
            <if test="result != null and result != ''">AND result = #{result}</if>
            <if test="traceId != null and traceId != ''">AND trace_id = #{traceId}</if>
            <if test="idempotencyKey != null and idempotencyKey != ''">AND idempotency_key = #{idempotencyKey}</if>
            <if test="keyword != null and keyword != ''">
              AND (summary ILIKE CONCAT('%', #{keyword}, '%') OR object_id ILIKE CONCAT('%', #{keyword}, '%')
                   OR operator_name ILIKE CONCAT('%', #{keyword}, '%') OR trace_id = #{keyword})
            </if>
            <if test="chainKey != null and chainKey != ''">AND chain_key = #{chainKey}</if>
            <if test="chainFromSeq != null">AND chain_seq &gt;= #{chainFromSeq}</if>
            <if test="chainToSeq != null">AND chain_seq &lt;= #{chainToSeq}</if>
            </script>
            """)
    long countPage(@Param("from") Instant from, @Param("to") Instant to,
            @Param("operatorIds") List<Long> operatorIds, @Param("orgIds") List<Long> orgIds,
            @Param("modules") List<String> modules, @Param("actions") List<String> actions,
            @Param("objectType") String objectType, @Param("objectId") String objectId,
            @Param("result") String result, @Param("traceId") String traceId,
            @Param("idempotencyKey") String idempotencyKey, @Param("keyword") String keyword,
            @Param("chainKey") String chainKey, @Param("chainFromSeq") Long chainFromSeq,
            @Param("chainToSeq") Long chainToSeq);

    @Select("""
            <script>
            SELECT
            <choose>
              <when test="groupBy == 'MODULE'">module</when>
              <when test="groupBy == 'ACTION'">action</when>
              <when test="groupBy == 'OPERATOR'">CAST(operator_id AS text)</when>
              <when test="groupBy == 'ORG'">CAST(org_id AS text)</when>
              <otherwise>to_char(occurred_at AT TIME ZONE 'UTC', 'YYYY-MM-DD')</otherwise>
            </choose> AS stat_key,
            count(*) AS total,
            sum(CASE WHEN result = 'FAILURE' THEN 1 ELSE 0 END) AS failures
            FROM eaio_audit.audit_event
            WHERE occurred_at &gt;= #{from} AND occurred_at &lt; #{to}
            <if test="orgIds != null and orgIds.size() > 0">
              AND org_id IN <foreach collection="orgIds" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="modules != null and modules.size() > 0">
              AND module IN <foreach collection="modules" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            <if test="actions != null and actions.size() > 0">
              AND action IN <foreach collection="actions" item="v" open="(" separator="," close=")">#{v}</foreach>
            </if>
            GROUP BY stat_key ORDER BY total DESC
            </script>
            """)
    List<java.util.Map<String, Object>> stats(@Param("from") Instant from, @Param("to") Instant to,
            @Param("groupBy") String groupBy, @Param("orgIds") List<Long> orgIds,
            @Param("modules") List<String> modules, @Param("actions") List<String> actions);
}

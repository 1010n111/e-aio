package com.eaio.audit.infrastructure.persistence.mapper;

import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AuditAlertMapper {
    @Insert("""
            INSERT INTO eaio_audit.audit_alert
            (id, rule_code, level, fingerprint, subject_key, chain_key, event_uid, window_start,
             hit_value, detail, notify_channel, notify_status, notify_attempts, notify_error,
             ack_status, ack_by, ack_at, created_at, created_by)
            VALUES (#{id}, #{ruleCode}, #{level}, #{fingerprint}, #{subjectKey}, #{chainKey},
             CAST(#{eventUid} AS uuid), #{windowStart}, #{hitValue}, #{detail}, #{notifyChannel},
             #{notifyStatus}, COALESCE(#{notifyAttempts}, 0), #{notifyError}, #{ackStatus}, #{ackBy}, #{ackAt},
             #{createdAt}, #{createdBy})
            ON CONFLICT (fingerprint) DO NOTHING
            """)
    int insertIfAbsent(AlertEntity entity);

    @Select("SELECT * FROM eaio_audit.audit_alert WHERE id = #{id}")
    AlertEntity findById(@Param("id") long id);

    @Update("UPDATE eaio_audit.audit_alert SET ack_status = 'ACKED', ack_by = #{ackBy}, ack_at = now() WHERE id = #{id}")
    int ack(@Param("id") long id, @Param("ackBy") Long ackBy);

    @Select("""
            SELECT * FROM eaio_audit.audit_alert
            WHERE ack_status = 'OPEN' AND created_at <= #{cutoff}
            ORDER BY created_at ASC LIMIT #{limit}
            """)
    List<AlertEntity> selectOpenForEscalation(@Param("cutoff") Instant cutoff, @Param("limit") int limit);

    @Update("""
            UPDATE eaio_audit.audit_alert
            SET ack_status = 'ESCALATED', ack_at = #{now}
            WHERE id = #{id} AND ack_status = 'OPEN'
            """)
    int escalate(@Param("id") long id, @Param("now") Instant now);

    @Select("""
            <script>
            SELECT * FROM eaio_audit.audit_alert
            WHERE created_at &gt;= #{from} AND created_at &lt; #{to}
            <if test="ruleCode != null and ruleCode != ''">AND rule_code = #{ruleCode}</if>
            <if test="ackStatus != null and ackStatus != ''">AND ack_status = #{ackStatus}</if>
            ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<AlertEntity> selectPage(@Param("from") Instant from, @Param("to") Instant to,
            @Param("ruleCode") String ruleCode, @Param("ackStatus") String ackStatus,
            @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(*) FROM eaio_audit.audit_alert
            WHERE created_at &gt;= #{from} AND created_at &lt; #{to}
            <if test="ruleCode != null and ruleCode != ''">AND rule_code = #{ruleCode}</if>
            <if test="ackStatus != null and ackStatus != ''">AND ack_status = #{ackStatus}</if>
            </script>
            """)
    long countPage(@Param("from") Instant from, @Param("to") Instant to,
            @Param("ruleCode") String ruleCode, @Param("ackStatus") String ackStatus);
}

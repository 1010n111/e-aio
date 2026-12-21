package com.eaio.audit.infrastructure.persistence.mapper;

import com.eaio.audit.infrastructure.persistence.entity.LoginLogEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface LoginLogMapper {
    @Insert("""
            INSERT INTO eaio_audit.audit_login_log
            (id, event_uid, chain_key, chain_seq, occurred_at, username, user_id, login_type, result,
             fail_reason, ip, device, session_id, trace_id, user_agent, prev_hash, row_hash, hash_algo,
             created_at, created_by)
            VALUES (#{id}, CAST(#{eventUid} AS uuid), #{chainKey}, #{chainSeq}, #{occurredAt}, #{username},
             #{userId}, #{loginType}, #{result}, #{failReason}, #{ip}, #{device}, #{sessionId}, #{traceId},
             #{userAgent}, #{prevHash}, #{rowHash}, #{hashAlgo}, #{createdAt}, #{createdBy})
            """)
    int insert(LoginLogEntity entity);

    @Select("SELECT nextval('eaio_audit.audit_login_seq')")
    long nextSequence();

    @Select("SELECT * FROM eaio_audit.audit_login_log WHERE chain_key = #{chainKey} ORDER BY chain_seq DESC LIMIT 1")
    LoginLogEntity findTail(@Param("chainKey") String chainKey);

    @Select("SELECT * FROM eaio_audit.audit_login_log WHERE event_uid = CAST(#{eventUid} AS uuid) LIMIT 1")
    LoginLogEntity findByEventUid(@Param("eventUid") UUID eventUid);

    @Select("SELECT * FROM eaio_audit.audit_login_log WHERE chain_key = #{chainKey} AND chain_seq = #{chainSeq}")
    LoginLogEntity findBySeq(@Param("chainKey") String chainKey, @Param("chainSeq") long chainSeq);

    @Select("""
            SELECT * FROM eaio_audit.audit_login_log
            WHERE chain_key = #{chainKey} AND chain_seq >= #{fromSeq} AND chain_seq <= #{toSeq}
            ORDER BY chain_seq ASC
            """)
    List<LoginLogEntity> findRange(@Param("chainKey") String chainKey, @Param("fromSeq") long fromSeq,
                                   @Param("toSeq") long toSeq);

    @Select("""
            <script>
            SELECT * FROM eaio_audit.audit_login_log
            WHERE occurred_at &gt;= #{from} AND occurred_at &lt; #{to}
            <if test="userId != null">AND user_id = #{userId}</if>
            <if test="result != null and result != ''">AND result = #{result}</if>
            <if test="keyword != null and keyword != ''">AND (username ILIKE CONCAT('%', #{keyword}, '%') OR ip = #{keyword})</if>
            ORDER BY occurred_at DESC LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<LoginLogEntity> selectPage(@Param("from") Instant from, @Param("to") Instant to,
            @Param("userId") Long userId, @Param("result") String result, @Param("keyword") String keyword,
            @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(*) FROM eaio_audit.audit_login_log
            WHERE occurred_at &gt;= #{from} AND occurred_at &lt; #{to}
            <if test="userId != null">AND user_id = #{userId}</if>
            <if test="result != null and result != ''">AND result = #{result}</if>
            <if test="keyword != null and keyword != ''">AND (username ILIKE CONCAT('%', #{keyword}, '%') OR ip = #{keyword})</if>
            </script>
            """)
    long countPage(@Param("from") Instant from, @Param("to") Instant to,
            @Param("userId") Long userId, @Param("result") String result, @Param("keyword") String keyword);
}

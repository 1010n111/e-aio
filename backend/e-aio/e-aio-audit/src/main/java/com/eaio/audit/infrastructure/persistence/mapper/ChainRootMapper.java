package com.eaio.audit.infrastructure.persistence.mapper;

import com.eaio.audit.infrastructure.persistence.entity.ChainRootEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ChainRootMapper {
    @Insert("""
            INSERT INTO eaio_audit.audit_chain_root
            (id, chain_key, from_seq, to_seq, root_hash, computed_at, row_count, verified,
             mismatch_seq, mismatch_type, elapsed_ms, job_run_id, created_at, created_by)
            VALUES (#{id}, #{chainKey}, #{fromSeq}, #{toSeq}, #{rootHash}, #{computedAt}, #{rowCount},
             #{verified}, #{mismatchSeq}, #{mismatchType}, #{elapsedMs}, #{jobRunId}, #{createdAt}, #{createdBy})
            """)
    int insert(ChainRootEntity entity);

    @Select("""
            SELECT * FROM eaio_audit.audit_chain_root
            WHERE chain_key = #{chainKey} ORDER BY computed_at DESC, to_seq DESC LIMIT 1
            """)
    ChainRootEntity findLatest(@Param("chainKey") String chainKey);

    @Select("""
            SELECT * FROM eaio_audit.audit_chain_root
            WHERE chain_key = #{chainKey} AND verified = TRUE
            ORDER BY to_seq DESC LIMIT 1
            """)
    ChainRootEntity findLatestVerified(@Param("chainKey") String chainKey);

    @Select("""
            SELECT * FROM eaio_audit.audit_chain_root
            WHERE chain_key = #{chainKey} AND to_seq < #{fromSeq} ORDER BY to_seq DESC LIMIT 1
            """)
    ChainRootEntity findPreviousRoot(@Param("chainKey") String chainKey, @Param("fromSeq") long fromSeq);
}

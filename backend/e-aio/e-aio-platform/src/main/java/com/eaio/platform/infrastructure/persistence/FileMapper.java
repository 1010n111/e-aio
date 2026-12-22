package com.eaio.platform.infrastructure.persistence;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.platform.domain.file.FileMetaFile;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface FileMapper extends BaseMapper<FileMetaFile> {

    @Select("""
            SELECT f.* FROM eaio_platform.file f
            WHERE f.deleted = false AND f.created_at < #{before}
              AND NOT EXISTS (SELECT 1 FROM eaio_platform.file_binding b WHERE b.file_id = f.id)
            ORDER BY f.created_at
            LIMIT #{limit}
            """)
    List<FileMetaFile> selectUnboundBefore(@Param("before") Instant before, @Param("limit") int limit);

    @Select("""
            SELECT f.* FROM eaio_platform.file f
            WHERE f.deleted = true AND f.updated_at IS NOT NULL AND f.updated_at < #{before}
            ORDER BY f.updated_at
            LIMIT #{limit}
            """)
    List<FileMetaFile> selectPurgeableBefore(@Param("before") Instant before, @Param("limit") int limit);

    @Delete("DELETE FROM eaio_platform.file WHERE id = #{id} AND deleted = true")
    int purgeById(@Param("id") long id);

    @Select("""
            SELECT count(*) FROM eaio_platform.file_binding b WHERE b.file_id = #{fileId}
            """)
    long countActiveBindings(@Param("fileId") long fileId);
}

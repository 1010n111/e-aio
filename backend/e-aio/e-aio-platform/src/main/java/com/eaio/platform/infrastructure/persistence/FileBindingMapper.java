package com.eaio.platform.infrastructure.persistence;

import java.util.Collection;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.platform.domain.file.FileBinding;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface FileBindingMapper extends BaseMapper<FileBinding> {

    @Insert("""
            INSERT INTO eaio_platform.file_binding (id, file_id, biz_type, biz_id, created_at, created_by)
            VALUES (#{id}, #{fileId}, #{bizType}, #{bizId}, #{createdAt}, #{createdBy})
            ON CONFLICT DO NOTHING
            """)
    int bindIfAbsent(@Param("id") long id, @Param("fileId") long fileId, @Param("bizType") String bizType,
            @Param("bizId") long bizId, @Param("createdAt") java.time.Instant createdAt,
            @Param("createdBy") Long createdBy);

    @Select("""
            <script>
            SELECT b.file_id FROM eaio_platform.file_binding b
            WHERE b.biz_type = #{bizType} AND b.biz_id = #{bizId}
              AND b.file_id IN
            <foreach item="id" collection="fileIds" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<Long> selectBoundFileIds(@Param("bizType") String bizType, @Param("bizId") long bizId,
            @Param("fileIds") Collection<Long> fileIds);

    @Select("""
            SELECT b.file_id FROM eaio_platform.file_binding b
            WHERE b.biz_type = #{bizType} AND b.biz_id = #{bizId}
            ORDER BY b.created_at, b.id
            """)
    List<Long> selectFileIdsByBiz(@Param("bizType") String bizType, @Param("bizId") long bizId);

    @Update("""
            <script>
            DELETE FROM eaio_platform.file_binding WHERE file_id IN
            <foreach item="id" collection="fileIds" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    int purgeByFileIds(@Param("fileIds") Collection<Long> fileIds);
}

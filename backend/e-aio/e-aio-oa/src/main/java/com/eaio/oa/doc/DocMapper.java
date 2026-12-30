package com.eaio.oa.doc;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface DocMapper extends BaseMapper<Doc> {

    @Select("SELECT * FROM eaio_oa.doc WHERE id = #{id}")
    Doc selectByIdIncludeDeleted(@Param("id") Long id);

    @Select("SELECT * FROM eaio_oa.doc WHERE deleted = TRUE AND status = 'DELETED' "
            + "AND owner_id = #{userId} ORDER BY updated_at DESC, id DESC")
    List<Doc> selectDeletedByOwner(@Param("userId") long userId);

    @Update("UPDATE eaio_oa.doc SET status = 'DELETED', deleted = TRUE, updated_at = #{now}, "
            + "updated_by = #{userId} WHERE id = #{id} AND deleted = FALSE")
    int softDelete(@Param("id") Long id, @Param("userId") long userId, @Param("now") Instant now);
}

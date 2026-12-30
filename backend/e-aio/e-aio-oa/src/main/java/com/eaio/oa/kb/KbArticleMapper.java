package com.eaio.oa.kb;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface KbArticleMapper extends BaseMapper<KbArticle> {

    @Update("UPDATE eaio_oa.kb_article SET view_count = view_count + 1, updated_at = now()"
            + " WHERE id = #{id} AND deleted = FALSE")
    int incrementViewCount(@Param("id") Long id);
}

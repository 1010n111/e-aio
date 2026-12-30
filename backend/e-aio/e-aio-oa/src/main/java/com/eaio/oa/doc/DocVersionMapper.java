package com.eaio.oa.doc;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DocVersionMapper extends BaseMapper<DocVersion> {

    @Select("SELECT COALESCE(MAX(version_no), 0) FROM eaio_oa.doc_version "
            + "WHERE doc_id = #{docId} AND deleted = FALSE")
    int selectMaxVersionNo(@Param("docId") Long docId);

    @Select("SELECT * FROM eaio_oa.doc_version WHERE doc_id = #{docId} AND deleted = FALSE "
            + "ORDER BY version_no DESC, id DESC")
    List<DocVersion> selectByDocIdDesc(@Param("docId") Long docId);

    @Delete("DELETE FROM eaio_oa.doc_version WHERE id IN ("
            + "SELECT id FROM eaio_oa.doc_version WHERE doc_id = #{docId} AND deleted = FALSE "
            + "ORDER BY version_no DESC, id DESC OFFSET #{keep})")
    int deleteOldestBeyond(@Param("docId") Long docId, @Param("keep") int keep);
}

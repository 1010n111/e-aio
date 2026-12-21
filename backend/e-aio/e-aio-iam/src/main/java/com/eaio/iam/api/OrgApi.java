package com.eaio.iam.api;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.OrgMoveCmd;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.OrgQuery;
import com.eaio.iam.api.dto.OrgSaveCmd;
import com.eaio.iam.api.dto.OrgTreeDTO;

import java.util.List;
import java.util.Optional;

public interface OrgApi {
    Optional<OrgNodeDTO> get(long nodeId);
    OrgTreeDTO tree(Long rootId, int depth);
    List<OrgNodeDTO> children(long nodeId);
    List<OrgNodeDTO> descendants(long nodeId);
    List<Long> subtreeIds(long nodeId);
    String pathOf(long nodeId);
    PageResult<OrgNodeDTO> getPage(OrgQuery query);
    long add(OrgSaveCmd cmd);
    void up(OrgSaveCmd cmd);
    void move(OrgMoveCmd cmd);
    void del(long nodeId);
}

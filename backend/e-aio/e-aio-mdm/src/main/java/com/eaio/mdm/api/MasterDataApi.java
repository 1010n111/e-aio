package com.eaio.mdm.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.eaio.common.api.PageResult;
import com.eaio.mdm.api.dto.DuplicateCandidateDTO;
import com.eaio.mdm.api.dto.DuplicateDetectCmd;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataHistoryDTO;
import com.eaio.mdm.api.dto.MasterDataMergeCmd;
import com.eaio.mdm.api.dto.MasterDataMergeResultDTO;
import com.eaio.mdm.api.dto.MasterDataQuery;
import com.eaio.mdm.api.dto.MasterDataUpdateCmd;
import com.eaio.mdm.api.dto.MasterDataUpdateResultDTO;

public interface MasterDataApi {

    Optional<MasterDataDTO> getActive(Long orgId, String typeCode, Long instanceId);

    Optional<MasterDataDTO> getActiveByCode(Long orgId, String typeCode, String code);

    List<MasterDataDTO> batchGetActive(Long orgId, String typeCode, Collection<Long> instanceIds);

    List<MasterDataDTO> listActive(Long orgId, String typeCode);

    MasterDataDTO get(Long orgId, Long instanceId);

    PageResult<MasterDataDTO> getPage(Long orgId, MasterDataQuery query);

    MasterDataDTO create(MasterDataCreateCmd cmd);

    MasterDataUpdateResultDTO update(MasterDataUpdateCmd cmd);

    void delete(Long instanceId);

    MasterDataDTO submit(Long instanceId, String comment);

    MasterDataDTO disable(Long instanceId, String reason);

    MasterDataDTO enable(Long instanceId);

    MasterDataDTO archive(Long instanceId, String reason);

    List<MasterDataHistoryDTO> history(Long orgId, Long instanceId);

    MasterDataMergeResultDTO merge(MasterDataMergeCmd cmd);

    List<DuplicateCandidateDTO> detectDuplicates(Long orgId, DuplicateDetectCmd cmd);
}

package com.eaio.audit.api;

import com.eaio.audit.api.dto.ChainRootDTO;
import com.eaio.audit.api.dto.ChainVerifyCmd;
import com.eaio.audit.api.dto.ChainVerifyResultDTO;
import com.eaio.audit.api.dto.ProofExportCmd;

public interface AuditChainApi {
    ChainVerifyResultDTO verify(ChainVerifyCmd cmd);
    ChainRootDTO latestRoot(String chainKey);
    String exportProof(ProofExportCmd cmd);
}

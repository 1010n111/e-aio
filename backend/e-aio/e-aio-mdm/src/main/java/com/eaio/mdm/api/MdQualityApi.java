package com.eaio.mdm.api;

import com.eaio.mdm.api.dto.MdQualityReportDTO;

public interface MdQualityApi {

    MdQualityReportDTO qualityReport(String typeCode, Long orgId);
}

package com.eaio.mdm.api;

import com.eaio.mdm.api.dto.MdChangeFeedAckCmd;
import com.eaio.mdm.api.dto.MdChangeFeedPageDTO;
import com.eaio.mdm.api.dto.MdChangeFeedQuery;

public interface MdDistributionApi {

    MdChangeFeedPageDTO pull(MdChangeFeedQuery query);

    void ack(MdChangeFeedAckCmd cmd);
}

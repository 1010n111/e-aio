package com.eaio.platform.api;

import com.eaio.platform.api.dto.JobContext;

public interface JobHandler {

    String code();

    void execute(JobContext ctx);
}

package com.eaio.arch.probes.audit;

public interface AuditAppendOnlyProbe {

    int updateById(long id);

    int deleteById(long id);

    int remove(long id);

    int truncate();
}

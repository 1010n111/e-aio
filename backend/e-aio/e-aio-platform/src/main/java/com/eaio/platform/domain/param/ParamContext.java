package com.eaio.platform.domain.param;

public record ParamContext(long orgId, long userId) {

    public static ParamContext systemOnly() {
        return new ParamContext(0L, 0L);
    }

    public boolean owns(ParamLevel level, long ownerId) {
        return switch (level) {
            case SYSTEM -> ownerId == 0L;
            case ORG -> orgId > 0L && ownerId == orgId;
            case USER -> userId > 0L && ownerId == userId;
        };
    }
}

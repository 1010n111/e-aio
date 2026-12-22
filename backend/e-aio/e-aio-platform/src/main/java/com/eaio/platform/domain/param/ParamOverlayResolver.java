package com.eaio.platform.domain.param;

import java.util.List;
import java.util.Optional;

public final class ParamOverlayResolver {

    private ParamOverlayResolver() {
    }

    public static Optional<ParamItem> effective(List<ParamItem> candidates, ParamContext context) {
        if (candidates == null || candidates.isEmpty()) {
            return Optional.empty();
        }
        ParamItem winner = null;
        ParamLevel winnerLevel = null;
        for (ParamItem candidate : candidates) {
            ParamLevel level = ParamLevel.fromName(candidate.getParamLevel());
            if (!context.owns(level, candidate.getOwnerId())) {
                continue;
            }
            if (winnerLevel == null || level.priority() > winnerLevel.priority()) {
                winner = candidate;
                winnerLevel = level;
            }
        }
        return Optional.ofNullable(winner);
    }

    public static String effectiveLevel(List<ParamItem> candidates, ParamContext context) {
        return effective(candidates, context).map(ParamItem::getParamLevel).orElse(null);
    }
}

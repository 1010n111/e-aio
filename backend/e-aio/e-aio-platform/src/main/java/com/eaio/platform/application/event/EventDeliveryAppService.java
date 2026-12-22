package com.eaio.platform.application.event;

import java.time.Instant;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.dto.EventDeliveryDTO;
import com.eaio.platform.api.dto.EventDeliveryQuery;
import com.eaio.platform.application.param.ParamContextProvider;
import com.eaio.platform.domain.event.EventDelivery;
import com.eaio.platform.domain.event.EventDeliveryStatus;
import com.eaio.platform.infrastructure.persistence.EventDeliveryStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventDeliveryAppService {

    private static final Logger log = LoggerFactory.getLogger(EventDeliveryAppService.class);

    private final EventDeliveryStore deliveries;
    private final EventDeliveryDtoMapper dtoMapper;
    private final ParamContextProvider contexts;

    public EventDeliveryAppService(EventDeliveryStore deliveries, EventDeliveryDtoMapper dtoMapper,
            ParamContextProvider contexts) {
        this.deliveries = deliveries;
        this.dtoMapper = dtoMapper;
        this.contexts = contexts;
    }

    public PageResult<EventDeliveryDTO> page(EventDeliveryQuery query) {
        IPage<EventDelivery> page = deliveries.page(query);
        return PageResult.from(page.getCurrent(), page.getSize(), page.getTotal(),
                page.getRecords().stream().map(dtoMapper::toDto).toList());
    }

    public EventDeliveryDTO byEventId(String eventId) {
        return dtoMapper.toDto(requireRow(eventId));
    }

    @Transactional
    public EventDeliveryDTO replay(String eventId) {
        EventDelivery row = requireRow(eventId);
        if (!EventDeliveryStatus.DEAD.name().equals(row.getStatus())) {
            throw new BusinessException(PlatformErrorCode.EVENT_REPLAY_NOT_ALLOWED,
                    "该事件状态不允许重放：" + row.getStatus() + "（只有 DEAD 死信可以人工重放）eventId=" + eventId);
        }
        long operator = contexts.current().userId();
        String note = "人工重放：operator=" + operator + " at=" + Instant.now();
        if (!deliveries.markReplay(eventId, note, operator)) {
            throw new BusinessException(PlatformErrorCode.EVENT_REPLAY_NOT_ALLOWED,
                    "该事件状态已变化，重放未生效（可能已被他人重放）：eventId=" + eventId);
        }
        EventDelivery updated = requireRow(eventId);
        log.info("事件已人工重放（回 RETRYING，等待 platform.event.retry 重投）：eventId={} operator={}", eventId,
                operator);
        return dtoMapper.toDto(updated);
    }


    private EventDelivery requireRow(String eventId) {
        if (eventId == null || eventId.isBlank()) {
            throw new BusinessException(PlatformErrorCode.EVENT_DELIVERY_NOT_FOUND, "eventId 不能为空");
        }
        EventDelivery row = deliveries.rowByEventId(eventId.trim());
        if (row == null) {
            throw new BusinessException(PlatformErrorCode.EVENT_DELIVERY_NOT_FOUND,
                    "事件投递记录不存在：eventId=" + eventId);
        }
        return row;
    }
}

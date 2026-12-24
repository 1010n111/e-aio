package com.eaio.mdm.api.dto;

public record MasterDataUpdateResultDTO(Long changeId, boolean applied, int version) {
}

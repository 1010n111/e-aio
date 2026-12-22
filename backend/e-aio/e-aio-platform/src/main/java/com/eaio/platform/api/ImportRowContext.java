package com.eaio.platform.api;

public record ImportRowContext(String taskId, long rowNum, boolean cancelled) {
}

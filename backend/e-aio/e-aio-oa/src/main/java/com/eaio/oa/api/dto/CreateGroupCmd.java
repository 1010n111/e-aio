package com.eaio.oa.api.dto;
import java.util.List;


public record CreateGroupCmd(String name, List<Long> memberIds) {
}

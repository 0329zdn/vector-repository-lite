package io.github.halcyonsong.knowledge.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum KnowledgeBaseStatusEnum {

    BUILDING("building"),
    READY("ready"),
    FAILED("failed");

    private final String value;
}

package com.example.advancereport.AdvanceReport.responseRequest;

import java.util.Map;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GraphData {
    private Map<String, Long> statusCount;         // {"READ_BY_RECIPIENT": 1, "SUBMITTED": 1, "DELETED": 2}
    private Map<String, Long> messageTypeCount;    // {"REACTION": 1, "TEXT": 3}
}
package com.example.advancereport.AdvanceReport.responseRequest;



import java.util.List;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MessageReportResponse {

    private List<MessageItem> data;           // messages ka array

    private int currentPage;
    private int totalPages;
    private long totalItems;

    private GraphData graphData;              // summary wala part
}
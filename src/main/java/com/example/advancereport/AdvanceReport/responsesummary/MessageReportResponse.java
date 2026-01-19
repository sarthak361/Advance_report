package com.example.advancereport.AdvanceReport.responsesummary;



import java.util.List;

import com.example.advancereport.AdvanceReport.responseRequest.GraphData;
import com.example.advancereport.AdvanceReport.responseRequest.MessageItem;


import lombok.Data;

@Data

public class MessageReportResponse {

    public MessageReportResponse() {
	
	}

	private List<MessageItem> data;           

    private int currentPage;
    private int totalPages;
    private long totalItems;

    private GraphData graphData;              

	

	
}
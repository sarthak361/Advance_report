package com.example.advancereport.AdvanceReport.responsesummary;



import com.example.advancereport.AdvanceReport.responseRequest.GraphData;


import lombok.Data;

@Data

public class MessageReportSummaryResponse {
    public MessageReportSummaryResponse() {
		// TODO Auto-generated constructor stub
	}

	private long submitted;
    private long rejected;
    private long failed;
    private long noneResponding;
    private long delivered;
    private long readByRecipient;
    private long edited;
    private long deleted;
    private long reactionAdded;
    private long contentViewed;
    private long inProcessing;
    private long others;

 
 // Pagination fields
    private int currentPage;
    private int totalPages;
    private long totalItems;

    // Graph (same as detailed)
    private GraphData graphData;
}

package com.example.advancereport.AdvanceReport.responseRequest;

import lombok.Data;

@Data
public class SummaryRequest {
	
	   private String clientId;

	    private String startDate;
	    private String endDate;

	    private String msgId;
	    private String destinationNo;
	    private String status;

	    private Integer pageNo;
	    private Integer pageSize;


	    private boolean firstTime = false;
	    private long totalCount = 0;

	    private String search;

	 

}

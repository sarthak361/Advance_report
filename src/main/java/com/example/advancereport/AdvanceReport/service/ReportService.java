package com.example.advancereport.AdvanceReport.service;

import com.example.advancereport.AdvanceReport.responseRequest.MessageReportRequest;
import com.example.advancereport.AdvanceReport.responsesummary.MessageReportResponse;

public interface ReportService {
    MessageReportResponse getMessagesWithGraph(MessageReportRequest filter);

	
   
}

package com.example.advancereport.AdvanceReport.service;

import com.example.advancereport.AdvanceReport.responseRequest.SummaryRequest;
import com.example.advancereport.AdvanceReport.responsesummary.MessageReportSummaryResponse;

public interface SummaryService {

     MessageReportSummaryResponse getMessageSummary(SummaryRequest filter);

		

}

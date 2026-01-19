package com.example.advancereport.AdvanceReport.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.advancereport.AdvanceReport.responseRequest.MessageReportRequest;
import com.example.advancereport.AdvanceReport.responseRequest.SummaryRequest;
import com.example.advancereport.AdvanceReport.responsesummary.MessageReportResponse;
import com.example.advancereport.AdvanceReport.responsesummary.MessageReportSummaryResponse;
import com.example.advancereport.AdvanceReport.service.ReportService;
import com.example.advancereport.AdvanceReport.service.SummaryService;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;
    
    private final SummaryService summaryService;

    @Autowired
    public ReportController(ReportService reportService,SummaryService summaryService) {
        this.reportService = reportService;
		this.summaryService = summaryService;
    }
    
   

    @PostMapping("/messages")
    public ResponseEntity<MessageReportResponse> getReport(@RequestBody MessageReportRequest filter) {
        MessageReportResponse response = reportService.getMessagesWithGraph(filter);  // ← yahan sahi call
        return ResponseEntity.ok(response);
    }
    
    @PostMapping("/summary")
    public MessageReportSummaryResponse getSummaryReport(@RequestBody SummaryRequest filter) {
        return summaryService.getMessageSummary(filter);
    }
}

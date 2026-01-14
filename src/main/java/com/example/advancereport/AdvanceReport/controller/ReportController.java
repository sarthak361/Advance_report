package com.example.advancereport.AdvanceReport.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.advancereport.AdvanceReport.responseRequest.MessageReportRequest;
import com.example.advancereport.AdvanceReport.responseRequest.MessageReportResponse;
import com.example.advancereport.AdvanceReport.service.ReportService;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    @Autowired
    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping("/messages")
    public ResponseEntity<MessageReportResponse> getReport(@RequestBody MessageReportRequest filter) {
        MessageReportResponse response = reportService.getMessagesWithGraph(filter);  // ← yahan sahi call
        return ResponseEntity.ok(response);
    }
}

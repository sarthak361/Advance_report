package com.example.advancereport.AdvanceReport.responseRequest;

import java.util.Map;


import lombok.Data;

@Data

public class GraphData {
    public GraphData() {
		
	}
	private Map<String, Long> statusCount;        
    private Map<String, Long> messageTypeCount;   
}
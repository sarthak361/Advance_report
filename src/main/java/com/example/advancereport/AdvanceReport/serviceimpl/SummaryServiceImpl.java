package com.example.advancereport.AdvanceReport.serviceimpl;

import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import com.example.advancereport.AdvanceReport.Exception.InvalidFilterException;
import com.example.advancereport.AdvanceReport.responseRequest.GraphData;
import com.example.advancereport.AdvanceReport.responseRequest.SummaryRequest;
import com.example.advancereport.AdvanceReport.responsesummary.MessageReportSummaryResponse;
import com.example.advancereport.AdvanceReport.service.SummaryService;

@Service
public class SummaryServiceImpl implements SummaryService {
	 private static final Logger trackLogger = LoggerFactory.getLogger("tracklogger");
	    private static final Logger dbLogger = LoggerFactory.getLogger("dbLogger");
	    
	    @Autowired
	    private NamedParameterJdbcTemplate jdbcTemplate;
	    
	    @Override
	    public MessageReportSummaryResponse getMessageSummary(SummaryRequest filter) {

	        
	        if (filter.getClientId() == null || filter.getClientId().trim().isEmpty()) {
	            trackLogger.error("clientId is missing");
	            throw new InvalidFilterException("clientId is mandatory", null);
	        }

	        if (!"SUPER".equalsIgnoreCase(filter.getClientId().trim())) {
	            trackLogger.warn("Unauthorized clientId: {}", filter.getClientId());
	            throw new InvalidFilterException("only super allowed", null);
//	            MessageReportSummaryResponse response = new MessageReportSummaryResponse();
//	            response.setSubmitted(0);
//	            response.setCurrentPage(0);
//	            response.setTotalPages(0);
//	            response.setTotalItems(0);
//	            response.setGraphData(null);
//	            return response;
	        }

	        if (filter.getPageNo() == null || filter.getPageSize() == null) {
	            trackLogger.info("pageNo and pageSize are mandatory");
	            throw new InvalidFilterException("pageNo and pageSize are mandatory", null);
	        }

	        if (filter.getPageNo() < 0) {
	            trackLogger.error("Invalid page number: {}", filter.getPageNo());
	            throw new InvalidFilterException("Page number cannot be negative", null);
	        }

	        trackLogger.info("Summary report request received for client: {}", filter.getClientId());

	       
	        int pageNo = Math.max(filter.getPageNo(), 0);
	        int pageSize = Math.min(Math.max(filter.getPageSize(), 1), 200);
	        int offset = pageNo * pageSize;

	      
	        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
	        Map<String, Object> params = new HashMap<>();

	        where.append(" AND rls.created_by = :clientId ");
	        params.put("clientId", filter.getClientId().trim());

	        if (isNotBlank(filter.getStartDate()) && isNotBlank(filter.getEndDate())) {
	            where.append(" AND rls.request_time BETWEEN :startDate AND :endDate ");
	            params.put("startDate", filter.getStartDate().trim() + " 00:00:00");
	            params.put("endDate", filter.getEndDate().trim() + " 23:59:59");
	        } else if (isNotBlank(filter.getStartDate())) {
	            where.append(" AND rls.request_time >= :startDate ");
	            params.put("startDate", filter.getStartDate().trim() + " 00:00:00");
	        } else if (isNotBlank(filter.getEndDate())) {
	            where.append(" AND rls.request_time <= :endDate ");
	            params.put("endDate", filter.getEndDate().trim() + " 23:59:59");
	        }

	 
	        if (isNotBlank(filter.getMsgId())) {
	            where.append(" AND rls.msg_id LIKE :msgId ");
	            params.put("msgId", "%" + filter.getMsgId().trim() + "%");
	        }

	        if (isNotBlank(filter.getStatus())) {
	            where.append(" AND COALESCE(mis.status, 'PENDING') = :status ");
	            params.put("status", filter.getStatus().trim());
	        }

	        if (isNotBlank(filter.getDestinationNo())) {
	            where.append(" AND rls.destination_no = :destNo ");
	            params.put("destNo", filter.getDestinationNo().trim());
	        }

	        if (isNotBlank(filter.getSearch())) {
	            where.append("""
	                AND (
	                    CAST(rls.msg_id AS CHAR) LIKE :search
	                    OR rls.destination_no LIKE :search
	                    OR COALESCE(mis.status, 'PENDING') LIKE :search
	                )
	            """);
	            params.put("search", "%" + filter.getSearch().trim() + "%");
	        }

	      
	        String countQuery = """
	            SELECT COUNT(*)
	            FROM request_log_super rls
	            LEFT JOIN mis_super mis ON rls.msg_id = mis.msg_id
	            """ + where;

	        MapSqlParameterSource namedParams = new MapSqlParameterSource(params)
	                .addValue("pageSize", pageSize)
	                .addValue("offset", offset);

	        long backendTotal;
	        try {
	            backendTotal = jdbcTemplate.queryForObject(countQuery, namedParams, Long.class);
	        } catch (Exception e) {
	            dbLogger.error("Count query failed", e);
	            backendTotal = 0;
	        }


	        long finalTotal;
	        GraphData finalGraph = null;

	        if (filter.isFirstTime()) {
	            finalTotal = backendTotal;

	            
	            String graphQuery = """
	                SELECT
	                    COALESCE(mis.status, 'PENDING') AS delivery_status,
	                    rls.message_type,
	                    COUNT(*) AS cnt
	                FROM request_log_super rls
	                LEFT JOIN mis_super mis ON rls.msg_id = mis.msg_id
	                """ + where + """
	                GROUP BY delivery_status, rls.message_type
	            """;

	            Map<String, Long> statusMap = new HashMap<>();
	            Map<String, Long> typeMap = new HashMap<>();

	            try {
	                jdbcTemplate.query(graphQuery, params, rs -> {
	                    statusMap.merge(rs.getString("delivery_status"), rs.getLong("cnt"), Long::sum);
	                    typeMap.merge(rs.getString("message_type"), rs.getLong("cnt"), Long::sum);
	                });
	            } catch (Exception e) {
	                dbLogger.error("Graph query failed", e);
	            }

	            finalGraph = new GraphData();
	            finalGraph.setStatusCount(statusMap.isEmpty() ? null : statusMap);
	            finalGraph.setMessageTypeCount(typeMap.isEmpty() ? null : typeMap);
	        } else {
	            finalTotal = filter.getTotalCount();
	            finalGraph = null;
	        }

	     
	        String summaryQuery = """
	            SELECT 
	                COALESCE(mis.status, 'PENDING') AS status,
	                COUNT(*) AS cnt
	            FROM request_log_super rls
	            LEFT JOIN mis_super mis ON rls.msg_id = mis.msg_id
	            """ + where + """
	            GROUP BY COALESCE(mis.status, 'PENDING')
	        """;

	        Map<String, Long> statusCounts = new HashMap<>();
	        try {
	            jdbcTemplate.query(summaryQuery, params, rs -> {
	                statusCounts.put(rs.getString("status"), rs.getLong("cnt"));
	            });
	        } catch (Exception e) {
	            dbLogger.error("Summary query failed", e);
	        }

	        long submitted = statusCounts.values().stream().mapToLong(Long::longValue).sum();

	       
	        MessageReportSummaryResponse response = new MessageReportSummaryResponse();

	        response.setSubmitted(submitted);
	        response.setRejected(statusCounts.getOrDefault("REJECTED", 0L));
	        response.setFailed(statusCounts.getOrDefault("FAILED", 0L));
	        response.setNoneResponding(statusCounts.getOrDefault("NONE_RESPONDING", 0L));
	        response.setDelivered(statusCounts.getOrDefault("DELIVERED", 0L));
	        response.setReadByRecipient(statusCounts.getOrDefault("READ_BY_RECIPIENT", 0L));
	        response.setEdited(statusCounts.getOrDefault("EDITED", 0L));
	        response.setDeleted(statusCounts.getOrDefault("DELETED", 0L));
	        response.setReactionAdded(statusCounts.getOrDefault("REACTION_ADDED", 0L));
	        response.setContentViewed(statusCounts.getOrDefault("CONTENT_VIEWED", 0L));
	        response.setInProcessing(statusCounts.getOrDefault("INPROCESSING", 0L));
	        response.setOthers(statusCounts.getOrDefault("OTHERS", 0L));

	        response.setCurrentPage(pageNo);
	        response.setTotalPages((int) Math.ceil(finalTotal / (double) pageSize));
	        response.setTotalItems(finalTotal);
	        response.setGraphData(finalGraph);

	        return response;
	    }

		private boolean isNotBlank(String startDate) {
			// TODO Auto-generated method stub
			return false;
		}
}

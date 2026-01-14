package com.example.advancereport.AdvanceReport.serviceimpl;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import com.example.advancereport.AdvanceReport.Exception.DatabaseException;
import com.example.advancereport.AdvanceReport.Exception.InvalidFilterException;
import com.example.advancereport.AdvanceReport.responseRequest.GraphData;
import com.example.advancereport.AdvanceReport.responseRequest.MessageItem;
import com.example.advancereport.AdvanceReport.responseRequest.MessageReportRequest;
import com.example.advancereport.AdvanceReport.responseRequest.MessageReportResponse;
import com.example.advancereport.AdvanceReport.service.ReportService;

@Service
public class ReportServiceimpl implements ReportService {  // Class name fixed (Impl capital I)

    private static final Logger trackLogger = LoggerFactory.getLogger("tracklogger");
    private static final Logger dbLogger = LoggerFactory.getLogger("dbLogger");

    @Autowired
    private NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public MessageReportResponse getMessagesWithGraph(MessageReportRequest filter) {
    	long startTime = System.currentTimeMillis();

        
        if (filter.getClientId() == null || filter.getClientId().trim().isEmpty()) {
            trackLogger.error("clientId is missing");
            throw new InvalidFilterException("clientId is mandatory", null);
        }

        // Sirf "SUPER" allowed (case-insensitive)
        if (!"SUPER".equalsIgnoreCase(filter.getClientId().trim())) {
            trackLogger.warn("Unauthorized clientId attempted: {}", filter.getClientId());
            return MessageReportResponse.builder()
                    .data(new ArrayList<>())
                    .currentPage(filter.getPageNo() != null ? filter.getPageNo() : 0)
                    .totalItems(0)
                    .totalPages(0)
                    .graphData(null)
                    .build();  // Empty response for unauthorized client
        }

        // ================= PAGE VALIDATION =================
        if (filter.getPageNo() == null || filter.getPageSize() == null) {
            trackLogger.info("pageNo and pageSize are mandatory");
            throw new InvalidFilterException("pageNo and pageSize are mandatory", null);
        }

        if (filter.getPageNo() < 0) {
            trackLogger.error("Invalid page number: {}", filter.getPageNo());
            throw new InvalidFilterException("Page number cannot be negative", null);
        }

        trackLogger.info("Message report request received for client: {}", filter.getClientId());

        
        // Pagination calculation
        int pageNo = Math.max(filter.getPageNo(), 0);
        int pageSize = Math.min(Math.max(filter.getPageSize(), 1), 5000);
        int offset = pageNo * pageSize;

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        Map<String, Object> params = new HashMap<>();

        // ================= CLIENT-SPECIFIC FILTER (rls.created_by = clientId) =================
        where.append(" AND rls.created_by = :clientId ");
        params.put("clientId", filter.getClientId().trim());

        // ================= DATE FILTER LOGIC =================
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

        // Filter: message id
        if (isNotBlank(filter.getMsgId())) {
            where.append(" AND rls.msg_id LIKE :msgId ");
            params.put("msgId", "%" + filter.getMsgId().trim() + "%");
        }

        // Filter: status
        if (isNotBlank(filter.getStatus())) {
            where.append(" AND COALESCE(mis.status, 'PENDING') = :status ");
            params.put("status", filter.getStatus().trim());
        }

        // Filter: destination number
        if (isNotBlank(filter.getDestinationNo())) {
            where.append(" AND rls.destination_no = :destNo ");
            params.put("destNo", filter.getDestinationNo().trim());
        }

        // Searching logic (global search)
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
        

        String baseQuery = """
                SELECT
                    rls.msg_id,
                    rls.destination_no,
                    rls.message_type,
                    rls.campaign_name,
                    rls.request_time,
                    rls.request_ip,
                    COALESCE(mis.status, 'PENDING') AS delivery_status,
                    mis.submit_time,
                    mis.read_time,
                    mis.delete_time AS deleted_time,
                    mis.edit_time,
                    mis.view_time,
                    mis.reaction_time,
                    mis.error_code,
                    mis.description AS delivery_description,
                    rp.status AS processing_status,
                    rp.content
                FROM request_log_super rls
                LEFT JOIN mis_super mis ON rls.msg_id = mis.msg_id
                LEFT JOIN request_processing_super rp ON rls.msg_id = rp.msg_id
                """ + where + """
                ORDER BY rls.request_time DESC
                LIMIT :pageSize OFFSET :offset
                """;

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
            dbLogger.info("Executing count query for client: {}", filter.getClientId());
            backendTotal = jdbcTemplate.queryForObject(countQuery, namedParams, Long.class);
        } catch (Exception e) {
            dbLogger.error("Count query failed for client: {}", filter.getClientId(), e);
            backendTotal = 0;
        }

        // ================= firstTime & totalCount LOGIC =================
        long finalTotal;
        GraphData finalGraph = null;

        if (filter.isFirstTime()) {
            // Pehli baar → full report (graph + backend total)
            finalTotal = backendTotal;
            // Graph calculate karo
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
                dbLogger.info("Executing graph query for client: {}", filter.getClientId());
                jdbcTemplate.query(graphQuery, params, rs -> {
                    String st = rs.getString("delivery_status");
                    String tp = rs.getString("message_type");
                    long cnt = rs.getLong("cnt");

                    statusMap.merge(st, cnt, Long::sum);
                    typeMap.merge(tp, cnt, Long::sum);
                });
            } catch (Exception e) {
                dbLogger.error("Graph query failed for client: {}", filter.getClientId(), e);
            }

            finalGraph = GraphData.builder()
                    .statusCount(statusMap.isEmpty() ? null : statusMap)
                    .messageTypeCount(typeMap.isEmpty() ? null : typeMap)
                    .build();
        } else {
            
            finalTotal = filter.getTotalCount();
            finalGraph = null;  
        }
        long endTime = System.currentTimeMillis();    // End time note karo
        long executionTimeMs = endTime - startTime;   // Difference in milliseconds

        // Console mein print kar do (ya logger use kar)
        System.out.println("API execution time: " + executionTimeMs + " ms");
        // Ya logger use karo (better production mein)
        trackLogger.info("Message report API took {} ms for client: {}", executionTimeMs, filter.getClientId());

  
        

        // Data fetch
        List<MessageItem> items;
        try {
            dbLogger.info("Executing data query for client: {}", filter.getClientId());
            items = jdbcTemplate.query(baseQuery, namedParams, (rs, rowNum) -> mapRow(rs));
        } catch (Exception e) {
            dbLogger.error("Data query failed for client: {}", filter.getClientId(), e);
            throw new DatabaseException("Failed to fetch message report data", e);
        }

        trackLogger.info("Message report fetched successfully for client: {}", filter.getClientId());

        return MessageReportResponse.builder()
                .data(items != null ? items : new ArrayList<>())
                .currentPage(pageNo)
                .totalItems(finalTotal)
                .totalPages((int) Math.ceil(finalTotal / (double) pageSize))
                .graphData(finalGraph)
                .build();
    }
    

    private MessageItem mapRow(ResultSet rs) throws SQLException {
        MessageItem item = new MessageItem();

        item.setMsgId(rs.getLong("msg_id"));
        item.setDestinationNo(rs.getString("destination_no"));
        item.setMessageType(rs.getString("message_type"));
        item.setCampaignName(rs.getString("campaign_name"));
        item.setRequestTime(getLocalDateTime(rs, "request_time"));
        item.setRequestIp(rs.getString("request_ip"));

        item.setStatus(rs.getString("delivery_status"));
        item.setDescription(rs.getString("delivery_description"));
        item.setErrorCode(rs.getInt("error_code"));

        item.setSubmitTime(getLocalDateTime(rs, "submit_time"));
        item.setReadTime(getLocalDateTime(rs, "read_time"));
        item.setDeletedTime(getLocalDateTime(rs, "deleted_time"));
        item.setEditTime(getLocalDateTime(rs, "edit_time"));
        item.setViewTime(getLocalDateTime(rs, "view_time"));
        item.setReactionTime(getLocalDateTime(rs, "reaction_time"));

        item.setProcessingStatus(rs.getString("processing_status"));
        item.setContent(rs.getString("content"));

        return item;
    }
    
    
    
  

    private LocalDateTime getLocalDateTime(ResultSet rs, String col) throws SQLException {
        java.sql.Timestamp ts = rs.getTimestamp(col);
        return ts != null ? ts.toLocalDateTime() : null;
    }

    private boolean isNotBlank(String str) {
        return str != null && !str.trim().isEmpty();
    }
    
  
}
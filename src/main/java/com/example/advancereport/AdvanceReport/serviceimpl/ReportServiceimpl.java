package com.example.advancereport.AdvanceReport.serviceimpl;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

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
import com.example.advancereport.AdvanceReport.responsesummary.MessageReportResponse;
import com.example.advancereport.AdvanceReport.service.ReportService;

@Service
public class ReportServiceimpl implements ReportService {  

    private static final Logger trackLogger = LoggerFactory.getLogger("tracklogger");
    private static final Logger dbLogger = LoggerFactory.getLogger("dbLogger");

    @Autowired
    private NamedParameterJdbcTemplate jdbcTemplate;
    @Override
    public MessageReportResponse getMessagesWithGraph(MessageReportRequest filter) {
    

        // ================= CLIENT VALIDATION =================
        if (filter.getClientId() == null || filter.getClientId().trim().isEmpty()) {
            trackLogger.error("clientId is missing");
            throw new InvalidFilterException("clientId is mandatory", null);
        }

        String username = filter.getClientId().trim();

        // ================= ROLE CHECK =================
        String role = getRole(username);
        trackLogger.info("Role detected for username {}: {}", username, role);

        // ================= MANAGED USERS FOR ADMIN =================
        List<String> managedUsers = null;
        if ("ADMIN".equals(role)) {
            managedUsers = getManagedUsersForAdmin(username);
            if (managedUsers == null || managedUsers.isEmpty()) {
                trackLogger.warn("Admin {} has no managed users", username);
            } else {
                trackLogger.info("Admin {} managing users: {}", username, managedUsers);
            }
        }

        
        String logTable;
        String misTable;
        String processingTable;

        if ("SUPER".equals(role)) {
            List<String> allLogTables = getAllTables("request_log_%");
            if (allLogTables.isEmpty()) {
                logTable = "(SELECT * FROM dual WHERE 1=0)"; 
            } else {
                StringBuilder sb = new StringBuilder("(");
                for (int i = 0; i < allLogTables.size(); i++) {
                    if (i > 0) sb.append(" UNION ALL ");
                    sb.append("SELECT * FROM ").append(allLogTables.get(i));
                }
                sb.append(")");
                logTable = sb.toString();
            }


            List<String> allMisTables = getAllTables("mis_%");
            StringBuilder misSb = new StringBuilder("(");
            for (int i = 0; i < allMisTables.size(); i++) {
                if (i > 0) misSb.append(" UNION ALL ");
                misSb.append("SELECT * FROM ").append(allMisTables.get(i));
            }
            misSb.append(")");
            misTable = misSb.toString();

       
            List<String> allProcTables = getAllTables("request_processing_%");
            StringBuilder procSb = new StringBuilder("(");
            for (int i = 0; i < allProcTables.size(); i++) {
                if (i > 0) procSb.append(" UNION ALL ");
                procSb.append("SELECT * FROM ").append(allProcTables.get(i));
            }
            procSb.append(")");
            processingTable = procSb.toString();

            trackLogger.info("SUPER: Dynamically unioned {} log tables", allLogTables.size());
        } else if ("ADMIN".equals(role) && managedUsers != null && !managedUsers.isEmpty()) {
            StringBuilder unionLog = new StringBuilder("(");
            StringBuilder unionMis = new StringBuilder("(");
            StringBuilder unionProc = new StringBuilder("(");

            for (int i = 0; i < managedUsers.size(); i++) {
                String user = managedUsers.get(i).trim();
                if (i > 0) {
                    unionLog.append(" UNION ALL ");
                    unionMis.append(" UNION ALL ");
                    unionProc.append(" UNION ALL ");
                }
                unionLog.append("SELECT * FROM request_log_").append(user);
                unionMis.append("SELECT * FROM mis_").append(user);
                unionProc.append("SELECT * FROM request_processing_").append(user);
            }

            unionLog.append(")");
            unionMis.append(")");
            unionProc.append(")");

            logTable = unionLog.toString();
            misTable = unionMis.toString();
            processingTable = unionProc.toString();

            trackLogger.info("ADMIN {}: Accessing managed users tables: {}", username, managedUsers);
        } else {
            logTable = getLogTable(username);
            misTable = getMisTable(username);
            processingTable = getProcessingTable(username);
            trackLogger.info("{}: Accessing personal tables: {}", role, logTable);
        }

   
        if (filter.getPageNo() == null || filter.getPageSize() == null) {
            trackLogger.info("pageNo and pageSize are mandatory");
            throw new InvalidFilterException("pageNo and pageSize are mandatory", null);
        }

        if (filter.getPageNo() < 0) {
            trackLogger.error("Invalid page number: {}", filter.getPageNo());
            throw new InvalidFilterException("Page number cannot be negative", null);
        }

        trackLogger.info("Message report request received for client: {}", username);

        int pageNo = Math.max(filter.getPageNo(), 0);
        int pageSize = Math.min(Math.max(filter.getPageSize(), 1), 5000);
        int offset = pageNo * pageSize;

       
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        Map<String, Object> params = new HashMap<>();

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
            FROM %s rls
            LEFT JOIN %s mis ON rls.msg_id = mis.msg_id
            LEFT JOIN %s rp ON rls.msg_id = rp.msg_id
            %s
            ORDER BY rls.request_time DESC
            LIMIT :pageSize OFFSET :offset
            """.formatted(logTable, misTable, processingTable, where.toString());

        String countQuery = """
            SELECT COUNT(*)
            FROM %s rls
            LEFT JOIN %s mis ON rls.msg_id = mis.msg_id
            %s
            """.formatted(logTable, misTable, where.toString());

        MapSqlParameterSource namedParams = new MapSqlParameterSource(params)
                .addValue("pageSize", pageSize)
                .addValue("offset", offset);

        String cacheKey = username + ":" + where.toString();
        long backendTotal;

         final Map<String, Long> countCache = new ConcurrentHashMap<>();
        if (countCache.containsKey(cacheKey)) {
            backendTotal = countCache.get(cacheKey);
            dbLogger.info("Count from CACHE for client: {} | key: {} | count: {}", username, cacheKey, backendTotal);
        } else {
            try {
                dbLogger.info("Executing count query for client: {} (first time)", username);
                backendTotal = jdbcTemplate.queryForObject(countQuery, namedParams, Long.class);
                countCache.put(cacheKey, backendTotal);
                dbLogger.info("Count cached for client: {} | key: {} | count: {}", username, cacheKey, backendTotal);
            } catch (Exception e) {
                dbLogger.error("Count query failed for client: {}", username, e);
                backendTotal = 0;
            }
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
                FROM %s rls
                LEFT JOIN %s mis ON rls.msg_id = mis.msg_id
                %s
                GROUP BY delivery_status, rls.message_type
                """.formatted(logTable, misTable, where.toString());

            Map<String, Long> statusMap = new HashMap<>();
            Map<String, Long> typeMap = new HashMap<>();

            try {
                dbLogger.info("Executing graph query for client: {}", username);
                jdbcTemplate.query(graphQuery, params, rs -> {
                    statusMap.merge(rs.getString("delivery_status"), rs.getLong("cnt"), Long::sum);
                    typeMap.merge(rs.getString("message_type"), rs.getLong("cnt"), Long::sum);
                });
            } catch (Exception e) {
                dbLogger.error("Graph query failed for client: {}", username, e);
            }

            GraphData graphData = new GraphData();
            graphData.setStatusCount(statusMap.isEmpty() ? null : statusMap);
            graphData.setMessageTypeCount(typeMap.isEmpty() ? null : typeMap);
            finalGraph = graphData;
        } else {
            finalTotal = filter.getTotalCount();
            finalGraph = null;
        }

        List<MessageItem> items = null;

        try {
            dbLogger.info("Executing data query for client: {}", username);

            items = jdbcTemplate.query(
                baseQuery,
                namedParams,
                (rs, rowNum) -> mapRow(rs, rowNum)
            );

            trackLogger.info("Successfully fetched {} items for client: {}", 
                             items != null ? items.size() : 0, username);
        } catch (Exception e) {
            dbLogger.error("Data query failed for client: {}", username, e);
            throw new DatabaseException("Failed to fetch message report data", e);
        }

        MessageReportResponse response = new MessageReportResponse();
        response.setData(items == null ? new ArrayList<>() : items);
        response.setCurrentPage(pageNo);
        response.setTotalItems(finalTotal);
        response.setTotalPages((int) Math.ceil(finalTotal / (double) pageSize));
        response.setGraphData(finalGraph);

        return response;
    }

    // ================= HELPER METHODS =================

    private List<String> getAllTables(String prefix) {
        try {
            MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("prefix", prefix + "%"); 

            return jdbcTemplate.query(
                "SELECT table_name FROM information_schema.tables " +
                "WHERE table_schema = DATABASE() " +
                "AND table_name LIKE :prefix",
                params,
                (rs, rowNum) -> rs.getString("table_name")
            );
        } catch (Exception e) {
            trackLogger.error("Failed to fetch tables with prefix {}: {}", prefix, e.getMessage());
            return new ArrayList<>();
        }
    }

    private String getLogTable(String username) {
        String sanitized = username.trim().toLowerCase().replaceAll("[^a-z0-9]", "_");
        return "request_log_" + sanitized;
    }

    private String getMisTable(String username) {
        String sanitized = username.trim().toLowerCase().replaceAll("[^a-z0-9]", "_");
        return "mis_" + sanitized;
    }

    private String getProcessingTable(String username) {
        String sanitized = username.trim().toLowerCase().replaceAll("[^a-z0-9]", "_");
        return "request_processing_" + sanitized;
    }

    private String getRole(String username) {
        if (username == null) return "USER";
        String upper = username.trim().toUpperCase();
        if ("SUPER".equals(upper)) return "SUPER";
        if (upper.startsWith("ADMIN")) return "ADMIN";
        return "USER";
    }

    private List<String> getManagedUsersForAdmin(String adminUsername) {
        try {
            String json = jdbcTemplate.queryForObject(
                "SELECT managed_users FROM admin_groups WHERE admin_username = :adminUsername",
                new MapSqlParameterSource("adminUsername", adminUsername),
                String.class
            );

            if (json == null || json.isEmpty()) {
                return new ArrayList<>();
            }

            json = json.replaceAll("[\\[\\]\"]", "");
            if (json.isEmpty()) return new ArrayList<>();
            return Arrays.asList(json.split(","));
        } catch (Exception e) {
            trackLogger.error("Failed to fetch managed users for admin {}: {}", adminUsername, e.getMessage());
            return new ArrayList<>();
        }
    }

    private MessageItem mapRow(ResultSet rs, int rowNum) throws SQLException {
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

    private LocalDateTime getLocalDateTime(ResultSet rs, String columnName) {
        try {
            return rs.getTimestamp(columnName) != null 
                ? rs.getTimestamp(columnName).toLocalDateTime() 
                : null;
        } catch (SQLException e) {
            return null;
        }
    }

    private boolean isNotBlank(String str) {
        return str != null && !str.trim().isEmpty();
    }
    
    
    
    
}
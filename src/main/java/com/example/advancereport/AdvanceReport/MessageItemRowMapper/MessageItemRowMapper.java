package com.example.advancereport.AdvanceReport.MessageItemRowMapper;



import com.example.advancereport.AdvanceReport.responseRequest.MessageItem;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;

public class MessageItemRowMapper implements RowMapper<MessageItem> {

    @Override
    public MessageItem mapRow(ResultSet rs, int rowNum) throws SQLException {
        MessageItem item = new MessageItem();

        
        item.setMsgId(rs.getLong("msg_id"));
        item.setDestinationNo(rs.getString("destination_no"));
        item.setMessageType(rs.getString("message_type"));
        item.setCampaignName(rs.getString("campaign_name"));
        item.setRequestTime(getLocalDateTime(rs, "request_time"));
        item.setRequestIp(rs.getString("request_ip"));

        
        item.setStatus(rs.getString("delivery_status") != null ? rs.getString("delivery_status") : "PENDING");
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
}
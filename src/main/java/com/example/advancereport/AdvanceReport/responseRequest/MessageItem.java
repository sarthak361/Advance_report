package com.example.advancereport.AdvanceReport.responseRequest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data                       
@Builder                    
@NoArgsConstructor          
@AllArgsConstructor         
public class MessageItem {

    private Long msgId;
    private String destinationNo;
    private String status;
    private String description;
    private Integer errorCode;

    private String content;
    private String messageType;
    private String campaignName;

    private Long responseId;
    private Long chatId;
    private Long sessionId;

    private LocalDateTime requestTime;      
    private String requestIp;

    private LocalDateTime submitTime;
    private LocalDateTime readTime;
    private LocalDateTime deletedTime;
    private LocalDateTime editTime;
    private LocalDateTime viewTime;
    private LocalDateTime reactionTime;

    private Boolean supportsStreaming;
    private Boolean showCaptionAboveMedia;
    private Boolean hasSpoiler;

    private Double latitude;
    private Double longitude;
    private Double accuracy;

    private Integer livePeriod;
    private String phoneNumber;
    private String firstName;
    private String lastName;
    private String vcard;
    private Long contactUserId;

    private String pollQuestion;
    private String pollOptions;
    private Boolean pollAnonymous;
    private String pollType;
    private Integer pollOpenPeriod;
    private Long pollCloseDate;
    private Boolean pollClosed;

    private String processingStatus; 
}
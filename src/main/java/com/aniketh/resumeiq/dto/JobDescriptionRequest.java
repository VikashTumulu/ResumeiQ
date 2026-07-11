package com.aniketh.resumeiq.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class JobDescriptionRequest {
    private Long resumeId;
    private String title;
    private String companyName;
    private String rawText;
}
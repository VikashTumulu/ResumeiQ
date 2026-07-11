package com.aniketh.resumeiq.service;

import com.aniketh.resumeiq.entity.AnalysisResult;
import com.aniketh.resumeiq.entity.JobDescription;
import com.aniketh.resumeiq.entity.Resume;
import com.aniketh.resumeiq.repository.AnalysisResultRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class AnalysisService {

    @Autowired
    private LlmAnalysisService llmAnalysisService;

    @Autowired
    private AnalysisResultRepository analysisResultRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public AnalysisResult analyzeResume(Resume resume, JobDescription jobDescription) throws Exception {
        String jdText = (jobDescription != null) ? jobDescription.getRawText() : null;

        String rawJson = llmAnalysisService.getAnalysis(resume.getRawExtractedText(), jdText);

        String cleanJson = stripCodeFences(rawJson);

        JsonNode node = objectMapper.readTree(cleanJson);

        AnalysisResult result = new AnalysisResult();
        result.setResume(resume);
        result.setJobDescription(jobDescription);
        result.setAtsScore(node.path("atsScore").asInt());
        result.setOverallSummary(node.path("overallSummary").asText());
        result.setStrengths(node.path("strengths").toString());
        result.setWeaknesses(node.path("weaknesses").toString());
        result.setMissingKeywords(node.path("missingKeywords").toString());
        result.setSectionFeedback(node.path("sectionFeedback").toString());
        result.setModelUsed("gemini-2.5-flash");

        return analysisResultRepository.save(result);
    }

    private String stripCodeFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```json", "");
            trimmed = trimmed.replaceFirst("^```", "");
            trimmed = trimmed.replaceFirst("```$", "");
        }
        return trimmed.trim();
    }
}
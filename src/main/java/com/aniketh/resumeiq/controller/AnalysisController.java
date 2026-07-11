package com.aniketh.resumeiq.controller;

import com.aniketh.resumeiq.entity.AnalysisResult;
import com.aniketh.resumeiq.entity.JobDescription;
import com.aniketh.resumeiq.entity.Resume;
import com.aniketh.resumeiq.repository.JobDescriptionRepository;
import com.aniketh.resumeiq.repository.ResumeRepository;
import com.aniketh.resumeiq.service.AnalysisService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@RestController
@RequestMapping("/api/analysis")
public class AnalysisController {

    @Autowired
    private AnalysisService analysisService;

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private JobDescriptionRepository jobDescriptionRepository;

    @PostMapping("/analyze/{resumeId}")
    public AnalysisResult analyze(@PathVariable Long resumeId,
                                  @RequestParam(required = false) Long jobDescriptionId,
                                  Authentication authentication) throws Exception {

        Optional<Resume> resumeOpt = resumeRepository.findById(resumeId);
        if (resumeOpt.isEmpty()) {
            throw new RuntimeException("Resume not found with id: " + resumeId);
        }

        Resume resume = resumeOpt.get();
        String currentUserEmail = authentication.getName();

        if (!resume.getUser().getEmail().equals(currentUserEmail)) {
            throw new org.springframework.security.access.AccessDeniedException("You don't own this resume");
        }

        JobDescription jobDescription = null;
        if (jobDescriptionId != null) {
            jobDescription = jobDescriptionRepository.findById(jobDescriptionId).orElse(null);

            if (jobDescription != null && !jobDescription.getResume().getId().equals(resumeId)) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "This job description is not linked to the specified resume");
            }
        }

        return analysisService.analyzeResume(resume, jobDescription);
    }
}
package com.aniketh.resumeiq.controller;

import com.aniketh.resumeiq.dto.JobDescriptionRequest;
import com.aniketh.resumeiq.entity.JobDescription;
import com.aniketh.resumeiq.entity.Resume;
import com.aniketh.resumeiq.repository.JobDescriptionRepository;
import com.aniketh.resumeiq.repository.ResumeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/jobdescriptions")
public class JobDescriptionController {

    @Autowired
    private JobDescriptionRepository jobDescriptionRepository;

    @Autowired
    private ResumeRepository resumeRepository;

    @PostMapping
    public ResponseEntity<?> create(@RequestBody JobDescriptionRequest request,
                                    Authentication authentication) {

        Resume resume = resumeRepository.findById(request.getResumeId())
                .orElseThrow(() -> new RuntimeException("Resume not found with id: " + request.getResumeId()));

        String currentUserEmail = authentication.getName();
        if (!resume.getUser().getEmail().equals(currentUserEmail)) {
            throw new AccessDeniedException("You don't own this resume");
        }

        JobDescription jd = new JobDescription();
        jd.setResume(resume);
        jd.setTitle(request.getTitle());
        jd.setCompanyName(request.getCompanyName());
        jd.setRawText(request.getRawText());

        JobDescription saved = jobDescriptionRepository.save(jd);
        return ResponseEntity.ok(saved);
    }
}
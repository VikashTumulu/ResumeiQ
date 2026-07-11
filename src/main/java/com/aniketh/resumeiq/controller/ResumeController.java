package com.aniketh.resumeiq.controller;

import com.aniketh.resumeiq.entity.Resume;
import com.aniketh.resumeiq.entity.User;
import com.aniketh.resumeiq.repository.ResumeRepository;
import com.aniketh.resumeiq.repository.UserRepository;
import com.aniketh.resumeiq.service.ResumeParserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Optional;

@RestController
@RequestMapping("/api/resumes")
public class ResumeController {

    @Autowired
    private ResumeParserService resumeParserService;

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private UserRepository userRepository;

    @PostMapping("/upload")
    public Resume uploadResume(@RequestParam("file") MultipartFile file,
                               Authentication authentication) throws IOException {

        String email = authentication.getName();

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found: " + email));

        String extractedText = resumeParserService.extractText(file);

        Resume resume = new Resume();
        resume.setUser(user);
        resume.setFileName(file.getOriginalFilename());
        resume.setRawExtractedText(extractedText);

        return resumeRepository.save(resume);
    }
}
package com.aniketh.resumeiq.repository;

import com.aniketh.resumeiq.entity.JobDescription;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobDescriptionRepository extends JpaRepository<JobDescription, Long> {
}
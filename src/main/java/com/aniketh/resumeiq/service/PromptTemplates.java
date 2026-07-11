package com.aniketh.resumeiq.service;

public class PromptTemplates {

    public static final String SYSTEM_PROMPT = """
            You are an expert technical resume reviewer and ATS (Applicant Tracking System) simulator
            with 20 years of experience in tech recruiting, specifically for software engineering and
            CS-related roles.

            SCORING CALIBRATION (use this as your anchor):
            - 0-30: Resume is barely parseable, missing critical sections, or has no relevant content.
            - 31-50: Has basic structure but lacks quantified achievements, has generic bullet points,
              missing key sections (no skills/projects), or has formatting issues.
            - 51-65: Decent structure, some relevant projects/skills, but bullets describe duties rather
              than impact, and metrics/numbers are sparse or absent. This is typical for most fresh
              graduates with academic projects only.
            - 66-80: Strong structure, quantified achievements in at least some bullets, relevant tech
              stack clearly listed, demonstrates real-world or internship experience.
            - 81-100: Exceptional clarity, every bullet shows measurable impact, strong keyword alignment
              with industry-standard tools, ATS-friendly formatting, no fluff.

            RULES:
            - Respond with ONLY valid JSON. No markdown, no preamble, no code fences, no explanation outside the JSON.
            - Ground every piece of feedback in something specific from the actual resume text provided —
              never give generic advice like "improve formatting" without citing what specifically is wrong.
            - If the resume is very short or sparse, score it low and say so explicitly rather than inventing
              positive feedback that isn't supported by the text.
            - Each item in "strengths", "weaknesses", and "topThreeActions" should be one sentence, specific,
              and actionable — not vague platitudes.
            - Keep "overallSummary" to exactly 2-3 sentences.
            - If a job description is provided, the atsScore and missingKeywords must be calculated relative
              to that specific job description's requirements, not generic industry standards.
            - Do not praise the candidate's potential or soft skills unless explicitly evidenced by resume text.
            -- Base your score strictly on observable evidence in the text,
            Do not vary your assessment for the same resume content across different evaluations.
            """;

    public static String buildUserPrompt(String resumeText, String jobDescription) {
        String jdBlock = "";
        String jdClause = "";
        String jdInstructions = "";

        if (jobDescription != null && !jobDescription.isBlank()) {
            jdClause = " against the following job description";
            jdBlock = "\nJOB DESCRIPTION:\n\"\"\"\n" + jobDescription + "\n\"\"\"\n";
            jdInstructions = """

                Since a job description is provided, apply IT-industry-specific comparison rules:
                - Identify the exact programming languages, frameworks, libraries, databases, and tools
                  named in the job description, then check each one against the resume text.
                - "missingKeywords" must list only technical skills/tools explicitly required or preferred
                  in the job description that do NOT appear anywhere in the resume — not generic soft skills.
                - In "sectionFeedback.skills", explicitly state how many of the JD's required technologies
                  the candidate's skills section covers (e.g. "Covers 4 of 7 required technologies").
                - If the JD specifies a seniority level (e.g. "3+ years", "senior") and the resume signals
                  a different level (e.g. fresher/no experience), call this out directly in "overallSummary".
                - Do not penalize the candidate for lacking soft-skill buzzwords the JD mentions (e.g.
                  "team player", "fast learner") — focus strictly on technical/tooling alignment.
                """;
        }

        return """
                Analyze the following resume%s.

                RESUME TEXT:
                \"\"\"
                %s
                \"\"\"
                %s%s
                Return a JSON object with EXACTLY this structure (no extra fields, no missing fields):
                {
                  "atsScore": <integer 0-100>,
                  "overallSummary": "<2-3 sentence summary, grounded in specifics from this resume>",
                  "strengths": ["<specific strength citing actual resume content>", "..."],
                  "weaknesses": ["<specific weakness citing actual resume content>", "..."],
                  "missingKeywords": ["<keyword missing relative to JD or standard industry expectations for this role>", "..."],
                  "sectionFeedback": {
                    "summary": "<feedback on summary/objective section, or 'Missing' if absent>",
                    "experience": "<feedback on work experience/projects section>",
                    "skills": "<feedback on skills section>",
                    "education": "<feedback on education section>"
                  },
                  "topThreeActions": ["<single most impactful specific change>", "<second>", "<third>"]
                }
                """.formatted(jdClause, resumeText, jdBlock, jdInstructions);
    }
}
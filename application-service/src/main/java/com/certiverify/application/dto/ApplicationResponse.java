package com.certiverify.application.dto;

public class ApplicationResponse {

    private Long id;
    private String applicantName;
    private String institutionName;
    private String courseName;
    private String description;
    private String status;
    private String certificateId;

    public ApplicationResponse() {
    }

    public ApplicationResponse(
            Long id,
            String applicantName,
            String institutionName,
            String courseName,
            String description,
            String status,
            String certificateId) {

        this.id = id;
        this.applicantName = applicantName;
        this.institutionName = institutionName;
        this.courseName = courseName;
        this.description = description;
        this.status = status;
        this.certificateId = certificateId;
    }

    public Long getId() {
        return id;
    }

    public String getApplicantName() {
        return applicantName;
    }

    public String getInstitutionName() {
        return institutionName;
    }

    public String getCourseName() {
        return courseName;
    }

    public String getDescription() {
        return description;
    }

    public String getStatus() {
        return status;
    }

    public String getCertificateId() {
        return certificateId;
    }
}
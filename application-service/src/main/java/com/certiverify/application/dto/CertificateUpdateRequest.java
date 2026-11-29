package com.certiverify.application.dto;

/**
 * Body sent to Certificate Service (PUT). A null field means "leave unchanged".
 */
public class CertificateUpdateRequest {

    private final String holderName;
    private final String institutionName;
    private final String courseName;
    private final String status;

    public CertificateUpdateRequest(
            String holderName,
            String institutionName,
            String courseName,
            String status) {

        this.holderName = holderName;
        this.institutionName = institutionName;
        this.courseName = courseName;
        this.status = status;
    }

    public String getHolderName() {
        return holderName;
    }

    public String getInstitutionName() {
        return institutionName;
    }

    public String getCourseName() {
        return courseName;
    }

    public String getStatus() {
        return status;
    }
}

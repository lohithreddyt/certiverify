package com.certiverify.certificate.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Partial update: a null field means "leave unchanged".
 * A field that is present must not be blank.
 */
public class CertificateUpdateRequest {

    @Size(max = 255, message = "Holder name is too long")
    @Pattern(regexp = ".*\\S.*", message = "Holder name must not be blank")
    private String holderName;

    @Size(max = 255, message = "Institution name is too long")
    @Pattern(regexp = ".*\\S.*", message = "Institution name must not be blank")
    private String institutionName;

    @Size(max = 255, message = "Course name is too long")
    @Pattern(regexp = ".*\\S.*", message = "Course name must not be blank")
    private String courseName;

    @Pattern(regexp = "(?i)VALID|REVOKED", message = "Status must be VALID or REVOKED")
    private String status;

    public CertificateUpdateRequest() {
    }

    public String getHolderName() {
        return holderName;
    }

    public void setHolderName(String holderName) {
        this.holderName = holderName;
    }

    public String getInstitutionName() {
        return institutionName;
    }

    public void setInstitutionName(String institutionName) {
        this.institutionName = institutionName;
    }

    public String getCourseName() {
        return courseName;
    }

    public void setCourseName(String courseName) {
        this.courseName = courseName;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}

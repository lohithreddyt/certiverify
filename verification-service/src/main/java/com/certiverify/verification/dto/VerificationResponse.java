package com.certiverify.verification.dto;

/**
 * Result of verifying one certificate.
 *
 * verified = hashMatches AND statusIsValid AND signatureValid
 */
public class VerificationResponse {

    private final String certificateId;
    private final String holderName;
    private final String institutionName;
    private final String courseName;
    private final String issueDate;
    private final String storedHash;
    private final String calculatedHash;
    private final String status;
    private final boolean hashMatches;
    private final boolean statusIsValid;
    private final boolean signaturePresent;
    private final boolean signatureValid;
    private final String signingKeyId;
    private final boolean verified;
    private final String message;

    public VerificationResponse(
            String certificateId,
            String holderName,
            String institutionName,
            String courseName,
            String issueDate,
            String storedHash,
            String calculatedHash,
            String status,
            boolean hashMatches,
            boolean statusIsValid,
            boolean signaturePresent,
            boolean signatureValid,
            String signingKeyId,
            boolean verified,
            String message) {

        this.certificateId = certificateId;
        this.holderName = holderName;
        this.institutionName = institutionName;
        this.courseName = courseName;
        this.issueDate = issueDate;
        this.storedHash = storedHash;
        this.calculatedHash = calculatedHash;
        this.status = status;
        this.hashMatches = hashMatches;
        this.statusIsValid = statusIsValid;
        this.signaturePresent = signaturePresent;
        this.signatureValid = signatureValid;
        this.signingKeyId = signingKeyId;
        this.verified = verified;
        this.message = message;
    }

    public String getCertificateId() {
        return certificateId;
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

    public String getIssueDate() {
        return issueDate;
    }

    public String getStoredHash() {
        return storedHash;
    }

    public String getCalculatedHash() {
        return calculatedHash;
    }

    public String getStatus() {
        return status;
    }

    public boolean isHashMatches() {
        return hashMatches;
    }

    public boolean isStatusIsValid() {
        return statusIsValid;
    }

    public boolean isSignaturePresent() {
        return signaturePresent;
    }

    public boolean isSignatureValid() {
        return signatureValid;
    }

    public String getSigningKeyId() {
        return signingKeyId;
    }

    public boolean isVerified() {
        return verified;
    }

    public String getMessage() {
        return message;
    }
}

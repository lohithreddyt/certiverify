package com.certiverify.application.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.certiverify.application.client.CertificateServiceClient;
import com.certiverify.application.dto.ApplicationRequest;
import com.certiverify.application.dto.ApplicationResponse;
import com.certiverify.application.dto.CertificateResponse;
import com.certiverify.application.dto.CertificateUpdateRequest;
import com.certiverify.application.dto.StatusHistoryResponse;
import com.certiverify.application.entity.ApplicationStatusHistory;
import com.certiverify.application.entity.CertificateApplication;
import com.certiverify.application.exception.ResourceNotFoundException;
import com.certiverify.application.repository.ApplicationRepository;
import com.certiverify.application.repository.ApplicationStatusHistoryRepository;

import feign.FeignException;

@Service
public class ApplicationService {

    private static final String PROCESSING = "PROCESSING";
    private static final String FAILED = "FAILED";
    private static final String REVOKED = "REVOKED";

    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final CertificateServiceClient certificateServiceClient;

    public ApplicationService(
            ApplicationRepository applicationRepository,
            ApplicationStatusHistoryRepository historyRepository,
            CertificateServiceClient certificateServiceClient) {

        this.applicationRepository = applicationRepository;
        this.historyRepository = historyRepository;
        this.certificateServiceClient = certificateServiceClient;
    }

    /*
     * Deliberately NOT @Transactional.
     *
     * A local database transaction cannot roll back a call that already
     * succeeded in another microservice. Instead each step is saved on its
     * own, and if Certificate Service fails the application is kept with
     * status FAILED (visible in the history) rather than silently lost.
     */
    public ApplicationResponse create(ApplicationRequest request) {

        CertificateApplication application = new CertificateApplication();
        applyRequest(application, request);
        application.setStatus(PROCESSING);

        application = applicationRepository.save(application);
        recordStatus(application, null, PROCESSING);

        CertificateResponse certificate;

        try {
            certificate = certificateServiceClient.generateCertificate(
                    application.getApplicantName(),
                    application.getInstitutionName(),
                    application.getCourseName());

        } catch (FeignException e) {

            application.setStatus(FAILED);
            applicationRepository.save(application);
            recordStatus(application, PROCESSING, FAILED);

            // GlobalExceptionHandler turns this into 503 / 502
            throw e;
        }

        application.setCertificateId(certificate.getCertificateId());
        application.setStatus(certificate.getStatus());
        application = applicationRepository.save(application);
        recordStatus(application, PROCESSING, certificate.getStatus());

        return toResponse(application);
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> search(
            String status,
            String institutionName) {

        boolean hasStatus = status != null && !status.isBlank();
        boolean hasInstitution = institutionName != null && !institutionName.isBlank();

        List<CertificateApplication> result;

        if (hasStatus && hasInstitution) {
            result = applicationRepository
                    .findByStatusIgnoreCaseAndInstitutionNameContainingIgnoreCase(
                            status.trim(), institutionName.trim());
        } else if (hasStatus) {
            result = applicationRepository.findByStatusIgnoreCase(status.trim());
        } else if (hasInstitution) {
            result = applicationRepository
                    .findByInstitutionNameContainingIgnoreCase(institutionName.trim());
        } else {
            result = applicationRepository.findAll();
        }

        return result.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ApplicationResponse getById(Long id) {
        return toResponse(findOrThrow(id));
    }

    @Transactional(readOnly = true)
    public List<StatusHistoryResponse> getHistory(Long id) {

        findOrThrow(id);

        return historyRepository
                .findByApplicationIdOrderByChangedAtAsc(id)
                .stream()
                .map(h -> new StatusHistoryResponse(
                        h.getOldStatus(),
                        h.getNewStatus(),
                        h.getChangedAt().toString()))
                .toList();
    }

    /*
     * The remote certificate is updated first so that the stored
     * application and its certificate never disagree. If the remote call
     * fails nothing is changed locally.
     */
    public ApplicationResponse update(Long id, ApplicationRequest request) {

        CertificateApplication application = findOrThrow(id);
        applyRequest(application, request);

        if (application.getCertificateId() != null) {
            certificateServiceClient.updateCertificate(
                    application.getCertificateId(),
                    new CertificateUpdateRequest(
                            application.getApplicantName(),
                            application.getInstitutionName(),
                            application.getCourseName(),
                            null));
        }

        return toResponse(applicationRepository.save(application));
    }

    /*
     * Deleting an application revokes its certificate first (the
     * certificate is kept for audit, but verification will reject it).
     * If the revoke call fails, nothing is deleted.
     */
    @Transactional
    public void delete(Long id) {

        CertificateApplication application = findOrThrow(id);

        if (application.getCertificateId() != null) {
            try {
                certificateServiceClient.updateCertificate(
                        application.getCertificateId(),
                        new CertificateUpdateRequest(null, null, null, REVOKED));
            } catch (FeignException.NotFound ignored) {
                // certificate already gone - nothing to revoke
            }
        }

        applicationRepository.delete(application);
    }

    private CertificateApplication findOrThrow(Long id) {

        return applicationRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Application not found with id " + id));
    }

    private void applyRequest(
            CertificateApplication application,
            ApplicationRequest request) {

        application.setApplicantName(request.getApplicantName().trim());
        application.setInstitutionName(request.getInstitutionName().trim());
        application.setCourseName(request.getCourseName().trim());
        application.setDescription(request.getDescription());
    }

    private void recordStatus(
            CertificateApplication application,
            String oldStatus,
            String newStatus) {

        historyRepository.save(new ApplicationStatusHistory(
                application,
                oldStatus,
                newStatus,
                LocalDateTime.now()));
    }

    private ApplicationResponse toResponse(
            CertificateApplication application) {

        return new ApplicationResponse(
                application.getId(),
                application.getApplicantName(),
                application.getInstitutionName(),
                application.getCourseName(),
                application.getDescription(),
                application.getStatus(),
                application.getCertificateId());
    }
}

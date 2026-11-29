package com.certiverify.application.service;

import static com.certiverify.application.support.TestData.certificate;
import static com.certiverify.application.support.TestData.feign;
import static com.certiverify.application.support.TestData.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.certiverify.application.client.CertificateServiceClient;
import com.certiverify.application.dto.ApplicationResponse;
import com.certiverify.application.dto.CertificateUpdateRequest;
import com.certiverify.application.dto.StatusHistoryResponse;
import com.certiverify.application.entity.ApplicationStatusHistory;
import com.certiverify.application.entity.CertificateApplication;
import com.certiverify.application.exception.ResourceNotFoundException;
import com.certiverify.application.repository.ApplicationRepository;
import com.certiverify.application.repository.ApplicationStatusHistoryRepository;

import feign.FeignException;

/** Unit tests: repositories and the Certificate Service client are mocked. */
@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private ApplicationRepository applicationRepository;

    @Mock
    private ApplicationStatusHistoryRepository historyRepository;

    @Mock
    private CertificateServiceClient certificateClient;

    private ApplicationService service;

    @BeforeEach
    void setUp() {
        service = new ApplicationService(applicationRepository, historyRepository, certificateClient);
    }

    private void saveReturnsArgument() {
        when(applicationRepository.save(any(CertificateApplication.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    private CertificateApplication storedApplication(String certificateId) {
        CertificateApplication application = new CertificateApplication();
        application.setApplicantName("Ravi Kumar");
        application.setInstitutionName("ABC University");
        application.setCourseName("B.Tech CSE");
        application.setStatus("VALID");
        application.setCertificateId(certificateId);
        return application;
    }

    // ---------------------------------------------------------------- create

    @Test
    @DisplayName("create: asks Certificate Service for a certificate and links it")
    void create_success_linksCertificate() {

        saveReturnsArgument();
        when(certificateClient.generateCertificate("Ravi Kumar", "ABC University", "B.Tech CSE"))
                .thenReturn(certificate("CERT-111", "VALID"));

        ApplicationResponse response = service.create(
                request("  Ravi Kumar ", "ABC University  ", " B.Tech CSE"));

        assertThat(response.getCertificateId()).isEqualTo("CERT-111");
        assertThat(response.getStatus()).isEqualTo("VALID");
        assertThat(response.getApplicantName()).isEqualTo("Ravi Kumar");
    }

    @Test
    @DisplayName("create: status history records PROCESSING and then the final status")
    void create_success_recordsHistory() {

        saveReturnsArgument();
        when(certificateClient.generateCertificate(anyString(), anyString(), anyString()))
                .thenReturn(certificate("CERT-111", "VALID"));

        service.create(request("A", "B", "C"));

        ArgumentCaptor<ApplicationStatusHistory> history =
                ArgumentCaptor.forClass(ApplicationStatusHistory.class);
        verify(historyRepository, times(2)).save(history.capture());

        assertThat(history.getAllValues().get(0).getOldStatus()).isNull();
        assertThat(history.getAllValues().get(0).getNewStatus()).isEqualTo("PROCESSING");
        assertThat(history.getAllValues().get(1).getOldStatus()).isEqualTo("PROCESSING");
        assertThat(history.getAllValues().get(1).getNewStatus()).isEqualTo("VALID");
    }

    @Test
    @DisplayName("create: when Certificate Service fails the application is kept as FAILED")
    void create_certificateServiceDown_marksFailedAndRethrows() {

        saveReturnsArgument();
        when(certificateClient.generateCertificate(anyString(), anyString(), anyString()))
                .thenThrow(feign(503));

        assertThatThrownBy(() -> service.create(request("A", "B", "C")))
                .isInstanceOf(FeignException.class);

        ArgumentCaptor<CertificateApplication> saved =
                ArgumentCaptor.forClass(CertificateApplication.class);
        verify(applicationRepository, times(2)).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo("FAILED");
        assertThat(saved.getValue().getCertificateId()).isNull();

        ArgumentCaptor<ApplicationStatusHistory> history =
                ArgumentCaptor.forClass(ApplicationStatusHistory.class);
        verify(historyRepository, times(2)).save(history.capture());
        assertThat(history.getAllValues().get(1).getNewStatus()).isEqualTo("FAILED");
    }

    // ------------------------------------------------------------------ read

    @Test
    void getById_returnsApplication() {

        CertificateApplication application = storedApplication("CERT-1");
        when(applicationRepository.findById(5L)).thenReturn(Optional.of(application));

        ApplicationResponse response = service.getById(5L);

        assertThat(response.getCertificateId()).isEqualTo("CERT-1");
        assertThat(response.getCourseName()).isEqualTo("B.Tech CSE");
    }

    @Test
    void getById_unknown_throwsNotFound() {

        when(applicationRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Application not found with id 99");
    }

    @Test
    @DisplayName("search: picks the right repository query for each filter combination")
    void search_usesMatchingRepositoryMethod() {

        List<CertificateApplication> found = List.of(storedApplication("CERT-1"));
        when(applicationRepository.findAll()).thenReturn(found);
        when(applicationRepository.findByStatusIgnoreCase("VALID")).thenReturn(found);
        when(applicationRepository.findByInstitutionNameContainingIgnoreCase("abc")).thenReturn(found);
        when(applicationRepository
                .findByStatusIgnoreCaseAndInstitutionNameContainingIgnoreCase("VALID", "abc"))
                .thenReturn(found);

        assertThat(service.search(null, null)).hasSize(1);
        assertThat(service.search(" ", " ")).hasSize(1);
        assertThat(service.search(" VALID ", null)).hasSize(1);
        assertThat(service.search(null, " abc ")).hasSize(1);
        assertThat(service.search("VALID", "abc")).hasSize(1);
    }

    @Test
    void getHistory_mapsRowsInOrder() {

        CertificateApplication application = storedApplication("CERT-1");
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(historyRepository.findByApplicationIdOrderByChangedAtAsc(1L)).thenReturn(List.of(
                new ApplicationStatusHistory(application, null, "PROCESSING", LocalDateTime.of(2026, 1, 1, 10, 0)),
                new ApplicationStatusHistory(application, "PROCESSING", "VALID", LocalDateTime.of(2026, 1, 1, 10, 1))));

        List<StatusHistoryResponse> history = service.getHistory(1L);

        assertThat(history).extracting(StatusHistoryResponse::getNewStatus)
                .containsExactly("PROCESSING", "VALID");
    }

    @Test
    void getHistory_unknownApplication_throwsNotFound() {

        when(applicationRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getHistory(7L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------------------------------------------------------------- update

    @Test
    @DisplayName("update: the linked certificate is updated first, then the application saved")
    void update_updatesCertificateAndApplication() {

        CertificateApplication application = storedApplication("CERT-1");
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        saveReturnsArgument();

        ApplicationResponse response = service.update(1L, request("Ravi K", "ABC University", "B.Tech AI"));

        ArgumentCaptor<CertificateUpdateRequest> sent =
                ArgumentCaptor.forClass(CertificateUpdateRequest.class);
        verify(certificateClient).updateCertificate(eq("CERT-1"), sent.capture());

        assertThat(sent.getValue().getHolderName()).isEqualTo("Ravi K");
        assertThat(sent.getValue().getCourseName()).isEqualTo("B.Tech AI");
        assertThat(sent.getValue().getStatus()).isNull();       // status is not touched
        assertThat(response.getCourseName()).isEqualTo("B.Tech AI");
    }

    @Test
    @DisplayName("update: if Certificate Service fails nothing is saved locally")
    void update_remoteFailure_savesNothing() {

        when(applicationRepository.findById(1L)).thenReturn(Optional.of(storedApplication("CERT-1")));
        when(certificateClient.updateCertificate(anyString(), any(CertificateUpdateRequest.class)))
                .thenThrow(feign(500));

        assertThatThrownBy(() -> service.update(1L, request("A", "B", "C")))
                .isInstanceOf(FeignException.class);

        verify(applicationRepository, never()).save(any());
    }

    @Test
    void update_applicationWithoutCertificate_skipsRemoteCall() {

        when(applicationRepository.findById(1L)).thenReturn(Optional.of(storedApplication(null)));
        saveReturnsArgument();

        service.update(1L, request("A", "B", "C"));

        verify(certificateClient, never()).updateCertificate(anyString(), any());
    }

    // ---------------------------------------------------------------- delete

    @Test
    @DisplayName("delete: revokes the certificate first, then removes the application")
    void delete_revokesCertificateThenDeletes() {

        CertificateApplication application = storedApplication("CERT-1");
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));

        service.delete(1L);

        ArgumentCaptor<CertificateUpdateRequest> sent =
                ArgumentCaptor.forClass(CertificateUpdateRequest.class);
        verify(certificateClient).updateCertificate(eq("CERT-1"), sent.capture());
        assertThat(sent.getValue().getStatus()).isEqualTo("REVOKED");

        verify(applicationRepository).delete(application);
    }

    @Test
    @DisplayName("delete: a certificate that no longer exists does not block the delete")
    void delete_certificateAlreadyGone_stillDeletes() {

        CertificateApplication application = storedApplication("CERT-1");
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(certificateClient.updateCertificate(anyString(), any(CertificateUpdateRequest.class)))
                .thenThrow(feign(404));

        service.delete(1L);

        verify(applicationRepository).delete(application);
    }

    @Test
    @DisplayName("delete: if the revoke fails the application is NOT deleted")
    void delete_revokeFails_doesNotDelete() {

        when(applicationRepository.findById(1L)).thenReturn(Optional.of(storedApplication("CERT-1")));
        when(certificateClient.updateCertificate(anyString(), any(CertificateUpdateRequest.class)))
                .thenThrow(feign(500));

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(FeignException.class);

        verify(applicationRepository, never()).delete(any());
    }

    @Test
    void delete_unknownApplication_throwsNotFound() {

        when(applicationRepository.findById(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(3L)).isInstanceOf(ResourceNotFoundException.class);

        verify(certificateClient, never()).updateCertificate(anyString(), any());
    }
}

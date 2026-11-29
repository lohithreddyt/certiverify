package com.certiverify.certificate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.certiverify.certificate.dto.CertificateUpdateRequest;
import com.certiverify.certificate.entity.Certificate;
import com.certiverify.certificate.exception.ResourceNotFoundException;
import com.certiverify.certificate.repository.CertificateRepository;

/** Unit tests of the issuing logic - repository and signer are mocked. */
@ExtendWith(MockitoExtension.class)
class CertificateServiceTest {

    @Mock
    private CertificateRepository repository;

    @Mock
    private DigitalSignatureService signatureService;

    private CertificateService service;

    @BeforeEach
    void setUp() {
        service = new CertificateService(repository, signatureService);
    }

    private static String sha256(String data) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8)));
    }

    private void stubSaveAndSigner() {
        when(repository.existsByCertificateId(anyString())).thenReturn(false);
        when(repository.save(any(Certificate.class))).thenAnswer(call -> call.getArgument(0));
        when(signatureService.sign(anyString())).thenReturn("SIGNATURE");
        when(signatureService.getKeyId()).thenReturn("key-1");
    }

    private Certificate existing() {
        Certificate certificate = new Certificate();
        certificate.setCertificateId("CERT-EXISTING1");
        certificate.setHolderName("Ravi Kumar");
        certificate.setInstitutionName("ABC University");
        certificate.setCourseName("B.Tech CSE");
        certificate.setIssueDate("2026-01-15");
        certificate.setCertificateHash("old-hash");
        certificate.setStatus("VALID");
        return certificate;
    }

    // ---------------------------------------------------------------- generate

    @Test
    @DisplayName("generate: builds a VALID, hashed and signed certificate")
    void generate_createsSignedCertificate() throws Exception {

        stubSaveAndSigner();

        Certificate result = service.generate("  Ravi Kumar ", " ABC University", "B.Tech CSE  ");

        String today = LocalDate.now().toString();

        assertThat(result.getCertificateId()).matches("CERT-[0-9A-F]{12}");
        assertThat(result.getHolderName()).isEqualTo("Ravi Kumar");
        assertThat(result.getInstitutionName()).isEqualTo("ABC University");
        assertThat(result.getCourseName()).isEqualTo("B.Tech CSE");
        assertThat(result.getIssueDate()).isEqualTo(today);
        assertThat(result.getStatus()).isEqualTo("VALID");
        assertThat(result.getCertificateHash())
                .isEqualTo(sha256("Ravi KumarABC UniversityB.Tech CSE" + today));
        assertThat(result.getDigitalSignature()).isEqualTo("SIGNATURE");
        assertThat(result.getSigningKeyId()).isEqualTo("key-1");
    }

    @Test
    @DisplayName("generate: the signed text is the canonical payload of the stored data")
    void generate_signsCanonicalPayload() {

        stubSaveAndSigner();

        Certificate result = service.generate("Ravi Kumar", "ABC University", "B.Tech CSE");

        ArgumentCaptor<String> signed = ArgumentCaptor.forClass(String.class);
        verify(signatureService).sign(signed.capture());

        assertThat(signed.getValue()).isEqualTo(DigitalSignatureService.canonicalPayload(
                result.getCertificateId(), "Ravi Kumar", "ABC University",
                "B.Tech CSE", result.getIssueDate()));
    }

    @Test
    @DisplayName("generate: picks another ID when the first one is already used")
    void generate_retriesOnIdCollision() {

        when(repository.existsByCertificateId(anyString())).thenReturn(true, false);
        when(repository.save(any(Certificate.class))).thenAnswer(call -> call.getArgument(0));
        when(signatureService.sign(anyString())).thenReturn("SIGNATURE");

        service.generate("A", "B", "C");

        verify(repository, times(2)).existsByCertificateId(anyString());
    }

    @Test
    @DisplayName("generate: gives up after five ID collisions and saves nothing")
    void generate_failsWhenNoUniqueIdFound() {

        when(repository.existsByCertificateId(anyString())).thenReturn(true);

        assertThatThrownBy(() -> service.generate("A", "B", "C"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("unique certificate ID");

        verify(repository, never()).save(any());
    }

    // -------------------------------------------------------------------- read

    @Test
    void findByCertificateId_returnsCertificate() {

        Certificate certificate = existing();
        when(repository.findByCertificateId("CERT-EXISTING1")).thenReturn(Optional.of(certificate));

        assertThat(service.findByCertificateId("CERT-EXISTING1")).isSameAs(certificate);
    }

    @Test
    void findByCertificateId_throwsNotFound() {

        when(repository.findByCertificateId("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findByCertificateId("NOPE"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Certificate not found: NOPE");
    }

    @Test
    @DisplayName("search: chooses the right repository query for each filter combination")
    void search_usesMatchingRepositoryMethod() {

        List<Certificate> all = List.of(existing());
        when(repository.findAll()).thenReturn(all);
        when(repository.findByStatusIgnoreCase("VALID")).thenReturn(all);
        when(repository.findByInstitutionNameContainingIgnoreCase("abc")).thenReturn(all);
        when(repository.findByStatusIgnoreCaseAndInstitutionNameContainingIgnoreCase("VALID", "abc"))
                .thenReturn(all);

        assertThat(service.search(null, null)).isSameAs(all);
        assertThat(service.search("  ", "")).isSameAs(all);
        assertThat(service.search(" VALID ", null)).isSameAs(all);
        assertThat(service.search(null, " abc ")).isSameAs(all);
        assertThat(service.search("VALID", "abc")).isSameAs(all);
    }

    // ------------------------------------------------------------------ update

    @Test
    @DisplayName("update: changed data gets a new hash and a new signature")
    void update_recalculatesHashAndResigns() throws Exception {

        Certificate certificate = existing();
        when(repository.findByCertificateId("CERT-EXISTING1")).thenReturn(Optional.of(certificate));
        when(repository.save(any(Certificate.class))).thenAnswer(call -> call.getArgument(0));
        when(signatureService.sign(anyString())).thenReturn("NEW-SIGNATURE");
        when(signatureService.getKeyId()).thenReturn("key-1");

        CertificateUpdateRequest request = new CertificateUpdateRequest();
        request.setHolderName("  Ravi K ");

        Certificate result = service.update("CERT-EXISTING1", request);

        assertThat(result.getHolderName()).isEqualTo("Ravi K");
        assertThat(result.getInstitutionName()).isEqualTo("ABC University");   // untouched
        assertThat(result.getCertificateHash())
                .isEqualTo(sha256("Ravi KABC UniversityB.Tech CSE2026-01-15"));
        assertThat(result.getDigitalSignature()).isEqualTo("NEW-SIGNATURE");
        assertThat(result.getCertificateId()).isEqualTo("CERT-EXISTING1");       // never changes
        assertThat(result.getIssueDate()).isEqualTo("2026-01-15");               // never changes
    }

    @Test
    @DisplayName("update: status is normalised to upper case (revocation)")
    void update_revokesCertificate() {

        Certificate certificate = existing();
        when(repository.findByCertificateId("CERT-EXISTING1")).thenReturn(Optional.of(certificate));
        when(repository.save(any(Certificate.class))).thenAnswer(call -> call.getArgument(0));
        when(signatureService.sign(anyString())).thenReturn("SIG");

        CertificateUpdateRequest request = new CertificateUpdateRequest();
        request.setStatus(" revoked ");

        assertThat(service.update("CERT-EXISTING1", request).getStatus()).isEqualTo("REVOKED");
    }

    @Test
    void update_unknownCertificate_throwsNotFound() {

        when(repository.findByCertificateId("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update("NOPE", new CertificateUpdateRequest()))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(repository, never()).save(any());
    }

    // ------------------------------------------------------------------ delete

    @Test
    void delete_removesCertificate() {

        Certificate certificate = existing();
        when(repository.findByCertificateId("CERT-EXISTING1")).thenReturn(Optional.of(certificate));

        service.delete("CERT-EXISTING1");

        verify(repository).delete(certificate);
    }

    @Test
    void delete_unknownCertificate_deletesNothing() {

        when(repository.findByCertificateId("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete("NOPE"))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(repository, never()).delete(any());
    }
}

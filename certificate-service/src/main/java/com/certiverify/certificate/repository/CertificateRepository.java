package com.certiverify.certificate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.certiverify.certificate.entity.Certificate;

public interface CertificateRepository
        extends JpaRepository<Certificate, Long> {

    Optional<Certificate> findByCertificateId(
            String certificateId);

    boolean existsByCertificateId(
            String certificateId);

    List<Certificate> findByStatusIgnoreCase(
            String status);

    List<Certificate> findByInstitutionNameContainingIgnoreCase(
            String institutionName);

    List<Certificate> findByStatusIgnoreCaseAndInstitutionNameContainingIgnoreCase(
            String status,
            String institutionName);
}

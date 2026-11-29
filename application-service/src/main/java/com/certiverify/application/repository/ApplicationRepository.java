package com.certiverify.application.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.certiverify.application.entity.CertificateApplication;

public interface ApplicationRepository
        extends JpaRepository<CertificateApplication, Long> {

    List<CertificateApplication> findByStatusIgnoreCase(String status);

    List<CertificateApplication> findByInstitutionNameContainingIgnoreCase(
            String institutionName);

    List<CertificateApplication> findByStatusIgnoreCaseAndInstitutionNameContainingIgnoreCase(
            String status,
            String institutionName);
}

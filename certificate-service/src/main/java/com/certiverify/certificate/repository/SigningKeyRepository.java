package com.certiverify.certificate.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.certiverify.certificate.entity.SigningKey;

public interface SigningKeyRepository
        extends JpaRepository<SigningKey, Long> {

    Optional<SigningKey> findByKeyName(String keyName);
}

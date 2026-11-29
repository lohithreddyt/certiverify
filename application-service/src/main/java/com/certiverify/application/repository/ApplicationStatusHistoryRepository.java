package com.certiverify.application.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.certiverify.application.entity.ApplicationStatusHistory;

public interface ApplicationStatusHistoryRepository
        extends JpaRepository<ApplicationStatusHistory, Long> {

    List<ApplicationStatusHistory> findByApplicationIdOrderByChangedAtAsc(
            Long applicationId);
}

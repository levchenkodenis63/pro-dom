package ru.prodom.assistant.crm.internal;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncStateRepository extends JpaRepository<SyncState, Integer> { }

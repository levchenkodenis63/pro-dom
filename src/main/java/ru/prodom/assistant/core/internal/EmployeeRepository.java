package ru.prodom.assistant.core.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.prodom.assistant.core.Employee;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {

    Optional<Employee> findByExternalId(String externalId);

    List<Employee> findByActiveTrue();

    List<Employee> findByNameIgnoreCase(String name);

    List<Employee> findByNameContainingIgnoreCase(String part);
}

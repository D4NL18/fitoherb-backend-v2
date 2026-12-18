package com.fitoherb.fitoherb_backend_v2.repositories;

import com.fitoherb.fitoherb_backend_v2.entities.MonthlyDashboardPublication;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MonthlyDashboardPublicationRepository extends JpaRepository<MonthlyDashboardPublication, String> {

    Optional<MonthlyDashboardPublication> findByMonth(String month);

    List<MonthlyDashboardPublication> findAllByOrderByMonthDesc();

    Optional<MonthlyDashboardPublication> findFirstByMonthStartingWithOrderByMonthDesc(String yearPrefix);

    Optional<MonthlyDashboardPublication> findFirstByOrderByMonthDesc();
}

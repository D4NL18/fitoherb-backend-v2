package com.fitoherb.fitoherb_backend_v2.repositories;

import com.fitoherb.fitoherb_backend_v2.entities.Campaign;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface CampaignRepository extends JpaRepository<Campaign, String> {

    List<Campaign> findAllByOrderByStartDateDesc();

    List<Campaign> findAllByActiveTrueOrderByStartDateDesc();

    @Modifying
    @Query("UPDATE campaigns c SET c.active = false WHERE c.active = true AND c.endDate < :today")
    int deactivateExpiredCampaigns(@Param("today") LocalDate today);
}

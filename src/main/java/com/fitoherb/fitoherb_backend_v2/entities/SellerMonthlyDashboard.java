package com.fitoherb.fitoherb_backend_v2.entities;

import jakarta.persistence.*;
import lombok.*;

@Table(name = "seller_monthly_dashboards")
@Entity(name = "seller_monthly_dashboards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "id")
public class SellerMonthlyDashboard {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "publication_id", nullable = false)
    private MonthlyDashboardPublication publication;

    @Column(name = "seller_code", nullable = false, length = 30)
    private String sellerCode;

    @Column(name = "seller_name", nullable = false, length = 150)
    private String sellerName;

    @Column(name = "has_individual_dashboard", nullable = false)
    private boolean hasIndividualDashboard;

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;
}

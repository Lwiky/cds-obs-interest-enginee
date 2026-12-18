package com.hsbc.obs.interest.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;

/** FRD §4.1 ACCOUNT_INTEREST_PROFILE. */
@Entity
@Table(name = "ACCOUNT_INTEREST_PROFILE")
public class AccountProfileEntity {

    @Id
    @Column(name = "ACCOUNT_ID", length = 40)
    public String accountId;

    @Column(name = "CURRENCY", length = 3, nullable = false)
    public String currency;

    @Column(name = "PRODUCT_CODE", length = 10)
    public String productCode;

    @Column(name = "CUSTOMER_GROUP", length = 20)
    public String customerGroup;

    @Column(name = "STAFF_IND", length = 1)
    public String staffInd = "N";

    @Column(name = "NCI_EXEMPT_IND", length = 1)
    public String nciExemptInd = "N";

    @Column(name = "SCHEME_OVERRIDE_ID", length = 40)
    public String schemeOverrideId;

    @Column(name = "OVERRIDE_FROM_DATE")
    public LocalDate overrideFromDate;

    @Column(name = "OVERRIDE_TO_DATE")
    public LocalDate overrideToDate;

    @Column(name = "SEGMENT_SCHEME_ID", length = 40)
    public String segmentSchemeId;

    @Column(name = "DEFAULT_SCHEME_ID", length = 40)
    public String defaultSchemeId;

    public static AccountProfileEntity of(String accountId, String currency, String defaultSchemeId) {
        AccountProfileEntity entity = new AccountProfileEntity();
        entity.accountId = accountId;
        entity.currency = currency;
        entity.defaultSchemeId = defaultSchemeId;
        return entity;
    }

    public boolean staff() {
        return "Y".equalsIgnoreCase(staffInd);
    }

    public boolean nciExempt() {
        return "Y".equalsIgnoreCase(nciExemptInd);
    }
}

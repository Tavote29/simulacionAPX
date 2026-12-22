package com.bbva.simu.dto.accounts;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Bank account. Data contract shared by transactions and libraries: no business logic.
 */
public class AccountDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String accountId;
    private String holderName;
    private String currencyCode;
    private BigDecimal balanceAmount;
    private String statusType;
    private LocalDate openingDate;

    public String getAccountId() {
        return accountId;
    }

    public void setAccountId(String accountId) {
        this.accountId = accountId;
    }

    public String getHolderName() {
        return holderName;
    }

    public void setHolderName(String holderName) {
        this.holderName = holderName;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public void setCurrencyCode(String currencyCode) {
        this.currencyCode = currencyCode;
    }

    public BigDecimal getBalanceAmount() {
        return balanceAmount;
    }

    public void setBalanceAmount(BigDecimal balanceAmount) {
        this.balanceAmount = balanceAmount;
    }

    public String getStatusType() {
        return statusType;
    }

    public void setStatusType(String statusType) {
        this.statusType = statusType;
    }

    public LocalDate getOpeningDate() {
        return openingDate;
    }

    public void setOpeningDate(LocalDate openingDate) {
        this.openingDate = openingDate;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof AccountDTO)) {
            return false;
        }
        AccountDTO that = (AccountDTO) other;
        return Objects.equals(accountId, that.accountId) && Objects.equals(holderName, that.holderName)
                && Objects.equals(currencyCode, that.currencyCode)
                && Objects.equals(balanceAmount, that.balanceAmount)
                && Objects.equals(statusType, that.statusType) && Objects.equals(openingDate, that.openingDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(accountId, holderName, currencyCode, balanceAmount, statusType, openingDate);
    }

    @Override
    public String toString() {
        return "AccountDTO{accountId='" + accountId + "', holderName='" + holderName + "', currencyCode='"
                + currencyCode + "', balanceAmount=" + balanceAmount + ", statusType='" + statusType
                + "', openingDate=" + openingDate + "}";
    }
}

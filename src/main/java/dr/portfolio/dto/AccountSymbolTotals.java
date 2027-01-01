package dr.portfolio.dto;

import java.time.LocalDateTime;

public class AccountSymbolTotals {

    private String accountName;
    private String symbol;
    private LocalDateTime lastSoldDate;
    private long maxDaysHeld;

    private double proceeds;
    private double costBasis;
    private double gain;
    private double percentGain;
    
    private double dividends;
    private double shortTermProceeds;
    private double shortTermCostBasis;
    private double shortTermGain;
    private double longTermProceeds;
    private double longTermCostBasis;
    private double longTermGain;
    private boolean hasShortTermLot;
    private boolean hasLongTermLot;
    private double totalReturn;
    private double totalReturnPercent;

    public AccountSymbolTotals(String accountName, String symbol) {
        this.accountName = accountName;
        this.symbol = symbol;
    }

    public void add(double proceeds, double costBasis) {
        this.proceeds += proceeds;
        this.costBasis += costBasis;
        recalc();
    }

    // Adds one matched lot to the totals and to the short/long-term split.
    public void addLot(double proceeds, double costBasis, boolean longTerm) {
        if (longTerm) {
            this.longTermProceeds += proceeds;
            this.longTermCostBasis += costBasis;
            this.hasLongTermLot = true;
        } else {
            this.shortTermProceeds += proceeds;
            this.shortTermCostBasis += costBasis;
            this.hasShortTermLot = true;
        }
        add(proceeds, costBasis);
    }

    public String getTermLabel() {
        if (hasShortTermLot && hasLongTermLot) {
            return "Mixed";
        }
        return hasLongTermLot ? "Long-Term" : "Short-Term";
    }

    public void addDividends(double dividends) {
        this.dividends += dividends;
        recalc();
    }

    private void recalc() {
        this.gain = this.proceeds - this.costBasis;
        this.shortTermGain = this.shortTermProceeds - this.shortTermCostBasis;
        this.longTermGain = this.longTermProceeds - this.longTermCostBasis;
        this.totalReturn = this.gain + this.dividends;
        this.percentGain = this.costBasis == 0 ? 0 : this.gain / this.costBasis;
        this.totalReturnPercent = this.costBasis == 0 ? 0 : this.totalReturn / this.costBasis;
    }

    public long getMaxDaysHeld() {
        return maxDaysHeld;
    }

    public void updateMaxDaysHeld(long daysHeld) {
        if (daysHeld > this.maxDaysHeld) {
            this.maxDaysHeld = daysHeld;
        }
    }
    
    public void updateLastSoldDate(LocalDateTime date) {
        if (lastSoldDate == null || date.isAfter(lastSoldDate)) {
            lastSoldDate = date;
        }
    }    

	public LocalDateTime getLastSoldDate() {
		return lastSoldDate;
	}

	public void setLastSoldDate(LocalDateTime lastSoldDate) {
		this.lastSoldDate = lastSoldDate;
	}

	public double getDividends() {
		return dividends;
	}

	public double getTotalReturn() {
		return totalReturn;
	}

	public double getTotalReturnPercent() {
		return totalReturnPercent;
	}

	public double getPercentGain() {
		return percentGain;
	}

	public String getAccountName() {
        return accountName;
    }

    public String getSymbol() {
        return symbol;
    }

    public double getProceeds() {
        return proceeds;
    }

    public double getCostBasis() {
        return costBasis;
    }

    public double getGain() {
        return gain;
    }

    public double getShortTermProceeds() { return shortTermProceeds; }
    public double getShortTermCostBasis() { return shortTermCostBasis; }
    public double getShortTermGain() { return shortTermGain; }
    public double getLongTermProceeds() { return longTermProceeds; }
    public double getLongTermCostBasis() { return longTermCostBasis; }
    public double getLongTermGain() { return longTermGain; }
    public boolean isHasShortTermLot() { return hasShortTermLot; }
    public boolean isHasLongTermLot() { return hasLongTermLot; }
}

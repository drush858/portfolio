package dr.portfolio.dto;

public class AccountSoldTotals {

    private String accountName;
    private double totalProceeds;
    private double totalCostBasis;
    private double totalGain;
    private double totalPercentGain;
    private double dividends;
    private double shortTermProceeds;
    private double shortTermCostBasis;
    private double shortTermGain;
    private double longTermProceeds;
    private double longTermCostBasis;
    private double longTermGain;
    private double totalReturn;
    private double totalReturnPercent;

    public AccountSoldTotals(String accountName) {
        this.accountName = accountName;
    }

    public void add(double proceeds, double costBasis) {
        this.totalProceeds += proceeds;
        this.totalCostBasis += costBasis;
        recalc();
    }

    // Adds one matched lot to the totals and to the short/long-term split.
    public void addLot(double proceeds, double costBasis, boolean longTerm) {
        if (longTerm) {
            this.longTermProceeds += proceeds;
            this.longTermCostBasis += costBasis;
        } else {
            this.shortTermProceeds += proceeds;
            this.shortTermCostBasis += costBasis;
        }
        add(proceeds, costBasis);
    }

    public void addDividends(double dividends) {
        this.dividends += dividends;
        recalc();
    }

    private void recalc() {
        this.totalGain = this.totalProceeds - this.totalCostBasis;
        this.shortTermGain = this.shortTermProceeds - this.shortTermCostBasis;
        this.longTermGain = this.longTermProceeds - this.longTermCostBasis;
        this.totalReturn = this.totalGain + this.dividends;
        this.totalPercentGain = this.totalCostBasis == 0 ? 0 : this.totalGain / this.totalCostBasis;
        this.totalReturnPercent = this.totalCostBasis == 0 ? 0 : this.totalReturn / this.totalCostBasis;
    }
    
    // getters
    
    public String getAccountName() { return accountName; }
    public double getDividends() {
		return dividends;
	}

	public double getTotalReturn() {
		return totalReturn;
	}

	public double getTotalReturnPercent() {
		return totalReturnPercent;
	}

	public double getTotalPercentGain() { return totalPercentGain; }

	public double getTotalProceeds() { return totalProceeds; }
    public double getTotalCostBasis() { return totalCostBasis; }
    public double getTotalGain() { return totalGain; }
    public double getShortTermProceeds() { return shortTermProceeds; }
    public double getShortTermCostBasis() { return shortTermCostBasis; }
    public double getShortTermGain() { return shortTermGain; }
    public double getLongTermProceeds() { return longTermProceeds; }
    public double getLongTermCostBasis() { return longTermCostBasis; }
    public double getLongTermGain() { return longTermGain; }
}
